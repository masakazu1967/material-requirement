# ステージング（開発もこのアカウントを共用）。構成は本番と同じで、規模だけが小さい。
# 状態の保管は、アカウントごとの S3（ロックは S3 の機能）。接続の値は backend.hcl に置く（init -backend-config=backend.hcl）。

terraform {
  required_version = ">= 1.10.0"

  backend "s3" {}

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

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Environment = "staging"
      Unit        = "u1-skeleton"
    }
  }
}

variable "region" {
  type    = string
  default = "ap-northeast-1"
}

variable "alb_certificate_arn" {
  type = string
}

variable "alb_origin_domain" {
  type = string
}

variable "app_environment" {
  type = map(string)
}

variable "alarm_emails" {
  type    = list(string)
  default = []
}

variable "github_repository" {
  type = string
}

variable "github_deploy_policy_arns" {
  type = list(string)
}

variable "production_account_id" {
  type        = string
  description = "イメージの複製先（本番）のアカウント"
}

variable "opensearch_image" {
  type        = string
  description = "OpenSearch のイメージ（版を固定）"
}

module "stack" {
  source = "../../modules/stack"

  environment                    = "staging"
  region                         = var.region
  alb_certificate_arn            = var.alb_certificate_arn
  alb_origin_domain              = var.alb_origin_domain
  app_environment                = var.app_environment
  alarm_emails                   = var.alarm_emails
  github_repository              = var.github_repository
  github_deploy_policy_arns      = var.github_deploy_policy_arns
  replicate_images_to_account_id = var.production_account_id

  # 規模: タスク 1〜2、データベースを 1 段小さく（複数 AZ は、構成をそろえるため保つ）
  task_cpu                = 512
  task_memory             = 1024
  min_tasks               = 1
  max_tasks               = 2
  db_instance_class       = "db.t4g.small"
  db_allocated_storage_gb = 20

  # 物品の検索のサービス: 1 ノード（複製 0）。構成は本番と同じ。
  search_node_count     = 1
  search_instance_type  = "r6g.large"
  search_heap_size      = "4g"
  search_data_volume_gb = 50
  opensearch_image      = var.opensearch_image
}

output "github_environment_variables" {
  value = module.stack.github_environment_variables
}

output "cloudfront_domain_name" {
  value = module.stack.cloudfront_domain_name
}
