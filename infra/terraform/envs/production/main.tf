# 本番（ステージングと別のアカウント）。構成はステージングと同じで、規模だけが大きい。
# イメージは、ステージングの ECR から、同じダイジェストのまま複製されて届く。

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
      Environment = "production"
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

variable "staging_account_id" {
  type        = string
  description = "イメージの複製元（ステージング）のアカウント"
}

module "stack" {
  source = "../../modules/stack"

  environment                   = "production"
  region                        = var.region
  alb_certificate_arn           = var.alb_certificate_arn
  alb_origin_domain             = var.alb_origin_domain
  app_environment               = var.app_environment
  alarm_emails                  = var.alarm_emails
  github_repository             = var.github_repository
  github_deploy_policy_arns     = var.github_deploy_policy_arns
  replication_source_account_id = var.staging_account_id

  # 規模（初期値）: タスク 1 vCPU、2 GB、最小 2、最大 4。データベース db.t4g.medium、50 GB
  task_cpu                = 1024
  task_memory             = 2048
  min_tasks               = 2
  max_tasks               = 4
  db_instance_class       = "db.t4g.medium"
  db_allocated_storage_gb = 50
}

output "github_environment_variables" {
  value = module.stack.github_environment_variables
}

output "cloudfront_domain_name" {
  value = module.stack.cloudfront_domain_name
}
