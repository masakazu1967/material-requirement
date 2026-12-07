# 業務の決まり: u1 動く薄い一式

U1（最初の Bolt。ログインから承認までを端から端まで動かす、最小の薄い一式）が守る決まりを、番号をつけて決める。U1 の範囲は、承認待ちと承認済みの2つの状態、承認者1人の固定のワークフロー、固定の物品数件である。差し戻し、取り下げ、再提出、連続操作、同時操作の細かい整合は、U4 が足す。

## 参照元

- 受け入れ基準は、ストーリーにある。U1 が答える基準は、U1 に割り当てた9つのストーリーのものである。 [stories: US1.1、US1.2、US1.3、US2.1、US2.2、US2.3、US3.1、US6.2、US6.3][unit-of-work-story-map: 対応表]
- 状態の遷移は、要件にある。 [requirements: 申請の状態の遷移]
- 誤りの種類と返し方は、契約にある。 [contract-summary: C1 エラーの扱い]
- 出来事の取り決めと、申請の中身を読む窓口は、契約と Unit の定義にある。 [contract-summary: C2、C3][unit-of-work: U1 責任]
- 契約 C4（承認ワークフローと物品の窓口、テスト用の代わり）は、コードの生成の範囲であり、この資料の決まりには含めない。 [contract-summary: C4]
- 入力の上限、数量、単位、状況の名前は、質問への回答による。 [Q1][Q2][Q3][Q4][Q5][F1][F2]
- 個人情報の扱いは、要件にある。 [requirements: NFR5、NFR6]

## 決まりの一覧（機械が読める形）

```yaml
rules:
  - id: BR1.1
    statement: "工事番号は必須で、前後の空白を除いた1文字以上10文字以下の文字列とする。"
    category: validation
    applies_to: Request.constructionNumber
    trigger: 申請を提出するとき
    logic: "IF 前後の空白を除いた工事番号が空、または10文字を超える THEN 提出を拒否する。ELSE 空白を除いた値を保存する。"
    violation: "400 validation。errors に constructionNumber と、直し方（1〜10文字）を、日本語と英語で返す。申請は作られない。入力済みの内容は、画面が残す。"
    source: [FR1.1, FR1.4, AC1.1.1, AC1.1.2]

  - id: BR1.2
    statement: "希望納期は必須で、日付だけとし、過去の日付も受け付ける。"
    category: validation
    applies_to: Request.desiredDeliveryDate
    trigger: 申請を提出するとき
    logic: "IF 希望納期が空、または日付として読めない THEN 提出を拒否する。ELSE 日付をそのまま保存する（今日より前でもよい）。"
    violation: "400 validation。errors に desiredDeliveryDate と、直し方（日付を入力）を返す。"
    source: [FR1.1, FR1.4, AC1.1.1]

  - id: BR1.3
    statement: "明細は1行以上100行以下とする。"
    category: validation
    applies_to: Request.lines
    trigger: 申請を提出するとき、画面で明細に行を足すとき
    logic: "IF 明細が0行 THEN 提出を拒否する。IF 明細が100行を超える THEN 提出を拒否し、画面は101行目を足せないようにする。"
    violation: "400 validation。errors に lines と、直し方（物品の追加が必要、または100行まで）を返す。申請は作られない。"
    source: [FR1.2, FR1.4, AC1.2.4]

  - id: BR1.4
    statement: "数量は 0.01 以上 99999.99 以下で、小数点以下は2桁までとする。"
    category: validation
    applies_to: RequestLine.quantity
    trigger: 明細に行を足すとき、申請を提出するとき
    logic: "IF 数量が数として読めない、0.01 未満、99999.99 を超える、または小数点以下が3桁以上 THEN 行を足さない、または提出を拒否する。ELSE 数量を保存する。"
    violation: "400 validation。errors に lines の該当の行の quantity と、直し方（0.01〜99999.99、小数点以下2桁まで）を返す。"
    source: [FR1.2, FR1.4, AC1.2.3, F1]

  - id: BR1.5
    statement: "明細の行は、登録済みの物品を選び、数量を指定して足す。物品の名前と単位を、その行に写す。同じ物品を2回足したときは、別の行として持つ。"
    category: policy
    applies_to: RequestLine
    trigger: 明細に行を足すとき
    logic: "WHEN 物品を選び、数量を指定して追加する THEN 物品名、単位、数量を持つ行を、明細の末尾に足す。既に同じ物品の行があっても、別の行として足す。"
    violation: "物品が選ばれていないときは、行を足さず、物品の選択が必要と、画面に示す。"
    source: [FR1.2, AC1.2.1, AC1.2.2, Q3]

  - id: BR1.6
    statement: "提出のとき、明細の物品がすべて存在することを確かめ、その時点の物品名と単位を、明細に写す。"
    category: constraint
    applies_to: RequestLine.itemId
    trigger: 申請を提出するとき
    logic: "IF 明細のいずれかの物品が、物品の窓口で見つからない THEN 提出を拒否する。ELSE 物品名と単位を明細へ写して保存する。"
    violation: "400 validation。errors に該当の行の itemId を返す。申請は作られない。"
    source: [FR1.2, FR2.2]

  - id: BR2.1
    statement: "提出のとき、承認ワークフローを1つ選ぶことが必須である。"
    category: validation
    applies_to: Request.workflowId
    trigger: 申請を提出するとき
    logic: "IF ワークフローが選ばれていない THEN 提出を拒否する。IF 選ばれたワークフローが見つからない THEN 404 workflow-not-found を返す。IF 受け付け停止 THEN 409 workflow-stopped を返す。"
    violation: "400 validation（選択が必要）、404 workflow-not-found、409 workflow-stopped。申請は作られない。"
    source: [FR1.6, FR11.2, AC1.3.3]

  - id: BR2.2
    statement: "選べるワークフローは、U1 では、設定で固定した受け付け中の1つであり、申請者の部門を問わず、選択肢に出す。"
    category: policy
    applies_to: WorkflowPort.listAvailableWorkflows
    trigger: 申請の入力画面で、ワークフローの選択肢を取得するとき
    logic: "THEN 固定のワークフロー1つを、名前と受け付けの状態とともに返す。部門による絞り込みは、U3 が足す。"
    violation: "固定のワークフローが設定にないときは、起動時の設定の誤りとして、起動を失敗させる。"
    source: [FR1.6, "unit-of-work: U1 責任"]

  - id: BR2.3
    statement: "提出のとき、選んだワークフローに登録された承認者の全員（1人以上5人以下）を、その申請の承認者として、承認の決定（未決）に写す。"
    category: policy
    applies_to: ApprovalDecision
    trigger: 申請を提出するとき
    logic: "WHEN 提出が成立する THEN 選んだワークフローの承認者ごとに、提出の回 1 の承認の決定を、結果「未決」で作る。申請の状態は「承認待ち」にする。"
    violation: "承認者の数が0人になる提出は BR2.5 で拒否する。6人以上が登録されているワークフローは、設定の誤りとして、起動時に失敗させる。"
    source: [FR1.3, AC1.3.2]

  - id: BR2.4
    statement: "申請者自身が承認者に登録されているときは、その申請の承認者から除く。"
    category: policy
    applies_to: ApprovalDecision.approverId
    trigger: 申請を提出するとき
    logic: "IF 承認者の中に申請者がいる THEN その人を除いた承認者だけを、承認の決定に写す。"
    violation: "除いた人には、承認待ちの一覧に出さない。"
    source: [FR1.3, AC1.3.4]

  - id: BR2.5
    statement: "申請者を除いた承認者が0人になるときは、提出を拒否する。"
    category: constraint
    applies_to: Request
    trigger: 申請を提出するとき
    logic: "IF 申請者を除いた承認者が0人 THEN 提出を拒否する。承認の決定が0件のまま承認済みになることはない。"
    violation: "409 conflict ではなく 400 validation。errors に workflowId と、承認者がいないことを、日本語と英語で返す。申請は作られない。"
    source: [FR1.3, AC1.3.5]

  - id: BR3.1
    statement: "提出が成立したとき、申請は「承認待ち」になり、提出の回は 1、版番号は 1、最初の提出の日時と最新の提出の日時は、提出の日時になる。同じ取引の中で、出来事 submitted を、送信待ちの出来事として保存する。"
    category: policy
    applies_to: Request
    trigger: 提出が成立したとき
    logic: "THEN 申請、明細、承認の決定、出来事 submitted（宛先は承認者の全員、sequence は 1）を、1つの取引で保存する。どれかが失敗したら、すべて保存しない。"
    violation: "保存に失敗したときは、申請は作られず、出来事も残らない。画面には、もう一度の操作を促す。"
    source: [FR1.3, NFR1]

  - id: BR3.2
    statement: "提出と承認は、同じ冪等キーで繰り返しても、結果が変わらない。"
    category: constraint
    applies_to: IdempotencyRecord
    trigger: 提出または承認の呼び出しを受けたとき
    logic: "IF （操作する人、冪等キー）の記録がなく THEN 記録を inProgress で作って処理する。処理が成功したとき、状態の保存と同じ取引の中で、記録を done にし、返す結果を持つ。処理が失敗したときは、記録も残さず、同じキーで再試行できる。IF 記録があり done THEN 先の結果と同じ結果を返す。IF 記録があり inProgress THEN 409 request-in-progress と Retry-After を返す。IF 同じキーが、別の操作や別の申請に使われた THEN 400 validation で拒否する。"
    violation: "冪等キーがない呼び出しは、400 validation で拒否する。"
    source: ["contract-summary: 契約の持ち主の決まり"]

  - id: BR3.3
    statement: "申請の状況は、仮の名前を正式として、日本語は 承認待ち、承認済み、差し戻し、取り下げ、英語は Pending approval、Approved、Returned、Withdrawn で表示する。名前は、画面の文言として分けて持つ。"
    category: policy
    applies_to: Request.status
    trigger: 状況を画面に出すとき
    logic: "THEN 状態の値（pending、approved、returned、withdrawn）を、選ばれた言語の名前に変えて出す。"
    violation: "対応する名前がない値は、値をそのまま出さず、エラーとして記録する。"
    source: [FR5.2, Q5]

  - id: BR4.1
    statement: "承認できるのは、その申請の、その提出の回で、結果が「未決」の承認の決定を持つ承認者だけである。"
    category: authorization
    applies_to: ApprovalDecision
    trigger: 承認の呼び出しを受けたとき
    logic: "IF 呼び出した人が、その申請の現在の提出の回の承認者でない THEN 拒否する。承認者でも、既に自分の決定が済んでいるとき、または申請が承認待ちでないときは、BR4.4 の状態の判定（409）で拒否する。"
    violation: "403 forbidden。申請の状況は変わらない。存在しない申請の識別子は 404 を返す。存在しても、見る権利がない人には 403 を返す（存在は隠さない。社内の利用者だけの前提）。"
    source: [FR3.6, NFR5]

  - id: BR4.2
    statement: "承認者が承認すると、その承認の決定は「承認」になる。承認の決定が、すべて「承認」になったとき、申請は「承認済み」になり、承認済みの日時が入る。それまでは「承認待ち」のままである。"
    category: calculation
    applies_to: Request.status
    trigger: 承認が成立したとき
    logic: "WHEN 承認者が承認する THEN 承認の決定を「承認」にして、決定の日時を入れる。IF 現在の提出の回の承認の決定がすべて「承認」 THEN 申請の状態を「承認済み」にし、承認済みの日時を今にする。ELSE 状態は「承認待ち」のままにする。いずれも版番号を1つ増やす。"
    violation: "BR4.4 のとおり。"
    source: [FR3.3, AC2.3.1, AC2.3.2]

  - id: BR4.3
    statement: "承認者同士に上下はなく、どの順番で承認しても、結果は同じである。"
    category: constraint
    applies_to: Request
    trigger: 承認が成立したとき
    logic: "THEN 結果は、承認した人の順番によらず、「全員が承認したときに限って承認済み」で決まる。"
    violation: "（違反はなく、結果の同値を保つ）"
    source: [FR3.3, AC2.3.3]

  - id: BR4.4
    statement: "承認は、申請が「承認待ち」のときだけ受け付ける。状態が許さないときは 409、版番号が合わないが状態は許すときは 412 で拒否する。判定の順は、資格と権限、入力、状態、版番号である。"
    category: constraint
    applies_to: Request.status、Request.version
    trigger: 承認の呼び出しを受けたとき
    logic: "IF 申請が「承認待ち」でない、または呼び出した人の決定が既に「承認」 THEN 409 conflict（現在の状態と、変えた人の氏名を返す。氏名は、最後に状態を変えた人の識別子から、人事の情報を読んで得る。読めないときは、氏名を省き、識別子なしで現在の状態だけを返す）。ELSE IF If-Match の版番号が現在の版番号と違う THEN 412 stale-version。ELSE 承認を処理する。"
    violation: "409 conflict または 412 stale-version。申請の状況は変わらない。"
    source: [FR3.7, "contract-summary: エラーの優先"]

  - id: BR4.5
    statement: "承認が成立するたびに、同じ取引の中で出来事 approved を保存する。最後の承認者の承認では、approved のあとに、連続する通し番号で fullyApproved を、同じ取引で保存する。"
    category: policy
    applies_to: OutboxEvent
    trigger: 承認が成立したとき
    logic: "THEN 承認の決定と申請の更新と出来事 approved（宛先は空）を、1つの取引で保存する。IF 申請が承認済みになった THEN 続けて fullyApproved（宛先は申請者）を、sequence を1つ増やして、同じ取引に含める。"
    violation: "取引が失敗したときは、承認の決定も、出来事も残らない。"
    source: [FR10, "contract-summary: C3"]

  - id: BR5.1
    statement: "承認待ちの一覧には、呼び出した人が、現在の提出の回で結果が「未決」の承認者になっている、承認待ちの申請だけを出す。各行に、申請者の氏名、工事番号、1行目の物品名、物品数（明細の行数）、希望納期、版番号を含める。並びは、希望納期の近い順で、同じ日は、最初の提出の日時の古い順、次に申請の識別子の順とする。"
    category: policy
    applies_to: Request
    trigger: 承認待ちの一覧を開くとき
    logic: "THEN 条件に合う申請を、20件ごとに、上の並びで返す。氏名は、人事の情報を読んで取得する。"
    violation: "人事の情報が読めないときは、BR6.4 のとおり、操作を中止して 503 を返す。"
    source: [FR3.1, FR4.3, AC2.1.1]

  - id: BR5.2
    statement: "承認待ちの申請がないときは、承認待ちの申請がないことを表示する。"
    category: policy
    applies_to: 承認待ちの一覧
    trigger: 承認待ちの一覧が空のとき
    logic: "THEN 空の一覧と、承認待ちの申請がないことを示す文を返す。読み込みの失敗とは別の表示にする。"
    violation: "（違反はなく、空と失敗を区別する）"
    source: [FR3.1, AC2.1.2]

  - id: BR5.3
    statement: "申請の内容（申請者の氏名、工事番号、希望納期、すべての明細の物品名、単位、数量）は、その申請の申請者と、その申請の承認者だけが見られる。"
    category: authorization
    applies_to: Request
    trigger: 申請の詳細を開くとき
    logic: "IF 呼び出した人が、申請者でも、その申請の承認者でもない THEN 拒否する。ELSE ヘッダと全明細を返す。"
    violation: "403 forbidden。内容は返さない。"
    source: [FR3.2, FR3.6, AC2.2.1]

  - id: BR5.4
    statement: "自分の申請の一覧には、呼び出した人が申請者の申請を、最初の提出の日時の新しい順に出す。各行に、申請日、工事番号、1行目の物品名、物品数、希望納期、状況を含める。"
    category: policy
    applies_to: Request
    trigger: 自分の申請の一覧を開くとき
    logic: "THEN 呼び出した人の申請を、20件ごとに返す。同じ日時は、申請の識別子の順にする。状況は BR3.3 の名前で出す。"
    violation: "他人の申請は出さない。"
    source: [FR5.1, AC3.1.1]

  - id: BR5.5
    statement: "自分の申請が1件もないときは、申請がないことと、新しい申請への導線を表示する。"
    category: policy
    applies_to: 自分の申請の一覧
    trigger: 自分の申請の一覧が空のとき
    logic: "THEN 空の一覧と、申請がないことを示す文と、新しい申請への導線を返す。読み込みの失敗とは別の表示にする。"
    violation: "（違反はなく、空と失敗を区別する）"
    source: [FR5.1, AC3.1.2]

  - id: BR6.1
    statement: "ログインしていない人は、どの画面と機能も使えない。権限の確認は、サーバー側で行う。"
    category: authorization
    applies_to: すべての呼び出し
    trigger: 呼び出しを受けたとき
    logic: "IF EntraID の資格がない、検証に失敗した、または期限切れ THEN 拒否する。"
    violation: "401 unauthenticated。画面は、入力を保管して、ログインへ移す（保管と復元は U4 が完成させる）。"
    source: [FR8, NFR5, AC6.3.2]

  - id: BR6.2
    statement: "利用者が社内のアカウントで、サービスを開いたときは、シングルサインオンでログインでき、氏名と所属部門は、社員マスタ・組織情報から取得して表示する。"
    category: policy
    applies_to: 利用者
    trigger: サービスを開いたとき
    logic: "WHEN 資格の検証が通る THEN 従業員の識別子で、人事の情報から氏名と所属部門を読み、画面に表示する。"
    violation: "BR6.3、BR6.4 のとおり。"
    source: [FR8, AC6.3.1]

  - id: BR6.3
    statement: "社員マスタ・組織情報に存在しない人は、ログインできても、サービスを利用できない。"
    category: authorization
    applies_to: 利用者
    trigger: 人事の情報に従業員がいないとき
    logic: "IF 資格は有効だが、従業員の識別子が、人事の情報にない THEN 利用を拒否する。"
    violation: "403 not-an-employee。画面は「利用できません」を表示する。"
    source: [FR8, AC6.3.3]

  - id: BR6.4
    statement: "人事の情報が読めないときは、その操作を中止し、状態を変えない。画面からの同期の呼び出しは、自動の再試行を2回までにして、それでも読めないときは 503 を返す。"
    category: constraint
    applies_to: HrDirectoryPort の呼び出し
    trigger: 人事の情報の読み取りが失敗した、または時間切れになったとき
    logic: "IF 人事の情報が読めない THEN 再試行は、間隔をあけて2回まで。IF それでも読めない THEN 操作を中止する。古い値で続けない。"
    violation: "503 upstream-unavailable。画面は「しばらくしてからもう一度」を表示する。"
    source: ["contract-summary: C5 と契約の Q4"]

  - id: BR7.1
    statement: "U1 の画面（画面1〜4の最小の版）の文言は、日本語と英語で表示でき、切り替えられる。"
    category: policy
    applies_to: 画面1〜4（U1 の範囲）
    trigger: 言語を切り替えたとき
    logic: "THEN 画面の文言、エラーの文、状況の名前を、選ばれた言語で表示する。"
    violation: "対応する文言がないときは、日本語を出し、欠けを記録する。"
    source: [FR9, AC6.2.1]

  - id: BR7.2
    statement: "U1 の画面のすべての操作（申請の入力から承認まで）は、キーボードだけでできる。"
    category: policy
    applies_to: 画面1〜4（U1 の範囲）
    trigger: キーボードだけで操作するとき
    logic: "THEN 入力、選択、提出、承認が、フォーカスの移動と Enter、Esc で完結する。"
    violation: "マウスでしかできない操作を作らない。"
    source: [FR9.1, NFR7, AC6.2.2]

  - id: BR7.3
    statement: "申請の状況は、色だけでなく、文字でも示す。"
    category: policy
    applies_to: 状況の表示
    trigger: 状況を表示するとき
    logic: "THEN BR3.3 の名前の文字を、必ず出す。色は、補助とする。"
    violation: "色だけの表示を作らない。"
    source: [FR9, NFR7, AC6.2.3]

  - id: BR7.4
    statement: "スマートフォンの画面では、一覧と操作を、縦に1列で並べる。"
    category: policy
    applies_to: 画面1〜4（U1 の範囲）
    trigger: 画面の幅が狭いとき
    logic: "THEN 一覧と操作を、縦に1列で並べる。"
    violation: "横にスクロールしないと操作できない配置にしない。"
    source: [FR9, AC6.2.4]

  - id: BR6.5
    statement: "ログインした人の役割（承認者か、管理者か）は、U1 では、固定のワークフローの承認者に登録された人を承認者とし、管理者は、設定で指定した従業員の識別子の一覧とする。"
    category: policy
    applies_to: "/me の応答"
    trigger: ログインした人の氏名、所属部門、役割を求められたとき
    logic: "THEN 従業員の識別子が、固定のワークフローの承認者にあれば承認者、設定の管理者の一覧にあれば管理者として返す。人事の情報のロールによる判定は、U3 が足す。"
    violation: "設定が読めないときは、起動を失敗させる。"
    source: [FR8, "unit-of-work: U1 責任"]

  - id: BR9.1
    statement: "申請の中身を読む窓口（契約 C2）は、U1 が形と最小の実装を持つ。提出の回ごとに、その回の項目、明細、承認者ごとの決定を固定して返し、識別子（applicantId、approverId）だけを返す。読むだけで、状態を変えない。"
    category: constraint
    applies_to: 申請の中身を読む窓口
    trigger: U5 または U6 が、requestId と submissionRound を渡して読むとき
    logic: "THEN その回の、ヘッダ、明細（物品名、単位、数量）、承認者ごとの決定（結果、理由、日時）を返す。氏名、メールアドレス、チャットの識別子は含めない。U1 の回は 1 だけである。"
    violation: "見つからない申請や回は 404 を返す。サーバーの内側からの呼び出しだけを受け付け、画面からの呼び出しは拒否する。"
    source: ["contract-summary: C2", "unit-of-work: U1 責任"]

  - id: BR8.1
    statement: "出来事の取り決めは、U1 が定め、後の Unit は、種類や項目を変えない。出来事は、eventId、sequence、種類、requestId、submissionRound、actorId、recipientIds、occurredAt を持ち、氏名、メールアドレス、チャットの識別子、差し戻しの理由、物品名などの中身は含めない。"
    category: constraint
    applies_to: OutboxEvent
    trigger: 出来事を保存するとき
    logic: "THEN 種類は6つ（submitted、resubmitted、approved、returned、fullyApproved、withdrawn）に限り、項目は上のものに限る。U1 が出すのは、submitted、approved、fullyApproved である。"
    violation: "定めにない種類、項目を持つ出来事は、保存しない。"
    source: ["contract-summary: C3", "unit-of-work: U1 責任", NFR6]

  - id: BR8.2
    statement: "状態の変更と、出来事の保存は、同じ取引の中で行い、片方だけが残ることはない。"
    category: constraint
    applies_to: Request、OutboxEvent
    trigger: 提出または承認が成立したとき
    logic: "THEN 状態の更新と出来事の追加を、1つの取引にまとめる。取引の外へ送る処理は、保存済みの出来事を、少なくとも1回、渡す。"
    violation: "取引が失敗したときは、状態も出来事も、もとのままである。"
    source: ["decisions: ADR-006", FR10]
```

## 決まりの要約

| ID | 区分 | 内容 | 元 |
|----|------|------|----|
| BR1.1 | validation | 工事番号は必須で、1〜10文字 | FR1.1 |
| BR1.2 | validation | 希望納期は必須で、日付だけ。過去も可 | FR1.1 |
| BR1.3 | validation | 明細は1〜100行 | FR1.2 |
| BR1.4 | validation | 数量は 0.01〜99999.99、小数点以下2桁まで | FR1.2 |
| BR1.5 | policy | 物品を選び、数量を指定して行を足す。同じ物品は別の行 | FR1.2 |
| BR1.6 | constraint | 提出のとき、物品の存在を確かめ、名前と単位を写す | FR1.2、FR2.2 |
| BR2.1 | validation | ワークフローの選択が必須 | FR1.6 |
| BR2.2 | policy | U1 の選べるワークフローは、固定の1つ | FR1.6 |
| BR2.3 | policy | 承認者を承認の決定に写す（未決） | FR1.3 |
| BR2.4 | policy | 申請者を承認者から除く | FR1.3 |
| BR2.5 | constraint | 承認者が0人なら提出を拒否 | FR1.3 |
| BR3.1 | policy | 提出の効果と出来事 submitted | FR1.3 |
| BR3.2 | constraint | 冪等キーで、繰り返しても結果が変わらない | 契約 |
| BR3.3 | policy | 状況の名前（日本語、英語） | FR5.2 |
| BR4.1 | authorization | 承認できるのは、未決の承認者だけ | FR3.6 |
| BR4.2 | calculation | 全員の承認で承認済み | FR3.3 |
| BR4.3 | constraint | 承認の順番によらない | FR3.3 |
| BR4.4 | constraint | 承認待ちのときだけ承認。409 と 412 | FR3.7 |
| BR4.5 | policy | 出来事 approved と fullyApproved | FR10 |
| BR5.1 | policy | 承認待ちの一覧の項目と並び | FR3.1 |
| BR5.2 | policy | 承認待ちが空のとき | FR3.1 |
| BR5.3 | authorization | 内容を見られるのは、申請者と承認者だけ | FR3.2 |
| BR5.4 | policy | 自分の申請の一覧の項目 | FR5.1 |
| BR5.5 | policy | 申請が空のとき | FR5.1 |
| BR6.1 | authorization | ログインしていなければ拒否 | FR8 |
| BR6.2 | policy | 氏名と所属を人事の情報から表示 | FR8 |
| BR6.3 | authorization | 人事の情報にいない人は利用できない | FR8 |
| BR6.4 | constraint | 人事の情報が読めないときは中止して 503 | 契約 |
| BR7.1 | policy | 日本語と英語 | FR9 |
| BR7.2 | policy | キーボードだけで操作 | FR9.1 |
| BR7.3 | policy | 状況を文字でも示す | NFR7 |
| BR7.4 | policy | スマートフォンは縦に1列 | FR9 |
| BR6.5 | policy | 役割の決め方（U1 は設定） | FR8 |
| BR9.1 | constraint | 申請の中身を読む窓口（契約 C2） | 契約 |
| BR8.1 | constraint | 出来事の取り決め | 契約 |
| BR8.2 | constraint | 状態の変更と出来事を同じ取引で保存 | ADR-006 |

## 決まりの穴の確認（corner-checklist）

- 空の一覧と読み込みの失敗を、別の表示にする（BR5.2、BR5.5）。
- 同じ操作の繰り返しは、冪等キーで1回にする（BR3.2）。
- 同時の承認は、版番号と状態で整合させる（BR4.4）。本格的な同時操作の試験は、U4 が行う。
- 人事の情報が読めないときは、古い値で続けず、中止する（BR6.4）。
- 通知の文面と出来事には、個人情報を入れない（BR8.1）。
- 権限は、サーバー側で、その申請ごとに確認する（BR4.1、BR5.3、BR6.1）。

## Sources

- 受け入れ基準: stories.md の U1 の9ストーリー
- 状態の遷移とエラー: requirements.md、contract-summary.md
- 出来事と窓口: contract-summary.md の C2、C3、unit-of-work.md
- 質問への回答: functional-design-questions.md の Q1〜Q5、F1、F2

## Assumptions & Open Questions

- 決まりの番号の区切りと、決まりの粒度は、私が置いた案であり、確認していない。 [assumption]
- BR2.5 の拒否を、400 validation とした。契約は、409 と 400 を区別して使っている。承認者がいない提出は、入力の誤りとして扱う案であり、U3、U4 の設計で見直せる。 [assumption]
- 一覧の件数の区切り（20件）は、契約の案をそのまま使った。 [contract-summary: 未決の点][assumption]
- 冪等キーの記録を持つ期間は、決めていない。 [assumption]
