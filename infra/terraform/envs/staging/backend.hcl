# 状態の保管（S3）。バケットは、ステージングのアカウントに、手で 1 回だけ作る（版管理と暗号化を有効にする）。
# TODO: バケット名は、AWS の環境が手配されたあと（手配 X2）に、実際の名前に置き換える。
bucket       = "mr-staging-terraform-state"
key          = "u1-skeleton/terraform.tfstate"
region       = "ap-northeast-1"
encrypt      = true
use_lockfile = true
