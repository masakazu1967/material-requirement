#!/bin/sh
# Java が手元に無い環境で、Gradle を Docker のコンテナ（JDK 21）の中で実行する補助。
# 使い方（リポジトリのルートから）: .tools/dgradle.sh ./gradlew -p backend test
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
export DOCKER_HOST="unix://$HOME/.rd/docker.sock"
exec docker --config "$ROOT/.tools/docker-config" run --rm \
  --user "$(id -u):$(id -g)" \
  -e HOME=/work/.tools/home \
  -e GRADLE_USER_HOME=/work/.tools/gradle-home \
  -e TESTCONTAINERS_RYUK_DISABLED=true \
  -e TESTCONTAINERS_HOST_OVERRIDE=172.17.0.1 \
  -e TEST_POSTGRES_IMAGE="${TEST_POSTGRES_IMAGE:-public.ecr.aws/docker/library/postgres:16-alpine}" \
  --group-add "$(docker --config "$ROOT/.tools/docker-config" run --rm -v /var/run/docker.sock:/s public.ecr.aws/docker/library/gradle:jdk21 stat -c %g /s)" \
  -v /var/run/docker.sock:/var/run/docker.sock \
  -v "$ROOT":/work -w /work \
  public.ecr.aws/docker/library/gradle:jdk21 "$@"
