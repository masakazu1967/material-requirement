# データベース（RDS for PostgreSQL）と、接続の資格の秘密。
# 複数 AZ、保存時の暗号化（KMS）、TLS 必須、自動のバックアップと時点の復元（7 日）、削除保護、最終スナップショット。
# バックアップの時間帯（日本時間 5:00〜6:00 = UTC 20:00〜21:00）は、メンテナンスの時間帯（土曜の日本時間 2:00 = UTC 金曜 17:00）と重ねない。

variable "name_prefix" {
  type = string
}

variable "db_subnet_ids" {
  type = list(string)
}

variable "db_security_group_id" {
  type = string
}

variable "kms_key_arn" {
  type = string
}

variable "instance_class" {
  type    = string
  default = "db.t4g.medium"
}

variable "allocated_storage_gb" {
  type    = number
  default = 50
}

variable "max_allocated_storage_gb" {
  type    = number
  default = 200
}

variable "multi_az" {
  type    = bool
  default = true
}

variable "tags" {
  type    = map(string)
  default = {}
}

resource "aws_db_subnet_group" "this" {
  name       = "${var.name_prefix}-db"
  subnet_ids = var.db_subnet_ids
  tags       = var.tags
}

resource "aws_db_parameter_group" "this" {
  name   = "${var.name_prefix}-pg16"
  family = "postgres16"

  parameter {
    name  = "rds.force_ssl"
    value = "1"
  }

  tags = var.tags
}

resource "aws_db_instance" "this" {
  identifier     = "${var.name_prefix}-db"
  engine         = "postgres"
  engine_version = "16"
  instance_class = var.instance_class

  db_name  = "materialrequest"
  username = "mr_admin"
  # 管理者の資格は、RDS が作り、Secrets Manager で（KMS で暗号化して）持つ。Terraform の状態には、値を置かない。
  manage_master_user_password   = true
  master_user_secret_kms_key_id = var.kms_key_arn

  allocated_storage     = var.allocated_storage_gb
  max_allocated_storage = var.max_allocated_storage_gb
  storage_type          = "gp3"
  storage_encrypted     = true
  kms_key_id            = var.kms_key_arn

  multi_az               = var.multi_az
  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [var.db_security_group_id]
  parameter_group_name   = aws_db_parameter_group.this.name
  publicly_accessible    = false

  backup_retention_period      = 7
  backup_window                = "20:00-21:00"
  maintenance_window           = "Fri:17:00-Fri:18:00"
  auto_minor_version_upgrade   = true
  copy_tags_to_snapshot        = true
  deletion_protection          = true
  skip_final_snapshot          = false
  final_snapshot_identifier    = "${var.name_prefix}-db-final"
  performance_insights_enabled = true

  performance_insights_kms_key_id = var.kms_key_arn

  enabled_cloudwatch_logs_exports = ["postgresql"]

  tags = var.tags
}

# アプリ、送信係の接続の資格。役割ごとに別の秘密として置く（SD11）。
# 資格の値（パスワード）は、データベース側のログインの役割の作成（運用の初回の手順）のときに入れる。ここでは、入れ物だけを作る。
resource "aws_secretsmanager_secret" "app" {
  name       = "${var.name_prefix}/db/app"
  kms_key_id = var.kms_key_arn
  tags       = var.tags
}

resource "aws_secretsmanager_secret" "relay" {
  name       = "${var.name_prefix}/db/relay"
  kms_key_id = var.kms_key_arn
  tags       = var.tags
}

output "endpoint" {
  value = aws_db_instance.this.address
}

output "port" {
  value = aws_db_instance.this.port
}

output "db_name" {
  value = aws_db_instance.this.db_name
}

output "instance_identifier" {
  value = aws_db_instance.this.identifier
}

output "master_secret_arn" {
  description = "移行用タスクの資格（RDS が管理する管理者の秘密）"
  value       = aws_db_instance.this.master_user_secret[0].secret_arn
}

output "app_secret_arn" {
  value = aws_secretsmanager_secret.app.arn
}

output "relay_secret_arn" {
  value = aws_secretsmanager_secret.relay.arn
}

output "allocated_storage_gb" {
  value = var.allocated_storage_gb
}
