# 試験の手順: u1 動く薄い一式

## 前提

- Java 21、Node.js 20、Docker（Testcontainers が PostgreSQL を起動する）。
- 外部（人事の情報、EntraID、SNS、SQS、メール、チャット）は使わない。テスト用の代わりと、記憶の中のキュー、固定の署名鍵で、試験が通ること（NFR8.4）。秘密の値は、試験では使わない。

## 試験の道具の準備（手順 2）

- サーバー：`backend/` に、JUnit 5、Cucumber（JUnit Platform）、Testcontainers、JaCoCo、ktlint、detekt を設定する。
- 画面：`frontend/` に、Vitest、Playwright、ESLint、Prettier を設定する。

## この Unit の試験の実行の命令（作業フォルダーは、リポジトリのルート）

| 目的 | 命令 |
|------|------|
| サーバーの試験（振る舞いの例と JUnit） | `./gradlew -p backend test --tests 'app.materialrequest.*'` |
| 画面の部品の試験 | `npm --prefix frontend run test -- --run` |
| 画面の流れの試験（Playwright、テスト用の代わり） | `npm --prefix frontend run e2e` |
| サーバーの書式と静的解析 | `./gradlew -p backend ktlintCheck detekt` |
| 画面の書式と静的解析 | `npm --prefix frontend run lint` |
| インフラの定義の検査 | `terraform -chdir=infra/terraform fmt -check -recursive` |

カバレッジの命令は、閾値の失敗がほかの手順を止めないよう、別に置く。

| 目的 | 命令 |
|------|------|
| サーバーのカバレッジの検査（行 80%） | `./gradlew -p backend jacocoTestCoverageVerification` |
| 画面のカバレッジの検査（行 80%） | `npm --prefix frontend run test:coverage` |

## 期待するカバレッジ

- 行カバレッジ 80% 以上（サーバーと画面の両方）が、チームの決まりである。この床は、全体の試験で Build and Test が確かめる。この Unit の範囲の試験だけでは、他の Unit のコードが加わると、判定が変わりうる。閾値は、通すために弱めない。
- Terraform には、行カバレッジの道具がない。検査は、`fmt` と `validate` までとする。

## 試験の構成（Standard、部品ごとに 5〜8 件）

- 振る舞いの例（Cucumber）：受け入れ基準ごとに 1 つ以上。日本語の Given/When/Then。実装より先に書く（BDD）。
- 業務の層（JUnit）：提出、承認、一覧、内容、冪等、人事の情報の窓口、遮断、出来事の送信係。
- 契約の検査：OpenAPI の定義と実際の応答の一致、項目の追加だけを許す決まり。
- 失敗の注入：取引の途中の失敗で、状態も出来事も残らない（NFR3.8）。人事の情報が止まったとき、503 になる（NFR3.5）。送信係を止めて再開しても出来事が欠けない（NFR3.6）。
- 画面：画面の部品（Vitest）、キーボードだけ、スマートフォンの幅、英語（Playwright）。

## 代わりと試験データ

- 人事の情報：固定の従業員（申請者、承認者 2 人、管理者、人事に存在しない人）を返す代わり。遅延、失敗、時間切れを、試験から指定できる。
- 物品：固定の数件（名前、種類、単位）。同じ名前の物品を 1 組含める。
- ワークフロー：固定の 1 つ（承認者は設定で 1 人、複数人の試験は設定を変えて行う）。
- キュー：記憶の中の FIFO（順序のグループと eventId の重複排除を再現する）。
- 資格：試験用の署名鍵で作る JWT（正常、期限切れ、署名違い、宛先違い）。
- データベース：試験ごとに Testcontainers の PostgreSQL。Flyway の移行を実際に当てる。表は、試験ごとに空にする。
- 個人情報の試験データは、架空の識別子だけを使う。
