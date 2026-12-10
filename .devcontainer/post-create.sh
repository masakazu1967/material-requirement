#!/usr/bin/env bash
# devcontainer 作成後に一度だけ実行する初期設定。
set -euo pipefail

cd "$(dirname "$0")/.."

# フロントエンドの依存と、E2E 用のブラウザ（Chromium）
npm --prefix frontend ci
npx --prefix frontend playwright install --with-deps chromium

# Gradle ラッパーと依存を先に取得しておく
chmod +x gradlew
./gradlew -p backend --version >/dev/null

echo "devcontainer ready."
echo "  バックエンドのテスト : ./gradlew -p backend test jacocoTestCoverageVerification"
echo "  フロントのテスト     : npm --prefix frontend run test:coverage"
echo "  E2E                  : npm --prefix frontend run e2e"
