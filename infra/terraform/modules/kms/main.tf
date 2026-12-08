# 暗号化の鍵。データベース、メッセージ、ログの鍵を分ける（NFR5.4）。
# 鍵の管理者（アカウントの管理）と、使うもの（サービスとタスクの役割）を分ける。年 1 度の自動の入れ替えを有効にする。

variable "name_prefix" {
  type        = string
  description = "資源の名前の頭（例: mr-staging）"
}

variable "keys" {
  type        = set(string)
  description = "作る鍵の用途（db、messaging、logs など）"
  default     = ["db", "messaging", "logs"]
}

variable "region" {
  type = string
}

variable "tags" {
  type    = map(string)
  default = {}
}

data "aws_caller_identity" "current" {}

data "aws_iam_policy_document" "key" {
  for_each = var.keys

  # アカウントの管理者が、鍵の方針を IAM の権限で管理できるようにする（鍵が管理不能にならないための標準の文）。
  statement {
    sid       = "EnableAccountAdministration"
    actions   = ["kms:*"]
    resources = ["*"]
    principals {
      type        = "AWS"
      identifiers = ["arn:aws:iam::${data.aws_caller_identity.current.account_id}:root"]
    }
  }

  dynamic "statement" {
    for_each = each.key == "logs" ? [1] : []
    content {
      sid = "AllowCloudWatchLogs"
      actions = [
        "kms:Encrypt*",
        "kms:Decrypt*",
        "kms:ReEncrypt*",
        "kms:GenerateDataKey*",
        "kms:Describe*",
      ]
      resources = ["*"]
      principals {
        type        = "Service"
        identifiers = ["logs.${var.region}.amazonaws.com"]
      }
      condition {
        test     = "ArnLike"
        variable = "kms:EncryptionContext:aws:logs:arn"
        values   = ["arn:aws:logs:${var.region}:${data.aws_caller_identity.current.account_id}:log-group:*"]
      }
    }
  }

  # SNS、CloudWatch のアラームが、暗号化されたトピックへ発行できるようにする。
  dynamic "statement" {
    for_each = each.key == "messaging" ? [1] : []
    content {
      sid       = "AllowSnsAndCloudWatch"
      actions   = ["kms:Decrypt", "kms:GenerateDataKey*"]
      resources = ["*"]
      principals {
        type        = "Service"
        identifiers = ["sns.amazonaws.com", "cloudwatch.amazonaws.com", "events.amazonaws.com", "rds.amazonaws.com"]
      }
      condition {
        test     = "StringEquals"
        variable = "aws:SourceAccount"
        values   = [data.aws_caller_identity.current.account_id]
      }
    }
  }
}

resource "aws_kms_key" "this" {
  for_each = var.keys

  description             = "${var.name_prefix} ${each.key}"
  enable_key_rotation     = true
  deletion_window_in_days = 30
  policy                  = data.aws_iam_policy_document.key[each.key].json
  tags                    = merge(var.tags, { Name = "${var.name_prefix}-${each.key}" })
}

resource "aws_kms_alias" "this" {
  for_each = var.keys

  name          = "alias/${var.name_prefix}-${each.key}"
  target_key_id = aws_kms_key.this[each.key].key_id
}

output "key_arns" {
  value = { for k, v in aws_kms_key.this : k => v.arn }
}
