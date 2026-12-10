# 実行: ECR、ECS（Fargate）、ALB、実行と移行の IAM の役割。
# サーバーの版（タスクの定義の版）は、パイプラインが入れ替える（_deploy.yml）。Terraform は、サービスの形だけを持つ。

variable "name_prefix" {
  type = string
}

variable "region" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "public_subnet_ids" {
  type = list(string)
}

variable "app_subnet_ids" {
  type = list(string)
}

variable "alb_security_group_id" {
  type = string
}

variable "app_security_group_id" {
  type = string
}

variable "certificate_arn" {
  type        = string
  description = "ALB の ACM の証明書（東京リージョン）"
}

variable "origin_verify_header_value" {
  type        = string
  sensitive   = true
  description = "CloudFront だけが付ける秘密の見出しの値。これが無い呼び出しは、ALB で拒む"
}

variable "logs_kms_key_arn" {
  type = string
}

variable "db_kms_key_arn" {
  type = string
}

variable "messaging_kms_key_arn" {
  type = string
}

variable "sns_topic_arn" {
  type = string
}

variable "db_endpoint" {
  type = string
}

variable "db_name" {
  type = string
}

variable "app_secret_arn" {
  type = string
}

variable "relay_secret_arn" {
  type = string
}

variable "migrate_secret_arn" {
  type = string
}

variable "app_environment" {
  type        = map(string)
  description = "秘密でない設定（AUTH_ISSUER、AUTH_AUDIENCE、AUTH_JWK_SET_URI、HR_BASE_URL、WORKFLOW_* など）"
}

variable "extra_secrets" {
  type        = list(object({ name = string, valueFrom = string }))
  default     = []
  description = "サーバーのタスクに足す秘密（Secrets Manager の参照）。U2 の検索のサービスの資格とカーソルの署名鍵"
}

variable "extra_secret_arns" {
  type        = list(string)
  default     = []
  description = "extra_secrets が指す Secrets Manager の秘密の ARN（実行の役割に、読む権限を足す）"
}

variable "task_cpu" {
  type    = number
  default = 1024
}

variable "task_memory" {
  type    = number
  default = 2048
}

variable "min_tasks" {
  type    = number
  default = 2
}

variable "max_tasks" {
  type    = number
  default = 4
}

variable "replicate_to_account_id" {
  type        = string
  default     = ""
  description = "ステージングだけ: イメージを複製する先（本番）のアカウント"
}

variable "replication_source_account_id" {
  type        = string
  default     = ""
  description = "本番だけ: イメージの複製を受ける元（ステージング）のアカウント"
}

variable "tags" {
  type    = map(string)
  default = {}
}

data "aws_caller_identity" "current" {}
data "aws_elb_service_account" "this" {}

locals {
  account_id = data.aws_caller_identity.current.account_id
}

# --- ECR（脆弱性の検査、タグの上書き禁止） ---
resource "aws_ecr_repository" "app" {
  name                 = "${var.name_prefix}-server"
  image_tag_mutability = "IMMUTABLE"

  image_scanning_configuration {
    scan_on_push = true
  }

  encryption_configuration {
    encryption_type = "KMS"
    kms_key         = var.db_kms_key_arn
  }

  tags = var.tags
}

resource "aws_ecr_lifecycle_policy" "app" {
  repository = aws_ecr_repository.app.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "keep the latest 50 images"
      selection    = { tagStatus = "any", countType = "imageCountMoreThan", countNumber = 50 }
      action       = { type = "expire" }
    }]
  })
}

# ステージングで作ったイメージを、同じ内容（ダイジェスト）のまま本番のアカウントの ECR へ複製する。
resource "aws_ecr_replication_configuration" "to_production" {
  count = var.replicate_to_account_id == "" ? 0 : 1

  replication_configuration {
    rule {
      destination {
        region      = var.region
        registry_id = var.replicate_to_account_id
      }
    }
  }
}

data "aws_iam_policy_document" "registry" {
  count = var.replication_source_account_id == "" ? 0 : 1

  statement {
    sid       = "AllowReplicationFromStaging"
    actions   = ["ecr:CreateRepository", "ecr:ReplicateImage"]
    resources = ["arn:aws:ecr:${var.region}:${local.account_id}:repository/*"]
    principals {
      type        = "AWS"
      identifiers = ["arn:aws:iam::${var.replication_source_account_id}:root"]
    }
  }
}

resource "aws_ecr_registry_policy" "this" {
  count  = var.replication_source_account_id == "" ? 0 : 1
  policy = data.aws_iam_policy_document.registry[0].json
}

# --- ログ（90 日で削除） ---
resource "aws_cloudwatch_log_group" "app" {
  name              = "/ecs/${var.name_prefix}"
  retention_in_days = 90
  kms_key_id        = var.logs_kms_key_arn
  tags              = var.tags
}

# --- IAM ---
data "aws_iam_policy_document" "ecs_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [local.account_id]
    }
  }
}

# (2) 実行の役割（起動時）: イメージの取得、ログの出力、アプリと送信係の資格の取得。移行の資格は読めない。
resource "aws_iam_role" "execution" {
  name               = "${var.name_prefix}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
  tags               = var.tags
}

data "aws_iam_policy_document" "execution" {
  statement {
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }
  statement {
    actions   = ["ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer"]
    resources = [aws_ecr_repository.app.arn]
  }
  statement {
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.app.arn}:*"]
  }
  statement {
    actions   = ["secretsmanager:GetSecretValue"]
    resources = concat([var.app_secret_arn, var.relay_secret_arn], var.extra_secret_arns)
  }
  statement {
    actions   = ["kms:Decrypt"]
    resources = [var.db_kms_key_arn]
  }
}

resource "aws_iam_role_policy" "execution" {
  name   = "execution"
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.execution.json
}

# (1) サーバーのタスクの役割: SNS への発行と、数値の出力だけ。
resource "aws_iam_role" "task" {
  name               = "${var.name_prefix}-ecs-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
  tags               = var.tags
}

data "aws_iam_policy_document" "task" {
  statement {
    actions   = ["sns:Publish"]
    resources = [var.sns_topic_arn]
  }
  statement {
    actions   = ["kms:GenerateDataKey", "kms:Decrypt"]
    resources = [var.messaging_kms_key_arn]
  }
  statement {
    actions   = ["cloudwatch:PutMetricData"]
    resources = ["*"]
    condition {
      test     = "StringEquals"
      variable = "cloudwatch:namespace"
      values   = ["MaterialRequest"]
    }
  }
}

resource "aws_iam_role_policy" "task" {
  name   = "task"
  role   = aws_iam_role.task.id
  policy = data.aws_iam_policy_document.task.json
}

# (3) 移行用のタスクの実行の役割: 移行の資格の秘密だけ。サーバーのタスクは、この資格を読めない（SD11）。
resource "aws_iam_role" "migrate_execution" {
  name               = "${var.name_prefix}-migrate-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
  tags               = var.tags
}

data "aws_iam_policy_document" "migrate_execution" {
  statement {
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }
  statement {
    actions   = ["ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer"]
    resources = [aws_ecr_repository.app.arn]
  }
  statement {
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["${aws_cloudwatch_log_group.app.arn}:*"]
  }
  statement {
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [var.migrate_secret_arn]
  }
  statement {
    actions   = ["kms:Decrypt"]
    resources = [var.db_kms_key_arn]
  }
}

resource "aws_iam_role_policy" "migrate_execution" {
  name   = "migrate-execution"
  role   = aws_iam_role.migrate_execution.id
  policy = data.aws_iam_policy_document.migrate_execution.json
}

# 移行のタスクの役割は、AWS の API を何も使わないので、権限を持たない空の役割にする。
resource "aws_iam_role" "migrate_task" {
  name               = "${var.name_prefix}-migrate-task"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
  tags               = var.tags
}

# --- ECS ---
resource "aws_ecs_cluster" "this" {
  name = var.name_prefix

  setting {
    name  = "containerInsights"
    value = "enabled"
  }

  tags = var.tags
}

locals {
  app_environment = [
    for k, v in merge(var.app_environment, {
      DB_URL                     = "jdbc:postgresql://${var.db_endpoint}:5432/${var.db_name}?sslmode=require"
      RELAY_DB_URL               = "jdbc:postgresql://${var.db_endpoint}:5432/${var.db_name}?sslmode=require"
      SNS_TOPIC_ARN              = var.sns_topic_arn
      AWS_REGION                 = var.region
      CLOUDWATCH_METRICS_ENABLED = "true"
    }) : { name = k, value = v }
  ]
}

# 初期の版。以後の版は、パイプラインが、イメージのダイジェストを差し替えた新しい版を登録して入れ替える。
resource "aws_ecs_task_definition" "app" {
  family                   = "${var.name_prefix}-app"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = var.task_cpu
  memory                   = var.task_memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = aws_iam_role.task.arn

  container_definitions = jsonencode([{
    name         = "app"
    image        = "${aws_ecr_repository.app.repository_url}:bootstrap"
    essential    = true
    stopTimeout  = 30
    portMappings = [{ containerPort = 8080, protocol = "tcp" }]
    environment  = local.app_environment
    secrets = concat([
      { name = "DB_USERNAME", valueFrom = "${var.app_secret_arn}:username::" },
      { name = "DB_PASSWORD", valueFrom = "${var.app_secret_arn}:password::" },
      { name = "RELAY_DB_USERNAME", valueFrom = "${var.relay_secret_arn}:username::" },
      { name = "RELAY_DB_PASSWORD", valueFrom = "${var.relay_secret_arn}:password::" },
    ], var.extra_secrets)
    readonlyRootFilesystem = false
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.app.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "app"
      }
    }
  }])

  tags = var.tags

  lifecycle {
    ignore_changes = [container_definitions]
  }
}

resource "aws_ecs_task_definition" "migrate" {
  family                   = "${var.name_prefix}-migrate"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = 512
  memory                   = 1024
  execution_role_arn       = aws_iam_role.migrate_execution.arn
  task_role_arn            = aws_iam_role.migrate_task.arn

  container_definitions = jsonencode([{
    name      = "migrate"
    image     = "${aws_ecr_repository.app.repository_url}:bootstrap"
    essential = true
    environment = [
      { name = "SPRING_PROFILES_ACTIVE", value = "migrate" },
      { name = "MIGRATION_DB_URL", value = "jdbc:postgresql://${var.db_endpoint}:5432/${var.db_name}?sslmode=require" },
    ]
    secrets = [
      { name = "MIGRATION_DB_USERNAME", valueFrom = "${var.migrate_secret_arn}:username::" },
      { name = "MIGRATION_DB_PASSWORD", valueFrom = "${var.migrate_secret_arn}:password::" },
    ]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.app.name
        awslogs-region        = var.region
        awslogs-stream-prefix = "migrate"
      }
    }
  }])

  tags = var.tags

  lifecycle {
    ignore_changes = [container_definitions]
  }
}

# --- ALB ---
resource "aws_s3_bucket" "alb_logs" {
  bucket        = "${var.name_prefix}-alb-logs-${local.account_id}"
  force_destroy = false
  tags          = var.tags
}

resource "aws_s3_bucket_public_access_block" "alb_logs" {
  bucket                  = aws_s3_bucket.alb_logs.id
  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_server_side_encryption_configuration" "alb_logs" {
  bucket = aws_s3_bucket.alb_logs.id
  rule {
    # ALB のアクセスログは、SSE-S3 だけに対応している。
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }
  }
}

resource "aws_s3_bucket_lifecycle_configuration" "alb_logs" {
  bucket = aws_s3_bucket.alb_logs.id
  rule {
    id     = "expire-90-days"
    status = "Enabled"
    filter {}
    expiration {
      days = 90
    }
  }
}

data "aws_iam_policy_document" "alb_logs" {
  statement {
    actions   = ["s3:PutObject"]
    resources = ["${aws_s3_bucket.alb_logs.arn}/alb/AWSLogs/${local.account_id}/*"]
    principals {
      type        = "AWS"
      identifiers = [data.aws_elb_service_account.this.arn]
    }
  }
  statement {
    sid       = "DenyInsecureTransport"
    effect    = "Deny"
    actions   = ["s3:*"]
    resources = [aws_s3_bucket.alb_logs.arn, "${aws_s3_bucket.alb_logs.arn}/*"]
    principals {
      type        = "*"
      identifiers = ["*"]
    }
    condition {
      test     = "Bool"
      variable = "aws:SecureTransport"
      values   = ["false"]
    }
  }
}

resource "aws_s3_bucket_policy" "alb_logs" {
  bucket = aws_s3_bucket.alb_logs.id
  policy = data.aws_iam_policy_document.alb_logs.json
}

resource "aws_lb" "this" {
  name                       = var.name_prefix
  load_balancer_type         = "application"
  internal                   = false
  subnets                    = var.public_subnet_ids
  security_groups            = [var.alb_security_group_id]
  idle_timeout               = 60
  drop_invalid_header_fields = true
  enable_deletion_protection = true

  access_logs {
    bucket  = aws_s3_bucket.alb_logs.id
    prefix  = "alb"
    enabled = true
  }

  tags       = var.tags
  depends_on = [aws_s3_bucket_policy.alb_logs]
}

resource "aws_lb_target_group" "app" {
  name                 = "${var.name_prefix}-app"
  port                 = 8080
  protocol             = "HTTP"
  target_type          = "ip"
  vpc_id               = var.vpc_id
  deregistration_delay = 30

  # 生存の確認だけ（データベースを含まない）。準備の確認は、置き換えに使わず、監視にだけ使う。
  health_check {
    path                = "/actuator/health/liveness"
    interval            = 15
    unhealthy_threshold = 3
    healthy_threshold   = 2
    timeout             = 5
    matcher             = "200"
  }

  tags = var.tags
}

resource "aws_lb_listener" "https" {
  load_balancer_arn = aws_lb.this.arn
  port              = 443
  protocol          = "HTTPS"
  ssl_policy        = "ELBSecurityPolicy-TLS13-1-2-2021-06"
  certificate_arn   = var.certificate_arn

  # 既定は拒否。CloudFront が付ける秘密の見出しがあるものだけ、下の規則で通す。
  default_action {
    type = "fixed-response"
    fixed_response {
      content_type = "text/plain"
      message_body = "Forbidden"
      status_code  = "403"
    }
  }

  tags = var.tags
}

resource "aws_lb_listener_rule" "from_cloudfront" {
  listener_arn = aws_lb_listener.https.arn
  priority     = 10

  action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.app.arn
  }

  condition {
    http_header {
      http_header_name = "X-Origin-Verify"
      values           = [var.origin_verify_header_value]
    }
  }

  tags = var.tags
}

# --- ECS のサービス（順に入れ替える。最小の健全率 100%、最大 200%。失敗したら自動で戻す） ---
resource "aws_ecs_service" "app" {
  name                               = "${var.name_prefix}-app"
  cluster                            = aws_ecs_cluster.this.id
  task_definition                    = aws_ecs_task_definition.app.arn
  desired_count                      = var.min_tasks
  launch_type                        = "FARGATE"
  deployment_minimum_healthy_percent = 100
  deployment_maximum_percent         = 200
  health_check_grace_period_seconds  = 120
  enable_execute_command             = false

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  network_configuration {
    subnets          = var.app_subnet_ids
    security_groups  = [var.app_security_group_id]
    assign_public_ip = false
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.app.arn
    container_name   = "app"
    container_port   = 8080
  }

  tags = var.tags

  # 実行する版と、台数（自動の増減）は、パイプラインと自動の増減が決める。
  lifecycle {
    ignore_changes = [task_definition, desired_count]
  }

  depends_on = [aws_lb_listener_rule.from_cloudfront]
}

resource "aws_appautoscaling_target" "app" {
  max_capacity       = var.max_tasks
  min_capacity       = var.min_tasks
  resource_id        = "service/${aws_ecs_cluster.this.name}/${aws_ecs_service.app.name}"
  scalable_dimension = "ecs:service:DesiredCount"
  service_namespace  = "ecs"
}

resource "aws_appautoscaling_policy" "cpu" {
  name               = "${var.name_prefix}-cpu"
  policy_type        = "TargetTrackingScaling"
  resource_id        = aws_appautoscaling_target.app.resource_id
  scalable_dimension = aws_appautoscaling_target.app.scalable_dimension
  service_namespace  = aws_appautoscaling_target.app.service_namespace

  target_tracking_scaling_policy_configuration {
    target_value = 60
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
  }
}

output "ecr_repository_url" {
  value = aws_ecr_repository.app.repository_url
}

output "cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "cluster_arn" {
  value = aws_ecs_cluster.this.arn
}

output "log_group_arn" {
  value = aws_cloudwatch_log_group.app.arn
}

output "service_name" {
  value = aws_ecs_service.app.name
}

output "app_task_family" {
  value = aws_ecs_task_definition.app.family
}

output "migrate_task_family" {
  value = aws_ecs_task_definition.migrate.family
}

output "alb_dns_name" {
  value = aws_lb.this.dns_name
}

output "alb_arn_suffix" {
  value = aws_lb.this.arn_suffix
}

output "target_group_arn_suffix" {
  value = aws_lb_target_group.app.arn_suffix
}

output "log_group_name" {
  value = aws_cloudwatch_log_group.app.name
}
