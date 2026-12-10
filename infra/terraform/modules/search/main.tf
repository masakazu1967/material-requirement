# 物品の検索のサービス（U2）。OpenSearch を、ECS の EC2 起動のタスクで、AZ ごとに 1 ノードずつ動かす。
# ステージングは 1 ノード、本番は 3 ノード（3 つの AZ）。構成は同じで、ノード数だけが違う。
# - ノードごとに、起動テンプレートと、台数が 1 の自動の増減のグループ（AZ に固定）。ノードを失うと、同じ AZ に新しいノードが作り直される。
# - データのボリューム（EBS）は、インスタンスと同時に消える。失った分は、複製（レプリカ）から、または全件の作り直しで戻す（運用の手順書を参照）。
# - ノード同士とサーバーのタスクの通信は、セキュリティグループで絞る（9200 はサーバーのタスクから、9200 と 9300 はノード間）。
# - 名前の解決は Cloud Map（os-a、os-b、os-c）。秘密（管理者の資格、カーソルの署名鍵）は Secrets Manager に置く。
# 検索のサービスが止まっても、検索はデータベースへ切り替わる（U2 の設計）。ここは、止まらない構成と、見張りを作る。

terraform {
  required_version = ">= 1.9.0"
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.80"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }
}

variable "name_prefix" {
  type = string
}

variable "region" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "vpc_cidr" {
  type    = string
  default = "10.20.0.0/16"
}

variable "azs" {
  type        = list(string)
  description = "ノードを置く AZ（node_count 個以上）。本番は 3 つ"
}

variable "app_subnet_ids" {
  type        = list(string)
  description = "既存の非公開のサブネット（AZ の並びは azs と同じ）。足りない AZ の分は、このモジュールが作る"
}

variable "nat_gateway_ids" {
  type        = list(string)
  description = "既存の NAT ゲートウェイ（AZ の並びは azs と同じ）。3 つ目の AZ の外への経路は、最後のものを使う"
}

variable "server_security_group_id" {
  type        = string
  description = "サーバーのタスクのセキュリティグループ（9200 を許す相手）"
}

variable "ecs_cluster_name" {
  type = string
}

variable "ecs_cluster_arn" {
  type = string
}

variable "node_count" {
  type        = number
  description = "ノード数（ステージング 1、本番 3）"
  validation {
    condition     = contains([1, 3], var.node_count)
    error_message = "node_count は 1 または 3 にしてください。"
  }
}

variable "instance_type" {
  type    = string
  default = "r6g.large"
}

variable "heap_size" {
  type        = string
  default     = "8g"
  description = "JVM のヒープ（メモリの半分まで）"
}

variable "data_volume_gb" {
  type    = number
  default = 100
}

variable "opensearch_image" {
  type        = string
  description = "OpenSearch のイメージ（ECR など。版は固定する。latest は使わない）"
}

variable "log_group_name" {
  type        = string
  description = "ノードの標準出力を送るログのグループ"
}

variable "logs_kms_key_arn" {
  type = string
}

variable "sns_topic_arn" {
  type        = string
  description = "警報の通知先"
}

variable "disk_alarm_percent" {
  type    = number
  default = 75
}

variable "tags" {
  type    = map(string)
  default = {}
}

locals {
  node_names = ["os-a", "os-b", "os-c"]
  nodes      = [for i in range(var.node_count) : { index = i, name = local.node_names[i], az = var.azs[i] }]
  # 3 つ目の AZ の非公開のサブネットが、既存の分に無いとき、作る。
  create_extra_subnets = max(var.node_count - length(var.app_subnet_ids), 0)
  subnet_ids           = concat(var.app_subnet_ids, aws_subnet.extra[*].id)
  namespace            = "${var.name_prefix}.search.internal"
  # クラスターの形（ノード名の一覧）。1 ノードなら単独で、3 ノードなら 3 つとも投票できる。
  seed_hosts   = join(",", [for n in local.nodes : "${n.name}.${local.namespace}"])
  initial_mgrs = join(",", [for n in local.nodes : n.name])
}

# --- ネットワーク ---
resource "aws_subnet" "extra" {
  count             = local.create_extra_subnets
  vpc_id            = var.vpc_id
  availability_zone = var.azs[length(var.app_subnet_ids) + count.index]
  cidr_block        = cidrsubnet(var.vpc_cidr, 8, 30 + count.index)
  tags              = merge(var.tags, { Name = "${var.name_prefix}-search-${count.index}", Tier = "search" })
}

resource "aws_route_table" "extra" {
  count  = local.create_extra_subnets
  vpc_id = var.vpc_id
  route {
    cidr_block     = "0.0.0.0/0"
    nat_gateway_id = var.nat_gateway_ids[length(var.nat_gateway_ids) - 1]
  }
  tags = merge(var.tags, { Name = "${var.name_prefix}-search-${count.index}" })
}

resource "aws_route_table_association" "extra" {
  count          = local.create_extra_subnets
  subnet_id      = aws_subnet.extra[count.index].id
  route_table_id = aws_route_table.extra[count.index].id
}

resource "aws_security_group" "nodes" {
  name        = "${var.name_prefix}-search-nodes"
  description = "OpenSearch nodes"
  vpc_id      = var.vpc_id
  tags        = merge(var.tags, { Name = "${var.name_prefix}-search-nodes" })
}

resource "aws_vpc_security_group_ingress_rule" "from_server" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "REST from server tasks"
  referenced_security_group_id = var.server_security_group_id
  from_port                    = 9200
  to_port                      = 9200
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_ingress_rule" "node_rest" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "REST between nodes"
  referenced_security_group_id = aws_security_group.nodes.id
  from_port                    = 9200
  to_port                      = 9200
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_ingress_rule" "node_transport" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "Transport between nodes"
  referenced_security_group_id = aws_security_group.nodes.id
  from_port                    = 9300
  to_port                      = 9300
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_egress_rule" "node_to_node" {
  security_group_id            = aws_security_group.nodes.id
  description                  = "Transport and REST to nodes"
  referenced_security_group_id = aws_security_group.nodes.id
  from_port                    = 9200
  to_port                      = 9300
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_egress_rule" "node_https_out" {
  security_group_id = aws_security_group.nodes.id
  description       = "HTTPS out via NAT (ECR, ECS, CloudWatch)"
  cidr_ipv4         = "0.0.0.0/0"
  from_port         = 443
  to_port           = 443
  ip_protocol       = "tcp"
}

# サーバーのタスクから、ノードへ（応答の戻りは自動で許される。出口だけ足す）。
resource "aws_vpc_security_group_egress_rule" "server_to_nodes" {
  security_group_id            = var.server_security_group_id
  description                  = "REST to search nodes"
  referenced_security_group_id = aws_security_group.nodes.id
  from_port                    = 9200
  to_port                      = 9200
  ip_protocol                  = "tcp"
}

# --- 名前の解決（Cloud Map） ---
resource "aws_service_discovery_private_dns_namespace" "this" {
  name        = local.namespace
  description = "OpenSearch nodes"
  vpc         = var.vpc_id
  tags        = var.tags
}

resource "aws_service_discovery_service" "node" {
  for_each = { for n in local.nodes : n.name => n }

  name = each.key
  dns_config {
    namespace_id   = aws_service_discovery_private_dns_namespace.this.id
    routing_policy = "MULTIVALUE"
    dns_records {
      ttl  = 10
      type = "A"
    }
  }
  health_check_custom_config {
    failure_threshold = 1
  }
  tags = var.tags
}

# --- 秘密 ---
resource "random_password" "admin" {
  length           = 32
  special          = true
  override_special = "-_.~"
  min_upper        = 2
  min_lower        = 2
  min_numeric      = 2
  min_special      = 2
}

resource "random_password" "cursor_key" {
  length  = 48
  special = false
}

resource "aws_secretsmanager_secret" "admin" {
  name                    = "${var.name_prefix}/search/admin"
  description             = "OpenSearch の管理者の資格。サーバーとノードだけが読む。入れ替えの手順は、運用の手順書を参照"
  recovery_window_in_days = 7
  tags                    = var.tags
}

resource "aws_secretsmanager_secret_version" "admin" {
  secret_id     = aws_secretsmanager_secret.admin.id
  secret_string = jsonencode({ username = "admin", password = random_password.admin.result })
}

resource "aws_secretsmanager_secret" "cursor_key" {
  name                    = "${var.name_prefix}/search/cursor-signing-key"
  description             = "検索のカーソルの署名鍵（16 文字以上）"
  recovery_window_in_days = 7
  tags                    = var.tags
}

resource "aws_secretsmanager_secret_version" "cursor_key" {
  secret_id     = aws_secretsmanager_secret.cursor_key.id
  secret_string = random_password.cursor_key.result
}

# 認証局の証明書（PEM）。値は、証明書を用意するとき（運用の手順書の証明書の更新）に、手で入れる。ここでは空の見出しだけ作る。
resource "aws_secretsmanager_secret" "ca_pem" {
  name                    = "${var.name_prefix}/search/ca-pem"
  description             = "検索のサービスの認証局の証明書（PEM）。サーバーがノードの証明書を検証するために使う"
  recovery_window_in_days = 7
  tags                    = var.tags
}

# --- 暗号化（EBS） ---
data "aws_caller_identity" "current" {}

data "aws_iam_policy_document" "ebs_key" {
  statement {
    sid       = "AccountAdministration"
    actions   = ["kms:*"]
    resources = ["*"]
    principals {
      type        = "AWS"
      identifiers = ["arn:aws:iam::${data.aws_caller_identity.current.account_id}:root"]
    }
  }
  # 自動の増減のグループが、暗号化したボリュームを作れるようにする。
  statement {
    sid       = "AutoScalingUse"
    actions   = ["kms:Encrypt", "kms:Decrypt", "kms:ReEncrypt*", "kms:GenerateDataKey*", "kms:DescribeKey"]
    resources = ["*"]
    principals {
      type        = "AWS"
      identifiers = ["arn:aws:iam::${data.aws_caller_identity.current.account_id}:role/aws-service-role/autoscaling.amazonaws.com/AWSServiceRoleForAutoScaling"]
    }
  }
  statement {
    sid       = "AutoScalingGrant"
    actions   = ["kms:CreateGrant"]
    resources = ["*"]
    principals {
      type        = "AWS"
      identifiers = ["arn:aws:iam::${data.aws_caller_identity.current.account_id}:role/aws-service-role/autoscaling.amazonaws.com/AWSServiceRoleForAutoScaling"]
    }
    condition {
      test     = "Bool"
      variable = "kms:GrantIsForAWSResource"
      values   = ["true"]
    }
  }
}

resource "aws_kms_key" "ebs" {
  description             = "${var.name_prefix} search EBS"
  enable_key_rotation     = true
  deletion_window_in_days = 30
  policy                  = data.aws_iam_policy_document.ebs_key.json
  tags                    = merge(var.tags, { Name = "${var.name_prefix}-search-ebs" })
}

resource "aws_kms_alias" "ebs" {
  name          = "alias/${var.name_prefix}-search-ebs"
  target_key_id = aws_kms_key.ebs.key_id
}

# --- ノードの役割 ---
data "aws_iam_policy_document" "ec2_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ec2.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "instance" {
  name               = "${var.name_prefix}-search-instance"
  assume_role_policy = data.aws_iam_policy_document.ec2_assume.json
  tags               = var.tags
}

resource "aws_iam_role_policy_attachment" "instance_ecs" {
  role       = aws_iam_role.instance.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonEC2ContainerServiceforEC2Role"
}

resource "aws_iam_instance_profile" "instance" {
  name = "${var.name_prefix}-search-instance"
  role = aws_iam_role.instance.name
  tags = var.tags
}

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "execution" {
  name               = "${var.name_prefix}-search-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_tasks_assume.json
  tags               = var.tags
}

data "aws_iam_policy_document" "execution" {
  statement {
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [aws_secretsmanager_secret.admin.arn]
  }
  statement {
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }
  statement {
    actions   = ["ecr:BatchGetImage", "ecr:GetDownloadUrlForLayer"]
    resources = ["*"]
  }
  statement {
    actions   = ["logs:CreateLogStream", "logs:PutLogEvents"]
    resources = ["arn:aws:logs:${var.region}:${data.aws_caller_identity.current.account_id}:log-group:${var.log_group_name}:*"]
  }
}

resource "aws_iam_role_policy" "execution" {
  name   = "execution"
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.execution.json
}

# --- ノード（AZ ごと） ---
data "aws_ssm_parameter" "ecs_ami" {
  name = "/aws/service/ecs/optimized-ami/amazon-linux-2023/arm64/recommended/image_id"
}

resource "aws_launch_template" "node" {
  for_each = { for n in local.nodes : n.name => n }

  name_prefix            = "${var.name_prefix}-${each.key}-"
  image_id               = data.aws_ssm_parameter.ecs_ami.value
  instance_type          = var.instance_type
  vpc_security_group_ids = [aws_security_group.nodes.id]

  iam_instance_profile {
    arn = aws_iam_instance_profile.instance.arn
  }

  metadata_options {
    http_endpoint               = "enabled"
    http_tokens                 = "required"
    http_put_response_hop_limit = 2
  }

  # データのボリューム。インスタンスと同時に消える（失ったときは、複製か、全件の作り直しで戻す）。
  block_device_mappings {
    device_name = "/dev/xvdf"
    ebs {
      volume_size           = var.data_volume_gb
      volume_type           = "gp3"
      encrypted             = true
      kms_key_id            = aws_kms_key.ebs.arn
      delete_on_termination = true
    }
  }

  user_data = base64encode(<<-EOT
    #!/bin/bash
    set -euxo pipefail
    echo "ECS_CLUSTER=${var.ecs_cluster_name}" >> /etc/ecs/ecs.config
    echo "ECS_INSTANCE_ATTRIBUTES={\"opensearch.node\":\"${each.key}\"}" >> /etc/ecs/ecs.config
    sysctl -w vm.max_map_count=262144
    echo "vm.max_map_count=262144" > /etc/sysctl.d/99-opensearch.conf
    if ! blkid /dev/nvme1n1 >/dev/null 2>&1; then mkfs -t xfs /dev/nvme1n1; fi
    mkdir -p /data/opensearch
    mount /dev/nvme1n1 /data/opensearch
    chown -R 1000:1000 /data/opensearch
  EOT
  )

  tag_specifications {
    resource_type = "instance"
    tags          = merge(var.tags, { Name = "${var.name_prefix}-${each.key}" })
  }

  tags = var.tags
}

resource "aws_autoscaling_group" "node" {
  for_each = { for n in local.nodes : n.name => n }

  name                = "${var.name_prefix}-${each.key}"
  min_size            = 1
  max_size            = 1
  desired_capacity    = 1
  vpc_zone_identifier = [local.subnet_ids[each.value.index]]

  launch_template {
    id      = aws_launch_template.node[each.key].id
    version = aws_launch_template.node[each.key].latest_version
  }

  protect_from_scale_in = false

  tag {
    key                 = "AmazonECSManaged"
    value               = "true"
    propagate_at_launch = true
  }
}

resource "aws_ecs_capacity_provider" "node" {
  for_each = { for n in local.nodes : n.name => n }

  name = "${var.name_prefix}-${each.key}"
  auto_scaling_group_provider {
    auto_scaling_group_arn         = aws_autoscaling_group.node[each.key].arn
    managed_termination_protection = "DISABLED"
    managed_scaling {
      status = "DISABLED"
    }
  }
  tags = var.tags
}

resource "aws_ecs_cluster_capacity_providers" "search" {
  cluster_name       = var.ecs_cluster_name
  capacity_providers = [for n in local.nodes : aws_ecs_capacity_provider.node[n.name].name]
}

# --- タスクとサービス（AZ ごとに 1 つ。台数 1、最小の健全 0%、最大 100%: 同じボリュームを 2 つのタスクが使わない） ---
resource "aws_ecs_task_definition" "node" {
  for_each = { for n in local.nodes : n.name => n }

  family                   = "${var.name_prefix}-${each.key}"
  requires_compatibilities = ["EC2"]
  network_mode             = "awsvpc"
  cpu                      = 1792
  memory                   = 14336
  execution_role_arn       = aws_iam_role.execution.arn

  volume {
    name      = "data"
    host_path = "/data/opensearch"
  }

  container_definitions = jsonencode([{
    name      = "opensearch"
    image     = var.opensearch_image
    essential = true
    portMappings = [
      { containerPort = 9200, protocol = "tcp" },
      { containerPort = 9300, protocol = "tcp" },
    ]
    ulimits = [
      { name = "nofile", softLimit = 65536, hardLimit = 65536 },
      { name = "memlock", softLimit = -1, hardLimit = -1 },
    ]
    mountPoints = [{ sourceVolume = "data", containerPath = "/usr/share/opensearch/data" }]
    environment = concat(
      [
        { name = "cluster.name", value = "${var.name_prefix}-items" },
        { name = "node.name", value = each.key },
        { name = "network.host", value = "0.0.0.0" },
        { name = "OPENSEARCH_JAVA_OPTS", value = "-Xms${var.heap_size} -Xmx${var.heap_size}" },
        { name = "bootstrap.memory_lock", value = "true" },
        { name = "action.auto_create_index", value = "false" },
        { name = "cluster.routing.allocation.awareness.attributes", value = "zone" },
        { name = "node.attr.zone", value = each.value.az },
      ],
      var.node_count == 1
      ? [{ name = "discovery.type", value = "single-node" }]
      : [
        { name = "discovery.seed_hosts", value = local.seed_hosts },
        { name = "cluster.initial_cluster_manager_nodes", value = local.initial_mgrs },
      ],
    )
    secrets = [
      { name = "OPENSEARCH_INITIAL_ADMIN_PASSWORD", valueFrom = "${aws_secretsmanager_secret.admin.arn}:password::" },
    ]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = var.log_group_name
        awslogs-region        = var.region
        awslogs-stream-prefix = each.key
      }
    }
  }])

  tags = var.tags
}

resource "aws_ecs_service" "node" {
  for_each = { for n in local.nodes : n.name => n }

  name                               = "${var.name_prefix}-${each.key}"
  cluster                            = var.ecs_cluster_arn
  task_definition                    = aws_ecs_task_definition.node[each.key].arn
  desired_count                      = 1
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100

  capacity_provider_strategy {
    capacity_provider = aws_ecs_capacity_provider.node[each.key].name
    weight            = 1
  }

  network_configuration {
    subnets         = [local.subnet_ids[each.value.index]]
    security_groups = [aws_security_group.nodes.id]
  }

  service_registries {
    registry_arn = aws_service_discovery_service.node[each.key].arn
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  tags = var.tags

  depends_on = [aws_ecs_cluster_capacity_providers.search]
}

# --- 見張り ---
# 検索のサービスの状態（緑／黄／赤）、ディスクの使用率、ヒープ、反映の遅れは、サーバーが数値として出す（ItemSearchMonitor）。
resource "aws_cloudwatch_metric_alarm" "cluster_red" {
  alarm_name          = "${var.name_prefix}-search-cluster-red"
  alarm_description   = "検索のサービスのクラスターが赤。検索はデータベースに切り替わっている。運用の手順書（クラスターの喪失）"
  namespace           = "MaterialRequest"
  metric_name         = "item_search_cluster_status"
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 3
  threshold           = 2
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "breaching"
  alarm_actions       = [var.sns_topic_arn]
  ok_actions          = [var.sns_topic_arn]
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "disk" {
  alarm_name          = "${var.name_prefix}-search-disk-high"
  alarm_description   = "検索のノードのディスクの使用率が高い。運用の手順書（ディスクの満杯）"
  namespace           = "MaterialRequest"
  metric_name         = "item_search_disk_used_percent"
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 2
  threshold           = var.disk_alarm_percent
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [var.sns_topic_arn]
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "heap" {
  alarm_name          = "${var.name_prefix}-search-heap-high"
  alarm_description   = "検索のノードの JVM のヒープの使用率が高い。運用の手順書（ヒープ）"
  namespace           = "MaterialRequest"
  metric_name         = "item_search_heap_used_percent"
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 3
  threshold           = 85
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [var.sns_topic_arn]
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "index_lag" {
  alarm_name          = "${var.name_prefix}-search-index-lag"
  alarm_description   = "反映の遅れが 5 分を超えている。運用の手順書（反映が進まない）"
  namespace           = "MaterialRequest"
  metric_name         = "item_index_lag_seconds"
  statistic           = "Maximum"
  period              = 60
  evaluation_periods  = 5
  threshold           = 300
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [var.sns_topic_arn]
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "fallback" {
  alarm_name          = "${var.name_prefix}-search-fallback"
  alarm_description   = "検索がデータベースへ切り替わり続けている"
  namespace           = "MaterialRequest"
  metric_name         = "item_search_fallback_total"
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 3
  threshold           = 0
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [var.sns_topic_arn]
  tags                = var.tags
}

resource "aws_cloudwatch_metric_alarm" "ca_expiry" {
  alarm_name          = "${var.name_prefix}-search-ca-expiry"
  alarm_description   = "検索のサービスの証明書の期限が近い。運用の手順書（証明書の更新）"
  namespace           = "MaterialRequest"
  metric_name         = "item_search_ca_days_remaining"
  statistic           = "Minimum"
  period              = 3600
  evaluation_periods  = 1
  threshold           = 30
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [var.sns_topic_arn]
  tags                = var.tags
}

# --- 出力（サーバーの設定へ） ---
output "app_environment" {
  description = "サーバーの秘密でない設定（検索のサービスの接続先）"
  value = {
    ITEM_OPENSEARCH_ENABLED  = "true"
    ITEM_OPENSEARCH_URL      = "https://${local.nodes[0].name}.${local.namespace}:9200"
    ITEM_OPENSEARCH_REPLICAS = var.node_count == 1 ? "0" : "2"
  }
}

output "app_secrets" {
  description = "サーバーのタスクの定義の secrets に足す値（名前と、Secrets Manager の参照）"
  value = [
    { name = "ITEM_OPENSEARCH_USERNAME", valueFrom = "${aws_secretsmanager_secret.admin.arn}:username::" },
    { name = "ITEM_OPENSEARCH_PASSWORD", valueFrom = "${aws_secretsmanager_secret.admin.arn}:password::" },
    { name = "ITEM_CURSOR_SIGNING_KEY", valueFrom = aws_secretsmanager_secret.cursor_key.arn },
    { name = "ITEM_OPENSEARCH_CA_PEM", valueFrom = aws_secretsmanager_secret.ca_pem.arn },
  ]
}

output "secret_arns" {
  value = [aws_secretsmanager_secret.admin.arn, aws_secretsmanager_secret.cursor_key.arn, aws_secretsmanager_secret.ca_pem.arn]
}

output "node_security_group_id" {
  value = aws_security_group.nodes.id
}

output "ebs_kms_key_arn" {
  value = aws_kms_key.ebs.arn
}
