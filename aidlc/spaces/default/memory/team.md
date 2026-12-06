# Team-Level Rules

> This team's affirmed practices and corrections. Loaded after `org.md` as
> strict-additive guidance.
> Populated by the practices-discovery affirmation gate. Edit at the gate,
> not directly.

## Way of Working

- 作業（タスク）ごとに短期間だけブランチを分け、1 つの変更として `main` にスカッシュマージします [Q1]。
- Construction のワークツリー（Bolt ごとのブランチ）も `main` を起点とし、Bolt のスラグ名の 1 コミットとして `main` にスカッシュマージします。
- ステージング／本番の複数環境は、長期のリリースブランチを持たず、タグまたは環境別のデプロイ設定でリリースを制御します。
- **Integration branch**: main

## Walking Skeleton

- 最初の Unit を、端から端まで動く最小の薄いスライスとして作り、各部品がつながることを確認してから本機能を作ります [Q2]。
- 検証には、人が承認した Construction Verification Command を使います。

## Testing Posture

- **Methodology**: bdd
- **Ordering**: 振る舞いの例を先に書き、その後で実装する。 [Q3]
- **Methodology evidence**: 利用者の視点の振る舞いの例を先に書いてから実装する、というインタビューでの回答 Q3（C）によるチームの確認結果です。 [Q3]org.md の既定（test-after）からは変更しています。
- カバレッジ: 行カバレッジ 80% 以上をマージの条件とし、CI で実行します [Q4]。
- ビルドとテストの工程では、定めたカバレッジ下限や品質目標を、通すために弱めない。

## Guard Policy

<!-- Affirmed by the team. Mode: strict, relaxed, or off. Strict here holds for every intent, whatever one person asks in chat; relaxed or off here applies to every intent whose policy came from its scope, unless project.md or the person sets another; changing this line changes it. A section under the retired Change Control heading, written by an earlier release, is still read. -->

## Deployment

- マージ時にステージング環境へ自動デプロイし、本番へは別途の手動承認（技術リーダーとプロダクトオーナーの承認など）を得てからデプロイします [Q5]。
- 動かす基盤は AWS です（インタビュー中に Microsoft Azure から変更。ログインは EntraID SSO のまま）。制約 C-T2 は更新済みです [Q5]。
- CI/CD には GitHub Actions を使います [Q6]。
- 継続的デプロイ（本番への全コミット自動デプロイ）は、採用しません。

## Code Style

- 開発チームは Java / Kotlin に慣れている（制約 C-T3）ため、言語の標準的な規約に従います [Q7]。
- フォーマッタと静的解析のツールを自動実行し、失敗した場合はマージできないようにします [Q7]。具体的なツール（例: ktlint / detekt / Spotless / Checkstyle）はリポジトリのルートの設定で選定します。
- 命名規則は言語の慣用（Java / Kotlin の標準）に従い、プロジェクト独自の追加ルールは設けません。
## Forbidden

<!-- Team-specific forbidden patterns -->

## Mandated

<!-- Team-specific mandates -->

## Corrections

<!-- Self-learning loop appends here. -->
