# コード生成の要約: u1 動く薄い一式

## 作ったもの

- サーバー（`backend/`、Kotlin 2.1、Spring Boot 3.5、Java 21、Gradle Kotlin DSL）: ログイン（EntraID の JWT）、人事の情報の窓口（使い回し、再試行、遮断、全体の期限）、申請の提出、自分の申請の一覧と内容、承認待ちの一覧と承認、冪等キー、楽観的な版の検査、出来事の保存と送信係（SNS の FIFO）、内側の窓口 C2、problem+json の誤り、JSON のログと個人情報の伏せ、Micrometer の数値、生存と準備の確認、`migrate` プロファイル。
- 画面（`frontend/`、React 19、TypeScript、Vite）: 画面 1〜4、日本語と英語、状況は文字で表示、キーボードだけの操作、狭い幅は 1 列、EntraID は MSAL（`VITE_AUTH_MODE=test` で試験用の資格）。
- コンテナ（`backend/Dockerfile`、`.dockerignore`）、CI/CD（`.github/workflows/`）、インフラ（`infra/terraform/`）。
- 契約: `backend/src/main/resources/openapi/openapi.yaml`（実際の応答との一致を試験で検査）。

## 動かし方（実行した命令）

```
# サーバー（この環境には Java が無いので、.tools/dgradle.sh が Gradle を JDK 21 のコンテナで実行する。Java があるなら ./gradlew を直接使える）
./gradlew -p backend ktlintCheck detekt
./gradlew -p backend test jacocoTestReport jacocoTestCoverageVerification
# 画面
npm --prefix frontend ci && npm --prefix frontend run lint && npm --prefix frontend run typecheck
npm --prefix frontend run test:coverage
npx --prefix frontend playwright install chromium && npm --prefix frontend run e2e
# コンテナ
docker build -f backend/Dockerfile -t material-request:local .
# インフラ（検証だけ。apply と plan は AWS に対して実行していない）
terraform fmt -check -recursive
terraform -chdir=infra/terraform/envs/<staging|production> init -backend=false && terraform ... validate
```

## 試験の結果

| 対象 | 結果 |
|------|------|
| サーバー（Cucumber 78 件の例（66 のシナリオ定義と、アウトラインの例）と JUnit 52 件。Testcontainers の PostgreSQL 16） | 130 件実行、成功 130、失敗 0、スキップ 0 |
| サーバーの行カバレッジ（JaCoCo） | 92.9%（1219 行のうち 1132 行）。基準 80% は、`jacocoTestCoverageVerification` で通った（基準は弱めていない） |
| ktlint、detekt | 通過（違反 0） |
| 画面の部品の試験（Vitest） | 39 件、成功 39。行カバレッジ 97.25%（基準 80%、`vite.config.ts` の thresholds） |
| 画面の流れ（Playwright、Chromium） | 5 件、成功 5（API は `e2e/fakeApi.ts` で置き換え） |
| ESLint、Prettier、`tsc --noEmit`、`vite build` | 通過 |
| `docker build` | 成功（イメージ 578 MB）。`migrate` プロファイルで 3 件の移行を適用して終了コード 0。サーバー起動後、liveness 200、readiness 200、認証なしの `/v1/me` は 401、`/actuator/metrics` は 401 |
| `terraform fmt -check -recursive`、staging と production の `init -backend=false` と `validate` | 成功（Terraform 1.10.5、AWS プロバイダー 5.x） |

総件数は計画の見積もり（約 90 件）と異なり、実際は 169 件（サーバー 130、画面の部品 39）と、画面の流れ 5 件である。

## 実行しなかったもの

- GitHub Actions の 3 つの流れ（`pr-checks.yml`、`main.yml`、`_deploy.yml`）: 書いただけ。YAML として読めることだけを確認した。AWS の環境がなく、GitHub 上でも実行していない。
- Terraform の `plan` と `apply`: AWS へは接続しない決まりのため、実行していない。リソースの属性の誤り（権限、既定値、名前の重複）は、`validate` では見つからない。
- 実 EntraID、実の人事の情報、実 SNS への接続: 実環境が無い。試験は、窓口の背後の代わり（`ControllableHrClient`、`InMemoryFifoQueue`、`TestJwt`）で行った。
- MSAL による実際のログイン: 画面の試験は試験用の資格で行った。
- 性能の試験（NFR2.2 の 2 秒）: U1 では行っていない（Build and Test の範囲）。

## 計画からのずれ（Deviations）

1. 版: Spring Boot 3.5.16、Kotlin 2.1.21、Gradle 8.14.3、画面は React 19 / Vite 6 / Vitest 3 / ESLint 9 を固定した（最新の主版ではない）。
2. 一覧の頁送りは、カーソルではなく、頁の番号（offset）にした。
3. 人事の情報の窓口は、2 つの操作に絞った。人事の情報の API の形は、仮定（外部の手配 X1 で確認）。
4. RL5 の署名鍵の保持の細かい扱いは、実装していない（JWT の検証と時間切れ 3 秒だけ）。
5. OpenAPI の経路は `/v1/...` で書いた（CloudFront が `/api` を外して渡す）。誤りの種類は `urn:material-request:problem:<名前>`。
6. detekt の規則を緩めた箇所: `MagicNumber` 無効、`MaxLineLength` 160（試験は対象外）、`CyclomaticComplexMethod` 20、`TooManyFunctions`（オブジェクト 12）、`UseCheckOrError`（試験は対象外）。ktlint は、日本語の長い文を許すため、折り返しなどの一部の規則を `.editorconfig` で外した。カバレッジの基準は緩めていない。
7. detekt 1.23.8 は Kotlin 2.0.21 で作られているため、`detekt` の設定だけ Kotlin を 2.0.21 に合わせた（`backend/build.gradle.kts`）。
8. Node 26.14 で実行した（計画は Node 20 を想定。`engines` は `>=20`）。Node 25 以降の `localStorage` の実験的な全体の値が jsdom と衝突するため、`src/test-setup.ts` に、使えないときだけの代わりを置いた。
9. 画面に `@types/node` を、開発の依存として足した（`playwright.config.ts` の型のため）。`npx playwright install chromium` で Chromium を取得した（利用者のキャッシュ `~/Library/Caches/ms-playwright`）。
10. Docker Hub の取得が資格の補助で失敗したため、基礎のイメージは `public.ecr.aws` の複製を使った。空の Docker 設定を `.tools/docker-config` に置いた。`Dockerfile` も同じ複製を既定にし、引数で差し替えられる。
11. Terraform の追加の判断: 画面の S3 は SSE-S3（公開の成果物のため）、ALB のログも SSE-S3（ALB の制約）。サービスと移行のタスクの定義は、イメージの版をパイプラインが差し替える前提で、`ignore_changes` にした。移行の資格には、RDS が管理する管理者の秘密を使う。
12. 追加の要素（計画に記載の 3 件だけ）: `outbox_delivery`、`requests.event_seq`、`idempotency_records` の `request_digest` と `response_body`。それ以外の表と列は作っていない。

## レビュー後の修正

- `FixedWorkflowSynchronizer.run()` が同じクラスの `sync()` を直接呼ぶため、`@Transactional` が効かず、承認者の削除と追加が別々に確定していた（レビューの Major）。`TransactionTemplate` で取引を明示的に開く形に直した。直したあと、サーバーの全試験、`jacocoTestCoverageVerification`、ktlint、detekt が通ることを再確認した（BUILD SUCCESSFUL）。この欠陥を直接捉える試験は、まだ追加していない。
- レビューの Minor は、この手順では直していない：If-Match の 400 が 403/404 より先に返る順序、`RELAY_DB_*` が空のときの `mr_app` への退避、409 の氏名の取得の遅れ、detekt の緩和 3 件（`TooGenericExceptionCaught`、`ReturnCount`/`ThrowsCount`、`LongParameterList`）の開示漏れ、traceability.json の NFR5.6 と BR9.1 の対象の精度。後の手順または次の Bolt で扱う。

## 品質の基準に対する不足（Gaps）

- **データベースのログインの役割が未作成**: 移行 V3 は `mr_app` と `mr_relay` の NOLOGIN の集団の役割と権限を作るが、パスワードを持つログインの役割（と、Secrets Manager の `app` と `relay` の秘密の値）を作る手順は、自動化していない。運用の初回の手順が要る（初回のデプロイの前に必要）。
- **「準備の確認の失敗」のアラームと「バックアップ 26 時間成功なし」のアラーム、SLO の日次の集計、AWS Chatbot の連携**は、monitoring-design にあるが、Terraform には含めていない（アプリが準備の確認の数値を出していない。EventBridge の集計の処理と、チャットの種類が未決）。RDS のバックアップの失敗は、イベント通知で代用した。
- **人事の情報の失敗の数のアラーム**は、`hr.circuit.state` の遮断のアラームだけにした。Micrometer の CloudWatch の出力での名前と次元は、実際に出してから確認する必要がある（アラームの数値の名前は仮定）。
- **GitHub のデプロイ役割の権限**は、`AdministratorAccess` の仮置き（TODO）。運用の準備で絞る必要がある。
- **Terraform の外部の値**（アカウント ID、証明書、ドメイン、EntraID の識別子、リポジトリ名 `OWNER/REPO`、状態のバケット名）は、`.tfvars` と `backend.hcl` に TODO の仮の値で置いた。手配 X1、X2、X3 のあとに置き換える。
- **Construction Verification Command**: 未決。`_deploy.yml` の動作の確認は、生存、準備、401 の確認までで、認証つきの確認は TODO（理由つき）。
- **脆弱性の検査**は Trivy（依存、秘密、設定、イメージ）を選んだが、実行していない。
- **`.gitignore` は変えていない**ため、`.tools/`、`backend/build`、`backend/.gradle`、`backend/.kotlin`、`frontend/node_modules`、`frontend/dist`、`frontend/coverage`、`frontend/test-results`、`frontend/playwright-report` は、追跡の対象外になっていない。コミットの前に、人が `.gitignore` に足すか確認すること（`infra/terraform/.gitignore` は、新しく作った）。
- 計画の試験の件数（約 90）と実際（169 + 5）が異なる。

## 導入したものの報告

- 全体にインストールしたソフトウェアは無い（Gradle と Terraform はコンテナで実行）。
- `npm install` で `frontend/node_modules` を作った。Playwright の Chromium を取得した。Docker のイメージ（gradle、postgres、terraform、temurin、ビルドした `material-request:local`）を取得または作成した。
