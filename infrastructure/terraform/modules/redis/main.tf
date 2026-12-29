variable "name_prefix" {
  type = string
}

variable "enable_redis" {
  description = "Toggle off in ultra-lean dev runs if you want only RDS + ECS."
  type        = bool
  default     = true
}

variable "isolated_subnet_ids" {
  type = list(string)
}

variable "redis_sg_id" {
  type = string
}

variable "node_type" {
  type    = string
  default = "cache.t4g.micro"
}

variable "num_cache_clusters" {
  type    = number
  default = 1
}

resource "random_password" "auth_token" {
  count   = var.enable_redis ? 1 : 0
  length  = 32
  special = false
}

resource "aws_secretsmanager_secret" "auth_token" {
  count                   = var.enable_redis ? 1 : 0
  name                    = "${var.name_prefix}/redis-auth-token"
  recovery_window_in_days = 0
}

resource "aws_secretsmanager_secret_version" "auth_token" {
  count         = var.enable_redis ? 1 : 0
  secret_id     = aws_secretsmanager_secret.auth_token[0].id
  secret_string = random_password.auth_token[0].result
}

resource "aws_elasticache_subnet_group" "this" {
  count      = var.enable_redis ? 1 : 0
  name       = "${var.name_prefix}-redis-subnets"
  subnet_ids = var.isolated_subnet_ids
}

resource "aws_elasticache_replication_group" "this" {
  count                      = var.enable_redis ? 1 : 0
  replication_group_id       = "${var.name_prefix}-redis"
  description                = "ChainPulse Redis cache and auth rate-limiter"
  engine                     = "redis"
  engine_version             = "7.1"
  node_type                  = var.node_type
  port                       = 6379
  num_cache_clusters         = var.num_cache_clusters
  parameter_group_name       = "default.redis7"
  subnet_group_name          = aws_elasticache_subnet_group.this[0].name
  security_group_ids         = [var.redis_sg_id]
  at_rest_encryption_enabled = true
  transit_encryption_enabled = true
  auth_token                 = random_password.auth_token[0].result
  automatic_failover_enabled = var.num_cache_clusters > 1
  multi_az_enabled           = var.num_cache_clusters > 1
}

output "endpoint" {
  value = var.enable_redis ? aws_elasticache_replication_group.this[0].primary_endpoint_address : ""
}

output "auth_secret_arn" {
  value = var.enable_redis ? aws_secretsmanager_secret.auth_token[0].arn : ""
}
