# 実体: u1 動く薄い一式

U1（最初の Bolt。ログインから承認までを端から端まで動かす、最小の薄い一式）が持つ、データの形を決める。技術や保存の方式には触れない。形の元は、部品の一覧にある実体であり、U1 は、その必要な部分だけを持つ。後の Unit が、同じ実体に、足りない状態や属性を足す。

## 参照元

- 実体と持ち主は、部品の一覧にある。 [components: 実体の持ち主]
- U1 の範囲は、Unit の定義にある。差し戻し、取り下げ、再提出は含まない。 [unit-of-work: U1 境界]
- 出来事の形は、契約にある。 [contract-summary: C3]
- 入力の上限、数量、単位は、質問への回答による。 [Q2][F1][F2]
- 状況の名前は、質問への回答による。 [Q5]
- 申請の項目と明細は、要件にある。 [requirements: FR1.1、FR1.2、FR1.3]

## 実体の一覧（機械が読める形）

```yaml
entities:
  - name: Request
    owner: MaterialRequest
    description: 1回の物品要求（申請）。ヘッダの項目、状態、版番号、提出の回を持つ。
    attributes:
      - { name: requestId, type: identifier, required: true, unique: true, note: 外から見て意味を持たない文字列 }
      - { name: applicantId, type: identifier, required: true, references: Employee（人事の情報、読むだけ） }
      - { name: constructionNumber, type: text, required: true, min: 1, max: 10, note: 前後の空白を除いた自由な文字列 }
      - { name: desiredDeliveryDate, type: date, required: true, note: 日付だけ。過去の日付も許す }
      - { name: status, type: enum, required: true, allowed: [pending, approved, returned, withdrawn], default: pending, note: U1 が使うのは pending と approved だけ }
      - { name: version, type: integer, required: true, min: 1, default: 1, note: 状態、または承認の決定が変わるたびに1ずつ増える。同時操作の判定に使う }
      - { name: submissionRound, type: integer, required: true, min: 1, default: 1, note: 提出のたびに1つ増える。U1 では常に1 }
      - { name: firstSubmittedAt, type: timestamp, required: true, note: 最初の提出の日時（成功指標の始まり） }
      - { name: latestSubmittedAt, type: timestamp, required: true }
      - { name: approvedAt, type: timestamp, required: false, note: 承認済みになった日時。承認済みになるまでは空 }
      - { name: workflowId, type: identifier, required: true, references: Workflow }
      - { name: workflowName, type: text, required: true, note: 提出のときの名前を写す }
    constraints:
      - status が approved のとき、approvedAt は空でない
      - status が pending のとき、approvedAt は空である
      - version は、状態または承認の決定が変わるときに限って増え、減らない
    relationships:
      - { to: RequestLine, cardinality: "1 対 1..100", direction: Request から RequestLine }
      - { to: ApprovalDecision, cardinality: "1 対 1..5 （提出の回ごと）", direction: Request から ApprovalDecision }
      - { to: OutboxEvent, cardinality: "1 対 0..n", direction: Request から OutboxEvent }
      - { to: Workflow, cardinality: "n 対 1", direction: Request から Workflow（提出のときの選択） }

  - name: RequestLine
    owner: MaterialRequest
    description: 申請の明細の1行。物品の名前と単位を、提出のときの値で写して持つ。
    attributes:
      - { name: lineId, type: identifier, required: true, unique: true }
      - { name: requestId, type: identifier, required: true, references: Request }
      - { name: lineNo, type: integer, required: true, min: 1, max: 100, note: 入力した順。同じ申請の中で一意 }
      - { name: itemId, type: identifier, required: true, references: Item }
      - { name: itemName, type: text, required: true, note: 提出のときの物品名を写す。物品を更新しても変わらない }
      - { name: unitName, type: text, required: true, note: 提出のときの物品の単位を写す }
      - { name: quantity, type: decimal, required: true, min: 0.01, max: 99999.99, scale: 2 }
    constraints:
      - 同じ申請の中で、lineNo は一意である
      - 同じ itemId の行が、同じ申請に複数あってもよい（別の行として持つ）
      - 申請の明細は、1行以上100行以下である
    relationships:
      - { to: Request, cardinality: "n 対 1", direction: RequestLine から Request }
      - { to: Item, cardinality: "n 対 1", direction: RequestLine から Item（参照だけ。名前と単位は写す） }

  - name: ApprovalDecision
    owner: MaterialRequest
    description: 承認者ごとの、1つの提出の回での結果。提出のときに、承認者ごとに「未決」で作る。
    attributes:
      - { name: decisionId, type: identifier, required: true, unique: true }
      - { name: requestId, type: identifier, required: true, references: Request }
      - { name: submissionRound, type: integer, required: true, min: 1 }
      - { name: approverId, type: identifier, required: true, references: Employee（人事の情報、読むだけ） }
      - { name: result, type: enum, required: true, allowed: [pending, approved, returned], default: pending, note: U1 が使うのは pending と approved だけ }
      - { name: reason, type: text, required: false, max: 1000, note: 差し戻しの理由。U1 では使わない }
      - { name: decidedAt, type: timestamp, required: false, note: 未決のあいだは空 }
    constraints:
      - （requestId、submissionRound、approverId）の組は一意である
      - 申請者自身は、その申請の approverId にならない
      - 1つの提出の回の承認の決定は、1件以上5件以下である
      - result が pending のとき、decidedAt は空である
    relationships:
      - { to: Request, cardinality: "n 対 1", direction: ApprovalDecision から Request }

  - name: OutboxEvent
    owner: MaterialRequest
    description: 状態の変更と同じ取引の中で保存する、送信待ちの出来事。U5 と U6 へ、少なくとも1回、渡す。
    attributes:
      - { name: eventId, type: identifier, required: true, unique: true, note: 重複を捨てる単位 }
      - { name: requestId, type: identifier, required: true, references: Request }
      - { name: sequence, type: integer, required: true, min: 1, note: 申請ごとの通し番号。1ずつ増える }
      - { name: kind, type: enum, required: true, allowed: [submitted, resubmitted, approved, returned, fullyApproved, withdrawn], note: U1 が出すのは submitted、approved、fullyApproved だけ }
      - { name: submissionRound, type: integer, required: true, min: 1 }
      - { name: actorId, type: identifier, required: true }
      - { name: recipientIds, type: "list of identifier", required: true, note: 空の一覧を許す }
      - { name: occurredAt, type: timestamp, required: true }
      - { name: deliveryStatus, type: enum, required: true, allowed: [unsent, sent], default: unsent }
    constraints:
      - （requestId、sequence）の組は一意で、申請ごとに欠番がない
      - 出来事は、追加するだけで、書き換えない（deliveryStatus を除く）
    relationships:
      - { to: Request, cardinality: "n 対 1", direction: OutboxEvent から Request }

  - name: IdempotencyRecord
    owner: MaterialRequest
    description: 同じ操作の繰り返し（同じ冪等キー）を、1回として扱うための記録。
    attributes:
      - { name: idempotencyKey, type: text, required: true, note: 画面が操作ごとに作る文字列 }
      - { name: actorId, type: identifier, required: true }
      - { name: operation, type: enum, required: true, allowed: [submit, approve] }
      - { name: requestId, type: identifier, required: false, note: 提出が成功したあとに入る。承認では、対象の申請 }
      - { name: outcome, type: enum, required: true, allowed: [inProgress, done], note: 処理の取引が成功したときに、同じ取引の中で done にする。失敗したときは、記録ごと残さない（再試行できる） }
      - { name: responseStatus, type: integer, required: false, note: done のときに、返した結果（状態の番号と版番号）を再び返すために持つ }
      - { name: createdAt, type: timestamp, required: true }
    constraints:
      - （actorId、idempotencyKey）の組は一意である。同じ冪等キーを、別の operation や別の申請に使ったときは、400 validation で拒否する
      - 同じ組での2回目の呼び出しは、outcome が done なら、同じ結果を返し、inProgress なら、処理中を返す
    relationships:
      - { to: Request, cardinality: "n 対 0..1", direction: IdempotencyRecord から Request }

  - name: Workflow
    owner: ApprovalWorkflow
    description: 承認ワークフロー。U1 では、設定で固定した1つだけを持つ（U3 が完全な機能で置き換える）。
    attributes:
      - { name: workflowId, type: identifier, required: true, unique: true }
      - { name: name, type: text, required: true }
      - { name: departmentId, type: identifier, required: true, note: U1 の固定のワークフローでは、申請者の部門を問わず、選択肢に出す }
      - { name: acceptingStatus, type: enum, required: true, allowed: [accepting, stopped], default: accepting }
      - { name: stopReason, type: text, required: false }
    constraints:
      - U1 では、受け付け中の固定のワークフローが1つある
    relationships:
      - { to: WorkflowApprover, cardinality: "1 対 1..5", direction: Workflow から WorkflowApprover }

  - name: WorkflowApprover
    owner: ApprovalWorkflow
    description: ワークフローに登録された承認者。U1 では、設定で固定した1人。
    attributes:
      - { name: workflowApproverId, type: identifier, required: true, unique: true }
      - { name: workflowId, type: identifier, required: true, references: Workflow }
      - { name: employeeId, type: identifier, required: true, references: Employee（人事の情報、読むだけ） }
      - { name: orderNo, type: integer, required: true, min: 1, max: 5 }
    constraints:
      - 同じワークフローに、同じ employeeId は2回登録されない
      - 同じワークフローの承認者は、1人以上5人以下である
    relationships:
      - { to: Workflow, cardinality: "n 対 1", direction: WorkflowApprover から Workflow }

  - name: Item
    owner: ItemCatalog
    description: 申請の明細で選べる物品。U1 では、固定の数件だけを持つ（U2 が完全な機能で置き換える）。
    attributes:
      - { name: itemId, type: identifier, required: true, unique: true }
      - { name: name, type: text, required: true, min: 1 }
      - { name: category, type: text, required: true }
      - { name: unit, type: text, required: true, min: 1, note: 数量の単位（個、m、kg など） }
      - { name: updatedAt, type: timestamp, required: true }
    constraints:
      - name は空でない
      - 同じ名前の物品があってもよい（itemId で見分ける）
    relationships: []
```

## 実体の要約

- U1 が保存するのは、Request、RequestLine、ApprovalDecision、OutboxEvent、IdempotencyRecord の5つ（MaterialRequest が持つ）と、固定の Workflow、WorkflowApprover（ApprovalWorkflow が持つ）、固定の Item（ItemCatalog が持つ）である。
- IdempotencyRecord は、部品の一覧にはなかった。契約が、提出と承認に冪等キーを求めるため、U1 が、MaterialRequest の内側に、技術上の実体として足した。業務の実体ではない。 [contract-summary: 契約の持ち主の決まり][assumption]
- 従業員、部門、ロールは、実体として持たない。識別子だけを持ち、氏名や所属は、人事の情報の窓口を読んで取得する。 [components: 実体の持ち主]
- 提出のときに、承認者（ApprovalDecision）、物品の名前と単位（RequestLine）、ワークフローの名前（Request）を写して持つため、あとでワークフローや物品を更新しても、提出済みの申請は変わらない。 [FR2.2][decisions: ADR-005]

## 実体の関係図（元は上の YAML である。読みやすさのための写し）

```mermaid
erDiagram
  Request ||--|{ RequestLine : has
  Request ||--|{ ApprovalDecision : has
  Request ||--o{ OutboxEvent : emits
  Request }o--|| Workflow : "chosen at submit"
  RequestLine }o--|| Item : "refers (name and unit copied)"
  Workflow ||--|{ WorkflowApprover : has
  IdempotencyRecord }o--o| Request : "points to"
```

図を読めない場合: Request は、RequestLine（1〜100行）、ApprovalDecision（1〜5件）、OutboxEvent（0件以上）を持つ。Request は、提出のときに選んだ Workflow に属する。RequestLine は Item を指し、名前と単位を写す。Workflow は WorkflowApprover を1〜5人持つ。IdempotencyRecord は、成功したあとに Request を指す。

## Sources

- 部品の一覧と実体の持ち主: components.md
- 契約: contract-summary.md の C1〜C4
- 要件とストーリー: requirements.md の FR1、FR2.2、FR3、NFR1、stories.md
- 質問への回答: functional-design-questions.md の Q2、Q5、F1、F2

## Assumptions & Open Questions

- IdempotencyRecord の持つ項目と、保持する期間は、契約の求めに合わせて置いた案であり、確認していない。期間は、NFR の設計のステージで決める。 [assumption]
- U1 の固定のワークフローは、申請者の部門を問わず、選択肢に出す。部門ごとの絞り込み（AC1.3.1）は、U3 が足す。 [unit-of-work: U1 責任][assumption]
- 固定の物品は数件とし、その名前、種類、単位は、仮のデータである。U2 が置き換える。 [unit-of-work: U1 使い捨て][assumption]
- 申請の識別子と、ほかの識別子の作り方（形式、衝突しない仕組み）は、技術の設計のステージで決める。 [assumption]
