# 契約のまとめ: 物品要求サービス

Unit の間と、画面とサーバーの間の取り決め（契約）を決める。外の人に公開する API は、要件になく（利用者は社内の従業員だけ）、画面とサーバーの間の契約と、Unit 同士の間の契約が対象である。

## 参照元

- Unit の定義と、画面と機能の担当は、作業の単位にある。 [unit-of-work: U1〜U6、画面の担当]
- 契約の候補は、Unit の依存関係の辺と、結合の点である。 [unit-of-work-dependency: 依存関係（DAG）、結合の点]
- 部品の依存、実体の形は、部品の一覧にある。 [components: 部品の一覧、実体の持ち主]
- 機能と非機能の条件（応答時間、ログイン、通知、操作の記録）は、要件にある。 [requirements: FR1〜FR11、NFR1〜NFR8]
- 呼び出し方式、出来事の受け渡し、版の扱い、エラーの形は、質問への回答による。 [Q1][Q2][Q3][Q4]

## 契約の一覧

| # | Provider Unit | Consumer | Mechanism | Owner |
|---|---------------|----------|-----------|-------|
| C1 | U1（骨組み）、U2（物品）、U3（ワークフロー）、U4（申請と承認） | WebUI（画面） | REST（OpenAPI）、HTTP と JSON | 提供する Unit（U1 が共通の決まり、U2、U3、U4 が自分の経路） |
| C2 | U1（形と最小）、U4（完成） | U5、U6 | REST（OpenAPI）、サーバーの内側、読むだけ | U1 |
| C3 | U1（形と保存）、U4（出来事を出す） | U5、U6 | メッセージのキュー（AsyncAPI） | U1 |
| C4 | U1（形と最小）、U2、U3（完成） | U4 | 呼び出しの形（共通の型、shared-schema） | U1 |
| C5 | 外部（EntraID、人事の情報、メール、チャット） | U1〜U6（使う側） | 外部の API を使う形 | 使う側の Unit（U1 が共通の決まり） |

## C1 画面とサーバーの間（REST）

すべての呼び出しは、EntraID が発行した資格（Bearer トークン）を受け取る。サーバーは、入り口で検証する。 [Q1][requirements: NFR5]

```yaml
openapi: 3.0.3
info:
  title: 物品要求サービス API
  version: 1.0.0
servers:
  - url: /v1
security:
  - bearerAuth: []
paths:
  /me:
    get:
      summary: ログインした人の氏名、所属部門、役割（承認者か、管理者か）
      responses:
        "200": { description: OK }
        "401": { $ref: "#/components/responses/Problem" }
  /requests:
    get:
      summary: 自分の申請の一覧（20件ごと、申請日の新しい順、状況で絞り込める）
      parameters:
        - { name: status, in: query, schema: { type: string, enum: [pending, approved, returned, withdrawn] } }
        - { name: page, in: query, schema: { type: integer, minimum: 1 } }
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema: { $ref: "#/components/schemas/RequestPage" }
    post:
      summary: 申請を作成して提出する（工事番号、希望納期、ワークフロー、明細）
      parameters:
        - { name: Idempotency-Key, in: header, required: true, schema: { type: string } }
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: "#/components/schemas/SubmitRequest" }
      responses:
        "201": { description: 提出した。ETag に版番号を返す }
        "400": { $ref: "#/components/responses/Problem" }
        "409": { $ref: "#/components/responses/Problem" }
        "503": { $ref: "#/components/responses/Problem" }
  /requests/{requestId}:
    get:
      summary: 申請の詳細（承認者ごとの状況、差し戻しの理由）。申請者と承認者だけ
      responses:
        "200":
          description: OK。ETag に版番号を返す（承認、差し戻し、取り下げ、再提出の If-Match に使う）
          headers:
            ETag: { schema: { type: string } }
          content:
            application/json:
              schema: { $ref: "#/components/schemas/RequestDetail" }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
  /requests/{requestId}/resubmit:
    post:
      summary: 差し戻された申請を、直して再提出する（ワークフローを選び直せる）
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: "#/components/schemas/SubmitRequest" }
      parameters:
        - { name: If-Match, in: header, required: true, schema: { type: string } }
        - { name: Idempotency-Key, in: header, required: true, schema: { type: string } }
      responses:
        "200":
          description: 再提出した。ETag に新しい版番号を返す
          headers:
            ETag: { schema: { type: string } }
        "400": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
        "409":
          description: 状態が許さない、または同じ冪等キーの処理が進行中（進行中のときは Retry-After を返す）
          headers:
            Retry-After: { schema: { type: integer } }
          content:
            application/problem+json:
              schema: { $ref: "#/components/schemas/Problem" }
        "412": { $ref: "#/components/responses/Problem" }
  /requests/{requestId}/withdraw:
    post:
      summary: 承認待ちまたは差し戻しの申請を取り下げる。承認済みは取り下げられない
      parameters:
        - { name: If-Match, in: header, required: true, schema: { type: string } }
        - { name: Idempotency-Key, in: header, required: true, schema: { type: string } }
      responses:
        "200":
          description: 取り下げた。ETag に新しい版番号を返す
          headers:
            ETag: { schema: { type: string } }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
        "409":
          description: 状態が許さない（承認済みなど）、または同じ冪等キーの処理が進行中（進行中のときは Retry-After を返す）
          headers:
            Retry-After: { schema: { type: integer } }
          content:
            application/problem+json:
              schema: { $ref: "#/components/schemas/Problem" }
        "412": { $ref: "#/components/responses/Problem" }
  /approvals:
    get:
      summary: 承認待ちの申請の一覧（既定は希望納期の近い順。並べ替えができる。連続操作の順序もこの並び）
      parameters:
        - { name: sort, in: query, schema: { type: string, enum: [desiredDeliveryDate, submittedAt] } }
        - { name: page, in: query, schema: { type: integer, minimum: 1 } }
      responses:
        "200":
          description: OK。各行に、申請の識別子と版番号（etag）を含める
          content:
            application/json:
              schema: { $ref: "#/components/schemas/ApprovalPage" }
        "403": { $ref: "#/components/responses/Problem" }
  /requests/{requestId}/approve:
    post:
      summary: 承認する（確認なしで確定する。元に戻す操作はない）
      parameters:
        - { name: If-Match, in: header, required: true, schema: { type: string } }
        - { name: Idempotency-Key, in: header, required: true, schema: { type: string } }
      responses:
        "200":
          description: 承認した。ETag に新しい版番号を返す
          headers:
            ETag: { schema: { type: string } }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
        "409": { $ref: "#/components/responses/Problem" }
        "412": { $ref: "#/components/responses/Problem" }
  /requests/{requestId}/reject:
    post:
      summary: 差し戻す（理由が必須）
      parameters:
        - { name: If-Match, in: header, required: true, schema: { type: string } }
        - { name: Idempotency-Key, in: header, required: true, schema: { type: string } }
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [reason]
              properties:
                reason: { type: string, minLength: 1, maxLength: 1000 }
      responses:
        "200":
          description: 差し戻した。ETag に新しい版番号を返す
          headers:
            ETag: { schema: { type: string } }
        "400": { $ref: "#/components/responses/Problem" }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
        "409": { $ref: "#/components/responses/Problem" }
        "412": { $ref: "#/components/responses/Problem" }
  /workflows:
    get:
      summary: 申請者の所属部門の承認ワークフローの一覧（受け付け停止のものは、停止の印と理由を付けて返す）
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                type: array
                items: { $ref: "#/components/schemas/WorkflowSummary" }
  /items:
    get:
      summary: 物品の検索（1文字から、種類の絞り込み、20件ごと、物品名順。同名は識別子で見分ける）
      parameters:
        - { name: q, in: query, schema: { type: string } }
        - { name: category, in: query, schema: { type: string } }
        - { name: status, in: query, description: 使用中、使用停止、すべて。省略は active（画面8）。画面6は all を使う（U2 の機能の設計 BR10.8）, schema: { type: string, enum: [active, inactive, all], default: active } }
        - { name: page, in: query, schema: { type: integer, minimum: 1 } }
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema: { $ref: "#/components/schemas/ItemPage" }
    post:
      summary: 物品を登録する（要求者と管理者。物品名が空のときは拒否する。同名で同じ種類の物品がすでにあるときは、confirmDuplicate がなければ 409 duplicate-item を返す）
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: "#/components/schemas/ItemInput" }
      responses:
        "201":
          description: 登録した。ETag に版番号を返す
          headers:
            ETag: { schema: { type: string } }
        "400": { $ref: "#/components/responses/Problem" }
        "403": { $ref: "#/components/responses/Problem" }
        "409": { $ref: "#/components/responses/Problem" }
        "503": { $ref: "#/components/responses/Problem" }
  /items/options:
    get:
      summary: 物品の入力の選択肢（登録済みの種類の一覧と、設定の単位の一覧）。U2 が提供（U2 の機能の設計 BR10.3、BR10.4）
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                type: object
                properties:
                  categories:
                    type: array
                    items: { type: string }
                  units:
                    type: array
                    items: { type: string }
  /items/{itemId}:
    get:
      summary: 物品の今の値（データベースの値）。更新の欄を開くとき、版番号を取る。U2 が提供（U2 の機能の設計 BR10.7）
      responses:
        "200":
          description: OK。ETag に版番号を返す
          headers:
            ETag: { schema: { type: string } }
          content:
            application/json:
              schema: { $ref: "#/components/schemas/ItemDetail" }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
    put:
      summary: 物品を更新する（提出済みの申請の明細は変わらない。版番号が合うときだけ更新する）
      parameters:
        - { name: If-Match, in: header, required: true, schema: { type: string } }
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: "#/components/schemas/ItemInput" }
      responses:
        "200":
          description: 更新した。ETag に新しい版番号を返す
          headers:
            ETag: { schema: { type: string } }
        "400": { $ref: "#/components/responses/Problem" }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
        "412": { $ref: "#/components/responses/Problem" }
        "503": { $ref: "#/components/responses/Problem" }
  /admin/workflows:
    get:
      summary: すべての部門の承認ワークフローの一覧（管理者だけ）
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                type: array
                items: { $ref: "#/components/schemas/WorkflowSummary" }
        "403": { $ref: "#/components/responses/Problem" }
    post:
      summary: 承認ワークフローを定義する（承認者は1人以上5人以下、条件を満たす人だけ）
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: "#/components/schemas/WorkflowInput" }
      responses:
        "201": { description: 定義した }
        "400": { $ref: "#/components/responses/Problem" }
        "403": { $ref: "#/components/responses/Problem" }
  /admin/workflows/{workflowId}:
    put:
      summary: 承認ワークフローを更新する（進行中の申請には影響しない）
      requestBody:
        required: true
        content:
          application/json:
            schema: { $ref: "#/components/schemas/WorkflowInput" }
      responses:
        "200": { description: 更新した }
        "400": { $ref: "#/components/responses/Problem" }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
  /admin/employees:
    get:
      summary: 承認者の候補の検索（部門と上位部門の、物品要求承認のロールを持つ従業員）
      parameters:
        - { name: departmentId, in: query, required: true, schema: { type: string } }
        - { name: q, in: query, schema: { type: string } }
      responses:
        "200":
          description: OK（氏名は、人事の情報を読んで返す。読めないときは 503）
          content:
            application/json:
              schema:
                type: array
                items:
                  type: object
                  properties:
                    employeeId: { type: string }
                    name: { type: string }
                    departmentId: { type: string }
        "403": { $ref: "#/components/responses/Problem" }
        "503": { $ref: "#/components/responses/Problem" }
  /admin/metrics/approval-lead-time:
    get:
      summary: 成功指標（最初の提出から承認済みまでの平均の経過時間、取り下げを除く）。管理者だけ（US6.4、NFR1）
      parameters:
        - { name: from, in: query, schema: { type: string, format: date } }
        - { name: to, in: query, schema: { type: string, format: date } }
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                type: object
                properties:
                  averageHours: { type: number }
                  count: { type: integer }
        "403": { $ref: "#/components/responses/Problem" }
  /admin/notifications:
    get:
      summary: 通知の一覧（既定は失敗したもの。管理者だけ。再送する通知を探すため。U5 が提供。AC4.4.2）
      parameters:
        - { name: status, in: query, schema: { type: string, enum: [failed, sent], default: failed } }
        - { name: requestId, in: query, schema: { type: string } }
        - { name: page, in: query, schema: { type: integer, minimum: 1 } }
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                type: object
                properties:
                  items:
                    type: array
                    items:
                      type: object
                      properties:
                        notificationId: { type: string }
                        requestId: { type: string }
                        kind: { type: string }
                        channel: { type: string, enum: [mail, chat] }
                        status: { type: string, enum: [failed, sent] }
                        attempts: { type: integer }
                        lastError: { type: string }
                  page: { type: integer }
                  totalPages: { type: integer }
        "403": { $ref: "#/components/responses/Problem" }
  /admin/notifications/{notificationId}/resend:
    post:
      summary: 失敗した通知を再送する（U5 が提供。管理者だけ。AC4.4.2）
      responses:
        "202": { description: 再送を受け付けた }
        "403": { $ref: "#/components/responses/Problem" }
        "404": { $ref: "#/components/responses/Problem" }
components:
  securitySchemes:
    bearerAuth: { type: http, scheme: bearer }
  schemas:
    SubmitRequest:
      type: object
      required: [constructionNumber, desiredDeliveryDate, workflowId, lines]
      properties:
        constructionNumber: { type: string, minLength: 1, maxLength: 10 }
        desiredDeliveryDate: { type: string, format: date }
        workflowId: { type: string }
        lines:
          type: array
          minItems: 1
          maxItems: 100
          items:
            type: object
            required: [itemId, quantity]
            properties:
              itemId: { type: string }
              quantity: { type: number, multipleOf: 0.01, minimum: 0.01, maximum: 99999.99 }
    RequestPage:
      type: object
      properties:
        items:
          type: array
          items:
            type: object
            properties:
              requestId: { type: string }
              submittedAt: { type: string, format: date-time }
              constructionNumber: { type: string }
              firstItemName: { type: string }
              lineCount: { type: integer }
              desiredDeliveryDate: { type: string, format: date }
              status: { type: string, enum: [pending, approved, returned, withdrawn] }
        page: { type: integer }
        totalPages: { type: integer }
    RequestDetail:
      type: object
      properties:
        requestId: { type: string }
        status: { type: string, enum: [pending, approved, returned, withdrawn] }
        version: { type: string }
        submissionRound: { type: integer }
        applicantName: { type: string }
        constructionNumber: { type: string }
        desiredDeliveryDate: { type: string, format: date }
        workflowName: { type: string }
        lines:
          type: array
          items:
            type: object
            properties:
              itemName: { type: string }
              unitName: { type: string }
              quantity: { type: number, multipleOf: 0.01 }
        decisions:
          type: array
          items:
            type: object
            properties:
              approverName: { type: string }
              result: { type: string, enum: [pending, approved, returned] }
              reason: { type: string }
              decidedAt: { type: string, format: date-time }
    ApprovalPage:
      type: object
      properties:
        items:
          type: array
          items:
            type: object
            properties:
              requestId: { type: string }
              etag: { type: string }
              applicantName: { type: string }
              constructionNumber: { type: string }
              firstItemName: { type: string }
              lineCount: { type: integer }
              desiredDeliveryDate: { type: string, format: date }
        page: { type: integer }
        totalPages: { type: integer }
    WorkflowSummary:
      type: object
      properties:
        workflowId: { type: string }
        name: { type: string }
        departmentId: { type: string }
        accepting: { type: boolean }
        stopReason: { type: string }
        approverNames:
          type: array
          items: { type: string }
    WorkflowInput:
      type: object
      required: [name, departmentId, approverIds]
      properties:
        name: { type: string }
        departmentId: { type: string }
        approverIds:
          type: array
          minItems: 1
          maxItems: 5
          items: { type: string }
    ItemPage:
      type: object
      properties:
        items:
          type: array
          items:
            type: object
            properties:
              itemId: { type: string }
              name: { type: string }
              category: { type: string }
              unit: { type: string }
              identifier: { type: string, description: 同名の物品を見分ける物品番号（itemNo） }
              status: { type: string, enum: [active, inactive] }
              version: { type: string }
        page: { type: integer }
        totalPages: { type: integer }
    ItemDetail:
      type: object
      properties:
        itemId: { type: string }
        identifier: { type: string }
        name: { type: string }
        category: { type: string }
        unit: { type: string }
        status: { type: string, enum: [active, inactive] }
        version: { type: string }
    ItemInput:
      type: object
      required: [name, category, unit]
      properties:
        name: { type: string, minLength: 1 }
        category: { type: string }
        unit: { type: string, minLength: 1, description: 設定の単位の一覧にある値 }
        status: { type: string, enum: [active, inactive], default: active }
        confirmDuplicate: { type: boolean, description: 登録のときだけ。同名で同じ種類の物品がすでにあることを確認したとき true }
    Problem:
      type: object
      required: [type, title, status]
      properties:
        conflict:
          type: object
          description: 409 のときに返す。操作できなくなった理由（US2.6、AC2.6.3）
          properties:
            changedByName: { type: string }
            currentStatus: { type: string }
            nextRequestId: { type: string, description: 連続操作のとき、次の申請の識別子（なければ省略） }
        duplicates:
          type: array
          description: 409 duplicate-item のときに返す。重なった物品（U2 の機能の設計 BR10.5）
          items:
            type: object
            properties:
              itemId: { type: string }
              identifier: { type: string }
              name: { type: string }
              category: { type: string }
              unit: { type: string }
              status: { type: string }
        type: { type: string, description: エラーの種類を表す識別子（URI） }
        title: { type: string }
        status: { type: integer }
        detail: { type: string }
        messages:
          type: object
          description: 画面に出す文（ja と en）
          properties: { ja: { type: string }, en: { type: string } }
        errors:
          type: array
          description: 項目ごとの誤り
          items:
            type: object
            properties:
              field: { type: string }
              messages: { type: object }
  responses:
    Problem:
      description: エラー（application/problem+json）
      content:
        application/problem+json:
          schema: { $ref: "#/components/schemas/Problem" }
```

エラーの扱いは、次のとおりとする。 [Q4]

| 状況 | HTTP | 種類（type） | 画面での扱い |
|------|------|--------------|--------------|
| ログインしていない、資格の期限切れ | 401 | unauthenticated | ログインへ移し、入力を保管して復元する [stories: US1.8] |
| 権限がない（承認者でない、管理者でない、他人の申請） | 403 | forbidden | 「権限なし」の表示（画面9） [stories: US2.5] |
| 社員マスタにいない | 403 | not-an-employee | 「利用できません」の表示 [stories: US6.3] |
| 入力の誤り（理由が空、物品名が空、承認者が6人など） | 400 | validation | 項目の横に誤りを出す |
| 状態の遷移が許されない、同時操作で先に確定された | 409 | conflict | 理由（誰が、どの状態にしたか。problem の conflict 項目）と「次の申請へ」を出す [stories: US2.6] |
| 版番号が合わない（状態は、その操作をまだ許している） | 412 | stale-version | 最新を読み直して、もう一度 |
| 同じ冪等キーの処理が進行中 | 409 | request-in-progress | 「処理中です」を出し、Retry-After の後に同じ冪等キーで読み直す。二重の提出にならない [stories: US1.5] |
| ワークフローが見つからない | 404 | workflow-not-found | 一覧を読み直す |
| ワークフローが受け付け停止 | 409 | workflow-stopped | 「受け付けを止めています。別のワークフローを選ぶか、管理者に連絡してください」を出す [stories: US5.4] |
| 物品が見つからない（提出） | 400 | validation（errors に itemId） | 項目の横に誤りを出す |
| 物品が見つからない（更新） | 404 | item-not-found | 一覧を読み直す |
| 同名で同じ種類の物品がすでにある（登録） | 409 | duplicate-item | 重なった物品の一覧と、「それでも登録」を出す。confirmDuplicate を付けて、もう一度送る |
| 人事の情報が読めない（画面からの同期の呼び出し） | 503 | upstream-unavailable | 操作を中止し、「しばらくしてからもう一度」を出す。自動の再試行は2回まで [Q4] |

**エラーの優先（判定の順）**: 資格と権限（401、403）、入力の誤り（400）、状態が操作を許さない（409）、版番号の不一致（412）の順に判定する。状態が操作を許さないときは、版番号の一致にかかわらず 409 を返し、problem の conflict 項目に、操作できなくした人の氏名（changedByName）と、現在の状態（currentStatus）、連続操作のとき次の申請の識別子（nextRequestId）を含める。412 は、状態はその操作を許しているのに、版番号だけが合わないときに限る。これにより、同時操作で先に確定された側の理由が、承認者に必ず届く。 [stories: US2.6][requirements: FR3.7]

人事の情報が読めないときの、非同期の通知（U5）は、中止せず、間隔をあけて再試行し、それでも失敗したときは、失敗を記録して再送を待つ。画面の呼び出しだけが、503 で中止する。 [stories: US4.4][Q4]

## C2 申請の中身を読む窓口（サーバーの内側）

通知と操作の記録が、出来事を受けたあとに、申請の中身を読むための窓口である。読むだけで、状態は変えない。提出の回（submissionRound）ごとに、その回の内容を固定して返す。 [unit-of-work: U1 責任][decisions: ADR-007]

```yaml
openapi: 3.0.3
info: { title: 申請の中身を読む窓口（内部）, version: 1.0.0 }
paths:
  /internal/v1/requests/{requestId}/rounds/{submissionRound}:
    get:
      summary: 提出の回ごとの申請の項目、明細、承認者ごとの決定、差し戻しの理由を、読むだけで返す
      responses:
        "200":
          description: OK
          content:
            application/json:
              schema:
                type: object
                properties:
                  requestId: { type: string }
                  submissionRound: { type: integer }
                  applicantId: { type: string }
                  constructionNumber: { type: string }
                  desiredDeliveryDate: { type: string, format: date }
                  workflowName: { type: string }
                  lines:
                    type: array
                    items:
                      type: object
                      properties:
                        itemName: { type: string }
                        unitName: { type: string }
                        quantity: { type: number, multipleOf: 0.01 }
                  decisions:
                    type: array
                    items:
                      type: object
                      properties:
                        approverId: { type: string }
                        result: { type: string, enum: [pending, approved, returned] }
                        reason: { type: string }
                        decidedAt: { type: string, format: date-time }
        "404": { description: 見つからない }
```

氏名、メールアドレス、チャットの識別子は含めず、識別子（applicantId、approverId）だけを返す。通知の Unit が、人事の情報を読んで取得する。 [stories: US4.1][decisions: ADR-002、ADR-003]

## C3 出来事（メッセージのキュー）

MaterialRequest が、状態の変更と同じ取引で、送信待ちの出来事を保存し、少なくとも1回、キューへ送る。受け取る側（U5、U6）は、eventId で重複を捨てる。出来事の形と種類は、U1 が定め、U4 は種類を足さず、定められた種類を出す。 [Q2][decisions: ADR-006][unit-of-work: U1 責任]

```yaml
asyncapi: 2.6.0
info: { title: 申請の出来事, version: 1.0.0 }
channels:
  request.events:
    description: 申請の状態の変更で出る出来事。申請ごとに、発生の順で受け取る
    subscribe:
      message:
        $ref: "#/components/messages/RequestEvent"
components:
  messages:
    RequestEvent:
      contentType: application/json
      payload:
        type: object
        required: [eventId, sequence, kind, requestId, submissionRound, actorId, recipientIds, occurredAt]
        properties:
          eventId: { type: string, description: 重複を捨てる単位 }
          sequence: { type: integer, description: 申請ごとに1ずつ増える通し番号。同じ時刻の出来事の順を決める }
          kind:
            type: string
            enum: [submitted, resubmitted, approved, returned, fullyApproved, withdrawn]
          requestId: { type: string }
          submissionRound: { type: integer }
          actorId: { type: string }
          recipientIds:
            type: array
            items: { type: string }
            description: 通知の宛先の従業員の識別子。操作の記録のためだけの出来事は空
          occurredAt: { type: string, format: date-time }
```

| 種類 | 出るとき | 宛先（recipientIds） | 通知 | 記録 |
|------|----------|----------------------|------|------|
| submitted | 申請者が提出したとき | 選んだワークフローの承認者の全員 | 承認待ち（US4.2） | する |
| resubmitted | 差し戻しのあとの再提出 | 新しい回の承認者の全員 | 承認待ち（US4.2） | する |
| approved | 承認者が1人ずつ承認したとき | 空 | しない | する |
| returned | 承認者が差し戻したとき | 申請者 | 結果（差し戻しの理由を含む。US4.1） | する |
| fullyApproved | 全員の承認がそろったとき（approved のあとに、同じ取引で） | 申請者 | 結果（US4.1） | する |
| withdrawn | 申請者が取り下げたとき | 承認待ちのときは選ばれた承認者の全員。差し戻しのときは空 | 承認待ちのときだけ（US4.3） | する |

- 受け取る側は、知らない項目を無視する。受け取る側は、種類ごとの扱いを、この表に従う。 [Q3]
- 通知に失敗しても、申請や承認の処理は成立している。失敗は記録し、再送を試みる。 [stories: US4.4]
- 順序: 同じ申請の出来事は、発生の順で受け取る。順序が入れ替わっても、sequence（申請ごとの通し番号）で並べ直せる。最後の承認者の承認で、approved と fullyApproved が同じ時刻になっても、sequence が連続して順を決める（approved が先）。 [unit-of-work: Assumptions & Open Questions]

## C4 承認ワークフローと物品の窓口（U4 が使う呼び出しの形）

U4 が、承認ワークフローと物品を使う、サーバーの内側の呼び出しの形である。U1 が形と最小の実装、およびテスト用の代わりを置き、U2、U3 が完成させる。U4 は、U1 の形とテスト用の代わりだけで、コードとテストを通す。 [unit-of-work: U1 責任][unit-of-work-dependency: 結合の点]

```yaml
shared-schema:
  ports:
    - name: WorkflowPort
      operations:
        - name: listAvailableWorkflows
          input: { applicantDepartmentId: string }
          output: "list of { workflowId, name, accepting: boolean, stopReason?: string }"
        - name: getWorkflowForSubmission
          input: { workflowId: string }
          output: "{ workflowId, name, accepting: boolean, approverIds: list of string }"
          errors: [workflow-not-found, workflow-stopped]
    - name: HrDirectoryPort
      operations:
        - name: getEmployee
          input: { employeeId: string }
          output: "{ employeeId, name, departmentId, email?, chatId? }"
          errors: [employee-not-found, upstream-unavailable]
        - name: getEmployeeNames
          input: { employeeIds: list of string }
          output: "map of employeeId to name"
          errors: [upstream-unavailable]
        - name: listApproverCandidates
          input: { departmentId: string, q?: string }
          output: "list of { employeeId, name, departmentId }  # 部門と上位部門の、物品要求承認のロールの人"
          errors: [upstream-unavailable]
        - name: isEligibleApprover
          input: { employeeId: string, departmentId: string }
          output: "boolean  # 指定した部門と上位部門に所属し、ロールを持つか"
          errors: [upstream-unavailable]
    - name: ItemPort
      operations:
        - name: searchItems
          input: { q?: string, category?: string, page: integer }
          output: "list of { itemId, name, category, unit, identifier }"
        - name: getItemNames
          input: { itemIds: list of string }
          output: "map of itemId to { name, unit, status }  # status は active か inactive（U2 の機能の設計 BR10.13）"
          errors: [item-not-found]
  test-doubles:
    - 複数のワークフロー、複数の承認者
    - 受け付け停止のワークフロー
    - 申請者が承認者に含まれる場合、承認者が0人になる場合
    - 多数の候補を返す物品の検索
    - 人事の情報の代わり（複数の部門と上位部門、ロールの有無、氏名、メールアドレス、チャットの識別子）と、読めない状態（upstream-unavailable）を返すもの
```

U1 が、HrDirectoryPort の形と、テスト用の代わり（読めない状態を含む）を置く。U2（登録・更新する人の役割の確認）、U3（承認者の条件）、U4（申請者の氏名と所属部門）、U5（氏名と宛先）は、これと、実際の人事の情報の窓口（C5）を、同じ形で使う。 [unit-of-work: U1 責任]

## C5 外部を使う形（このサービスから見た、使う側の取り決め）

| 外部 | 使う Unit | 用途 | 取り決め |
|------|-----------|------|----------|
| EntraID | U1〜U6 | ログイン、資格の検証 | OpenID Connect の資格（Bearer トークン）を検証する。検証に失敗したときは 401 |
| 社員マスタ・組織情報（人事） | U3、U4、U5、U2 | 所属部門、役割、承認者の条件、氏名、メールアドレス、チャットの識別子 | 読むだけ。HrDirectoryPort（C4）の形で使う。画面からの同期の呼び出しは、読めないとき操作を中止し 503 を返す（自動の再試行は2回まで）。U5 の非同期の通知は、中止せず、間隔をあけて再試行し、失敗は記録して再送を待つ [Q4] |
| メール送信 | U5 | メールの通知 | 送信に失敗したときは、記録して再送を試みる |
| チャット | U5 | チャットの通知 | 送信に失敗したときは、記録して再送を試みる |

外部の具体的な仕組み（製品、API）は、後のステージで決める。 [assumption]

## 契約の持ち主の決まり

- 契約の持ち主は、提供する Unit である。C1 は、共通の決まり（認証、エラー、版番号、冪等キー）を U1 が持ち、各経路を U2、U3、U4 が持つ。C2、C3、C4 は U1 が持つ。 [assumption]
- 契約の変更は、項目の追加だけを許す。受け取る側は、知らない項目を無視する。 [Q3]
- 互換性を壊す変更（項目の削除、意味の変更）は、版を分けて（/v2 など）、一定期間、両方の版を残す。受け取る側が移れたことを確認してから、古い版を消す。 [Q3]
- C3 の出来事の種類や項目を増やす変更は、U1 の契約の変更として、U5、U6 と合意してから行う。 [unit-of-work: U1 責任]
- 同時操作は、申請の版番号（If-Match、ETag）で整合させる。承認、差し戻し、提出、再提出は、同じ冪等キー（Idempotency-Key）を繰り返しても、結果が変わらない。 [requirements: FR3.7][assumption]

## 未決の点

| Contract | Question | Blocks |
|----------|----------|--------|
| C3 | キューの具体的な仕組み（製品）と、sequence を申請ごとに採番する方法は、まだ決めていない | U1、U5、U6 |
| C2 | 申請の中身を提出の回ごとに固定する保管の方法（履歴の持ち方）は、まだ決めていない | U1、U4 |
| C5 | 人事の情報を読む具体的な API、メール、チャットの具体的な仕組みは、まだ決めていない | U3、U5 |
| C1 | 一覧の件数の区切り（20件）と、並べ替えの項目は案であり、確認していない | U4、U2 |
| C1 | 進行中の申請の承認者が条件を満たさなくなった場合の扱いは、要件の未決事項のまま | U3、U4 |
| C3 | 操作の記録の保管期間は、規程の確認が済んでいない | U6 |

## Sources

- Unit と依存関係: unit-of-work.md、unit-of-work-dependency.md
- 部品と実体: components.md
- 要件: requirements.md
- 質問への回答: contract-design-questions.md の Q1〜Q4

## Assumptions & Open Questions

- 契約を5つにする分け方と、持ち主の決まりは、私が置いた案であり、確認していない。 [assumption]
- 呼び出しの経路の一覧（/requests、/approvals など）と、エラーの種類の名前は、案であり、機能の設計のステージで詳しくする。 [assumption]
- 冪等キーと版番号（ETag）を使う形は、案であり、確認していない。 [assumption]
- 応答時間の目標（95%が3秒以内）は、非機能のステージで、各契約の応答の目標に落とす。 [requirements: NFR2]
- 外部の具体的な仕組み（キュー、メール、チャット、人事の情報の API）は、決まっていない。 [assumption]
