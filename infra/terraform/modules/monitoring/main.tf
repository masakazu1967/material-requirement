# 監視: 知らせる先（SNS、メール）、アラーム、ダッシュボード（monitoring-design.md のとおり）。
# アプリが出す数値（名前空間 MaterialRequest）は Micrometer の CloudWatch の出力による。数値の名前と次元は、
# 実際の出力を見て確認する（確認前の前提）。

variable "name_prefix" {
  type = string
}

variable "region" {
  type = string
}

variable "kms_key_arn" {
  type = string
}

variable "alarm_emails" {
  type        = list(string)
  default     = []
  description = "アラームの通知先のメール。チャット（AWS Chatbot）の連携は、手配（X3）のあとで足す"
}

variable "alb_arn_suffix" {
  type = string
}

variable "target_group_arn_suffix" {
  type = string
}

variable "cluster_name" {
  type = string
}

variable "service_name" {
  type = string
}

variable "db_instance_identifier" {
  type = string
}

variable "db_allocated_storage_gb" {
  type = number
}

variable "dlq_names" {
  type = map(string)
}

variable "is_production" {
  type        = bool
  default     = false
  description = "健全なタスクが 2 未満の重大のアラームは、本番だけ"
}

variable "tags" {
  type    = map(string)
  default = {}
}

locals {
  ns = "MaterialRequest"
}

resource "aws_sns_topic" "alarms" {
  name              = "${var.name_prefix}-alarms"
  kms_master_key_id = var.kms_key_arn
  tags              = var.tags
}

resource "aws_sns_topic_subscription" "email" {
  for_each  = toset(var.alarm_emails)
  topic_arn = aws_sns_topic.alarms.arn
  protocol  = "email"
  endpoint  = each.value
}

locals {
  actions = [aws_sns_topic.alarms.arn]
}

# エラー率: 5 分で 5xx が 1% 超（呼び出しが 20 件以上のとき）
resource "aws_cloudwatch_metric_alarm" "error_rate" {
  alarm_name          = "${var.name_prefix}-error-rate"
  alarm_description   = "5xx rate over 1% in 5 minutes (at least 20 requests)"
  comparison_operator = "GreaterThanThreshold"
  threshold           = 1
  evaluation_periods  = 1
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions

  metric_query {
    id          = "rate"
    expression  = "IF(requests >= 20, 100 * errors / requests, 0)"
    label       = "5xx rate (%)"
    return_data = true
  }
  metric_query {
    id = "errors"
    metric {
      namespace   = "AWS/ApplicationELB"
      metric_name = "HTTPCode_Target_5XX_Count"
      period      = 300
      stat        = "Sum"
      dimensions  = { LoadBalancer = var.alb_arn_suffix }
    }
  }
  metric_query {
    id = "requests"
    metric {
      namespace   = "AWS/ApplicationELB"
      metric_name = "RequestCount"
      period      = 300
      stat        = "Sum"
      dimensions  = { LoadBalancer = var.alb_arn_suffix }
    }
  }
  tags = var.tags
}

# 1 日に数十件の規模では、割合のアラームがほとんど鳴らないので、1 時間で 5xx が 3 件以上のときも警告する。
resource "aws_cloudwatch_metric_alarm" "error_count" {
  alarm_name          = "${var.name_prefix}-error-count"
  alarm_description   = "3 or more 5xx in 1 hour"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HTTPCode_Target_5XX_Count"
  dimensions          = { LoadBalancer = var.alb_arn_suffix }
  statistic           = "Sum"
  period              = 3600
  evaluation_periods  = 1
  threshold           = 3
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "latency_p95" {
  alarm_name          = "${var.name_prefix}-latency-p95"
  alarm_description   = "p95 response time over 2.5 seconds in 5 minutes"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "TargetResponseTime"
  dimensions          = { LoadBalancer = var.alb_arn_suffix }
  extended_statistic  = "p95"
  period              = 300
  evaluation_periods  = 1
  threshold           = 2.5
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

# 出来事の遅れ: 最も古い未送信が 5 分超。数値が 10 分届かない（欠測）ときも、送信係の停止として警告する。
resource "aws_cloudwatch_metric_alarm" "outbox_age" {
  alarm_name          = "${var.name_prefix}-outbox-oldest-age"
  alarm_description   = "Oldest unsent event over 5 minutes, or no metric for 10 minutes (relay stopped)"
  namespace           = local.ns
  metric_name         = "outbox.unsent.oldest.age.seconds"
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 2
  datapoints_to_alarm = 1
  threshold           = 300
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "breaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

# 人事の情報: 遮断が開いた（状態 2）。失敗の数は、数値の出力の形を確認したあとに足す。
resource "aws_cloudwatch_metric_alarm" "hr_circuit" {
  alarm_name          = "${var.name_prefix}-hr-circuit-open"
  alarm_description   = "HR directory circuit breaker is open"
  namespace           = local.ns
  metric_name         = "hr.circuit.state"
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 2
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "dlq" {
  for_each = var.dlq_names

  alarm_name          = "${var.name_prefix}-dlq-${each.key}"
  alarm_description   = "Messages in the dead-letter queue"
  namespace           = "AWS/SQS"
  metric_name         = "ApproximateNumberOfMessagesVisible"
  dimensions          = { QueueName = each.value }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

# ヘルスチェック: 連続 3 回の失敗（1 分の 3 つの窓）は重大
resource "aws_cloudwatch_metric_alarm" "unhealthy" {
  alarm_name          = "${var.name_prefix}-unhealthy-hosts"
  alarm_description   = "CRITICAL: unhealthy targets for 3 consecutive minutes"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "UnHealthyHostCount"
  dimensions          = { LoadBalancer = var.alb_arn_suffix, TargetGroup = var.target_group_arn_suffix }
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "healthy_below_two" {
  count = var.is_production ? 1 : 0

  alarm_name          = "${var.name_prefix}-healthy-below-two"
  alarm_description   = "CRITICAL: fewer than 2 healthy tasks (multi-AZ redundancy lost)"
  namespace           = "AWS/ApplicationELB"
  metric_name         = "HealthyHostCount"
  dimensions          = { LoadBalancer = var.alb_arn_suffix, TargetGroup = var.target_group_arn_suffix }
  statistic           = "Minimum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 2
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "breaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

# データベース: 使用量 80% 超（空きが 20% 未満）、CPU
resource "aws_cloudwatch_metric_alarm" "db_storage" {
  alarm_name          = "${var.name_prefix}-db-storage"
  alarm_description   = "Database storage usage over 80%"
  namespace           = "AWS/RDS"
  metric_name         = "FreeStorageSpace"
  dimensions          = { DBInstanceIdentifier = var.db_instance_identifier }
  statistic           = "Minimum"
  period              = 300
  evaluation_periods  = 1
  threshold           = var.db_allocated_storage_gb * 0.2 * 1024 * 1024 * 1024
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "db_cpu" {
  alarm_name          = "${var.name_prefix}-db-cpu"
  alarm_description   = "Database CPU over 80% for 15 minutes"
  namespace           = "AWS/RDS"
  metric_name         = "CPUUtilization"
  dimensions          = { DBInstanceIdentifier = var.db_instance_identifier }
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 3
  threshold           = 80
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = local.actions
  tags                = var.tags
}

# バックアップの失敗は、RDS のイベントで知らせる。
resource "aws_db_event_subscription" "backup" {
  name             = "${var.name_prefix}-db-backup-events"
  sns_topic        = aws_sns_topic.alarms.arn
  source_type      = "db-instance"
  source_ids       = [var.db_instance_identifier]
  event_categories = ["backup", "failure", "failover"]
  tags             = var.tags
}

resource "aws_cloudwatch_dashboard" "this" {
  dashboard_name = var.name_prefix
  dashboard_body = jsonencode({
    widgets = [
      {
        type = "metric", x = 0, y = 0, width = 12, height = 6
        properties = {
          title  = "Response time p95 / requests"
          region = var.region
          view   = "timeSeries"
          metrics = [
            ["AWS/ApplicationELB", "TargetResponseTime", "LoadBalancer", var.alb_arn_suffix, { stat = "p95" }],
            [".", "RequestCount", ".", ".", { stat = "Sum", yAxis = "right" }],
          ]
          period = 300
        }
      },
      {
        type = "metric", x = 12, y = 0, width = 12, height = 6
        properties = {
          title  = "5xx / 4xx"
          region = var.region
          view   = "timeSeries"
          metrics = [
            ["AWS/ApplicationELB", "HTTPCode_Target_5XX_Count", "LoadBalancer", var.alb_arn_suffix, { stat = "Sum" }],
            [".", "HTTPCode_Target_4XX_Count", ".", ".", { stat = "Sum" }],
          ]
          period = 300
        }
      },
      {
        type = "metric", x = 0, y = 6, width = 12, height = 6
        properties = {
          title  = "Unsent events (count / oldest age seconds)"
          region = var.region
          view   = "timeSeries"
          metrics = [
            [local.ns, "outbox.unsent.count", { stat = "Maximum" }],
            [".", "outbox.unsent.oldest.age.seconds", { stat = "Maximum", yAxis = "right" }],
          ]
          period = 300
        }
      },
      {
        type = "metric", x = 12, y = 6, width = 12, height = 6
        properties = {
          title   = "HR directory circuit state"
          region  = var.region
          view    = "timeSeries"
          metrics = [[local.ns, "hr.circuit.state", { stat = "Maximum" }]]
          period  = 300
        }
      },
      {
        type = "metric", x = 0, y = 12, width = 12, height = 6
        properties = {
          title  = "Dead-letter queues"
          region = var.region
          view   = "timeSeries"
          metrics = [
            for k, name in var.dlq_names : ["AWS/SQS", "ApproximateNumberOfMessagesVisible", "QueueName", name, { stat = "Maximum" }]
          ]
          period = 300
        }
      },
      {
        type = "metric", x = 12, y = 12, width = 12, height = 6
        properties = {
          title  = "Database"
          region = var.region
          view   = "timeSeries"
          metrics = [
            ["AWS/RDS", "CPUUtilization", "DBInstanceIdentifier", var.db_instance_identifier, { stat = "Average" }],
            [".", "DatabaseConnections", ".", ".", { stat = "Maximum", yAxis = "right" }],
          ]
          period = 300
        }
      },
      {
        type = "metric", x = 0, y = 18, width = 12, height = 6
        properties = {
          title  = "ECS tasks"
          region = var.region
          view   = "timeSeries"
          metrics = [
            ["AWS/ECS", "CPUUtilization", "ClusterName", var.cluster_name, "ServiceName", var.service_name, { stat = "Average" }],
            ["ECS/ContainerInsights", "RunningTaskCount", "ClusterName", var.cluster_name, "ServiceName", var.service_name, { stat = "Average", yAxis = "right" }],
          ]
          period = 300
        }
      },
    ]
  })
}

output "alarm_topic_arn" {
  value = aws_sns_topic.alarms.arn
}
