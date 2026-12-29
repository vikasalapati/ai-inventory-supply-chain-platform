variable "name_prefix" {
  type = string
}

variable "aws_region" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  description = "Private subnets (with NAT) in prod, or public subnets (assign_public_ip=true) in low-cost dev."
  type        = list(string)
}

variable "assign_public_ip" {
  type    = bool
  default = false
}

variable "backend_sg_id" {
  type = string
}

variable "ai_sg_id" {
  type = string
}

variable "target_group_arn" {
  type = string
}

variable "execution_role_arn" {
  type = string
}

variable "backend_task_role_arn" {
  type = string
}

variable "ai_task_role_arn" {
  type = string
}

variable "backend_image" {
  type = string
}

variable "ai_image" {
  type = string
}

variable "backend_cpu" {
  type    = number
  default = 512
}

variable "backend_memory" {
  type    = number
  default = 1024
}

variable "ai_cpu" {
  type    = number
  default = 256
}

variable "ai_memory" {
  type    = number
  default = 512
}

variable "backend_desired_count" {
  type    = number
  default = 1
}

variable "ai_desired_count" {
  type    = number
  default = 1
}

variable "enable_container_insights" {
  type    = bool
  default = false
}

variable "log_retention_days" {
  type    = number
  default = 7
}

variable "db_host" {
  type = string
}

variable "db_port" {
  type = number
}

variable "db_name" {
  type = string
}

variable "db_username" {
  type = string
}

variable "db_secret_arn" {
  type = string
}

variable "redis_host" {
  type    = string
  default = ""
}

variable "redis_auth_secret_arn" {
  type    = string
  default = ""
}

variable "jwt_secret_arn" {
  type = string
}

variable "ai_token_secret_arn" {
  type = string
}

variable "cors_allowed_origins" {
  type = string
}

variable "enable_autoscaling" {
  type    = bool
  default = false
}

resource "aws_cloudwatch_log_group" "backend" {
  name              = "/ecs/${var.name_prefix}/backend"
  retention_in_days = var.log_retention_days
}

resource "aws_cloudwatch_log_group" "ai" {
  name              = "/ecs/${var.name_prefix}/ai-service"
  retention_in_days = var.log_retention_days
}

resource "aws_ecs_cluster" "this" {
  name = "${var.name_prefix}-cluster"

  setting {
    name  = "containerInsights"
    value = var.enable_container_insights ? "enabled" : "disabled"
  }
}

# Private AWS Cloud Map namespace so Spring Boot calls FastAPI directly inside the VPC.
resource "aws_service_discovery_private_dns_namespace" "internal" {
  name        = "chainpulse.internal"
  description = "Private service discovery for internal microservices"
  vpc         = var.vpc_id
}

resource "aws_service_discovery_service" "ai" {
  name = "ai-service"

  dns_config {
    namespace_id = aws_service_discovery_private_dns_namespace.internal.id
    dns_records {
      ttl  = 10
      type = "A"
    }
    routing_policy = "MULTIVALUE"
  }

  health_check_custom_config {
    failure_threshold = 1
  }
}

locals {
  backend_secrets = concat(
    [
      { name = "POSTGRES_PASSWORD", valueFrom = "${var.db_secret_arn}:password::" },
      { name = "JWT_SECRET", valueFrom = var.jwt_secret_arn },
      { name = "AI_SERVICE_TOKEN", valueFrom = var.ai_token_secret_arn }
    ],
    var.redis_auth_secret_arn != "" ? [
      { name = "REDIS_PASSWORD", valueFrom = var.redis_auth_secret_arn }
    ] : []
  )
}

resource "aws_ecs_task_definition" "ai" {
  family                   = "${var.name_prefix}-ai-service"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = tostring(var.ai_cpu)
  memory                   = tostring(var.ai_memory)
  execution_role_arn       = var.execution_role_arn
  task_role_arn            = var.ai_task_role_arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([
    {
      name      = "ai-service"
      image     = var.ai_image
      essential = true
      portMappings = [
        { containerPort = 8000, protocol = "tcp" }
      ]
      environment = [
        { name = "AI_SERVICE_ENV", value = "prod" }
      ]
      secrets = [
        { name = "AI_SERVICE_TOKEN", valueFrom = var.ai_token_secret_arn }
      ]
      logConfiguration = {
        logDriver = "awslogs"
        options = {
          awslogs-group         = aws_cloudwatch_log_group.ai.name
          awslogs-region        = var.aws_region
          awslogs-stream-prefix = "ecs"
        }
      }
    }
  ])
}

resource "aws_ecs_task_definition" "backend" {
  family                   = "${var.name_prefix}-backend"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = tostring(var.backend_cpu)
  memory                   = tostring(var.backend_memory)
  execution_role_arn       = var.execution_role_arn
  task_role_arn            = var.backend_task_role_arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "X86_64"
  }

  container_definitions = jsonencode([
    {
      name      = "backend"
      image     = var.backend_image
      essential = true
      portMappings = [
        { containerPort = 8080, protocol = "tcp" }
      ]
      environment = [
        { name = "SPRING_PROFILES_ACTIVE", value = "prod" },
        { name = "POSTGRES_HOST", value = var.db_host },
        { name = "POSTGRES_PORT", value = tostring(var.db_port) },
        { name = "POSTGRES_DB", value = var.db_name },
        { name = "POSTGRES_USER", value = var.db_username },
        { name = "REDIS_HOST", value = var.redis_host != "" ? var.redis_host : "localhost" },
        { name = "REDIS_PORT", value = "6379" },
        { name = "REDIS_SSL", value = var.redis_host != "" ? "true" : "false" },
        { name = "AI_SERVICE_URL", value = "http://ai-service.chainpulse.internal:8000" },
        { name = "CORS_ALLOWED_ORIGINS", value = var.cors_allowed_origins }
      ]
      secrets = local.backend_secrets
      logConfiguration = {
        logDriver = "awslogs"
        options = {
          awslogs-group         = aws_cloudwatch_log_group.backend.name
          awslogs-region        = var.aws_region
          awslogs-stream-prefix = "ecs"
        }
      }
    }
  ])
}

resource "aws_ecs_service" "ai" {
  name            = "${var.name_prefix}-ai-service"
  cluster         = aws_ecs_cluster.this.id
  task_definition = aws_ecs_task_definition.ai.arn
  desired_count   = var.ai_desired_count
  launch_type     = "FARGATE"

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = [var.ai_sg_id]
    assign_public_ip = var.assign_public_ip
  }

  service_registries {
    registry_arn = aws_service_discovery_service.ai.arn
  }

  lifecycle {
    # CI/CD updates task definitions on deploy without Terraform fighting it later.
    ignore_changes = [task_definition]
  }
}

resource "aws_ecs_service" "backend" {
  name                              = "${var.name_prefix}-backend"
  cluster                           = aws_ecs_cluster.this.id
  task_definition                   = aws_ecs_task_definition.backend.arn
  desired_count                     = var.backend_desired_count
  launch_type                       = "FARGATE"
  health_check_grace_period_seconds = 60

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.subnet_ids
    security_groups  = [var.backend_sg_id]
    assign_public_ip = var.assign_public_ip
  }

  load_balancer {
    target_group_arn = var.target_group_arn
    container_name   = "backend"
    container_port   = 8080
  }

  lifecycle {
    ignore_changes = [task_definition]
  }
}

resource "aws_appautoscaling_target" "backend" {
  count              = var.enable_autoscaling ? 1 : 0
  max_capacity       = 4
  min_capacity       = var.backend_desired_count
  resource_id        = "service/${aws_ecs_cluster.this.name}/${aws_ecs_service.backend.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_policy" "backend_cpu" {
  count              = var.enable_autoscaling ? 1 : 0
  name               = "${var.name_prefix}-backend-cpu-scaling"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.backend[0].resource_id
  scalable_dimension = aws_appautoscaling_target.backend[0].scalable_dimension
  service_namespace  = aws_appautoscaling_target.backend[0].service_namespace

  target_tracking_scaling_policy_configuration {
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
    target_value       = 65.0
    scale_in_cooldown  = 180
    scale_out_cooldown = 60
  }
}

output "cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "backend_service_name" {
  value = aws_ecs_service.backend.name
}

output "ai_service_name" {
  value = aws_ecs_service.ai.name
}

output "backend_task_family" {
  value = aws_ecs_task_definition.backend.family
}

output "ai_task_family" {
  value = aws_ecs_task_definition.ai.family
}

output "backend_log_group" {
  value = aws_cloudwatch_log_group.backend.name
}

output "ai_log_group" {
  value = aws_cloudwatch_log_group.ai.name
}
