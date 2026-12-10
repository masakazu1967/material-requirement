# 1 つの環境の全体。ステージングと本番が、同じ定義を使い、違いは変数（規模など）だけにする。
# モジュール: kms、network、data、messaging、compute、delivery、monitoring、github_oidc。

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

variable "environment" {
  type        = string
  description = "staging または production"
}

variable "region" {
  type    = string
  default = "ap-northeast-1"
}

variable "azs" {
  type    = list(string)
  default = ["ap-northeast-1a", "ap-northeast-1c"]
}

variable "alb_certificate_arn" {
  type        = string
  description = "ALB の ACM の証明書（東京）。ドメインと証明書は、会社の決まりの確認のあとに決まる"
}

variable "alb_origin_domain" {
  type        = string
  description = "ALB の証明書に載っているドメイン名（DNS で ALB を指す）"
}

variable "cloudfront_aliases" {
  type    = list(string)
  default = []
}

variable "cloudfront_certificate_arn" {
  type    = string
  default = ""
}

variable "app_environment" {
  type        = map(string)
  description = "サーバーの秘密でない設定（AUTH_*、HR_BASE_URL、WORKFLOW_*、ADMIN_EMPLOYEE_IDS）"
}

variable "task_cpu" {
  type = number
}

variable "task_memory" {
  type = number
}

variable "min_tasks" {
  type = number
}

variable "max_tasks" {
  type = number
}

variable "db_instance_class" {
  type = string
}

variable "db_allocated_storage_gb" {
  type = number
}

variable "db_multi_az" {
  type    = bool
  default = true
}

variable "search_node_count" {
  type        = number
  default     = 1
  description = "検索のサービスのノード数（ステージング 1、本番 3）"
}

variable "search_azs" {
  type        = list(string)
  default     = ["ap-northeast-1a", "ap-northeast-1c", "ap-northeast-1d"]
  description = "検索のノードの AZ。先頭の 2 つは、network の azs と同じ並びにする"
}

variable "search_instance_type" {
  type    = string
  default = "r6g.large"
}

variable "search_heap_size" {
  type    = string
  default = "8g"
}

variable "search_data_volume_gb" {
  type    = number
  default = 100
}

variable "opensearch_image" {
  type        = string
  description = "OpenSearch のイメージ（版を固定。例: <アカウント>.dkr.ecr.<リージョン>.amazonaws.com/opensearch:2.19.1）"
}

variable "alarm_emails" {
  type    = list(string)
  default = []
}

variable "github_repository" {
  type        = string
  description = "owner/name"
}

variable "github_deploy_policy_arns" {
  type = list(string)
}

variable "github_create_oidc_provider" {
  type    = bool
  default = true
}

variable "replicate_images_to_account_id" {
  type    = string
  default = ""
}

variable "replication_source_account_id" {
  type    = string
  default = ""
}

locals {
  name_prefix = "mr-${var.environment}"
  tags = {
    Environment = var.environment
    Unit        = "u1-skeleton"
    Service     = "material-request"
    ManagedBy   = "terraform"
  }
}

# CloudFront だけが持つ秘密の見出しの値。ALB は、この見出しが無い呼び出しを拒む。
resource "random_password" "origin_verify" {
  length  = 48
  special = false
}

module "kms" {
  source      = "../kms"
  name_prefix = local.name_prefix
  region      = var.region
  tags        = local.tags
}

module "network" {
  source      = "../network"
  name_prefix = local.name_prefix
  region      = var.region
  azs         = var.azs
  tags        = local.tags
}

module "data" {
  source                   = "../data"
  name_prefix              = local.name_prefix
  db_subnet_ids            = module.network.db_subnet_ids
  db_security_group_id     = module.network.db_security_group_id
  kms_key_arn              = module.kms.key_arns["db"]
  instance_class           = var.db_instance_class
  allocated_storage_gb     = var.db_allocated_storage_gb
  max_allocated_storage_gb = var.db_allocated_storage_gb * 4
  multi_az                 = var.db_multi_az
  tags                     = local.tags
}

module "messaging" {
  source      = "../messaging"
  name_prefix = local.name_prefix
  kms_key_arn = module.kms.key_arns["messaging"]
  tags        = local.tags
}

module "compute" {
  source                        = "../compute"
  name_prefix                   = local.name_prefix
  region                        = var.region
  vpc_id                        = module.network.vpc_id
  public_subnet_ids             = module.network.public_subnet_ids
  app_subnet_ids                = module.network.app_subnet_ids
  alb_security_group_id         = module.network.alb_security_group_id
  app_security_group_id         = module.network.app_security_group_id
  certificate_arn               = var.alb_certificate_arn
  origin_verify_header_value    = random_password.origin_verify.result
  logs_kms_key_arn              = module.kms.key_arns["logs"]
  db_kms_key_arn                = module.kms.key_arns["db"]
  messaging_kms_key_arn         = module.kms.key_arns["messaging"]
  sns_topic_arn                 = module.messaging.topic_arn
  db_endpoint                   = module.data.endpoint
  db_name                       = module.data.db_name
  app_secret_arn                = module.data.app_secret_arn
  relay_secret_arn              = module.data.relay_secret_arn
  migrate_secret_arn            = module.data.master_secret_arn
  app_environment               = merge(var.app_environment, module.search.app_environment)
  extra_secrets                 = module.search.app_secrets
  extra_secret_arns             = module.search.secret_arns
  task_cpu                      = var.task_cpu
  task_memory                   = var.task_memory
  min_tasks                     = var.min_tasks
  max_tasks                     = var.max_tasks
  replicate_to_account_id       = var.replicate_images_to_account_id
  replication_source_account_id = var.replication_source_account_id
  tags                          = local.tags
}

# 物品の検索のサービス（U2）。ノード数だけが、ステージングと本番の違い。
module "search" {
  source                   = "../search"
  name_prefix              = local.name_prefix
  region                   = var.region
  vpc_id                   = module.network.vpc_id
  azs                      = var.search_azs
  app_subnet_ids           = module.network.app_subnet_ids
  nat_gateway_ids          = module.network.nat_gateway_ids
  server_security_group_id = module.network.app_security_group_id
  ecs_cluster_name         = module.compute.cluster_name
  ecs_cluster_arn          = module.compute.cluster_arn
  node_count               = var.search_node_count
  instance_type            = var.search_instance_type
  heap_size                = var.search_heap_size
  data_volume_gb           = var.search_data_volume_gb
  opensearch_image         = var.opensearch_image
  log_group_name           = module.compute.log_group_name
  logs_kms_key_arn         = module.kms.key_arns["logs"]
  sns_topic_arn            = module.messaging.topic_arn
  tags                     = local.tags
}

module "delivery" {
  source                     = "../delivery"
  name_prefix                = local.name_prefix
  alb_origin_domain          = var.alb_origin_domain
  origin_verify_header_value = random_password.origin_verify.result
  aliases                    = var.cloudfront_aliases
  certificate_arn            = var.cloudfront_certificate_arn
  tags                       = local.tags
}

module "monitoring" {
  source                  = "../monitoring"
  name_prefix             = local.name_prefix
  region                  = var.region
  kms_key_arn             = module.kms.key_arns["messaging"]
  alarm_emails            = var.alarm_emails
  alb_arn_suffix          = module.compute.alb_arn_suffix
  target_group_arn_suffix = module.compute.target_group_arn_suffix
  cluster_name            = module.compute.cluster_name
  service_name            = module.compute.service_name
  db_instance_identifier  = module.data.instance_identifier
  db_allocated_storage_gb = module.data.allocated_storage_gb
  dlq_names               = module.messaging.dlq_names
  is_production           = var.environment == "production"
  tags                    = local.tags
}

module "github_oidc" {
  source              = "../github_oidc"
  name_prefix         = local.name_prefix
  github_repository   = var.github_repository
  github_environments = var.environment == "production" ? ["production", "production-plan"] : ["staging"]
  policy_arns         = var.github_deploy_policy_arns
  create_provider     = var.github_create_oidc_provider
  tags                = local.tags
}

# パイプラインの環境の値（GitHub の vars）に入れる値。秘密ではない。
output "github_environment_variables" {
  value = {
    AWS_ROLE_ARN               = module.github_oidc.role_arn
    AWS_REGION                 = var.region
    ECR_REPOSITORY_URL         = module.compute.ecr_repository_url
    ECS_CLUSTER                = module.compute.cluster_name
    ECS_SERVICE                = module.compute.service_name
    ECS_APP_FAMILY             = module.compute.app_task_family
    ECS_MIGRATE_FAMILY         = module.compute.migrate_task_family
    MIGRATE_SUBNETS            = join(",", module.network.app_subnet_ids)
    MIGRATE_SECURITY_GROUP     = module.network.app_security_group_id
    FRONTEND_BUCKET            = module.delivery.bucket_name
    CLOUDFRONT_DISTRIBUTION_ID = module.delivery.distribution_id
  }
}

output "cloudfront_domain_name" {
  value = module.delivery.distribution_domain_name
}

output "alb_dns_name" {
  value = module.compute.alb_dns_name
}
