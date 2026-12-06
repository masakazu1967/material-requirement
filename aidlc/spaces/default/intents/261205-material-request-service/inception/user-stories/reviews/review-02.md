## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-06
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US2.7 AC2.7.3 と US2.8 / US2.9 | US2.7(Must Have)の AC2.7.3 は「終了、パス、差し戻し、承認の4つの操作が表示される」と求めるが、パス(US2.8)と終了(US2.9)は Should Have である。Must のストーリーを満たすにはパスと終了が要るため、優先度が食い違い、MVP の境界が決められない。US2.8 / US2.9 は US2.7 に依存するのに、US2.7 の AC がそれらを先取りしている。 | 次のどちらかにそろえる。(1) AC2.7.3 を「承認と差し戻しの操作が表示される」に絞り、パスと終了の表示は US2.8 / US2.9 の AC に移す。(2) パスと終了を Must に上げる。あわせて、US2.7 から FR4.1 の対応を外すか、分担を明記する。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US2.3 / US2.4 / US2.6 / US1.6 / US1.7(状態の遷移表に対応する AC) | requirements.md の「申請の状態の遷移」にある拒否のケースの一部に、AC がない。具体的には、承認済みの申請への承認・差し戻し、取り下げ済みの申請への承認・差し戻し・再提出、承認待ちの申請への再提出である。取り下げ済みの申請への承認は AC1.7.5 / AC2.6.2 にあるが、取り下げ済みの申請の再提出と、承認済みの申請への差し戻しは、QA がテストを書けない。遷移表が状態の仕様の中心なので、拒否の網羅が必要である。 | 遷移表の「（拒否）」の行ごとに、Given/When/Then の AC を1件ずつ追加する。たとえば US1.6 に「取り下げ済みの申請は再提出できない」、US2.6 に「承認済みの申請への差し戻しは拒否され、状況は変わらない」を足す。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US1.3 | 所属部門に承認ワークフローが1件もないとき(FR1.6 の「選ぶ」対象がない場合)の AC がない。要求者は提出できず、何をすればよいかも分からない状態になる。 | 「所属部門にワークフローがないとき、提出できず、管理者への依頼が必要と表示される」旨の AC を追加する。要件側が未決なら、前提として明記する。 | Unresolved |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US5.1、US5.3、US5.4 | (1) US5.1 の担い手が「要求者または管理者」で、AC がどちらの視点か分からない。(2) 管理機能(物品、ワークフローの定義)を、管理者だけが使える(要求者や承認者は使えない)ことを確かめる AC がない。FR11 の未決事項(誰が定義するか)は Q1 で A(業務部門の担当者)と決まったので、権限の確認が書ける。(3) US5.4 は管理者のストーリーだが、AC が要求者側の提出の拒否だけで、管理者が見直す場面(見直しが必要なワークフローを知る・直す)がない。 | US5.1 は、AC ごとに操作する人を明記する。US5.3 に「管理者でない人はワークフローを定義・更新できない」を追加する。US5.4 に、管理者がワークフローを見直して、再び受け付けられる状態に戻る AC を追加する。 | Unresolved |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US2.11 AC2.11.2 | 「連続操作の途中で新しい申請が届いたとき、最後の1件を処理すると、新しい申請が続けて開く」は、FR4.4 にも FR4.3 にもない振る舞いで、出どころがない(新しい申請が一覧のどこに入るかも未決)。 | 要件に根拠を足すか、AC を外す。残す場合は、Assumptions & Open Questions に [assumption] として載せる。 | Unresolved |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US6.2 | 言語切り替え、キーボード操作、スマートフォンの縦1列、色以外での状況表示の4つを1つのストーリーにまとめている。「細かく分ける」(Q4)と INVEST の Small に合わず、1つが未達でも全体が未達になる。 | 少なくとも、言語(FR9)、キーボード・色以外の表示(NFR7、FR9.1)、スマートフォン(FR9)に分けるか、分けない理由を書く。AC6.2.3 は US3.2 の AC3.2.1 と重複している。 | Unresolved |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US6.4 AC6.4.1〜6.4.3、および traceability.json > NFR5 | (1) NFR1 の合否(評価の期間の平均が8時間以下なら合格)が AC にない。計算の AC だけで、合否の判定が書かれていない。(2) traceability.json は NFR5 を US6.3 だけに対応づけているが、NFR5 の「権限の確認はサーバー側でも行う」は US2.5 のほうが近い。 | AC6.4 に「平均が8時間以下なら合格、超えたら不合格と判定される」を追加する。traceability.json の NFR5 の target に US2.5 を加える。 | Unresolved |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US4.3、US4.4 の優先度 | FR6 は承認者への取り下げの通知を要件にしているのに、US4.3 を Should Have にしている。優先度の根拠が書かれていない。FR7.3(US4.4)も同じである。 | 優先度の方針に、通知の補助機能を Should とする理由を1行書く。または、MVP の判断(Delivery Planning)に委ねると明記する。 | Unresolved |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > AC1.7.5 と AC2.6.2、AC1.7.4 と AC2.6.8 | 同じ振る舞い（取り下げ後の承認の拒否、承認済みの申請の取り下げの拒否）が、US1.7 と US2.6 に重複している。AC1.7.4 は「取り下げられないと表示される」、AC2.6.8 は「拒否され、申請は承認済みのまま」と書き方が違うだけで、期待結果は両立する。ブロックはしない。 | どちらかに寄せるか、一方から他方を参照する形にする。Delivery Planning までに、テストが二重にならないようにしておく。 | New |

> R-01 Reviewer note: US2.8 と US2.9 が Must Have に上がり、理由（連続操作の4つの操作の1つで US2.7 の画面に必要）が優先度の行に書かれた。US2.7 の対応要件は「FR4.1（4つの操作の画面の表示。パスと終了の動きは US2.8、US2.9）、FR4.2」と分担が明記され、traceability.json の FR4.1 は US2.7, US2.8, US2.9 に対応している。優先順位の方針（Should Have の行）にも「4つの操作はいずれも Must Have」とあり、本文と食い違いはない。

> R-02 Reviewer note: 遷移表の「（拒否）」3行を確認した。(1) 承認済み×取り下げ・承認・差し戻し は AC1.7.4 と AC2.6.8（取り下げ）、AC2.6.5（承認）、AC2.6.4（差し戻し）。(2) 取り下げ×承認・差し戻し・再提出 は AC1.7.5 と AC2.6.2（承認）、AC2.6.6（差し戻し）、AC1.6.4（再提出）。(3) 差し戻し×承認 は AC2.6.7。すべて Given/When/Then で、状況が変わらないことまで書かれ、QA がテストを書ける。表にない承認待ち・承認済みへの再提出（AC1.6.5、AC1.6.6）も加わったが、矛盾はない。

> R-03 Reviewer note: 意図的に先送り。判定に含めない。

> R-04 Reviewer note: 意図的に先送り。判定に含めない。

> R-05 Reviewer note: 意図的に先送り。判定に含めない。

> R-06 Reviewer note: 意図的に先送り。判定に含めない。

> R-07 Reviewer note: 意図的に先送り。判定に含めない。

> R-08 Reviewer note: 意図的に先送り。判定に含めない。

### Summary

R-01（US2.8/US2.9 を Must に上げ、FR4.1 の分担を明記）と R-02（遷移表の拒否3行すべてに AC を追加）は、どちらも解決した。優先度の文言、AC の番号、traceability.json、ストーリー数（34）に新しい矛盾は見つからなかった。残るのは、先送りした Minor（R-03〜R-08）と、重複の Minor 1件だけなので、エンジニアリングは質問なしで始められる。

READY
