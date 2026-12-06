# チームの進め方の確認: 質問

## Q1. [開発者] 変更の取り込み方

作ったコードを、どのように本流へ取り込みますか？（本流は `main` ブランチを想定しています）

A. 作業ごとに短い期間だけ枝を分けて、1つの変更としてまとめて `main` に取り込む（既定）
B. 枝を分けず、直接 `main` に変更を入れる
C. 長く続く複数の枝（開発用、リリース用など）を使い分ける
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q2. [開発者] 最初に薄い一通りの部分を作るか

最初に、薄い一通りの部分（ウォーキングスケルトン）を作りますか？ウォーキングスケルトンとは、画面から保存までを端から端まで通る最小の版を先に作り、本格的な機能を入れる前に、各部分がつながることを確かめるやり方です。

A. 作る（最初の1つ目を、端から端まで通る最小の版にする）
B. 作らない（機能ごとに順に作る）
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q3. [品質担当] テストの進め方

テストは、どの順序で書きますか？

A. 実装してから、そのテストを書く（既定）
B. 先にテストを書き、それが通るように実装する（テスト駆動）
C. 先に、利用者の視点の例（振る舞い）を書いてから実装する
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: C

## Q4. [品質担当] テストの目安

テストが十分かどうかを判断する目安は、どれにしますか？

A. 行の網羅率80%以上を、マージの条件にする（既定）
B. 網羅率の目安は決めず、要件ごとのテストがあることを条件にする
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q5. [リリース担当] 公開（デプロイ）の進め方

変更をどのように公開しますか？（動かす場所は Microsoft Azure を想定しています）
> 確認中に、公開先を AWS に変更すると回答があった（動かす場所を Microsoft Azure から AWS に変更。ログインは EntraID のまま）。

A. マージしたら、検証用の環境へ自動で公開し、本番へは別に承認を得てから公開する（既定）
B. マージしたら、本番まで自動で公開する
C. 公開は手作業で行う
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q6. [リリース担当] 自動化に使う仕組み

テストや公開の自動実行に、使うと決まっている仕組みはありますか？

A. GitHub Actions
B. Azure DevOps（Azure Pipelines）
C. 決まっていない
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q7. [開発者] コードの書き方の取り決め

コードの書き方（書式、静的な検査）は、どうしますか？（開発チームは Java / Kotlin に慣れています）

A. 言語の標準的な書き方に従い、書式と静的検査のツールを自動で実行し、失敗したらマージできないようにする（既定）
B. 言語の標準的な書き方に従うが、ツールによる自動の検査は行わない
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Looks correct
- Request changes

[Answer]: Looks correct
