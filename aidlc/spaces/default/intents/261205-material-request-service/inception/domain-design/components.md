# コンポーネントの一覧: 物品要求サービス

コードを書く部品（コンポーネント）を洗い出す。データベースや外部のサービスは部品ではなく、部品が使うもの（外部への依存）として扱う。どう束ねてデプロイするかは、次の単位の分け方のステージで決める。

## 参照元

- 機能と制約は、要件から取る。 [requirements: FR1〜FR11、NFR1〜NFR8]
- 部品の分担は、ストーリーの受け入れ基準を実現できるように決める。 [stories: US1.1〜US6.4]
- 承認、通知、操作の記録の扱いは、チームの進め方に合わせ、振る舞いの例で確かめられる粒度にする。 [team-practices: Testing Posture]
- 画面の役割と画面数は、詳細な画面を元に、画面の部品を1つにまとめる。 [Q4][mockups: 画面一覧]
- 実装の言語は Java / Kotlin に慣れたチームである。言語や技術の選定は、この段階では行わない。 [team-practices: Code Style]

## 部品の一覧（機械が読める形）

```yaml
components:
  - name: WebUI
    summary: 要求者、承認者、管理者が使う画面（パソコン、スマートフォン、日本語、英語）。役割は権限で出し分ける。
    behaviour: >
      画面1〜9（申請の一覧、申請の入力、承認待ちの一覧、連続操作、申請の詳細、物品の管理、
      承認ワークフローの管理、物品の選択、利用できない状態）を表示する。
      業務の決まり（状態の遷移、承認の判定）は持たず、他の部品を呼んで結果を表示する。
      権限のない項目はメニューに出さない。ログインの期限切れの前に、入力中の申請をブラウザに保管し、
      再ログインの後に復元する。確認なしで承認・差し戻しを確定し、元に戻す操作は設けない。
    responsibilities:
      - 画面の表示、入力の検査（形式の誤り）、状態（読み込み中、空、エラー、成功）の表示
      - 日本語と英語の切り替え、パソコンとスマートフォンの配置
      - 連続操作の画面の流れ（承認、差し戻し、パス、終了）
      - ログインの期限切れのときの入力の保管と復元
    depends_on:
      - component: MaterialRequest
        interaction: 申請の作成、提出、取り下げ、再提出、一覧と詳細の取得、承認・差し戻しの実行
        style: sync
      - component: ApprovalWorkflow
        interaction: 申請者が選べるワークフローの取得、ワークフローの定義と更新（管理者）
        style: sync
      - component: ItemCatalog
        interaction: 物品の検索と選択、物品の登録・更新
        style: sync
    dependents: []
    external_dependencies:
      - name: EntraID（シングルサインオン）
        kind: third-party-api
        purpose: ログインと、利用者の識別
    entities: []

  - name: MaterialRequest
    summary: 物品要求（申請）の作成から承認の完了までを持つ。承認者ごとの結果と、全員の承認で完了する判定も持つ。
    behaviour: >
      申請の状態は、承認待ち、承認済み、差し戻し、取り下げの4つで、状態の遷移の表に従って遷移する。
      提出のときに、選んだ承認ワークフローの承認者を、申請ごとの承認の決定として写し、
      物品の名前を明細に写す（物品を更新しても提出済みの申請は変わらない）。
      承認は並行で、すべての承認者が承認すると承認済みになり、1人でも差し戻すと全体が差し戻しになる。
      差し戻しには理由が必須である。申請者が承認者に登録されているときは、その申請の承認者から除く。
      申請者を除いた承認者が0人になるときは、提出を拒否する（承認の決定が0件のまま承認済みになることを防ぐ）。
      再提出では、承認をすべてやり直し、ワークフローを選び直せる。
      承認待ちと差し戻しの申請は、承認者の一部が承認済みでも取り下げられる。承認済みは取り下げられない。
      複数の操作が同時でも、先に確定した操作が有効で、後の操作は遷移の表で許されなければ拒否して理由を返す。
      申請者でも承認者でもない人の操作は、サーバー側で拒否する。
      状態が変わるたびに、出来事（出来事の識別子、種類、申請、操作した人、宛先となる従業員の識別子）を、
      状態の保存と同じ取引の中で、送信待ちの出来事（OutboxEvent）として保存する（アウトボックス）。
      別の仕組みが、送信待ちの出来事を、少なくとも1回、監査記録と通知へ渡す。受け取る側は、出来事の識別子で重複を捨てる。
      これにより、操作が成功したのに、記録や通知が失われることはない。通知が失敗しても、処理は続ける。
      申請には版番号（version）を持たせ、同時の操作は、版番号が一致したものだけを確定し、
      一致しないものは拒否して理由を返す（楽観的な排他）。
      提出のたびに、提出の回（submissionRound）を1つ増やし、承認の決定はその回ごとに持つ。
      承認の決定は、提出のときに、承認者ごとに「未決」で作る。再提出では、新しい回の「未決」を作り、前の回の結果は残す。
      最初の提出の日時（firstSubmittedAt）と、承認済みになった日時（approvedAt）を持ち、成功指標の経過時間は、この2つから求める。
      ログインの確認（EntraID が発行した資格の検証）は、この部品の入り口で行う。
    responsibilities:
      - 申請の作成、検査（工事番号、希望納期、明細1行以上、数量）、二重の提出の防止
      - 状態の遷移（提出、承認、差し戻し、取り下げ、再提出）の判定と、同時操作の整合
      - 承認の決定（承認者ごとの結果）の保持と、全員の承認の判定
      - 承認待ちの一覧（希望納期の近い順、並べ替え）と、連続操作の順序
      - 申請の一覧と詳細（承認者ごとの状況、差し戻しの理由）の提供
      - 操作する人の権限の確認（申請者、承認者）と、ログインの確認
      - 同時操作の整合（版番号による排他）と、再提出の回ごとの承認の決定の保持
      - 出来事の保存（アウトボックス）と、監査記録、通知への受け渡し
      - 成功指標（最初の提出から承認済みまでの平均の経過時間、取り下げを除く）の集計の提供（US6.4、NFR1）
    depends_on:
      - component: ApprovalWorkflow
        interaction: 提出のときに、ワークフローが受け付け中か確認し、承認者を取得する
        style: sync
      - component: ItemCatalog
        interaction: 提出のときに、物品の名前を取得して明細に写す
        style: sync
      - component: Notification
        interaction: 提出、承認、差し戻し、取り下げの出来事を渡して、通知を依頼する（失敗しても処理を続ける）
        style: event
      - component: AuditLog
        interaction: 申請、承認、差し戻し、取り下げの操作（誰が、いつ、何を）を渡して、記録する
        style: async
    dependents:
      - component: WebUI
        interaction: 申請の作成、一覧、詳細、承認・差し戻しの実行を呼ぶ
    external_dependencies:
      - name: EntraID（シングルサインオン）
        kind: third-party-api
        purpose: ログインの資格の検証（サーバー側）
      - name: 社員マスタ・組織情報（人事）
        kind: third-party-api
        purpose: 申請者の氏名と所属部門の取得（読むだけ）
      - name: データベース
        kind: database
        purpose: 申請、明細、承認の決定、送信待ちの出来事の保存
    entities:
      - name: Request
        identifier: requestId
        attributes: [requestId, applicantId, constructionNumber, desiredDeliveryDate, status, version, submissionRound, firstSubmittedAt, latestSubmittedAt, approvedAt, workflowId, workflowName]
        references:
          - entity: Workflow
            owned_by: ApprovalWorkflow
            relationship: 各申請は、提出のときに選んだ1つの承認ワークフローに属する
      - name: RequestLine
        identifier: lineId
        attributes: [lineId, requestId, itemId, itemName, unitName, quantity]
        references:
          - entity: Item
            owned_by: ItemCatalog
            relationship: 各明細は、提出のときに選んだ1つの物品を指す（物品の名前は明細に写す）
      - name: ApprovalDecision
        identifier: decisionId
        attributes: [decisionId, requestId, submissionRound, approverId, result, reason, decidedAt]
        references:
          - entity: Request
            owned_by: MaterialRequest
            relationship: 各承認の決定は、1つの申請の、1つの提出の回に属する（result は 未決、承認、差し戻し のいずれか）
      - name: OutboxEvent
        identifier: eventId
        attributes: [eventId, requestId, sequence, kind, submissionRound, actorId, recipientIds, occurredAt, deliveryStatus]
        references:
          - entity: Request
            owned_by: MaterialRequest
            relationship: 各出来事は、1つの申請の状態の変更に対応する

  - name: ApprovalWorkflow
    summary: 部門ごとの承認ワークフローと、その承認者の登録を持つ。
    behaviour: >
      承認ワークフローは、名前と部門を持ち、承認者を1人以上5人以下で登録する。
      承認者に選べるのは、指定した部門とそれより上位の部門に所属し、物品要求承認のロールを持つ従業員だけである。
      承認者が条件を満たさなくなったとき、そのワークフローは受け付けを止める。受け付けの状態は、定義や更新のとき、
      および定期の点検（人事の情報を読み直す）のときに、この部品が更新する。
      すでに提出された申請に対する扱い（進行中の申請の承認者が条件を満たさなくなった場合）は、要件の未決事項であり、
      ここでは決めない。提出のときに承認者を申請に写すため、ワークフローの編集は、進行中の申請に影響しない。
      ワークフローを定義、更新できるのは管理者だけである。ログインの確認は、この部品の入り口で行う。
    responsibilities:
      - ワークフローの定義、更新、受け付けの状態（受け付け中、受け付け停止）の更新と、定期の点検
      - 承認者の登録と、条件（部門、上位部門、ロール）の検査
      - 申請者の所属部門のワークフローの一覧の提供
      - 管理者の権限の確認
    depends_on: []
    dependents:
      - component: WebUI
        interaction: ワークフローの一覧、定義、更新を呼ぶ
      - component: MaterialRequest
        interaction: 提出のときに、受け付け中か確認し、承認者を取得する
    external_dependencies:
      - name: EntraID（シングルサインオン）
        kind: third-party-api
        purpose: ログインの資格の検証（サーバー側）
      - name: 社員マスタ・組織情報（人事）
        kind: third-party-api
        purpose: 承認者の条件（部門、上位部門、ロール）の確認と、承認者の検索（読むだけ）
      - name: データベース
        kind: database
        purpose: ワークフロー、承認者の登録の保存
    entities:
      - name: Workflow
        identifier: workflowId
        attributes: [workflowId, name, departmentId, acceptingStatus, stopReason]
      - name: WorkflowApprover
        identifier: workflowApproverId
        attributes: [workflowApproverId, workflowId, employeeId, orderNo]

  - name: ItemCatalog
    summary: 申請の明細で選ぶ物品の一覧を持つ。1万件以上を見込み、検索と種類の絞り込みを提供する。
    behaviour: >
      物品は、物品名と種類を持つ。要求者（工場側）と管理者が、登録・更新できる。
      物品名が空のときは登録を拒否する。検索は1文字から始められ、種類だけの絞り込みもできる。
      同じ名前の物品は、識別子で見分ける。更新しても、提出済みの申請の明細は変わらない。
      ログインの確認と、権限の確認（登録・更新は要求者と管理者だけ）は、この部品の入り口で行う。
    responsibilities:
      - ログインの確認と、権限の確認
      - 物品の登録、更新
      - 物品の検索（文字、種類）と、件数の区切り
    depends_on: []
    dependents:
      - component: WebUI
        interaction: 物品の検索、選択、登録、更新を呼ぶ
      - component: MaterialRequest
        interaction: 提出のときに、物品の名前を取得する
    external_dependencies:
      - name: EntraID（シングルサインオン）
        kind: third-party-api
        purpose: ログインの資格の検証（サーバー側）
      - name: 社員マスタ・組織情報（人事）
        kind: third-party-api
        purpose: 登録・更新する人の役割の確認（読むだけ）
      - name: データベース
        kind: database
        purpose: 物品の保存と検索
    entities:
      - name: Item
        identifier: itemId
        attributes: [itemId, name, category, unit, updatedAt]

  - name: Notification
    summary: 申請と承認の出来事を受けて、メールとチャットで通知を、あとから送る。
    behaviour: >
      結果の通知、承認待ちの通知、取り下げの通知を送る。承認者が承認待ちの通知を受けたあとに申請が取り下げられたときは、
      その承認者に取り下げを通知する。通知の失敗は記録し、再送を試みる。失敗しても、申請や承認の処理には影響しない。
      受け取る出来事は、出来事の識別子、種類、申請の識別子、宛先となる従業員の識別子を含む。
      メールアドレス、チャットの識別子、文面に入れる氏名は、受け取ったあとに、社員マスタ・組織情報を読んで取得する。
      重複の判定は、出来事の識別子（eventId）と、宛先と送り先（メール、チャット）の組で行い、同じ組は1回だけ送る。
      同じ出来事の識別子は、重複して送らない。通知の文面と宛先の個人情報は、必要な期間だけ保持する。
    responsibilities:
      - 出来事の受け取りと、重複の破棄
      - 宛先（メールアドレス、チャットの識別子）と氏名の取得
      - 出来事の受け取りと、通知の宛先、本文、種類の決定
      - メールとチャットへの送信、失敗の記録と再送
    depends_on: []
    dependents:
      - component: MaterialRequest
        interaction: 出来事を渡して、通知を依頼する
    external_dependencies:
      - name: 社員マスタ・組織情報（人事）
        kind: third-party-api
        purpose: メールアドレス、チャットの識別子、氏名の取得（読むだけ）
      - name: メール送信
        kind: third-party-api
        purpose: メールでの通知
      - name: チャット
        kind: third-party-api
        purpose: チャットでの通知
      - name: キュー
        kind: queue
        purpose: 出来事を受けて、あとから送る
    entities:
      - name: NotificationRecord
        identifier: notificationId
        attributes: [notificationId, eventId, recipientId, channel, kind, requestId, status, attempts, lastError]
        references:
          - entity: Request
            owned_by: MaterialRequest
            relationship: 各通知は、1つの申請の出来事に対応する

  - name: AuditLog
    summary: 申請、承認、差し戻し、取り下げの操作を、誰が、いつ、何をしたか、書き換えず、消さずに記録する。
    behaviour: >
      記録は追記だけで、書き換えと削除をしない。規程で決まった期間、保管する。
      MaterialRequest の送信待ちの出来事（OutboxEvent）を、少なくとも1回受け取り、出来事の識別子で重複を捨てて追記する。
      したがって、成功した操作には、必ず対応する記録が残る。
      重複の判定は、出来事の識別子（eventId）で行い、同じ eventId は1回だけ追記する。
      成功指標の集計は、この部品の責任ではなく、MaterialRequest が持つ。
    responsibilities:
      - 操作の記録の受け取りと、追記だけの保管
      - 保管期間の管理
    depends_on: []
    dependents:
      - component: MaterialRequest
        interaction: 申請、承認、差し戻し、取り下げの操作を渡す
    external_dependencies:
      - name: キュー
        kind: queue
        purpose: MaterialRequest の送信待ちの出来事の受け取り（申請ごとに、出来事の発生順に受け取る。順序が入れ替わっても、発生日時で並べられる）
      - name: データベース
        kind: database
        purpose: 追記だけの記録の保存
    entities:
      - name: AuditEntry
        identifier: entryId
        attributes: [entryId, eventId, actorId, action, requestId, occurredAt, detail]
        references:
          - entity: Request
            owned_by: MaterialRequest
            relationship: 各記録は、1つの申請の操作に対応する
```

## 部品の図

```mermaid
graph LR
  WebUI -->|sync| MaterialRequest
  WebUI -->|sync| ApprovalWorkflow
  WebUI -->|sync| ItemCatalog
  MaterialRequest -->|sync| ApprovalWorkflow
  MaterialRequest -->|sync| ItemCatalog
  MaterialRequest -->|event| Notification
  MaterialRequest -->|async| AuditLog
```

図を読めない場合: WebUI が MaterialRequest、ApprovalWorkflow、ItemCatalog を呼ぶ。MaterialRequest が ApprovalWorkflow と ItemCatalog を呼び、Notification と AuditLog へ出来事を渡す。

## 部品のまとめ

| Component | Purpose | Depends On | Dependents | Entities Owned |
|---|---|---|---|---|
| WebUI | 3つの役割の画面 | MaterialRequest、ApprovalWorkflow、ItemCatalog | なし | なし |
| MaterialRequest | 申請から承認の完了まで | ApprovalWorkflow、ItemCatalog、Notification、AuditLog | WebUI | Request、RequestLine、ApprovalDecision |
| ApprovalWorkflow | 部門ごとのワークフローと承認者 | なし | WebUI、MaterialRequest | Workflow、WorkflowApprover |
| ItemCatalog | 物品の一覧と検索 | なし | WebUI、MaterialRequest | Item |
| Notification | メール・チャットの通知 | なし | MaterialRequest | NotificationRecord |
| AuditLog | 操作の記録 | なし | MaterialRequest | AuditEntry |

## 実体の持ち主

| Entity | Owning Component | Identifier | Attributes | References |
|---|---|---|---|---|
| Request | MaterialRequest | requestId | applicantId、constructionNumber、desiredDeliveryDate、status、version、submissionRound、firstSubmittedAt、latestSubmittedAt、approvedAt、workflowId、workflowName | Workflow（ApprovalWorkflow） |
| RequestLine | MaterialRequest | lineId | requestId、itemId、itemName、unitName、quantity | Item（ItemCatalog） |
| ApprovalDecision | MaterialRequest | decisionId | requestId、submissionRound、approverId、result、reason、decidedAt | Request（MaterialRequest） |
| OutboxEvent | MaterialRequest | eventId | requestId、sequence、kind、submissionRound、actorId、recipientIds、occurredAt、deliveryStatus | Request（MaterialRequest） |
| Workflow | ApprovalWorkflow | workflowId | name、departmentId、acceptingStatus、stopReason | なし |
| WorkflowApprover | ApprovalWorkflow | workflowApproverId | workflowId、employeeId、orderNo | なし |
| Item | ItemCatalog | itemId | name、category、unit、updatedAt | なし |
| NotificationRecord | Notification | notificationId | eventId、recipientId、channel、kind、requestId、status、attempts、lastError | Request（MaterialRequest） |
| AuditEntry | AuditLog | entryId | eventId、actorId、action、requestId、occurredAt、detail | Request（MaterialRequest） |

従業員、部門、ロールは、社内の既存の情報を読むだけで、このサービスは実体として持たない。applicantId、approverId、employeeId、departmentId は、その情報の識別子を保持するだけである。 [Q2]

## 外部への依存

| Component | Dependency | Kind | Purpose |
|---|---|---|---|
| WebUI | EntraID | third-party-api | ログイン |
| MaterialRequest | EntraID | third-party-api | ログインの資格の検証（サーバー側） |
| MaterialRequest | 社員マスタ・組織情報 | third-party-api | 申請者の氏名と所属部門 |
| MaterialRequest | データベース | database | 申請、明細、承認の決定、送信待ちの出来事の保存 |
| ApprovalWorkflow | EntraID | third-party-api | ログインの資格の検証（サーバー側） |
| ApprovalWorkflow | 社員マスタ・組織情報 | third-party-api | 承認者の条件と検索 |
| ItemCatalog | EntraID | third-party-api | ログインの資格の検証（サーバー側） |
| ItemCatalog | 社員マスタ・組織情報 | third-party-api | 登録・更新する人の役割 |
| Notification | 社員マスタ・組織情報 | third-party-api | メールアドレス、チャットの識別子、氏名 |
| ApprovalWorkflow | データベース | database | ワークフローの保存 |
| ItemCatalog | データベース | database | 物品の保存と検索 |
| Notification | メール送信 | third-party-api | メールの通知 |
| Notification | チャット | third-party-api | チャットの通知 |
| Notification | キュー | queue | あとから送る |
| AuditLog | キュー | queue | 送信待ちの出来事の受け取り |
| AuditLog | データベース | database | 追記だけの記録 |

## 根拠

| Component | 別の部品にする理由 | Source |
|---|---|---|
| WebUI | 画面の表示は、業務の決まりと変更の速さが違う。役割ごとに分けず、権限で出し分ける | [Q4][mockups: 全体の前提] |
| MaterialRequest | 申請と承認の結果は、状態の整合を1か所で守る必要がある（同時操作、全員の承認の判定）。承認の決定は申請と同じ寿命で、分けると部品間の整合が要る。成功指標の元になる日時も、ここに集まる | [Q1][requirements: FR3.7、申請の状態の遷移、NFR1] |
| ApprovalWorkflow | 管理者が整える設定で、変更の頻度と持ち主が申請と違う。承認者の条件の検査を1か所に置く | [requirements: FR11][stories: US5.3、US5.4] |
| ItemCatalog | 1万件以上の検索が必要で、データの量と使い方が申請と違う。更新が提出済みの申請に影響しないよう、明細へ名前を写す | [Q3: mockups][stories: US5.1、US5.2] |
| Notification | 失敗しても本体に影響させない決まりのため、出来事を受けて、あとから送る | [Q3][stories: US4.4] |
| AuditLog | 追記だけで、書き換えと削除をしない決まりのため、持ち主を分け、保管期間を独立して管理する | [requirements: FR10、NFR4][stories: US6.1] |

### 退けた案（Alternatives Rejected）

- 申請と承認を2つの部品に分ける案: 承認の判定を独立させられるが、状態の整合（同時操作、全員の承認）に部品間のやり取りが要り、初版では複雑さが利点を上回るため退けた。 [Q1]
- 従業員・部門・ロールの写しを持つ案: 検索は速くなるが、写しを最新に保つ仕組みが要る。既存の情報を読むだけにして、最新性を既存側に任せるため退けた。読む速度が足りなければ、後のステージで見直す。 [Q2]
- 通知を申請・承認の中から直接送る案: 部品は少ないが、失敗の扱いを各所に書くことになり、本体への影響を避けにくいため退けた。 [Q3]
- 画面を役割ごとに3つの部品に分ける案: 役割ごとに変更しやすいが、共通の部品が重複する。ほとんどの画面が同じ部品（一覧、状況、物品の選択）を使うため退けた。 [Q4]
- 監査記録を各部品の中に持つ案: 部品は少ないが、書き換えと削除をしない決まりを各部品で守る必要があり、保管期間も分かれるため退けた。 [assumption]

## Sources

- 要件: requirements.md の FR1〜FR11、NFR1〜NFR8、申請の状態の遷移
- ストーリー: stories.md の US1.1〜US6.4
- チームの進め方: team-practices.md の Testing Posture、Code Style
- 質問への回答: domain-design-questions.md の Q1〜Q4

## Assumptions & Open Questions

- 物品、承認ワークフロー、監査記録を別の部品にする分け方は、質問せずに私が置いた案であり、確認していない。 [assumption]
- 従業員・部門・ロールの情報を、読むだけにする。人事の情報を読む速さと可用性（NFR）が足りるかは、確認していない。 [Q2][assumption]
- 通知の「あとから送る」仕組み（キュー）と、監査記録の渡し方（非同期）は、方式の案であり、技術の選定は後のステージで行う。 [assumption]
- 承認者の「部門と上位部門」の判定を、人事の情報のどの項目で行うかは、確認していない（要件の未決事項）。 [requirements: Open questions]
- 操作の記録の保管期間は、規程の確認が済んでいない（要件の未決事項）。 [requirements: Open questions]
- 申請ごとに承認者を写す（承認の決定として保持する）ため、提出後にワークフローの承認者を変えても、進行中の申請は影響を受けない。この扱いは確認していない。 [assumption]
- 進行中の申請の承認者が条件を満たさなくなった場合の扱いは、決めていない（要件の未決事項）。 [requirements: FR11.2、Open questions]
- 送信待ちの出来事（アウトボックス）で、操作と記録・通知を同じ取引で保存する方式は、レビューの指摘を受けて置いた案であり、確認していない。 [assumption]
- 成功指標の集計を MaterialRequest に置き、監査記録の中身には頼らない案は、確認していない。 [assumption]
- 人事の情報が使えないとき、通知の文面の氏名や、画面の氏名の表示に影響する。その扱いは、NFR のステージで決める。 [Q2][assumption]
