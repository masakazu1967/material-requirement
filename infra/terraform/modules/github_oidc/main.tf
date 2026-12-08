# GitHub Actions から AWS へ、OpenID Connect で、このアカウントの役割を引き受ける。長く使う鍵は置かない。
# 役割は、指定したリポジトリの、指定した GitHub の環境（staging、production）の実行だけが引き受けられる。

variable "name_prefix" {
  type = string
}

variable "github_repository" {
  type        = string
  description = "owner/name"
}

variable "github_environments" {
  type        = list(string)
  description = "この役割を引き受けてよい GitHub の環境"
}

variable "policy_arns" {
  type        = list(string)
  description = "役割に付ける権限（Terraform の適用が複数のサービスにまたがるため、範囲は、運用の準備のときに絞る）"
}

variable "create_provider" {
  type        = bool
  default     = true
  description = "アカウントに GitHub の OIDC プロバイダーが既にあれば false"
}

variable "tags" {
  type    = map(string)
  default = {}
}

data "aws_caller_identity" "current" {}

resource "aws_iam_openid_connect_provider" "github" {
  count          = var.create_provider ? 1 : 0
  url            = "https://token.actions.githubusercontent.com"
  client_id_list = ["sts.amazonaws.com"]
  tags           = var.tags
}

locals {
  provider_arn = var.create_provider ? aws_iam_openid_connect_provider.github[0].arn : "arn:aws:iam::${data.aws_caller_identity.current.account_id}:oidc-provider/token.actions.githubusercontent.com"
}

data "aws_iam_policy_document" "assume" {
  statement {
    actions = ["sts:AssumeRoleWithWebIdentity"]
    principals {
      type        = "Federated"
      identifiers = [local.provider_arn]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:aud"
      values   = ["sts.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "token.actions.githubusercontent.com:sub"
      values   = [for env in var.github_environments : "repo:${var.github_repository}:environment:${env}"]
    }
  }
}

resource "aws_iam_role" "deploy" {
  name                 = "${var.name_prefix}-github-deploy"
  assume_role_policy   = data.aws_iam_policy_document.assume.json
  max_session_duration = 3600
  tags                 = var.tags
}

resource "aws_iam_role_policy_attachment" "deploy" {
  for_each   = toset(var.policy_arns)
  role       = aws_iam_role.deploy.name
  policy_arn = each.value
}

output "role_arn" {
  value = aws_iam_role.deploy.arn
}
