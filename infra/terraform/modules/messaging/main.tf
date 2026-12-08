# 出来事の発行（SNS FIFO トピック）と、受け手ごとの SQS FIFO キュー、DLQ。
# 順序のグループは申請の識別子。重複排除は、アプリが付ける eventId（内容による重複排除は使わない）。

variable "name_prefix" {
  type = string
}

variable "kms_key_arn" {
  type = string
}

variable "consumers" {
  type        = set(string)
  description = "受け手（通知、操作の記録など）。受け手ごとに、別のキューと別の権限を持つ"
  default     = ["notification", "audit-log"]
}

variable "tags" {
  type    = map(string)
  default = {}
}

data "aws_caller_identity" "current" {}

resource "aws_sns_topic" "events" {
  name                        = "${var.name_prefix}-events.fifo"
  fifo_topic                  = true
  content_based_deduplication = false
  kms_master_key_id           = var.kms_key_arn
  tags                        = var.tags
}

resource "aws_sqs_queue" "dlq" {
  for_each = var.consumers

  name                      = "${var.name_prefix}-${each.key}-dlq.fifo"
  fifo_queue                = true
  message_retention_seconds = 1209600 # 14 日
  kms_master_key_id         = var.kms_key_arn
  tags                      = var.tags
}

resource "aws_sqs_queue" "consumer" {
  for_each = var.consumers

  name                       = "${var.name_prefix}-${each.key}.fifo"
  fifo_queue                 = true
  visibility_timeout_seconds = 60
  kms_master_key_id          = var.kms_key_arn
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.dlq[each.key].arn
    maxReceiveCount     = 5
  })
  tags = var.tags
}

data "aws_iam_policy_document" "queue" {
  for_each = var.consumers

  statement {
    sid       = "AllowTopic"
    actions   = ["sqs:SendMessage"]
    resources = [aws_sqs_queue.consumer[each.key].arn]
    principals {
      type        = "Service"
      identifiers = ["sns.amazonaws.com"]
    }
    condition {
      test     = "ArnEquals"
      variable = "aws:SourceArn"
      values   = [aws_sns_topic.events.arn]
    }
  }

  statement {
    sid       = "DenyInsecureTransport"
    effect    = "Deny"
    actions   = ["sqs:*"]
    resources = [aws_sqs_queue.consumer[each.key].arn]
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

resource "aws_sqs_queue_policy" "consumer" {
  for_each = var.consumers

  queue_url = aws_sqs_queue.consumer[each.key].id
  policy    = data.aws_iam_policy_document.queue[each.key].json
}

resource "aws_sns_topic_subscription" "consumer" {
  for_each = var.consumers

  topic_arn            = aws_sns_topic.events.arn
  protocol             = "sqs"
  endpoint             = aws_sqs_queue.consumer[each.key].arn
  raw_message_delivery = true
}

output "topic_arn" {
  value = aws_sns_topic.events.arn
}

output "dlq_names" {
  value = { for k, q in aws_sqs_queue.dlq : k => q.name }
}

output "queue_arns" {
  value = { for k, q in aws_sqs_queue.consumer : k => q.arn }
}
