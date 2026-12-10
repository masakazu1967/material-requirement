# ステージングの値。秘密は置かない（置いてよいのは、識別子や名前だけ）。
# TODO: 下の外部に依存する値は、外部の手配（X1 人事の情報、X2 AWS、X3 通知）のあとに、実際の値に置き換える。
#       置き換えるまで、この環境は適用できない（検証は terraform validate まで）。

github_repository         = "OWNER/REPO"
github_deploy_policy_arns = ["arn:aws:iam::aws:policy/AdministratorAccess"] # TODO: 運用の準備のときに、必要な範囲へ絞る
production_account_id     = "000000000000"
alb_certificate_arn       = "arn:aws:acm:ap-northeast-1:000000000000:certificate/00000000-0000-0000-0000-000000000000"
alb_origin_domain         = "origin.staging.example.invalid"
alarm_emails              = []
opensearch_image          = "000000000000.dkr.ecr.ap-northeast-1.amazonaws.com/opensearch:2.19.1" # TODO: 取り込んだイメージ（脆弱性の検査済み）に置き換える

app_environment = {
  AUTH_ISSUER           = "https://login.microsoftonline.com/TENANT_ID/v2.0"
  AUTH_AUDIENCE         = "api://CLIENT_ID"
  AUTH_JWK_SET_URI      = "https://login.microsoftonline.com/TENANT_ID/discovery/v2.0/keys"
  HR_BASE_URL           = "https://hr.example.invalid"
  WORKFLOW_ID           = "00000000-0000-0000-0000-000000000001"
  WORKFLOW_NAME         = "標準"
  WORKFLOW_APPROVER_IDS = "APPROVER_EMPLOYEE_ID"
  ADMIN_EMPLOYEE_IDS    = ""
}
