## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-07
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C1 の approve / reject / withdraw / resubmit と「エラーの扱い」表の 409 と 412 | 操作はすべて If-Match が必須なので、承認者が申請を開いたあとに別の承認者が差し戻した場合や、申請者が取り下げた場合（AC2.6.1、AC2.6.2、AC1.7.5）、版番号が必ずずれて 412 になる。409（理由と「次の申請へ」を出す。US2.6）に届くのは版番号が合っている場合だけで、その場合は状態の遷移違反のときに限られる。そのため、同時操作の拒否で AC2.6.3 の「拒否の理由を承認者に表示する」を満たせるのか、契約から判断できない。412 は「読み直してもう一度」としか表示しない。 | 同時に操作された場合に 409 と 412 のどちらを返すかの優先順位を、契約に書く。たとえば、サーバーは先に現在の状態を見て、状態がすでに終わっていれば 412 ではなく 409（誰が、どの状態にしたか）を返し、状態が同じで中身だけがずれた場合に 412 を返す。あわせて、409 の Problem に「誰が、どの状態にしたか」「次の申請」を入れる項目を決める。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C1 のスペック（paths と components） | 画面とサーバーの契約は、画面側と U4・U2・U3 が並行して作る境目なのに、中身が足りない。(a) `/requests/{requestId}/resubmit` に requestBody がなく、直した明細とワークフローの選び直し（AC1.6.1、AC1.6.2）を渡せない。(b) `GET /requests`、`/requests/{id}`、`/approvals`、`/workflows`、`/me`、`/items` の 200 に応答のスキーマがなく、`POST /items`、`PUT /items/{id}`、`/admin/workflows` にも requestBody がない。(c) 版番号（ETag）を画面がどこで受け取るかが書かれていない。201 と 200 の操作の応答にしか触れておらず、If-Match に入れる値を返す `GET /requests/{id}` と `GET /approvals` には ETag の記載がない。(d) `/requests/{id}` と withdraw の 404、withdraw と resubmit の 400、403 が抜けている。 | resubmit の requestBody（SubmitRequest と同じ形でよい）を追加する。画面から読む応答（申請の一覧と詳細、承認待ちの一覧、ワークフローの一覧、`/me`、物品の検索）の最小のスキーマを置く。承認者ごとの状況、差し戻しの理由、受け付け停止の印と理由、1行目の物品名と物品数など、画面 1〜5 と 7、8 が使う項目を含める。ETag を返す応答を明記し、404 など抜けている応答を足す。項目の細かい名前は機能の設計のステージに任せてもよいが、画面がどの項目を読むかは契約として固める。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C5「社員マスタ・組織情報（人事）」の行、C4 の test-doubles | 人事の情報（所属部門、役割、承認者の条件、氏名、連絡先）の読み出しは、U3、U4、U5、U2 の結合の点（unit-of-work-dependency の結合の点）なのに、呼び出しの形も、U1 が置くテスト用の代わりも、契約にない。C4 の test-doubles にも人事の情報はなく、unit-of-work の U1 の責任にも書かれていない。これでは、承認者の条件検査（U3）と所属部門のワークフロー絞り込み（U4）は、他 Unit を待たずにテストを通せない。また C5 の「読めないときは、操作を中止し 503 を返す」は同期の画面操作にしか当てはまらず、非同期に動く U5 の通知（氏名と宛先の取得）でどう振る舞うかが決まっていない（Q4 の確認は画面の操作が対象）。 | 人事の情報を読む呼び出しの形（所属部門と上位部門、役割、氏名と連絡先を識別子から取得）を、C4 と同じ shared-schema の形で定め、U1 が形と代わり（読めない場合の代わりを含む）を置くと決める。U5 は、読めないときは中止ではなく、失敗を記録して再送する、と C5 に書く。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C3 の「順序」の項目 | 「順序が入れ替わっても、occurredAt で並べ直せる」とあるが、最後の承認者の承認では approved と fullyApproved を同じ取引で出す（unit-of-work の U1）。同じ時刻になりうるため、occurredAt では順序が決まらない。 | 申請ごとの連番（sequence）を出来事の項目に足すか、同じ時刻のときは approved を先にする決まりを書く。項目を足すなら、U1 が最初に決める今のうちが最小のコストで済む。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C4 の WorkflowPort のエラー、「エラーの扱い」表 | `workflow-stopped`、`workflow-not-found`、`item-not-found` を C1 のどの HTTP とエラーの種類に対応させるかが、表にない。受け付け停止のワークフローへの提出（US5.4）の画面での扱いが決まらない。 | エラーの表に、これらの対応（たとえば 409 か 400 と type）を追加する。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C1 の `POST /requests`、withdraw | 提出の二重押し（AC1.5.2）で、同じ Idempotency-Key の処理が進行中のときの応答（処理中の表示）が決まっていない。取り下げには Idempotency-Key がなく、再送すると 412 になり、「繰り返しても結果が変わらない」と書いた持ち主の決まりと合わない。 | 進行中の同じキーへの応答（たとえば 409 の type を決める）を書く。取り下げの再送について、冪等にするか、対象外と明記する。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C1（成功指標 US6.4、通知の再送 AC4.4.2） | U4 が集計する成功指標を、どの画面と経路で出すかが C1 にない。通知の「再送できる」（AC4.4.2）も、U5 の内部の操作なのか、人が使う経路なのかが書かれていない。 | 該当する経路を足すか、画面のない内部の機能であること、または経路が機能の設計のステージで決まることを、未決の点の表に記録する。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C1 の resubmit、withdraw、reject、approve の応答 | resubmit と withdraw の 200 に ETag の記載がなく、404 と 400 の応答もない。request-in-progress の Retry-After ヘッダーも応答に宣言されていない。 | 機能の設計のステージで、操作の 200 すべてに ETag、404、Retry-After を揃える。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/contract-design/contract-summary.md > C1 POST /admin/notifications/{notificationId}/resend | 失敗した通知の一覧を読む経路がない。管理者は再送する通知の ID を画面で知る手段が契約にない。 | 一覧の経路を足すか、機能の設計のステージで決めると未決の点に記録する。 | New |

> R-01 Reviewer note: 「エラーの優先」で 401/403、400、409、412 の順を定めた。状態が許さないときは版番号に関係なく 409 を返す。Problem の conflict 項目に changedByName、currentStatus、nextRequestId を追加した。AC2.6.3 を満たせる。

> R-02 Reviewer note: resubmit に SubmitRequest の requestBody を追加した。RequestPage、RequestDetail、ApprovalPage、WorkflowSummary、WorkflowInput、ItemPage、ItemInput の各スキーマを置いた。ETag は GET /requests/{id}、POST 201、approve の応答に明記し、一覧は etag 項目で返す。主な 404、400、403 を足した。

> R-03 Reviewer note: C4 に HrDirectoryPort（4 操作とエラー）と、読めない状態を返す代わりを追加した。unit-of-work.md の U1 責任にも HrDirectoryPort の代わりを追加したことを確認した（54 行目）。C5 では、同期の画面は 503、U5 の非同期は再試行と記録、と分けて書いた。

> R-04 Reviewer note: RequestEvent に sequence を追加した。approved と fullyApproved の順は sequence が決める。採番の方法は未決の点に記録した。

> R-05 Reviewer note: エラー表に workflow-not-found（404）、workflow-stopped（409）、item 不在（400 validation）、upstream-unavailable（503）を対応づけた。

> R-06 Reviewer note: request-in-progress（409）を定めた。withdraw に Idempotency-Key を足した。

> R-07 Reviewer note: GET /admin/metrics/approval-lead-time と POST /admin/notifications/{id}/resend を追加した。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（このステージの検証ツールの指定なし） | 該当なし | 参照の整合は、unit-of-work.md の U1 責任との突き合わせで手作業で確認した。 |

### Summary

前回の R-01 から R-07 はすべて解決している。新しい Critical と Major はなく、残るのは機能の設計で埋められる Minor 2件だけである。
