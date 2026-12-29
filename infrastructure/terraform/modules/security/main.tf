# Least-privilege Security Group chaining:
#   Internet -> ALB SG -> Backend SG -> AI SG (port 8000, never public!)
#                                    -> RDS SG (port 5432)
#                                    -> Redis SG (port 6379)

variable "name_prefix" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "enable_https_listener" {
  type    = bool
  default = false
}

resource "aws_security_group" "alb" {
  name        = "${var.name_prefix}-alb-sg"
  description = "Inbound HTTP/HTTPS to ALB (origin protected via CloudFront custom header)"
  vpc_id      = var.vpc_id

  ingress {
    description = "HTTP from CloudFront / redirect"
    from_port   = 80
    to_port     = 80
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  dynamic "ingress" {
    for_each = var.enable_https_listener ? [1] : []
    content {
      description = "HTTPS"
      from_port   = 443
      to_port     = 443
      protocol    = "tcp"
      cidr_blocks = ["0.0.0.0/0"]
    }
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.name_prefix}-alb-sg"
  }
}

resource "aws_security_group" "backend" {
  name        = "${var.name_prefix}-backend-sg"
  description = "Spring Boot API - accepts port 8080 ONLY from ALB"
  vpc_id      = var.vpc_id

  ingress {
    description     = "HTTP from ALB"
    from_port       = 8080
    to_port         = 8080
    protocol        = "tcp"
    security_groups = [aws_security_group.alb.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.name_prefix}-backend-sg"
  }
}

resource "aws_security_group" "ai_service" {
  name        = "${var.name_prefix}-ai-sg"
  description = "FastAPI AI Service - accepts port 8000 ONLY from Spring Boot backend"
  vpc_id      = var.vpc_id

  ingress {
    description     = "Internal AI API from Spring Boot"
    from_port       = 8000
    to_port         = 8000
    protocol        = "tcp"
    security_groups = [aws_security_group.backend.id]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }

  tags = {
    Name = "${var.name_prefix}-ai-sg"
  }
}

resource "aws_security_group" "rds" {
  name        = "${var.name_prefix}-rds-sg"
  description = "PostgreSQL - accepts port 5432 ONLY from Spring Boot backend"
  vpc_id      = var.vpc_id

  ingress {
    description     = "Postgres from backend tasks"
    from_port       = 5432
    to_port         = 5432
    protocol        = "tcp"
    security_groups = [aws_security_group.backend.id]
  }

  tags = {
    Name = "${var.name_prefix}-rds-sg"
  }
}

resource "aws_security_group" "redis" {
  name        = "${var.name_prefix}-redis-sg"
  description = "ElastiCache Redis - accepts port 6379 ONLY from Spring Boot backend"
  vpc_id      = var.vpc_id

  ingress {
    description     = "Redis from backend tasks"
    from_port       = 6379
    to_port         = 6379
    protocol        = "tcp"
    security_groups = [aws_security_group.backend.id]
  }

  tags = {
    Name = "${var.name_prefix}-redis-sg"
  }
}

output "alb_sg_id" {
  value = aws_security_group.alb.id
}

output "backend_sg_id" {
  value = aws_security_group.backend.id
}

output "ai_sg_id" {
  value = aws_security_group.ai_service.id
}

output "rds_sg_id" {
  value = aws_security_group.rds.id
}

output "redis_sg_id" {
  value = aws_security_group.redis.id
}
