# 単位（Unit）の分け方: 質問

ドメイン設計で決めた6つの部品（WebUI、MaterialRequest、ApprovalWorkflow、ItemCatalog、Notification、AuditLog）を、作る・出す単位（Unit）にまとめます。ここでは「何に依存するか」の形だけを決め、作る順番は、次の配達の計画のステージで決めます。

## Q1. [設計] デプロイのまとめ方

6つの部品を、どうデプロイしますか？（想定: 約100人、1日に数十件の申請）

A. 画面（WebUI）と、サーバー側（4つの部品をまとめて1つ）の2つにする（部品ごとの境界はコードの中で守る。運用が軽い）
B. 部品ごとに別々のサービスにする（独立して出せるが、運用と部品間の通信が増える）
C. すべてを1つにまとめる（画面もサーバーも1つ。最も軽いが、画面だけの変更でもすべてを出し直す）
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q2. [設計] Unit の細かさ

作業の単位を、どのくらいの大きさにしますか？

A. 粗い（4つ前後。最初の動く薄い一式、申請と承認の中心、管理、通知と記録）
B. 細かい（部品ごとに1つで、6つ前後。依存の形が分かりやすいが、数が増える）
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: B

## Q3. [設計] 最初の動く薄い一式（ウォーキングスケルトン）の範囲

チームの進め方で、最初の Unit は、端から端まで動く最小の薄い一式にします。どこまでを最初に動かしますか？

A. ログインして、申請を1件提出し、承認者が承認し、状況が「承認済み」になるまで（主な流れの全体）
B. ログインして、自分の申請の一覧を見るまで（画面から保存までの最小の流れ）
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q4. [進め方] 並行して作るか

依存のない Unit を、同時に作ることを許しますか？

A. 許す（依存のない Unit は、同時に作れる前提で依存関係を描く）
B. 許さない（1つずつ順に作る前提で、依存関係を描く）
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

Unit に分ける前に、お答えいただいた内容を確認します。

- デプロイ: 画面（WebUI）と、サーバー側（MaterialRequest、ApprovalWorkflow、ItemCatalog、AuditLog、Notification の処理）の2つにする。部品の境界はコードの中で守る。 [Q1]
- Unit の細かさ: 細かく、6つ前後にする。 [Q2]
- 最初の動く薄い一式: ログイン、申請を1件提出、承認者が承認、状況が「承認済み」になるまでの主な流れの全体を、最初の Unit にする。 [Q3]
- 並行: 依存のない Unit は、同時に作れる前提で依存関係を描く。 [Q4]
- 私が置く前提（案）: 6つの Unit は、次のとおりにする。 [assumption]
  - u1-skeleton: 主な流れの全体を薄く動かす（最小の承認ワークフロー、最小の物品、アウトボックスを含む）。
  - u2-item-catalog: 物品の管理と検索、物品の選択の画面。
  - u3-approval-workflow: 承認ワークフローの管理の画面と、承認者の条件の検査。
  - u4-material-request: 申請と承認の全機能（再提出、取り下げ、連続操作、同時操作、成功指標）と、その画面。
  - u5-notification: メールとチャットの通知。
  - u6-audit-log: 操作の記録。
- 私が置く前提（案）: 画面は、デプロイでは1つだが、画面ごとに、その機能を持つ Unit が作る（画面6と8は u2、画面7は u3、画面1〜5と9は u4、最小の画面は u1）。 [assumption]
- 私が置く前提（案）: u2〜u6 は、u1 の完成の後に、互いに依存せず同時に作れる。u1 に、各 Unit が使う窓口（呼び出しの形と出来事の形）を最小で置く。 [assumption]

- Looks correct
- Request changes

[Answer]: Looks correct
