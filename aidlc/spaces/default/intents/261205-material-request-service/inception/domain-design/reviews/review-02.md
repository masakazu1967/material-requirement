## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-06
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component MaterialRequest depends_on (AuditLog style: async, Notification style: event); component AuditLog behaviour | 監査記録への受け渡しが「async」で、AuditLog の behaviour は「操作が成功したことと記録が対応する」と書いている。しかし、状態の保存と記録の受け渡しを同じ単位で確定する仕組み（同じトランザクションで出来事を保存してあとから送る、など）がどこにもない。要求の FR10 と NFR4 は、承認・差し戻し・取り下げの操作を漏れなく記録することを求める。通知の「event」も同じで、保存だけ成功して出来事が失われると、通知と記録が欠ける。 | 状態の変更と出来事・監査記録の保存を、同じ確定の単位で行う方式（出来事の先行保存など）を components.md に決めて書く。AuditLog への受け渡しは、記録が失われないことを behaviour に明記する。技術の選定は後のステージでよい。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component MaterialRequest > entity ApprovalDecision, Request | 差し戻しのあとの再提出では、承認をすべてやり直し、ワークフローも選び直せる（FR3.5）。しかし ApprovalDecision に提出の回（何回目の提出か）がなく、Request.submittedAt も1つだけである。再提出の前の承認者ごとの結果と、新しい回の結果を区別できない。承認者が「承認待ち」の初期状態をどう表すか（result と decidedAt が空か）も定まっていない。US3.3（差し戻した人と理由の表示）と、US6.4（差し戻しを挟んでも最初の提出から数える）が、実装でぶれる。 | ApprovalDecision に提出の回（または同等の世代の識別）と、未決定の状態を足す。Request に最初の提出の日時と承認済みになった日時を持たせるか、どこで持つかを書く。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component Notification (depends_on, external_dependencies) | 通知の宛先はメールアドレスとチャットの識別子で、文面には申請者の氏名・承認者の氏名などが入る（NFR6）。しかし Notification は depends_on も、社員マスタ・組織情報への外部依存も持たない。NotificationRecord にも recipientId しかない。宛先の解決を誰が行い、出来事に何を載せて渡すのかが決まっていない。実装者は推測しないと作れない。 | 出来事の中身（宛先の解決を MaterialRequest 側で行うのか、Notification が社員マスタを読むのか）を決め、後者なら Notification に外部依存を足す。文面に使える項目（NFR6）を超えないことも書く。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component WebUI external_dependencies (EntraID) と MaterialRequest, ApprovalWorkflow, ItemCatalog | EntraID は WebUI の外部依存にしか置かれていない。NFR5 と AC6.3.2 は「ログインしていない人は、どの機能も拒否」「権限の確認はサーバー側でも行う」と求める。サーバー側の部品のどれが、ログインの確認（トークンの検証）と利用者の識別を持つのかが宣言されていない。ItemCatalog には「要求者（工場側）と管理者だけが登録・更新できる」権限の確認の責務もない（ApprovalWorkflow と MaterialRequest にはある）。 | サーバー側のログインの確認の持ち主（各部品の共通の責務として書くか、部品を追加する）を決め、EntraID を該当部品の外部依存に足す。ItemCatalog に操作する人の権限の確認を責務として足す。 | Resolved (reviewer) |
| R-05 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/traceability.json > coverage US6.4 | US6.4（成功指標の平均所要時間）が AuditEntry に割り当てられているが、AuditLog の responsibilities には集計がなく、AuditEntry.detail に提出と承認済みの日時が必ず入る保証もない。指標を求める部品もデータも、持ち主が決まっていない（ほかに、再提出のときに最初の提出の日時が残るかも未定。上の ApprovalDecision の指摘を参照）。 | 指標を求める持ち主（MaterialRequest の問い合わせか、AuditLog の集計か）と、必要な属性を決めて components.md に書き、traceability.json を合わせる。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component ApprovalWorkflow behaviour、Assumptions & Open Questions | 「提出済みの申請は、承認者が条件を満たさなくなってもそのまま進む」と決めたように書いているが、要件 FR11.2 では未決事項である。また、acceptingStatus を誰がいつ「受け付け停止」に変えるか（社員マスタの変更の検知か、提出時の検査か）が書かれていない。 | 未決事項のままであることを Assumptions に明記するか、決めて ADR に残す。受け付けの状態は提出時に条件を検査して判定する、などの方式を書く。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/decisions.md > ADR-001〜ADR-005 | チームのフェーズの規則は、ADR に2案以上の比較と、セキュリティ・コンプライアンスへの影響を求める。ADR-001〜004 は退けた案が1つだけで、ADR-005 は3つの判断をまとめている（退けた案は物品とワークフロー、記録の2つ）。ADR-003 と ADR-005 には監査・個人情報（NFR6）への影響の記述もない。 | 各 ADR に比較した案を2つ以上書き、監査や個人情報の影響を一言足す。ADR-005 は判断ごとに分けるか、判断ごとに案を書く。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > entity Request | FR3.7 の同時操作の整合のために、競合を検出する属性（版番号など）が Request にない。behaviour の文に頼ることになる。申請者と承認者の氏名は社員マスタから都度読むため、人事の情報が止まると詳細の表示も影響を受ける（ADR-002 の影響の範囲が提出と登録だけと書かれている）。 | 競合の検出に使う属性、または方式を書く。人事の情報が使えないときの影響に、表示も含めて ADR-002 に書く。 | Resolved (reviewer) |
| R-09 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > entity NotificationRecord, entity AuditEntry (behaviour of Notification and AuditLog) | Notification と AuditLog は「出来事の識別子で重複を捨てる」と書いている。しかし NotificationRecord の属性（notificationId, recipientId, channel, kind, requestId, status, attempts, lastError）にも AuditEntry の属性（entryId, actorId, action, requestId, occurredAt, detail）にも、出来事の識別子（eventId）がない。重複の判定に使うキーがどこにも持たれておらず、1つの出来事が宛先とチャネルごとに複数の通知になることもあり、どの単位で重複を捨てるかが定まらない。少なくとも1回の受け渡し（ADR-006）が成り立つかは、この判定に懸かっている。 | NotificationRecord と AuditEntry に eventId を属性として足す。重複の単位を書く（AuditEntry は eventId、NotificationRecord は eventId、recipientId、channel の組など）。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component AuditLog external_dependencies, component MaterialRequest external_dependencies, 部品の図 | 送信待ちの出来事を渡す仕組み（アウトボックスからの送り出し）は、キューとして Notification の外部依存にだけ宣言されている。AuditLog への受け渡しの経路は、どの部品の外部依存にもない。図と depends_on は、MaterialRequest から AuditLog と Notification への直接の呼び出し（async、event）に見える。同じ出来事を同じ順序で渡す必要（承認待ちの通知のあとの取り下げの通知など）も書かれていない。 | 送り出しの仕組みの持ち主（MaterialRequest の責務）と、AuditLog への経路を、外部依存または behaviour に書く。申請ごとの出来事の順序を保つかどうかを決める。技術の選定は後のステージでよい。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component MaterialRequest behaviour | 要求者自身が承認者に登録されている場合は承認者から除く、とあるが、FR1.3 の「除いた結果、承認者が1人もいなくなる場合は、提出できない」が書かれていない。承認の決定が0件の申請が、全員の承認の判定で承認済みになる抜け道になりうる。 | 除いた結果が0人のときは、提出を拒否して理由を返す、を behaviour と検査の責務に足す。 | New |

> R-01 Reviewer note: MaterialRequest が状態の変更と OutboxEvent を同じ取引で保存し、AuditLog と Notification へ少なくとも1回渡す方式が components.md と ADR-006 に書かれた。退けた案が3つある。受け渡しの持ち主は MaterialRequest の責務に入っている。重複破棄のキーの不足は、下の新しい指摘に分けた。

> R-02 Reviewer note: Request に version、submissionRound、firstSubmittedAt、latestSubmittedAt、approvedAt が入った。ApprovalDecision は提出の回ごとに「未決」から作られ、前の回の結果は残る（ADR-007）。

> R-03 Reviewer note: Notification が受け取り後に社員マスタ・組織情報を読む形に決まった。external_dependencies に社員マスタが足され、出来事は識別子だけを運ぶ（ADR-003）。

> R-04 Reviewer note: EntraID の資格の検証が MaterialRequest、ApprovalWorkflow、ItemCatalog の入り口の責務になり、external_dependencies にも宣言された。ItemCatalog に権限の確認（登録・更新は要求者と管理者）が足された。

> R-05 Reviewer note: US6.4 の持ち主は MaterialRequest（Request の firstSubmittedAt と approvedAt から集計）になり、traceability.json も MaterialRequest, Request に合っている。

> R-06 Reviewer note: acceptingStatus は ApprovalWorkflow が、定義・更新と定期の点検のときに更新する。FR11.2 の提出済みの申請の扱いは、未決事項として Assumptions と ADR に明記された。

> R-07 Reviewer note: ADR-001〜007 のすべてに、退けた案が2つ以上あり、セキュリティ面の記述がある。ADR-005 の記述も判断ごとに案が書かれている。

> R-08 Reviewer note: Request に版番号による楽観的な排他が入った。ADR-002 の影響の範囲に、画面の氏名の表示が含まれた。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 手作業の構造確認（stage に検証ツールの指定なし） | 部品名は一意。depends_on と dependents は6部品すべてで対称。循環なし（WebUI から MaterialRequest、ApprovalWorkflow、ItemCatalog、Notification、AuditLog の一方向）。9つの実体の持ち主はそれぞれ1つ。他部品の実体への参照（Workflow、Item、Request）は owned_by つきで宣言されている。DB、キュー、外部APIは external_dependencies のみ | 形式の問題はなし |
| traceability.json と stories.md の突き合わせ（python で集合比較） | stories.md の US は34件、upstream_ids は34件、coverage は34件で、差分なし。すべて OK で、target の部品と実体は実在する | 対応づけは完全 |

### Summary

前回の R-01〜R-08 は、いずれも components.md、decisions.md、traceability.json で解消された。構造も整っている。残る Major は、重複を捨てるキー（eventId）が NotificationRecord と AuditEntry にない点の1件だけで、Major が2件以下のため READY とする。この属性は、次のステージへ進む前に足すのが望ましい。
