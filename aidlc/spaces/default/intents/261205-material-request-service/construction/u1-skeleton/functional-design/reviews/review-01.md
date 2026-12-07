## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-07
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major（blocking） | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/entities.md > Request の version の note と constraints、および rules.md > BR4.2、functional-spec.md > W3 手順5 | entities.md は「version は状態が変わるときに限って増える」としている。一方、BR4.2 と W3 は、一部の承認者が承認しただけで状態が「承認待ち」のままでも、版番号を1つ増やすとしている。2人以上の承認者がいる申請では、実装者がどちらに従うか推測することになる。増やさないと、承認者 B が古い画面のまま承認したときに 412 が出ず、画面の内容が古いことを検出できない。 | 版番号は「承認の決定を含む申請の更新のたびに増える」に統一する。entities.md の version の note と constraint を、BR4.2 に合わせて直す。 | New |
| R-02 | Major（blocking） | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/rules.md > BR4.1 と BR4.4、functional-spec.md > 申請の状態の遷移の表（承認済み → 承認は 409） | BR4.1 は「結果が未決の決定を持つ承認者だけが承認できる。既に承認済みの人は 403」としている。判定の順は、権限、状態、版番号の順である。U1 の承認者は1人なので、その人が承認して「承認済み」になったあと、別の画面などで承認を重ねて呼ぶと、その人の決定は未決でないため、BR4.1 で 403 になる。遷移の表と BR4.4 は同じ場面で 409（現在の状態と、変えた人の氏名）を返すとしており、契約の「先に確定された側へ理由を届ける」とも食い違う。 | BR4.1 の拒否の条件を「その申請の現在の提出の回の承認者でない」だけにする。「既に承認済み」は、権限の判定ではなく、BR4.4 の状態の判定（409）に移す。その人が、承認待ちの申請で自分の決定を済ませている場合の応答（409 か 403）も明記する。 | New |
| R-03 | Major（blocking） | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/functional-spec.md（参照元と Sources に C2 がない）、rules.md（C2 の決まりがない） | U1 は契約 C2（申請の中身を読む窓口）の持ち主で、unit-of-work.md の U1 責任にも「窓口の定義と最小の実装」とある。機能の設計には、この窓口の決まりが一つもない。提出の回ごとの内容の固定、識別子だけを返し氏名を含めないこと、読むだけであること、見つからないときの 404 を、どの BR も扱っていない。参照元と Sources は C1、C3、C4、C5 だけを挙げている。U5 と U6 はこの形を前提に進むため、U1 で決めておかないと後の Unit が推測することになる。 | C2 の決まり（読むだけ、提出の回で固定、識別子だけ、見つからなければ 404）を BR として加え、参照元に C2 を挙げる。U1 が C2 を最小の形（提出の回 1 だけ）でどこまで実装するかも書く。C4 の窓口とテスト用の代わり（6種類の出来事の見本を含む）の扱いは、「U1 の機能の設計の範囲外とし、コードの生成で扱う」と一言明記する。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/rules.md > BR3.2、entities.md > IdempotencyRecord、functional-spec.md > W2 手順6 | BR3.2 は「記録を inProgress で作ってから処理する」とある。W2 手順6 は、冪等キーの記録を「完了」で、1つの取引の中で保存するとある。inProgress の記録がいつ見えるようになるか、処理が 400 などで失敗したとき記録がどうなるか、決まっていない。失敗後も inProgress が残ると、同じキーの再送が 409 request-in-progress を返し続ける。また、一意の組は（actorId、キー）で、operation を含まないため、同じ人が同じキーを提出と承認に使うと衝突する。承認の再送で同じ結果を返すために必要な「新しい版番号」と requestId の保持も、承認では書かれていない。 | 記録の状態の移り方を一段落で書く（作る時点、成功で done、失敗で削除か失敗の結果を残すか）。一意の組に operation を含めるか、キーの使い回しを禁じるかを決める。承認の再送で返す結果（新しい版番号）を、記録に持たせるか決める。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/functional-spec.md > W2 手順5 | 検査の順で、承認者の人数（BR2.5、400）が、ワークフローの受け付け停止（409）の後にある。契約は「入力の誤り（400）が状態の 409 より先」としている。ワークフローを取得してから承認者を数える必要があるため、順序そのものはやむを得ないが、契約との差が説明されていない。契約の POST /requests の応答には 404（workflow-not-found）も書かれていないが、エラーの表にはある。 | 「承認者の人数は、ワークフローの取得が前提なので 409 の後になる」と注記する。404 の応答が OpenAPI に欠けている点は、契約の持ち主（U1）の修正として、記録しておく。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/rules.md > BR4.4（409 の changedByName）、entities.md > Request | 409 は「変えた人の氏名」を返すとするが、誰が最後に状態を変えたかを持つ属性が Request にない。最後の OutboxEvent の actorId から求められるが、書かれていない。氏名の取得で人事の情報が読めないときの 409 の返し方（503 になるのか、氏名なしか）も未定である。 | 出どころ（最後の状態を変えた出来事の actorId）を書く。人事の情報が読めないときは、氏名を省いて 409 を返すか、503 とするかを一行で決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/functional-spec.md > W1 手順4、rules.md > BR6.2 | `/me` が「役割（承認者か、管理者か）」を返すとするが、HrDirectoryPort.getEmployee の出力には役割がない。U1 で承認者かどうかをどう決めるか（固定のワークフローの承認者かどうか、など）が書かれていない。画面3 の出し分けに関わる。 | U1 での役割の決め方を一行で決める（例: 固定のワークフローの承認者に含まれるかで判定。管理者は U1 では使わない）。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/rules.md > BR4.1 の violation、BR5.3 | 申請が見つからない、または権利がない場合を「404 または 403」としている。どちらかに決まっておらず、存在を隠す意図と、BR5.3 の「403」が噛み合わない。 | 404 に統一するか、403 に統一するかを決める（契約の `GET /requests/{id}` は両方を持つ）。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/domain-design/components.md > MaterialRequest > OutboxEvent の attributes | entities.md の OutboxEvent は sequence と submissionRound を持つ。契約 C3 の定めとも合う。しかし components.md の OutboxEvent の attributes には、この2つがない。数量の変更の際、components.md の RequestLine と Item は直されているが、この差は残っている。 | components.md の OutboxEvent の attributes に sequence と submissionRound を加える。または、entities.md が部品の一覧の上位集合であることを、明記する。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/functional-design/traceability.json > AC1.1.1 | AC1.1.1（ヘッダの内容が保持され、明細の入力に進める）を BR1.2 だけに対応づけているが、BR1.2 は希望納期の検査であり、「保持して明細へ進む」を扱っていない。保持の決めは W2 手順2 の流れにしかない。 | AC1.1.1 の対応先に BR1.1 も加える。または、「ヘッダの保持は画面の動きであり、W2 が元」と備考を足す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| YAML 構文の確認（entities.md、rules.md の fenced block を yaml.safe_load で読んだ） | PASS: entities 8件、rules 34件。ID の重複なし。全ての rule に statement、category、trigger、logic、violation、source がある | 構文と必須項目に問題はない |
| traceability.json の JSON 構文 | PASS | 構文に問題はない |
| 受け入れ基準の網羅（stories.md の U1 の9ストーリー、27件の AC と traceability.json の upstream_ids の突き合わせ） | PASS: 27件すべてが OK か N/A。N/A の AC1.3.1 は u3、AC2.2.2 は u4 で、story-map の該当行（US1.3 は U1;U3;U4、US2.2 は U1;U4）にいる | 引き渡し先は、story-map と矛盾しない |
| BR の対応づけ（順方向と逆方向の和集合） | PASS: BR1.1〜BR8.2 の34件がすべて、順方向か reverse のどちらかにある | 孤立した BR はない |
| 数量と単位の変更の整合（requirements FR1.1、FR1.2、stories AC1.2.3、components RequestLine と Item、contract の SubmitRequest と ItemPage、mockups、unit-of-work U2） | PASS: 0.01〜99999.99、小数点以下2桁、工事番号 1〜10、明細 100行、単位の持ち方が、すべて一致している | 変更の波及に漏れはない。OutboxEvent の2項目は components.md に残る差（Minor に記載） |
| 契約との整合（エラーの種類、409 と 412 の順、出来事の種類と並び） | 一部の不整合: エラーの種類、出来事の種類、sequence（approved の次が fullyApproved）、宛先は一致。BR4.1 の 403 が 409 の判定を妨げている | Major 2件目と Minor の指摘のとおり |

### Summary

構文、AC の網羅、数量と単位の波及、契約の出来事の定めとの整合は問題ありません。ただし、版番号の増え方の食い違い、BR4.1 が 409 の判定を先に潰す点、U1 が持つ契約 C2 の決まりの欠落の3件は、実装者が推測せざるをえない設計の穴で、いずれも小さな修正で直せます。この3件を直せば READY に近づきます。

**NOT-READY**
