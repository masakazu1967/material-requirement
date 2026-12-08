#!/bin/sh
# Terraform が手元に無い環境で、Docker のコンテナの中で実行する補助（検証用。AWS へは接続しない）。
# 使い方（リポジトリのルートから）: .tools/dterraform.sh fmt -check -recursive
#                                   .tools/dterraform.sh -chdir=envs/staging validate
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export DOCKER_HOST="unix://$HOME/.rd/docker.sock"
exec docker --config "$ROOT/.tools/docker-config" run --rm \
  --user "$(id -u):$(id -g)" \
  -e HOME=/work/.tools/home \
  -v "$ROOT/infra/terraform":/work/infra/terraform \
  -v "$ROOT/.tools/home":/work/.tools/home \
  -w /work/infra/terraform \
  public.ecr.aws/hashicorp/terraform:1.10.5 "$@"
