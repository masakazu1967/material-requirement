## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-06
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component MaterialRequest depends_on (AuditLog style: async, Notification style: event); component AuditLog behaviour | 監査記録への受け渡しが「async」で、AuditLog の behaviour は「操作が成功したことと記録が対応する」と書いている。しかし、状態の保存と記録の受け渡しを同じ単位で確定する仕組み（同じトランザクションで出来事を保存してあとから送る、など）がどこにもない。要求の FR10 と NFR4 は、承認・差し戻し・取り下げの操作を漏れなく記録することを求める。通知の「event」も同じで、保存だけ成功して出来事が失われると、通知と記録が欠ける。 | 状態の変更と出来事・監査記録の保存を、同じ確定の単位で行う方式（出来事の先行保存など）を components.md に決めて書く。AuditLog への受け渡しは、記録が失われないことを behaviour に明記する。技術の選定は後のステージでよい。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component MaterialRequest > entity ApprovalDecision, Request | 差し戻しのあとの再提出では、承認をすべてやり直し、ワークフローも選び直せる（FR3.5）。しかし ApprovalDecision に提出の回（何回目の提出か）がなく、Request.submittedAt も1つだけである。再提出の前の承認者ごとの結果と、新しい回の結果を区別できない。承認者が「承認待ち」の初期状態をどう表すか（result と decidedAt が空か）も定まっていない。US3.3（差し戻した人と理由の表示）と、US6.4（差し戻しを挟んでも最初の提出から数える）が、実装でぶれる。 | ApprovalDecision に提出の回（または同等の世代の識別）と、未決定の状態を足す。Request に最初の提出の日時と承認済みになった日時を持たせるか、どこで持つかを書く。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component Notification (depends_on, external_dependencies) | 通知の宛先はメールアドレスとチャットの識別子で、文面には申請者の氏名・承認者の氏名などが入る（NFR6）。しかし Notification は depends_on も、社員マスタ・組織情報への外部依存も持たない。NotificationRecord にも recipientId しかない。宛先の解決を誰が行い、出来事に何を載せて渡すのかが決まっていない。実装者は推測しないと作れない。 | 出来事の中身（宛先の解決を MaterialRequest 側で行うのか、Notification が社員マスタを読むのか）を決め、後者なら Notification に外部依存を足す。文面に使える項目（NFR6）を超えないことも書く。 | New |
| R-04 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component WebUI external_dependencies (EntraID) と MaterialRequest, ApprovalWorkflow, ItemCatalog | EntraID は WebUI の外部依存にしか置かれていない。NFR5 と AC6.3.2 は「ログインしていない人は、どの機能も拒否」「権限の確認はサーバー側でも行う」と求める。サーバー側の部品のどれが、ログインの確認（トークンの検証）と利用者の識別を持つのかが宣言されていない。ItemCatalog には「要求者（工場側）と管理者だけが登録・更新できる」権限の確認の責務もない（ApprovalWorkflow と MaterialRequest にはある）。 | サーバー側のログインの確認の持ち主（各部品の共通の責務として書くか、部品を追加する）を決め、EntraID を該当部品の外部依存に足す。ItemCatalog に操作する人の権限の確認を責務として足す。 | New |
| R-05 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/traceability.json > coverage US6.4 | US6.4（成功指標の平均所要時間）が AuditEntry に割り当てられているが、AuditLog の responsibilities には集計がなく、AuditEntry.detail に提出と承認済みの日時が必ず入る保証もない。指標を求める部品もデータも、持ち主が決まっていない（ほかに、再提出のときに最初の提出の日時が残るかも未定。上の ApprovalDecision の指摘を参照）。 | 指標を求める持ち主（MaterialRequest の問い合わせか、AuditLog の集計か）と、必要な属性を決めて components.md に書き、traceability.json を合わせる。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > component ApprovalWorkflow behaviour、Assumptions & Open Questions | 「提出済みの申請は、承認者が条件を満たさなくなってもそのまま進む」と決めたように書いているが、要件 FR11.2 では未決事項である。また、acceptingStatus を誰がいつ「受け付け停止」に変えるか（社員マスタの変更の検知か、提出時の検査か）が書かれていない。 | 未決事項のままであることを Assumptions に明記するか、決めて ADR に残す。受け付けの状態は提出時に条件を検査して判定する、などの方式を書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/decisions.md > ADR-001〜ADR-005 | チームのフェーズの規則は、ADR に2案以上の比較と、セキュリティ・コンプライアンスへの影響を求める。ADR-001〜004 は退けた案が1つだけで、ADR-005 は3つの判断をまとめている（退けた案は物品とワークフロー、記録の2つ）。ADR-003 と ADR-005 には監査・個人情報（NFR6）への影響の記述もない。 | 各 ADR に比較した案を2つ以上書き、監査や個人情報の影響を一言足す。ADR-005 は判断ごとに分けるか、判断ごとに案を書く。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > entity Request | FR3.7 の同時操作の整合のために、競合を検出する属性（版番号など）が Request にない。behaviour の文に頼ることになる。申請者と承認者の氏名は社員マスタから都度読むため、人事の情報が止まると詳細の表示も影響を受ける（ADR-002 の影響の範囲が提出と登録だけと書かれている）。 | 競合の検出に使う属性、または方式を書く。人事の情報が使えないときの影響に、表示も含めて ADR-002 に書く。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 手作業の構造確認（stage に検証ツールの指定なし） | 名前は一意。depends_on と dependents は対称。循環なし。各実体の持ち主は1つで、他部品の実体は references に owned_by つきで宣言されている。インフラ（DB、キュー、外部API）は external_dependencies のみ。traceability.json は US の34件すべてを OK で対応づけ、stories.md の34件と一致。Q1〜Q4 の回答（Request と Approval の統合、従業員データは読み取りのみ、Notification の分離、単一の WebUI）と一致 | 形式の問題はなし。指摘は内容の抜け（出来事の確定、承認の回、宛先の解決、ログインの確認、指標の持ち主）に集中している |

### Summary

構造は整っていて、Q1〜Q4 とも一致し、ストーリーはすべて部品に対応づけられている。ただし、監査と通知の出来事を失わない方式、再提出の回の持ち方、通知の宛先の解決、サーバー側のログインの確認、成功指標の持ち主が未決で、実装者が推測するしかないため、Major が4件あり NOT-READY とする。
