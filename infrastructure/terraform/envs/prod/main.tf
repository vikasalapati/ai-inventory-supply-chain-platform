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

  backend "s3" {}
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = var.project_name
      Environment = "prod"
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
  description = "Set false if dev environment already created token.actions.githubusercontent.com in this account."
  type        = bool
  default     = false
}

variable "acm_certificate_arn" {
  description = "ACM certificate ARN for end-to-end TLS between CloudFront and ALB."
  type        = string
}

variable "alert_email" {
  type = string
}

variable "monthly_budget_usd" {
  type    = string
  default = "150"
}

variable "image_tag" {
  description = "Immutable git SHA image tag pushed to ECR."
  type        = string
}

data "aws_availability_zones" "available" {
  state = "available"
}

locals {
  name_prefix = "${var.project_name}-prod"
  azs         = slice(data.aws_availability_zones.available.names, 0, 2)
}

resource "random_password" "jwt_secret" {
  length  = 48
  special = false
}

resource "aws_secretsmanager_secret" "jwt_secret" {
  name = "${local.name_prefix}/jwt-secret"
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
  name = "${local.name_prefix}/ai-service-token"
}

resource "aws_secretsmanager_secret_version" "ai_token" {
  secret_id     = aws_secretsmanager_secret.ai_token.id
  secret_string = random_password.ai_token.result
}

# 1) Network: Dual-AZ NAT Gateways for high availability
module "vpc" {
  source             = "../../modules/vpc"
  name_prefix        = local.name_prefix
  azs                = local.azs
  enable_nat_gateway = true
  single_nat_gateway = false
}

# 2) Least-privilege Security Group chaining (HTTPS enabled)
module "security" {
  source                = "../../modules/security"
  name_prefix           = local.name_prefix
  vpc_id                = module.vpc.vpc_id
  enable_https_listener = true
}

# 3) Immutable ECR Repositories
module "ecr" {
  source               = "../../modules/ecr"
  name_prefix          = local.name_prefix
  image_tag_mutability = "IMMUTABLE"
}

# 4) Multi-AZ RDS PostgreSQL 16 with deletion protection + 7-day backups
module "rds" {
  source                  = "../../modules/rds"
  name_prefix             = local.name_prefix
  isolated_subnet_ids     = module.vpc.isolated_subnet_ids
  rds_sg_id               = module.security.rds_sg_id
  instance_class          = "db.t4g.small"
  allocated_storage       = 50
  multi_az                = true
  backup_retention_period = 7
  deletion_protection     = true
  skip_final_snapshot     = false
}

# 5) Multi-AZ ElastiCache Redis 7 with TLS + AUTH + auto failover
module "redis" {
  source              = "../../modules/redis"
  name_prefix         = local.name_prefix
  enable_redis        = true
  isolated_subnet_ids = module.vpc.isolated_subnet_ids
  redis_sg_id         = module.security.redis_sg_id
  node_type           = "cache.t4g.small"
  num_cache_clusters  = 2
}

# 6) ALB with TLS 1.3 + CloudFront origin verification header
module "alb" {
  source              = "../../modules/alb"
  name_prefix         = local.name_prefix
  vpc_id              = module.vpc.vpc_id
  public_subnet_ids   = module.vpc.public_subnet_ids
  alb_sg_id           = module.security.alb_sg_id
  acm_certificate_arn = var.acm_certificate_arn
}

# 7) S3 + CloudFront (end-to-end HTTPS)
module "frontend" {
  source                     = "../../modules/frontend"
  name_prefix                = local.name_prefix
  alb_dns_name               = module.alb.alb_dns_name
  origin_verify_header_value = module.alb.origin_verify_header_value
  alb_use_https              = true
}

# 8) IAM Roles (least privilege + GitHub OIDC)
module "iam" {
  source               = "../../modules/iam"
  name_prefix          = local.name_prefix
  github_repo          = var.github_repo
  environment          = "prod"
  create_oidc_provider = var.create_oidc_provider
  secret_arns = [
    module.rds.master_secret_arn,
    aws_secretsmanager_secret.jwt_secret.arn,
    aws_secretsmanager_secret.ai_token.arn,
    module.redis.auth_secret_arn
  ]
  ecr_repository_arns         = values(module.ecr.repository_arns)
  frontend_bucket_arn         = module.frontend.bucket_arn
  cloudfront_distribution_arn = module.frontend.distribution_arn
}

# 9) Multi-AZ ECS Fargate in private subnets with CPU auto scaling (2-4 tasks)
module "ecs" {
  source                    = "../../modules/ecs"
  name_prefix               = local.name_prefix
  aws_region                = var.aws_region
  vpc_id                    = module.vpc.vpc_id
  subnet_ids                = module.vpc.private_subnet_ids
  assign_public_ip          = false
  backend_sg_id             = module.security.backend_sg_id
  ai_sg_id                  = module.security.ai_sg_id
  target_group_arn          = module.alb.target_group_arn
  execution_role_arn        = module.iam.ecs_execution_role_arn
  backend_task_role_arn     = module.iam.ecs_backend_task_role_arn
  ai_task_role_arn          = module.iam.ecs_ai_task_role_arn
  backend_image             = "${module.ecr.repository_urls["backend"]}:${var.image_tag}"
  ai_image                  = "${module.ecr.repository_urls["ai-service"]}:${var.image_tag}"
  backend_cpu               = 1024
  backend_memory            = 2048
  ai_cpu                    = 512
  ai_memory                 = 1024
  backend_desired_count     = 2
  ai_desired_count          = 2
  enable_container_insights = true
  log_retention_days        = 30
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
  enable_autoscaling        = true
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

output "github_deploy_role_arn" {
  value = module.iam.github_deploy_role_arn
}
