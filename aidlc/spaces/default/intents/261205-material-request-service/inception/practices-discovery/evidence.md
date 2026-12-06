# 根拠

## 確認した情報（リード）

- プロジェクト種別: Greenfield（既存コードなし）。git にはまだコミットがありません（no commits yet）。
- `aidlc/spaces/default/memory/org.md` の 5 セクション（Way of Working / Walking Skeleton / Testing Posture / Deployment / Code Style）を、提案された既定値として読みました。
- `aidlc/spaces/default/memory/team.md` は空のため、再実行の基準はありません。
- Ideation の `feasibility/constraint-register.md` を読みました（C-T2 は本インタビュー中の変更で更新済み）。

## 推論したこと

- C-T3（Java / Kotlin に慣れている）から、コードスタイルは Java / Kotlin の標準に沿う案とし、Q7 で確認されました。
- 開発チームが 1〜3 人であることから、トランクベース開発と `main` への統合を既定案としましたが、Q1 で確認されました。

## インタビューでの決定

- Q1 A: 作業ごとの短期ブランチを `main` にスカッシュマージ（統合ブランチは main）。 [Q1]
- Q2 A: Walking Skeleton を最初に作る（最初の Unit を端から端まで通る最小スライスにする）。 [Q2]
- Q3 C: Methodology は BDD-style、Ordering は「振る舞いの例が先、実装が後」。org.md の既定（test-after）から変更。 [Q3]
- Q4 A: 行カバレッジ 80% 以上をマージの条件とする。 [Q4]
- Q5 A: マージ時にステージングへ自動デプロイ、本番は別途の手動承認後。 [Q5]
- Q6 A: CI/CD は GitHub Actions。 [Q6]
- Q7 A: 言語標準の規約に従い、書式・静的解析を自動実行し、失敗はマージをブロック。 [Q7]
- 要約確認: Looks correct。

## 変更の記録

- 動かす基盤を Microsoft Azure から AWS に変更しました。ログインは EntraID SSO のままです。これに伴い `ideation/feasibility/constraint-register.md` の制約 C-T2 が更新されました。 [practices-discovery-questions: Q5]
- 上記変更により、drafts にあった「Azure DevOps / Azure Pipelines」を CD 候補とする記述は不要になり、Q6 で GitHub Actions に確定しました。

## Sources

- [practices-discovery-questions: Q1]〜[practices-discovery-questions: Q7]（`practices-discovery-questions.md`、人の回答）
- [memory:org.md]（既定値）
- `ideation/feasibility/constraint-register.md`（C-T2, C-T3）

## Assumptions & Open Questions

None.
