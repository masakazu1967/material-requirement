# 試験の手順: u2 物品の管理と検索

## 前提

- Java 21、Node.js 20、Docker（Testcontainers が PostgreSQL と OpenSearch を起動する。devcontainer では、Docker-in-Docker）。
- 外部（人事の情報、EntraID、SNS、SQS）は使わない。テスト用の代わりと、固定の署名鍵で通ること。秘密の値は、試験では使わない（検索のサービスの資格は、試験用の使い捨て）。

## 試験の道具

- サーバー：u1 の JUnit 5、Cucumber、Testcontainers、JaCoCo、ktlint、detekt。足すのは、OpenSearch のコンテナの試験の支え（TLS と基本認証つき。固定の版）。
- 画面：u1 の Vitest、Playwright、ESLint、Prettier。

## この Unit の試験の実行の命令（作業フォルダーは、リポジトリのルート）

| 目的 | 命令 |
|------|------|
| サーバーの試験（振る舞いの例と JUnit） | `./gradlew -p backend test --tests 'app.materialrequest.item.*'` |
| 画面の部品の試験 | `npm --prefix frontend run test -- --run src/items` |
| 画面の流れの試験（Playwright、テスト用の代わり） | `npm --prefix frontend run e2e -- e2e/items.spec.ts` |
| サーバーの書式と静的解析 | `./gradlew -p backend ktlintCheck detekt` |
| 画面の書式と静的解析 | `npm --prefix frontend run lint` |
| インフラの定義の検査 | `terraform fmt -check -recursive infra/terraform/modules/search` |

カバレッジの命令は、閾値の失敗がほかの手順を止めないよう、別に置く。

| 目的 | 命令 |
|------|------|
| サーバーのカバレッジの検査（行 80%） | `./gradlew -p backend jacocoTestCoverageVerification` |
| 画面のカバレッジの検査（行 80%） | `npm --prefix frontend run test:coverage` |

夜間の性能の試験（10万件。通常の命令には含めない）：

| 目的 | 命令 |
|------|------|
| 検索、5000ページ目、切り替え先、全件の作り直しの測定 | `./gradlew -p backend test --tests 'app.materialrequest.item.perf.*' -Pperf=true` |

## 期待するカバレッジ

- 行カバレッジ 80% 以上（サーバーと画面）が、チームの決まりである。この床は、全体の試験で Build and Test が確かめる。この Unit の範囲の試験だけでは、他の Unit のコードが加わると判定が変わりうる。閾値は、通すために弱めない。
- Terraform には、行カバレッジの道具がない。検査は、`fmt` と `validate` までとする。
- 性能の目標（NFR2.1、NFR2.6、NFR2.10、NFR2.15）は、夜間の性能の試験で測り、結果を報告する。満たさないときは、目標を下げずに、報告する。

## 試験の構成（Standard、部品ごとに 5〜8 件）

- 振る舞いの例（Cucumber）：受け入れ基準ごとに 1 つ以上。日本語の Given/When/Then。実装より先に書く（BDD）。S1（登録、更新、使用停止、同名の確認、版番号）、S2（データベースの検索）、S3（反映、切り替え）。
- 業務の層（JUnit）：畳む関数、物品の業務、検索の入口、cursor（署名、問い合わせへの結びつけ）、頻度の制限、ItemPort の実装。
- 検索のサービスの結合（Testcontainers の OpenSearch）：索引、検索（1〜3文字、4文字以上、複数語）、並びと区切り、search_after、深いページの道、反映（版の衝突、冪等、遮断中の一時停止と再開、再試行）、全件の作り直し（別名の切り替え、作り直し中の更新の取り込み）。
- 切り替えと遮断：検索のサービスの停止、遅延（1秒の時間切れ）、遮断の開閉、切り替えの前後で、並びと区切りが一致すること。
- 2方式の一致（NFR2.14、NFR8.5）：共通の例の一覧（畳み、部分一致、1〜2文字、記号、並び）を、畳む関数、OpenSearch、データベースの検索に通し、結果が一致すること。
- 契約の検査：OpenAPI の定義と実際の応答の一致、項目の追加だけを許す決まり。
- 失敗の注入：登録の取引の途中の失敗で、物品も反映待ちも残らない。反映の失敗で、登録は取り消されない。人事の情報が止まったとき、登録と更新は 503、検索と取得は成功する。
- 画面：画面の部品（Vitest）、キーボードだけ、スマートフォンの幅、英語（Playwright）。

## 代わりと試験データ

- 人事の情報：u1 の代わり（従業員、人事にいない人、遅延、失敗）。
- 物品：固定の数件に加え、畳みの例（全角と半角、大文字と小文字、ひらがなとカタカナ、記号）、同じ名前で同じ種類の組、同じ名前で種類違いの組、使用停止の物品。性能の試験では、10万件を生成する。
- 検索のサービス：Testcontainers の OpenSearch（試験ごとに索引を作り直す）。停止と遅延は、コンテナの停止と、プロキシの遅延で再現する。
- 資格：u1 の試験用の署名鍵で作る JWT。
- データベース：試験ごとに Testcontainers の PostgreSQL（`pg_trgm` を有効にする）。Flyway の移行を実際に当てる。
- 個人情報の試験データは、架空の識別子だけを使う。
