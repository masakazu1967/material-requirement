# コード生成の計画: u1 動く薄い一式

## Summary

- Builds: ログインから、申請の提出、承認、承認済みまでを端から端まで動かす、最小の薄い一式（サーバー、画面、出来事の送信係、CI の流れ、インフラの定義）
- Touches: `backend/`（Kotlin と Spring Boot）、`frontend/`（React と TypeScript）、`infra/terraform/`、`.github/workflows/`。既存のファイルは変えない
- Tests: 約 90 件。サーバー（Cucumber の振る舞いの例と JUnit、Testcontainers の PostgreSQL）、画面（Vitest と Playwright）。行カバレッジ 80% は、全体の試験で Build and Test が確かめる
- Adds: 3 件の要素（outbox_delivery の表、requests.event_seq の列、idempotency_records の request_digest と response_body の列）。要件は直接求めておらず、NFR の設計が求めるため。Assumptions を参照

## 進め方（試験の契約）

- 方法は BDD。「利用者の視点の振る舞いの例を先に書き、その後で実装する」（チームの決まり）。層ごとの試験ではなく、観測できる機能の薄い一切れ（スライス）ごとに、例を先に書き、各層を通して実装し、例が通るまで進め、通ってから整える。
- 試験の量は Standard（部品ごとに 5〜8 件、主要な境界の結合試験）。範囲の床は、行カバレッジ 80%（Build and Test が全体で確かめる）と、マージ前の CI での実行。
- 試験の実行の命令は、手順 2 で整え、`unit-test-instructions.md` に記録する。

## 機能のスライスとストーリーの対応

| スライス | 内容 | ストーリー（受け入れ基準） |
|----------|------|----------------------------|
| S1 | ログインと自分の情報（/me）、人事の情報の窓口 | US6.3（AC6.3.1〜AC6.3.3）、US6.2（AC6.2.1〜AC6.2.4 の画面の枠） |
| S2 | 申請の作成と提出（明細、数量、物品、ワークフロー、承認者、冪等キー） | US1.1（AC1.1.1、AC1.1.2）、US1.2（AC1.2.1〜AC1.2.4）、US1.3（AC1.3.2〜AC1.3.5） |
| S3 | 自分の申請の一覧と、申請の内容 | US3.1（AC3.1.1、AC3.1.2）、US2.2（AC2.2.1） |
| S4 | 承認待ちの一覧と承認 | US2.1（AC2.1.1、AC2.1.2）、US2.3（AC2.3.1〜AC2.3.3） |
| S5 | 出来事の保存と送信係、申請の中身を読む窓口（C2） | 受け入れ基準なし。契約 C2、C3、BR8.1、BR8.2、BR9.1 と NFR3.6、NFR4.1 |
| S6 | 画面（画面 1〜4 の最小の版）、日本語と英語、キーボード、スマートフォン | US6.2（AC6.2.1〜AC6.2.4）、画面側の US1.x、US2.x、US3.1 |

AC1.3.1（部門ごとのワークフローの絞り込み）は U3、AC2.2.2 は U4 が持つ（機能の設計のとおり）。

## 実装の手順

- [x] **Step 1: プロジェクトの構成と、本番の設定の骨組み。**
  `backend/`（Gradle の Kotlin DSL、Spring Boot）、`frontend/`（Vite、React、TypeScript）、`infra/terraform/`、`.github/workflows/` を作る。設定の項目：固定のワークフロー 1 つとその承認者、管理者の従業員の識別子の一覧、人事の情報の接続先、EntraID の発行者と宛先、SNS のトピック、データベースの接続。秘密の値は、環境の値から読み、コードに書かない。固定のワークフローが無い、承認者が 6 人以上のときは、起動を失敗させる（BR2.2、BR2.3、BR6.5）。 [NFR5.5]
- [x] **Step 2: 試験の道具の準備と、実行の命令の記録。**
  JUnit 5、Cucumber（JUnit Platform）、Testcontainers（PostgreSQL）、JaCoCo、ktlint、detekt（サーバー）。Vitest、Playwright、ESLint、Prettier（画面）。Gradle のラッパーと npm の依存を整え、`unit-test-instructions.md` の命令が、空の試験で通ることを確かめる。カバレッジの床 80% の設定は、閾値を弱めずに入れる。 [NFR8.2、NFR8.3]
- [x] **Step 3: 振る舞いの例を先に書く（Gherkin と画面の E2E のシナリオ）。**
  `backend/src/test/resources/features/` に、S1〜S5 の例（AC ごとに 1 つ以上、日本語の Given/When/Then）。`frontend/e2e/` に、画面 1〜4 の主要な流れ（申請の入力から承認まで、キーボードだけ、スマートフォンの幅、英語）の Playwright のシナリオ。実装前は、すべて失敗または未実装であることを記録する。 [AC1.1.1〜AC6.3.3]
- [x] **Step 4: データベースの移行（Flyway、`backend/src/main/resources/db/migration/`）。**
  表と列を、次のとおり名前で作る。
  - `requests`：request_id（BR1.x、FR1.1）、applicant_id（FR1.1）、construction_number（BR1.1）、desired_delivery_date（BR1.2）、status（BR3.3、状態の遷移）、version（BR4.4）、submission_round（BR3.1）、first_submitted_at、latest_submitted_at、approved_at（NFR1.1）、workflow_id、workflow_name（BR2.1）、**event_seq（出来事の連番の採番。SC4、BR8.1、契約 C3 の未決事項）**
  - `request_lines`：line_id、request_id、line_no（BR1.3）、item_id、item_name、unit_name（BR1.5、BR1.6）、quantity（NUMERIC(7,2)、BR1.4）
  - `approval_decisions`：decision_id、request_id、submission_round、approver_id、result、reason、decided_at（BR2.3、BR4.2、NFR5.9。（request_id、submission_round、approver_id）は一意）
  - `outbox_event`：event_id、request_id、sequence、kind、submission_round、actor_id、recipient_ids、occurred_at（BR8.1、BR8.2。（request_id、sequence）は一意）。アプリの役割には、追加と読み取りの権限だけを与える（NFR4.1、SD11）
  - **`outbox_delivery`**：event_id（outbox_event を参照）、status、attempts、next_attempt_at、lease_until、sent_at（SC4、SD11、RL6。機能の設計の deliveryStatus を、別の表へ分ける）
  - `idempotency_records`：actor_id、idempotency_key（（actor_id、idempotency_key）は一意）、operation、request_id、outcome、response_status、**request_digest、response_body（RL7）**、created_at（BR3.2）
  - `workflows`、`workflow_approvers`、`items`：固定の 1 つと、固定の物品数件を、設定と初期データで入れる（BR2.2、BR2.3、BR1.5。U3、U2 が置き換える）
  - 索引：requests（applicant_id、first_submitted_at）、requests と approval_decisions（承認待ちの一覧のため、approver_id と result）、request_lines（request_id）、outbox_delivery（status、next_attempt_at）（PD2）
  - データベースの役割：移行の役割、アプリの役割、送信係の役割（SD11）。
- [x] **Step 5: 薄い一切れの実装（データ、リポジトリ、業務、API）。S1〜S5 を、例が通る順に、層を通して実装する。**
  - 5a 認証と /me：EntraID の JWT の検証（署名、発行者、宛先、有効期限）、時計のずれ 60 秒。人事の情報の窓口（時間切れ 3 秒、再試行 2 回、全体 10 秒、遮断、15 分のメモリの使い回し、期限切れは使わない）。テスト用の代わり（人事の情報、物品、ワークフロー、キュー）を持つ。 [BR6.1〜BR6.5、NFR2.3、NFR2.4、NFR3.5、NFR3.9、NFR5.1、NFR5.8]
  - 5b 提出：入力の検査（BR1.1〜BR1.4）、物品の確認と名前、単位の写し（BR1.6）、承認者の写し（BR2.3〜BR2.5）、申請、明細、承認の決定、出来事 submitted を 1 つの取引で保存（BR3.1、BR8.2）。冪等キー（BR3.2）。
  - 5c 一覧と内容：自分の申請（BR5.4、BR5.5）、承認待ち（BR5.1、BR5.2）、内容の権限（BR5.3、NFR5.2）。20 件ごと、カーソル、氏名は人事の情報から並行に取得（PD1）。
  - 5d 承認：権限、状態、版番号の判定（BR4.1、BR4.4）、承認の決定、全員の承認で承認済み（BR4.2、BR4.3）、出来事 approved と fullyApproved（BR4.5）、冪等キー。
  - 5e 申請の中身を読む窓口（C2、BR9.1）：サーバーの内側からだけ。
  - 5f API：problem+json の誤り、OpenAPI の定義、実際の応答との一致を確かめる契約の試験、安全の見出し、入力の検査、識別子は UUID（NFR5.6、NFR5.7）。
- [x] **Step 6: 出来事の送信係と SNS への送信。**
  申請の行の event_seq を取引の中で増やす採番（SC4）。送信係は、別の接続の溜まり（2 本）で、取り出し（貸し出し 60 秒）、送信（取引の外、SNS の FIFO、順序のグループは申請の識別子、重複排除は eventId）、記録の 3 つの短い取引を、1 秒ごとに行う。失敗は、回数と次の送信の時刻を更新し、同じ申請の後続を止める。テスト用には、記憶の中のキューで、順序と重複を確かめる。 [NFR2.8、NFR3.6、SC4、SC5、RL6]
- [x] **Step 7: 画面（`frontend/`）。**
  画面 1〜4（申請の入力、自分の申請の一覧、承認待ちの一覧、申請の内容と承認）の最小の版。物品の選択、数量（小数 2 桁）、明細 100 行の上限、ワークフローの選択。日本語と英語の切り替え、状況は文字でも示す、キーボードだけの操作、スマートフォンの縦 1 列。操作できる要素に data-testid を付ける。資格は Authorization ヘッダーで送り、操作ごとの冪等キーと X-Request-Id を作る。 [BR7.1〜BR7.4、NFR7.1〜NFR7.3、NFR2.10]
- [x] **Step 8: 振る舞いの例を、通るまで実行する。**
  サーバー、画面の部品、E2E（テスト用の代わりで）の順に、手順 3 の例を通す。失敗は、実装を直し、例を弱めない。外が使えなくても、試験が通ること（NFR8.4）。
- [x] **Step 9: 例が通ったまま、整える（リファクタリング）。**
  重複の排除、命名、層の境界の確認。ktlint、detekt、ESLint、Prettier を通す。
- [x] **Step 10: 監視と実行の設定。**
  JSON のログ、correlationId、個人情報と秘密を伏せる出力の検査（NFR6.3）、Micrometer の数値（NFR2.12、NFR3.11）、生存の確認と準備の確認（NFR3.12）、コンテナのイメージの Dockerfile。ログと数値の名前は、監視の設計のとおり。
- [x] **Step 11: CI/CD の流れ（`.github/workflows/`）。**
  変更の提案ごとの検査（書式、静的解析、試験、カバレッジ 80%、安全の検査）、main へのマージでのビルド、ステージングへのデプロイ、本番の承認と本番へのデプロイの流れを、`cicd-pipeline.md` のとおり書く。AWS の環境が無いので、デプロイの流れは書くだけで、実行しない。
- [x] **Step 12: インフラの定義（`infra/terraform/`、Terraform）。**
  ネットワーク、データ（RDS、役割）、実行（ECS、ALB）、配信（S3、CloudFront）、メッセージ（SNS、SQS、DLQ）、監視（アラーム、画面）、秘密、KMS、IAM の各モジュールを、インフラの仕様のとおり書く。`terraform fmt -check` と `terraform validate` までを行い、適用（apply）はしない。Terraform に行カバレッジの道具はない。 [NFR3.1〜NFR3.4]
- [x] **Step 13: 文書と追跡。**
  OpenAPI の定義、`code-summary.md`（作ったもの、動かし方、試験の結果、実行しなかった試験と理由）、`traceability.json`、`source-manifest.json`。既存のファイル（README など）は、変えない。

## 試験の件数の見積もり

| 部品 | 種類 | 件数 |
|------|------|------|
| 振る舞いの例（S1〜S5、AC ごと） | Cucumber（結合を含む） | 約 30 |
| 提出、承認、一覧の業務の層 | JUnit | 約 20 |
| 人事の情報の窓口（使い回し、再試行、遮断）、認証の検証 | JUnit | 約 10 |
| 出来事の送信係（順序、重複、貸し出し、失敗） | JUnit と Testcontainers | 約 8 |
| 契約の検査（OpenAPI と実際の応答） | JUnit | 約 5 |
| 画面の部品 | Vitest | 約 12 |
| 画面の流れ | Playwright | 約 5 |

## Assumptions

- `outbox_delivery` の表（event_id、status、attempts、next_attempt_at、lease_until、sent_at）：機能の設計の OutboxEvent の deliveryStatus を別の表に分ける。追加のみの出来事の表を、データベースの権限で守るため（Step 4。NFR4.1、SD11、SC4）。
- `requests.event_seq` の列：出来事の連番（sequence）を、申請ごとに欠けも重複もなく採るため（Step 4。契約 C3 の未決事項、SC4、BR8.1）。
- `idempotency_records.request_digest` と `response_body` の列：同じキーで内容が違う拒否と、同じ結果の再送のため（Step 4。RL7、BR3.2）。
- パッケージ名は `app.materialrequest`、サーバーは Java 21、画面は Node.js 20 を想定する。使うライブラリのバージョンは、コードの生成のときに、現行の安定版を調べて決める。 [tech-stack-decisions]
- 手元の環境に、Java、Node.js、Docker（Testcontainers 用）があるかは、手順 2 で確かめる。無いものがあれば、その試験は実行できないものとして、`code-summary.md` に記録する。
- AWS の環境は、まだ手配されていない。手順 11 と 12 は、書いて検査するまでで、デプロイと適用は行わない。この 2 つを、この Bolt から外したい場合は、承認のときに知らせてほしい。
- 動作の確認の命令（Construction Verification Command）は、最初のチェックポイントで、人の承認を得て決める。この計画では決めない。

## Testing Contract

```json
{
  "version": 1,
  "methodology": "bdd",
  "source": "team",
  "ordering": "振る舞いの例を先に書き、その後で実装する。 [Q3]",
  "scope": "feature",
  "test_strategy": "standard",
  "project_type": "greenfield",
  "applicable_notes": [
    {
      "layer": "org",
      "text": "We treat tests as a first-class deliverable in every Bolt. The specific\nmethodology (TDD, BDD, ATDD, or classic test-after) is affirmed at\npractices-discovery and recorded in `team.md` under this heading with explicit\n`Methodology` and `Ordering` fields; Code Generation resolves those fields\nindependently from coverage, tooling, and scope notes.\n\nWhen no posture has been affirmed, our default per scope is:\n- **Methodology**: test-after\n- **Ordering**: implement each applicable testable layer, then write and run\n  that layer's tests.\n- `mvp`, `enterprise`, `feature`, `infra` add an 80% line-coverage\n  floor and CI execution before merge.\n- `bugfix`, `security-patch` add a targeted regression for the specific\n  bug/vulnerability and require the existing suite to remain green.\n- `express` uses the Minimal strategy: requirement-driven unit tests (one per\n  requirement, with a happy-path floor per component); existing tests remain\n  green.\n- `poc`, `refactor`, `workshop`, `classic` add no extra new-test floor and require the\n  existing suite to remain green.\n\nThe active `Test Strategy` still applies in every scope and determines test\nvolume/types. Scope floors are additive; they never reduce or replace the\nselected strategy.\n\nBuild and Test verifies defined coverage floors and affirmed quality targets;\nthey may not be weakened to make a step pass.\n\nAffirm a stricter posture in `team.md` if the team commits to one."
    },
    {
      "layer": "team",
      "text": "- **Methodology**: bdd\n- **Ordering**: 振る舞いの例を先に書き、その後で実装する。 [Q3]\n- **Methodology evidence**: 利用者の視点の振る舞いの例を先に書いてから実装する、というインタビューでの回答 Q3（C）によるチームの確認結果です。 [Q3]org.md の既定（test-after）からは変更しています。\n- カバレッジ: 行カバレッジ 80% 以上をマージの条件とし、CI で実行します [Q4]。\n- ビルドとテストの工程では、定めたカバレッジ下限や品質目標を、通すために弱めない。"
    }
  ],
  "obligations": {
    "strategy": "standard",
    "strategy_volume": [
      "Five to eight tests per component.",
      "Unit tests plus integration tests for key boundaries.",
      "Add E2E, performance, or security tests when requirements demand them."
    ],
    "scope_floor": [
      "Meet an 80% line-coverage floor.",
      "Run the selected tests in CI before merge."
    ],
    "combination_rule": "Apply every selected-strategy obligation and every scope-floor obligation; neither replaces the other, and a targeted scope regression may add the narrowest necessary test type beyond the strategy default."
  },
  "plan_profile": {
    "methodology": "bdd",
    "runner_step": "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
    "runner_ready_before_first_test": true,
    "testable_layers": [
      "Data model / database behavior",
      "Repository / data access",
      "Business logic",
      "API / endpoint",
      "Frontend behavior"
    ],
    "steps": [
      "Project structure and production configuration skeleton.",
      "Bootstrap the minimal test runner/configuration and record the exact unit-scoped command.",
      "Behavior scenarios - define executable examples for the observable feature slice before implementation.",
      "Feature slice - implement the required data, repository, business, API, and frontend layers.",
      "Behavior scenarios - run the scenarios until they pass.",
      "Feature slice - refactor while the scenarios stay green.",
      "Environment/build configuration.",
      "Documentation and traceability."
    ]
  },
  "input_sha256": "sha256:d618d2ca6db5d31728aa6b6839c8cd67ca13c4c96d09ed058228be06c718bc23",
  "contract_sha256": "sha256:1f0990e8338fd874f46807a0ec01fc776dd698a52a1cc6e6fe4aa8eb5e1f664d"
}
```
