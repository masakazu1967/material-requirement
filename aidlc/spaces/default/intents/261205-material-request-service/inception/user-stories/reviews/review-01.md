## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-06
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US2.7 AC2.7.3 と US2.8 / US2.9 | US2.7(Must Have)の AC2.7.3 は「終了、パス、差し戻し、承認の4つの操作が表示される」と求めるが、パス(US2.8)と終了(US2.9)は Should Have である。Must のストーリーを満たすにはパスと終了が要るため、優先度が食い違い、MVP の境界が決められない。US2.8 / US2.9 は US2.7 に依存するのに、US2.7 の AC がそれらを先取りしている。 | 次のどちらかにそろえる。(1) AC2.7.3 を「承認と差し戻しの操作が表示される」に絞り、パスと終了の表示は US2.8 / US2.9 の AC に移す。(2) パスと終了を Must に上げる。あわせて、US2.7 から FR4.1 の対応を外すか、分担を明記する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US2.3 / US2.4 / US2.6 / US1.6 / US1.7(状態の遷移表に対応する AC) | requirements.md の「申請の状態の遷移」にある拒否のケースの一部に、AC がない。具体的には、承認済みの申請への承認・差し戻し、取り下げ済みの申請への承認・差し戻し・再提出、承認待ちの申請への再提出である。取り下げ済みの申請への承認は AC1.7.5 / AC2.6.2 にあるが、取り下げ済みの申請の再提出と、承認済みの申請への差し戻しは、QA がテストを書けない。遷移表が状態の仕様の中心なので、拒否の網羅が必要である。 | 遷移表の「（拒否）」の行ごとに、Given/When/Then の AC を1件ずつ追加する。たとえば US1.6 に「取り下げ済みの申請は再提出できない」、US2.6 に「承認済みの申請への差し戻しは拒否され、状況は変わらない」を足す。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US1.3 | 所属部門に承認ワークフローが1件もないとき(FR1.6 の「選ぶ」対象がない場合)の AC がない。要求者は提出できず、何をすればよいかも分からない状態になる。 | 「所属部門にワークフローがないとき、提出できず、管理者への依頼が必要と表示される」旨の AC を追加する。要件側が未決なら、前提として明記する。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US5.1、US5.3、US5.4 | (1) US5.1 の担い手が「要求者または管理者」で、AC がどちらの視点か分からない。(2) 管理機能(物品、ワークフローの定義)を、管理者だけが使える(要求者や承認者は使えない)ことを確かめる AC がない。FR11 の未決事項(誰が定義するか)は Q1 で A(業務部門の担当者)と決まったので、権限の確認が書ける。(3) US5.4 は管理者のストーリーだが、AC が要求者側の提出の拒否だけで、管理者が見直す場面(見直しが必要なワークフローを知る・直す)がない。 | US5.1 は、AC ごとに操作する人を明記する。US5.3 に「管理者でない人はワークフローを定義・更新できない」を追加する。US5.4 に、管理者がワークフローを見直して、再び受け付けられる状態に戻る AC を追加する。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US2.11 AC2.11.2 | 「連続操作の途中で新しい申請が届いたとき、最後の1件を処理すると、新しい申請が続けて開く」は、FR4.4 にも FR4.3 にもない振る舞いで、出どころがない(新しい申請が一覧のどこに入るかも未決)。 | 要件に根拠を足すか、AC を外す。残す場合は、Assumptions & Open Questions に [assumption] として載せる。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US6.2 | 言語切り替え、キーボード操作、スマートフォンの縦1列、色以外での状況表示の4つを1つのストーリーにまとめている。「細かく分ける」(Q4)と INVEST の Small に合わず、1つが未達でも全体が未達になる。 | 少なくとも、言語(FR9)、キーボード・色以外の表示(NFR7、FR9.1)、スマートフォン(FR9)に分けるか、分けない理由を書く。AC6.2.3 は US3.2 の AC3.2.1 と重複している。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US6.4 AC6.4.1〜6.4.3、および traceability.json > NFR5 | (1) NFR1 の合否(評価の期間の平均が8時間以下なら合格)が AC にない。計算の AC だけで、合否の判定が書かれていない。(2) traceability.json は NFR5 を US6.3 だけに対応づけているが、NFR5 の「権限の確認はサーバー側でも行う」は US2.5 のほうが近い。 | AC6.4 に「平均が8時間以下なら合格、超えたら不合格と判定される」を追加する。traceability.json の NFR5 の target に US2.5 を加える。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/stories.md > US4.3、US4.4 の優先度 | FR6 は承認者への取り下げの通知を要件にしているのに、US4.3 を Should Have にしている。優先度の根拠が書かれていない。FR7.3(US4.4)も同じである。 | 優先度の方針に、通知の補助機能を Should とする理由を1行書く。または、MVP の判断(Delivery Planning)に委ねると明記する。 | New |

### Summary

全 FR・NFR の葉の ID は、ストーリー(OK)、または理由つきの Deferred / N/A に対応しており、traceability.json の OK の対象は stories.md の US にすべて存在する。承認者モデル(承認者は承認ワークフローに登録され、要求者はワークフローを選ぶだけ)も、US1.3、US1.6、US5.3 で一貫している。ストーリーの形式、Given/When/Then、優先度の大筋は十分で、既知の未決事項(R-05〜R-09、R-16、R-17)は判定に含めていない。足りないのは、US2.7 の Must と Should の食い違い(Major)と、状態の遷移表の拒否ケースの AC(Major)の2点で、どちらも実装の前に直せる範囲のため、Major は2件以内という基準で READY とする。ゲートで、この2件を直す要望を出すことを勧める。

READY
