terraform {
  required_version = ">= 1.9.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.70"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }

  # Configured via: terraform init -backend-config=backend.hcl
  # (Create bucket & lock table once using infrastructure/terraform/bootstrap/)
  backend "s3" {}
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = var.project_name
      Environment = "dev"
      ManagedBy   = "terraform"
    }
  }
}

variable "aws_region" {
  type    = string
  default = "ap-south-1"
}

variable "project_name" {
  type    = string
  default = "chainpulse"
}

variable "github_repo" {
  type    = string
  default = "vikasalapati/ai-inventory-supply-chain-platform"
}

variable "create_oidc_provider" {
  type    = bool
  default = true
}

variable "enable_redis" {
  description = "Enable single-node ElastiCache Redis cache.t4g.micro (set false for ultra-low cost tests)."
  type        = bool
  default     = false
}

variable "alert_email" {
  description = "Email address for CloudWatch alarms and AWS Budget monthly alerts."
  type        = string
  default     = ""
}

variable "monthly_budget_usd" {
  type    = string
  default = "10"
}

variable "image_tag" {
  description = "Initial container image tag in ECR (GitHub Actions rolls forward with git SHA)."
  type        = string
  default     = "latest"
}

data "aws_availability_zones" "available" {
  state = "available"
}

locals {
  name_prefix = "${var.project_name}-dev"
  azs         = slice(data.aws_availability_zones.available.names, 0, 2)
}

# App secrets generated directly in Secrets Manager (zero plaintext secrets in tfvars/Git).
resource "random_password" "jwt_secret" {
  length  = 48
  special = false
}

resource "aws_secretsmanager_secret" "jwt_secret" {
  name                    = "${local.name_prefix}/jwt-secret"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "jwt_secret" {
  secret_id     = aws_secretsmanager_secret.jwt_secret.id
  secret_string = random_password.jwt_secret.result
}

resource "random_password" "ai_token" {
  length  = 48
  special = false
}

resource "aws_secretsmanager_secret" "ai_token" {
  name                    = "${local.name_prefix}/ai-service-token"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "ai_token" {
  secret_id     = aws_secretsmanager_secret.ai_token.id
  secret_string = random_password.ai_token.result
}

# 1) Network: NO NAT Gateway in dev (saves ~32 USD/mo!)
module "vpc" {
  source             = "../../modules/vpc"
  name_prefix        = local.name_prefix
  azs                = local.azs
  enable_nat_gateway = false
}

# 2) Least-privilege Security Group chaining
module "security" {
  source      = "../../modules/security"
  name_prefix = local.name_prefix
  vpc_id      = module.vpc.vpc_id
}

# 3) Container Registries
module "ecr" {
  source               = "../../modules/ecr"
  name_prefix          = local.name_prefix
  image_tag_mutability = "MUTABLE"
}

# 4) PostgreSQL 16 (Single-AZ db.t4g.micro — Free Tier eligible in Year 1)
module "rds" {
  source                  = "../../modules/rds"
  name_prefix             = local.name_prefix
  isolated_subnet_ids     = module.vpc.isolated_subnet_ids
  rds_sg_id               = module.security.rds_sg_id
  instance_class          = "db.t4g.micro"
  multi_az                = false
  backup_retention_period = 1
  deletion_protection     = false
  skip_final_snapshot     = true
}

# 5) Optional Redis 7 (toggle enable_redis = true when testing cache layer in AWS)
module "redis" {
  source              = "../../modules/redis"
  name_prefix         = local.name_prefix
  enable_redis        = var.enable_redis
  isolated_subnet_ids = module.vpc.isolated_subnet_ids
  redis_sg_id         = module.security.redis_sg_id
  node_type           = "cache.t4g.micro"
  num_cache_clusters  = 1
}

# 6) ALB (origin-locked via X-Origin-Verify header)
module "alb" {
  source            = "../../modules/alb"
  name_prefix       = local.name_prefix
  vpc_id            = module.vpc.vpc_id
  public_subnet_ids = module.vpc.public_subnet_ids
  alb_sg_id         = module.security.alb_sg_id
}

# 7) S3 + CloudFront (single HTTPS domain for UI /* and API /api/*)
module "frontend" {
  source                     = "../../modules/frontend"
  name_prefix                = local.name_prefix
  alb_dns_name               = module.alb.alb_dns_name
  origin_verify_header_value = module.alb.origin_verify_header_value
  alb_use_https              = false
}

# 8) IAM Roles (ECS execution, least-privilege task roles, GitHub OIDC deploy role)
module "iam" {
  source               = "../../modules/iam"
  name_prefix          = local.name_prefix
  github_repo          = var.github_repo
  environment          = "dev"
  create_oidc_provider = var.create_oidc_provider
  secret_arns = compact([
    module.rds.master_secret_arn,
    aws_secretsmanager_secret.jwt_secret.arn,
    aws_secretsmanager_secret.ai_token.arn,
    module.redis.auth_secret_arn
  ])
  ecr_repository_arns         = values(module.ecr.repository_arns)
  frontend_bucket_arn         = module.frontend.bucket_arn
  cloudfront_distribution_arn = module.frontend.distribution_arn
}

# 9) ECS Fargate Services (uses public subnets + assign_public_ip only because NAT is disabled in dev;
#    Security Groups still block ALL inbound traffic except ALB -> backend:8080 and backend -> ai:8000!)
module "ecs" {
  source                    = "../../modules/ecs"
  name_prefix               = local.name_prefix
  aws_region                = var.aws_region
  vpc_id                    = module.vpc.vpc_id
  subnet_ids                = module.vpc.public_subnet_ids
  assign_public_ip          = true
  backend_sg_id             = module.security.backend_sg_id
  ai_sg_id                  = module.security.ai_sg_id
  target_group_arn          = module.alb.target_group_arn
  execution_role_arn        = module.iam.ecs_execution_role_arn
  backend_task_role_arn     = module.iam.ecs_backend_task_role_arn
  ai_task_role_arn          = module.iam.ecs_ai_task_role_arn
  backend_image             = "${module.ecr.repository_urls["backend"]}:${var.image_tag}"
  ai_image                  = "${module.ecr.repository_urls["ai-service"]}:${var.image_tag}"
  backend_cpu               = 512
  backend_memory            = 1024
  ai_cpu                    = 256
  ai_memory                 = 512
  backend_desired_count     = 1
  ai_desired_count          = 1
  enable_container_insights = false
  log_retention_days        = 7
  db_host                   = module.rds.endpoint
  db_port                   = module.rds.port
  db_name                   = module.rds.db_name
  db_username               = module.rds.username
  db_secret_arn             = module.rds.master_secret_arn
  redis_host                = module.redis.endpoint
  redis_auth_secret_arn     = module.redis.auth_secret_arn
  jwt_secret_arn            = aws_secretsmanager_secret.jwt_secret.arn
  ai_token_secret_arn       = aws_secretsmanager_secret.ai_token.arn
  cors_allowed_origins      = module.frontend.cloudfront_url
  enable_autoscaling        = false
}

# 10) CloudWatch Alarms + AWS Budgets monthly alert
module "monitoring" {
  source                  = "../../modules/monitoring"
  name_prefix             = local.name_prefix
  alert_email             = var.alert_email
  monthly_budget_usd      = var.monthly_budget_usd
  alb_arn_suffix          = module.alb.alb_arn_suffix
  target_group_arn_suffix = module.alb.target_group_arn_suffix
  ecs_cluster_name        = module.ecs.cluster_name
  backend_service_name    = module.ecs.backend_service_name
  rds_instance_id         = module.rds.instance_id
}

output "app_url" {
  value = module.frontend.cloudfront_url
}

output "frontend_bucket" {
  value = module.frontend.bucket_name
}

output "cloudfront_distribution_id" {
  value = module.frontend.distribution_id
}

output "ecr_backend_url" {
  value = module.ecr.repository_urls["backend"]
}

output "ecr_ai_url" {
  value = module.ecr.repository_urls["ai-service"]
}

output "ecs_cluster_name" {
  value = module.ecs.cluster_name
}

output "backend_service_name" {
  value = module.ecs.backend_service_name
}

output "ai_service_name" {
  value = module.ecs.ai_service_name
}

output "github_deploy_role_arn" {
  value = module.iam.github_deploy_role_arn
}
