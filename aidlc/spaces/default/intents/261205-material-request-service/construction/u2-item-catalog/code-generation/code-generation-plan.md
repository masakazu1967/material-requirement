# コード生成の計画: u2 物品の管理と検索

## Summary

- Builds: 物品の登録・更新・使用停止、部分一致の検索（データベースと自前の OpenSearch の2方式、切り替えと遮断つき）、検索への非同期の反映と全件の作り直し、画面6（物品の管理）と画面8（物品の選択）、検索のサービスのインフラの定義
- Touches: `backend/`（`app/materialrequest/item/` を新設。u1 の `ItemPort` の実装と `items` の表を置き換える）、`frontend/src/items/` と `frontend/e2e/`、`infra/terraform/modules/search/`、`.github/workflows/`。u1 の既存のコードは、物品の窓口の差し替えと、画面2への組み込みの呼び出しの形に必要な最小の変更だけにする
- Tests: 約 85 件。振る舞いの例（Cucumber）、JUnit、Testcontainers（PostgreSQL と OpenSearch）、画面（Vitest と Playwright）。行カバレッジ 80% は、全体の試験で Build and Test が確かめる
- Adds: 0 件（データの要素はすべて、NFR 設計と機能の設計が求めるもの）

## 進め方（試験の契約）

- 方法は BDD（チームの決まり）。観測できる機能の薄い一切れ（スライス）ごとに、振る舞いの例を先に書き、各層を通して実装し、例が通るまで進め、通ってから整える。層ごとの Red/Green にはしない。
- 試験の量は Standard（部品ごとに 5〜8 件、主要な境界の結合試験）。範囲の床は、行カバレッジ 80%（Build and Test が全体で確かめる）と、マージ前の CI での実行。
- 試験の実行の命令は、手順 2 で確かめ、`unit-test-instructions.md` に記録する（u1 の道具を使うため、新しい試験の土台の構築はない。OpenSearch のコンテナの試験の土台だけを足す）。

## 機能のスライスとストーリーの対応

| スライス | 内容 | ストーリー（受け入れ基準） |
|----------|------|----------------------------|
| S1 | 物品の登録（名前・種類・単位、同名の確認）、更新（版番号）、使用停止、入力の選択肢 | US5.1（AC5.1.1〜AC5.1.3）、US5.2（AC5.2.1、AC5.2.2） |
| S2 | 検索（データベースの方式）：部分一致、畳み、種類と状態の絞り込み、並び、20件の区切り、cursor、ItemPort の差し替え | US1.2（AC1.2.1） |
| S3 | 検索のサービス（OpenSearch）：索引、非同期の反映、遮断と切り替え、全件の作り直し、2方式の一致 | US1.2（AC1.2.1）、US5.1（AC5.1.1）、US5.2（AC5.2.2）。NFR2、NFR3 |
| S4 | 画面6（物品の管理）と画面8（物品の選択）。日本語と英語、キーボード、文字での状態、スマートフォン | US6.2（AC6.2.1〜AC6.2.4）、US1.2（AC1.2.1）、US5.1 |
| S5 | インフラの定義（OpenSearch のモジュール）、監視、CI の追加 | NFR2.8、NFR3.2、NFR5.3、NFR6.2、NFR8 |

AC1.2.2〜AC1.2.4 は、U4 が持つ（機能の設計のとおり）。

## 実装の手順

- [x] **Step 1: プロジェクトの構成と、設定の骨組み。**
  `backend/src/main/kotlin/app/materialrequest/item/`（`web`、`service`、`persistence`、`search`、`reindex` の下位パッケージ）を作る。設定の項目を `AppProperties` に足す：単位の一覧（BR10.4）、検索のサービスの接続先・資格・証明書・時間切れ・遮断の値（NFR2.6）、頻度の制限（NFR5.8）、cursor の署名の鍵。秘密の値は、環境の値から読み、コードに書かない。単位の一覧が空のときは、起動を失敗させる。 [BR10.4、NFR6.2]
- [ ] **Step 2: 試験の土台の確認と、実行の命令の記録。**
  u1 の JUnit、Cucumber、Testcontainers、JaCoCo、ktlint、detekt、Vitest、Playwright が、`app.materialrequest.item.*` と `frontend/src/items` を対象に、空の試験で通ることを確かめる。OpenSearch のコンテナ（固定の版、TLS と基本認証つき）を、Testcontainers で起動する試験の支えを足す（`item/support/`）。`unit-test-instructions.md` の命令を、この手順で確かめる。カバレッジの閾値は弱めない。 [NFR8.1、NFR8.2、NFR8.5]
- [x] **Step 3: 振る舞いの例を先に書く（Gherkin と画面の E2E のシナリオ）。**
  `backend/src/test/resources/features/item/` に、S1〜S3 の例（受け入れ基準ごとに 1 つ以上。日本語の Given/When/Then）：登録、空の名前の拒否、同名の確認と「それでも登録」、更新と版番号の衝突、使用停止と候補からの除外、更新しても提出済みの明細が変わらない、部分一致（1文字、全角と半角、大文字と小文字、かな）、種類の絞り込み、並びと区切り、切り替え（検索のサービスの停止）、反映の遅れのあとに検索へ出る。`frontend/e2e/items.spec.ts` に、画面6と画面8の主要な流れ（候補なしから登録して画面2へ戻る、キーボードだけ、スマートフォンの幅、英語）。実装前は、すべて失敗または未実装であることを記録する。 [AC1.2.1、AC5.1.1〜AC5.2.2、AC6.2.1〜AC6.2.4]
- [x] **Step 4: データベースの移行（Flyway、`backend/src/main/resources/db/migration/`）。**
  表と列を、次のとおり名前で作る（u1 の `items` を拡張し、使い捨ての固定の物品は、置き換える）。
  - `items`（V4 で拡張）：item_no（物品番号。連番。BR10.10、BR10.5）、name_key と category_key（畳んだ形。BR10.9、BR10.3、BR10.5）、status（active/inactive。BR10.8）、version（BR10.7）、created_at、created_by、updated_by（更新した人。BR10.7）。既存の name、category、unit、updated_at は残す。name は 200 文字、category は 50 文字の制約を足す（BR10.2、BR10.3）。V2 の固定の物品は、畳んだ形と物品番号を計算して残す（u1 の試験とデモが使う）。
  - 索引：name_key の部分一致（pg_trgm の GIN。NFR 設計 SC3）、category_key と status、並び（name_key を `COLLATE "C"`、item_no）の複合の索引、（name_key、category_key）の同名の確認用。拡張 `pg_trgm` を有効にする。
  - `item_index_pending`（V5）：seq（通し番号）、item_id、version、operation、status（pending、failed）、attempts、next_attempt_at、created_at（NFR3.4、NFR3.6、NFR 設計 RL3）。
  - データベースの役割：アプリの役割に、`items` の読み書きと、`item_index_pending` の読み書きの権限を、送信係の役割（反映）に、`item_index_pending` の読み書きを、足す（V6。SD11 の分離を保つ）。
- [ ] **Step 5: S1 の実装（データ、リポジトリ、業務、API）。例が通る順に、層を通して。**
  - 5a 畳む関数（`item/service/Fold.kt`）：全角と半角、大文字と小文字、ひらがなとカタカナを畳む（NFKC、小文字化、かな変換）。サーバーに1つだけ置く（BR10.9、NFR 設計 PD2）。
  - 5b 物品のリポジトリと業務（`ItemRepository`、`ItemService`）：登録（物品番号の採番、nameKey と categoryKey、種類の綴りの再利用、同名の確認。重なった物品の返却）、更新（If-Match、404、412、状態の省略は今の状態を保つ）、取得（`GET /items/{itemId}`）、入力の選択肢（種類の一覧と単位。60秒の使い回し）。登録と更新は、物品と `item_index_pending` を、同じ取引で保存する。同名の確認の同時実行の保証は、ここで決める（物品の名前と種類の組に対する勧告ロック、または一意の制約。機能の設計からの持ち越し）。 [BR10.1〜BR10.8、BR10.11、BR10.12]
  - 5c API（`ItemController`）：`POST /items`（confirmDuplicate、409）、`PUT /items/{itemId}`（If-Match、ETag）、`GET /items/{itemId}`、`GET /items/options`。資格の検査、人事の情報の確認（登録と更新だけ。使い回しは u1 の窓口）、入力の検査、誤りの返し方（problem+json、日本語と英語）。契約の追加を `openapi.yaml` に反映し、契約の検査を通す。 [BR10.1、BR10.2〜BR10.4、契約 C1]
- [ ] **Step 6: S2 の実装（データベースの検索と ItemPort の差し替え）。**
  - 6a データベースの検索（`DbItemSearch`）：畳んだ語のすべてを含む（AND、最大5語、記号はエスケープ）、categoryKey と status の絞り込み、並び（name_key の `COLLATE "C"`、item_no）、20件の区切り、totalPages、cursor（署名つき。問い合わせに結びつける）。 [BR10.9、BR10.10、NFR 設計 PD4、SD3]
  - 6b 検索の入口（`ItemSearchService`）：入力の検査（q は100文字、page は1以上）、畳み、検索の窓口（`ItemSearchPort`）への委譲。この段階の実装は、データベースだけ。 [NFR 設計 PD1]
  - 6c `GET /items`：status の指定（使用中、使用停止、すべて）、cursor、頻度の制限（429、Retry-After）。 [BR10.8、NFR5.8]
  - 6d `ItemPort` の差し替え（`item/adapter/ItemPortAdapter.kt`）：searchItems は使用中だけを返す。getItemNames は状態を含め、データベースの今の値で返す（使用停止も含む）。u1 の `DbItemAdapter` は、この実装に置き換えて削除する（u1 の窓口の形とテスト用の代わりは、状態の項目を足すだけで保つ）。 [BR10.13]
- [ ] **Step 7: S3 の実装（検索のサービス、反映、切り替え、作り直し）。**
  - 7a 索引と検索（`OpenSearchItemSearch`）：索引の形（itemId、itemNo、name、nameKey の n-gram の項目と keyword の項目、category、categoryKey、unit、status、version。許可した項目だけ）、1〜3文字は n-gram、4文字以上は重なる三つ組の絞り込みと確認、並び、cursor（search_after）、番号で飛ぶ道（500ページまで from/size、それより深いと軽い呼び出しの連鎖。連鎖の全体の時間切れは2秒。遮断の失敗に数えない）、接続は TLS と基本認証。 [NFR 設計 PD3、PD4、SD2、SD3、SD5]
  - 7b 反映の処理（`item/reindex/ItemIndexer`）：u1 の送信係とは別の実行の枠（固定の大きさ）で、1秒ごとに `item_index_pending` を、行のロック（スキップして読む）で読み、版番号つきのバルクで書く。版の衝突は成功として扱う。通常の失敗は 2秒から5分の間隔で最大10回、超えたら failed。書き込みの遮断が開いている間は、試行を数えず、状態を pending のままにして一時停止し、閉じたら通し番号の順に再開する。書き込みの時間切れは5秒。 [NFR3.4〜NFR3.6、NFR 設計 RL3、SC4]
  - 7c 遮断と切り替え（`SearchBreaker`、`ResilientItemSearch`）：時間切れ1秒、5秒の窓で失敗が5割超かつ10回以上のとき、30秒の遮断、半開で3回の試し。遮断中と失敗時は、データベースの検索へ切り替える。2方式の並びと区切りは同じ。 [NFR2.6、NFR3.3、RL2]
  - 7d 全件の作り直し（`ItemReindexer`）：新しい索引を作り、主キーの順に1000件ずつ書き、開始時点の反映待ちの通し番号を記録し、書き終えたあとにその位置からの反映を新しい索引へ適用し、別名を切り替える。運用の操作として呼べる形（管理用の内部の入口。公開しない）にする。 [NFR2.10、NFR3.7、SC5]
  - 7e 数値とログ（`ItemMetrics`）：`item_request_duration`、`item_search_backend_duration`、`item_search_fallback_total`、`item_search_breaker_state`、`item_index_lag_seconds`、`item_index_pending_count`、`item_index_retry_total`、`item_rate_limited_total` を、u1 の数値の出口に足す。検索の文字を、ログに残さない。検索のサービスの健康の確認の定期の処理と、物品の件数の差の日次の確認（`item_index_count_mismatch`）。 [NFR2.12、NFR2.13、NFR3.10〜NFR3.12、NFR6.1、OB1〜OB5]
- [ ] **Step 8: S1〜S3 の例が通るまで進める。** Step 3 の振る舞いの例を、通るまで実行する。失敗したら、実装を直す（試験の期待を弱めない）。
- [x] **Step 9: S4 の実装（画面6と画面8）。**
  `frontend/src/items/` に、物品の管理の画面（検索、種類と状態の絞り込み、一覧、登録と更新の欄、同名の確認の表示、「それでも登録」、版番号の衝突の案内）、物品の選択の部品（検索、候補、「見つかりません」と登録への案内、画面2の入力の保管と復元、登録した物品を移った元の行へ入れる）、文言（日本語と英語）、`data-testid`、キーボードの操作とフォーカス、文字での状態と誤り、スマートフォンの幅（カードの一覧）、読み込み中・候補なし・失敗の別の表示、待ち時間 0.3 秒と古い呼び出しの取り消し。`api.ts` に、物品の呼び出しを足す。`App.tsx` に画面6の経路（`/items`）とメニューを足す。画面2への組み込みは、u1 が定めた呼び出しの形（物品の選択）に沿って、画面8の部品を、U4 が画面2へ置けるよう公開する。 [BR10.14〜BR10.19、AC6.2.1〜AC6.2.4]
- [ ] **Step 10: 画面の例を通す。** Vitest と Playwright（テスト用の代わり）を、通るまで実行する。
- [ ] **Step 11: 整える（リファクタリング）。** 例が通っている間に、重複を整える。2方式の検索の共通の試験の例の一覧（畳み、部分一致、1〜2文字、記号、並び）で、畳む関数、OpenSearch、データベースの結果の一致を確かめる試験を、通す。 [NFR2.14、NFR8.5]
- [ ] **Step 12: インフラの定義（Terraform。`infra/terraform/modules/search/`）。**
  自前の OpenSearch のモジュール：3つ目の AZ の非公開のサブネット、安全のグループ（サーバーのタスクから 9200、ノード同士 9200 と 9300）、AZ ごとの EC2 の起動のテンプレートとオートスケーリンググループ（最小1、最大1、ディスクはインスタンスと一緒に消える）、ECS のクラスターの EC2 のキャパシティプロバイダ、AZ ごとの ECS のサービス（希望数1、最小の健全率0%、最大100%）、Cloud Map の名前（os-a、os-b、os-c）、KMS の鍵（EBS 用）、Secrets Manager の資格と証明書の置き場、CloudWatch のアラームと数値（monitoring-design.md の表）。ステージングは1ノード、本番は3ノード（`envs/*/main.tf` と tfvars に足す）。適用はしない。 [infrastructure-specification.md、monitoring-design.md、NFR2.8、NFR3.2、NFR5.3、NFR6.2]
- [x] **Step 13: CI の追加（`.github/workflows/`）。**
  `pr-checks.yml` に、OpenSearch のコンテナを使う試験（Testcontainers）と、Terraform の検査（検索のモジュール）を足す。夜間の定期の実行として、10万件の性能の試験（検索、5000ページ目、切り替え先、全件の作り直し）の道を足す（既定では、変更の対象のときだけ必須）。OpenSearch のイメージの脆弱性の検査を足す。閾値は弱めない。 [cicd-pipeline.md、NFR8.1〜NFR8.5]
- [ ] **Step 14: 文書と追跡。**
  運用の手順（ノードの喪失、クラスターの喪失、ディスクの満杯、ヒープ、証明書の入れ替え、更新、全件の作り直し）を、`docs/operations/item-search.md` に置く。`code-summary.md`、`traceability.json`、`source-manifest.json` を書く。

## 設計からの持ち越しと確認の項目

- 同名の確認の同時実行の保証（物品の名前と種類の組）は、Step 5b で決める。
- 500ページより深い直接の移動を NFR2.1 の分布から外す案（2秒までの別の目標）は、人の確認が要る。確認があるまで、2秒を上限の目安とし、その応答時間を、性能の試験に記録する。
- 10万件の性能（検索 95%が1秒以内、切り替え先 95%が1.5秒以内、全件の作り直し 15分以内）は、実測で確かめる。満たさないときは、閾値を弱めず、索引や問い合わせを調整し、結果を報告する。
- 費用の概算（月2万円前後）は、AWS の料金の計算機で確かめる（この段階の外）。
- 契約の追加（cursor、nextCursor、prevCursor、`GET /items/{itemId}`）は、項目の追加だけである。`openapi.yaml` に反映する。

## Sources

- 機能の設計（rules.md、functional-spec.md、entities.md）、非機能要件、非機能設計、インフラ設計、契約、Unit の定義、要件
- チームの決まり（BDD、行カバレッジ 80%、書式と静的解析、GitHub Actions、AWS）

## Assumptions & Open Questions

- Unit の画面の経路（`/items`）とメニューの置き方は、案である。画面2への組み込みは、U4 が置く。 [unit-of-work: U4]
- OpenSearch のクライアントの選び方（公式の Java クライアント）は、実装の最初に、版との整合を確かめる。 [assumption]
- 10万件の性能の試験の実行の環境は、CI の大きなランナー、またはステージングの一時の環境である。本番と形が違う（1ノード）ため、結果は目安である。 [infrastructure-design: cicd-pipeline]
- ノードの喪失と復旧の訓練は、3ノードの環境でないとできず、この段階では、実行しない（本番の稼働の前の手順）。 [infrastructure-design: cicd-pipeline]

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
