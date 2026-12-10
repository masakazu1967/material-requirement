## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-10T09:21:27Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/functional-design/functional-spec.md > 契約の変更（ItemInput の status）、rules.md > BR10.7 | 契約に足した ItemInput.status は「省略は active」である。更新（PUT）は全項目を保存する決まり（BR10.7）なので、使用停止の物品を、status を付けずに更新すると、黙って使用中に戻ってしまう。更新で status を省略したときの意味が、どの資料にも書かれていない。 | 更新（PUT）では status を必須にするか、省略したときは今の状態を保つと決め、契約の ItemInput の注記と BR10.7 に書く。「停止中の物品の名前だけ直す」例を、振る舞いの例に加える。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/functional-design/rules.md > BR10.5、決まりの穴の確認 / functional-spec.md > W2 手順7 | 「二重の押下でも、確認が出て、1件になる」と書いているが、成り立つのは、1つ目の登録が確定したあとに2つ目が届く場合だけである。ほぼ同時に届いた2件の登録は、どちらも「同名なし」と判定されて、2件とも登録できる。「それでも登録」を付けた再送が重なったときも、再度の確認はなく、重複が増える。重複防止の保証が、決まりの範囲を超えている。 | 同時の登録に対する保証の範囲を決めて書く（例: 重複の確認は、最善の努力であり、同時の登録は許す。または、冪等キーなど、同じ操作の再送を見分ける仕組みを契約に足す）。穴の確認の記述を、その範囲に合わせて直す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/functional-design/rules.md > BR10.1、末尾の Assumptions | 部品の一覧（ItemCatalog）は「登録・更新は要求者と管理者だけ」とするが、BR10.1 は、人事の情報にいる従業員なら誰でも登録・更新できるとしている。承認者だけの人も含み、権限が広がる。案として明記されているが、確認されていない。 | ゲートで、権限を広げてよいか、人に確認する。広げないなら、ロールを検査する決まりに直す。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/functional-design/rules.md > BR10.14、functional-spec.md > W5 | 画面8から画面6へ移り、登録後に画面2へ戻って、元の行へ物品を入れる流れの、画面間の受け渡し（戻り先、登録した物品の識別子の渡し方）が決まっていない。保管と復元は画面2、つなぎは U4 の責任（unit-of-work の U4）だが、U2 の決まりの文が、その役割を「画面は」と曖昧に書いている。 | W5 と BR10.14 に、U2 が画面6で提供するもの（登録後に返す物品の識別子など）と、U4 が画面2で行うこと（保管、復元、行への挿入）を分けて書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/functional-design/entities.md > UnitOfMeasure の constraints | 単位の一覧から外した単位を持つ物品は、状態だけを切り替える更新でも、単位を一覧のものへ直さないと保存できない。この扱いが、使用停止の物品の再開を妨げうることを、確認していない。 | 状態だけの更新のときは、単位の検査をしないか、する理由を、BR10.4 に書く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/functional-design/rules.md > BR10.9、BR10.10 | 部分一致の検索で、総件数（totalPages）を毎回求める。1万件以上で、先頭ページの応答（NFR2: 95%が3秒以内）を保てるかを、設計の段階で裏づけていない。穴の確認は「NFR は後のステージ」としている。 | NFR 設計のステージで、部分一致の検索と総件数の求め方の性能の裏づけを持つことを、引き継ぎ事項として明記する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor fire traceability | `{"result":"passed"}`（fire_id e0f48f35） | traceability.json の AC1.2.1〜4、AC5.1.1〜3、AC5.2.1〜2、AC6.2.1〜4 が漏れなく覆われている。AC1.2.2〜4 は U4 へ引き渡し（US1.2 の Units 行に U4 がある）。BR10.1〜BR10.19 が、rules.md、functional-spec.md、traceability.json で一致している。 |
| 契約の差分の確認（contract-summary.md） | 追加は、`status` の問い合わせ、`/items/options`、`confirmDuplicate`、If-Match、409/404/412、`duplicates`、ItemPort の `status` | 項目と経路の追加であり、U1（ItemPort の形は維持）と U4（getItemNames の出力に項目が増えるだけ）を壊さない。ただし PUT の If-Match 必須は、呼び出し側が U2 の画面6だけという前提による。 |

### Summary

Q1〜Q7 の回答は矛盾なく反映され、U2 の受け入れ基準は網羅され、契約の追加も加算的で安全である。ただし、PUT で status を省略したときの意味と、同時の登録に対する重複防止の保証の範囲を決めれば、実装に進める。この2点（Major）を直すことを勧める。
