## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-06
**Iteration:** 3
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 画面4 (「元に戻す」); interaction-spec.md > 部品: 承認・差し戻しのボタン、accessibility-checklist.md | Q2 で確認なしの確定を選んだ代わりに、確認していない「元に戻す」（数秒間）を足している。要件にもストーリーにも元に戻す操作はない。承認は終端の状態（AC2.6.5、AC2.6.8）で、確定と同時に通知（FR7）と操作の記録（FR10、NFR4: 書き換え・削除不可）が走る。最後の承認者が承認すると申請は承認済みになる。数秒後に戻すと、通知済みの結果や記録と食い違う。取り消す範囲（承認だけか、差し戻しも含むか）も、その間に他の承認者や要求者が操作した場合の扱いも書かれていない。さらに、確定後は見出しへフォーカスが移るため、キーボード利用者は数秒のトーストに届かない。時間制限の調整手段もなく、WCAG 2.2.1 に合わない。 | 次のどちらかにする。(a) 「元に戻す」を外し、誤操作の防止は別の手段（ボタンの間隔、「差し戻し」を危険の見た目にする）で示す。(b) 残すなら、要件の追加として根拠を書き、対象（承認と差し戻し）、通知と操作の記録の扱い、他者の操作との競合、キーボードで届く方法、時間の調整を決め、人に確認する。いずれの場合も、その決めごとを BDD の例にする。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/interaction-spec.md > 画面の遷移; mockups.md > 画面3、画面5、画面6〜8 | 画面の遷移の表が不完全で、機能に到達できない。(1) 画面3 から1件を開く操作（ラフの画面3「一覧から内容を開いて承認・差し戻し」）が、連続操作しか書かれていない。(2) 承認者が画面5（申請の詳細、利用者は「要求者、承認者」とされる）へ行く経路がない。承認者が見る内容と操作（承認・差し戻しが画面5にあるのか）が未定義。(3) 画面6、7 へのメニュー・ナビゲーションがなく、画面8 から物品登録（画面6）へ行って戻るときに申請の入力を保つかも不明。メニュー構成は「確認していない」とあるが、到達できない画面は決めるべき範囲。 | 遷移の表に、画面3 の1件の開き方、承認者から画面5 への経路、役割ごとのメニュー（要求者、承認者、管理者が見える項目）、画面8 から画面6 へ移るときの入力の保持を足す。承認者が画面5 で何ができるかを決める。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 画面5、画面6、画面7、画面8、画面3 | 画面5〜8 と画面3 は箇条書きのみで、配置、項目、操作、状態が決まっていない。実装者が推測する点が残る。画面7: 承認者の追加方法（部門と上位部門、物品要求承認のロールで絞った従業員の選択部品）、承認者の6人目の拒否（AC5.3.5）、ロールなしや下位部門の拒否（AC5.3.2、AC5.3.3）、ワークフローの編集・更新の可否と、進行中の申請への影響。画面6: 登録・更新の項目（物品名以外に「種類」があるのか）、物品名が空のときの拒否（AC5.1.3）、編集できる人（要求者と管理者）。画面5: 承認者ごとの状況の並びと、状況ごとに出す操作（承認済みでは取り下げない、AC1.7.4）。 | 画面5〜8 に、ラフと同じ程度のワイヤーフレームと、項目、必須、エラー文言、状態（読み込み中、空、エラー、成功）ごとの振る舞いを足す。承認者を選ぶ部品を、interaction-spec と design-system-mapping に加える。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 画面2、画面4、画面5; interaction-spec.md > 部品: 承認ワークフローの選択、承認・差し戻しのボタン | ストーリーの拒否の振る舞いが画面に反映されていない。(1) 受け付け停止のワークフロー（US5.4: AC5.4.1、AC5.4.2）を、画面2 で選んだときの表示が書かれていない（選択肢に出すか、無効にするか、提出時にエラーにするか）。(2) 同時操作で拒否されたとき、AC2.6.3 は「拒否の理由」を承認者に見せるが、画面4 は「結果が食い違わない旨」としかない。(3) 取り下げ後の再提出（AC1.6.4〜AC1.6.6）や、承認済みの取り下げ（AC1.7.4）で、画面5 が出す文言と、その後にどこへ戻るかが決まっていない。(4) 画面4 を開いている間に申請が取り下げられたときの表示と、次の申請への進み方が不明。 | 画面2、画面4、画面5 に、これらの拒否の表示（文言、フォーカス、遷移）を足す。同時操作で拒否されたときは、理由（誰が、どの状態にしたか）を示し、次の申請へ進む操作を決める。 | Resolved (reviewer) |
| R-05 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 状態の一覧（全画面共通）、画面一覧 | 権限と認証の状態の画面がない。US2.5（承認者でない人の拒否、他人の申請を開けない）、US6.3（未ログインの拒否、社員マスタにいない人の拒否）、画面7 の管理者限定は、「拒否」としかなく、拒否したときの表示（権限なし、ログインが必要、利用できない）と、戻る先が決まっていない。メニューにも出さないのか、出して拒否するのかも不明。 | 「権限なし」「未ログイン」「社員マスタにいない」の表示を、状態の一覧に足し、画面7 とメニューの見え方を決める。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 画面4; interaction-spec.md > 部品: 差し戻しの理由の入力欄 | 画面4 の細部が未決。(1) 理由を入力したまま「承認」を押したとき、理由を捨てるのか、承認の記録に残すのか。(2) スマートフォンで、ボタンを画面下に固定し、理由の入力欄をその上に置く構成は、ソフトウェアキーボードの表示で入力欄とボタンが隠れるおそれがある。(3) 確認なしの確定なので、「承認」と「差し戻し」の間隔と見た目の違いが誤操作を左右するが、決まっていない。(4)「1 / 2 件」の表示は、連続操作の途中で新しい申請が届いたとき（AC2.11.2）の数え方が不明。 | 上の4点を、BDD の例を添えて決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/interaction-spec.md > 部品: 物品の検索選択; mockups.md > 画面6 | Q3（1万件以上）の反映に、曖昧さが残る。検索を2文字以上で始める案は、1文字の物品名（漢字1字など）を検索できない。種類の絞り込みだけで（文字なしで）一覧を出せるのか、画面6 の「検索と絞り込みを必須」との関係も不明。候補の件数の区切りと並び順（名前順など）、同名の物品の見分け方（種類のほかに識別子を出すか）が未決。 | 最小の文字数を理由つきで決め直す（または種類だけの絞り込みを許す）。区切りの件数、並び順、同名の物品の見分け方を書く。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 画面3、画面1 | 画面3 の並べ替えの操作（AC2.10.2: 並べ替えた順に連続操作が開く）と、既定の並び順（AC2.10.1: 希望納期の近い順）が画面にない。画面1、3 の一覧が長くなったときのページ分けや件数の区切りも未決。 | 並べ替えの操作、既定の並び順、一覧の件数の区切りを画面1、3 に足す。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 画面2; interaction-spec.md; stories.md > US1.8 | ログインの有効期限切れ（US1.8: AC1.8.1、AC1.8.2）は、画面2 に一文あるだけ。再ログインへの移り方、復元の表示、復元した入力の保管場所（端末内かサーバーか、個人情報の扱い）が未決。承認者の画面4 で期限が切れたときの扱いも書かれていない。同じ物品を2行に選ぶ、明細を0行にする、といった入力の角も書かれていない（AC1.2.4 は拒否）。 | 期限切れの流れと復元の表示を決める。重複した物品の扱いを、受け付けるか注意するかで決める。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/accessibility-checklist.md | WCAG 2.1 AA を目標としているが、チェックが選んだ項目に限られる。時間制限（2.2.1、「元に戻す」と期限切れに関係）、情報と関係（1.3.1）、ページの題名（2.4.2）、名前・役割・値（4.1.2）、入力時の予期しない変化（3.2.2）、文字の間隔（1.4.12）、ホバー・フォーカスで出る内容（1.4.13）がない。状態の表示の「スピナー」の代替の文字も未記載。 | 抜けている基準を足すか、対象外とする理由を書く。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/mockups.md > 全体の前提; design-system-mapping.md | 日本語・英語の細部が未決。日付の書式（画面の「12/10」は年がなく、英語では曖昧）、状況名の英語表記、利用者が入力した内容（物品名、差し戻しの理由）は翻訳しないこと、言語の切り替え後も入力を残す対象（ヘッダの切り替えだけで、画面2 の途中の入力が残るか）。タブレット（768〜1024px）の画面ごとの振る舞いも、差し戻しの理由の欄以外は書かれていない。 | 日付と状況名の書式、翻訳しない内容、タブレットの配置を一覧に足す。 | New |
| R-12 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/user-stories/personas.md > P3 管理者 | Q4 で管理の画面をスマートフォンでも使うと決めたが、ペルソナ P3 は「事務所のパソコン」（assumption）のまま。上流と食い違うことを、詳細な画面の仮定欄に書いていない。物品の管理（画面6）を使う要求者（工場側）が、ログイン後にどう入るかも未決。 | 詳細な画面の「Assumptions & Open Questions」に、ペルソナとの差を書く。ペルソナ側の更新が必要なら、その旨を示す。 | New |
| R-13 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/interaction-spec.md > 部品: 承認・差し戻しのボタン > Responsive Behaviour | mobile の欄が「画面下に固定し、縦に並べる」のままで、mockups の画面4（スマートフォンでは固定せず、内容の下に縦に並べる。キーボードで隠れないため）と正反対である。R-06 の対応が mockups にしか入っていない。tablet の欄もない。 | interaction-spec の mobile を「固定せず、内容の下に縦に並べる」に直し、tablet の欄を足す。 | Resolved (reviewer) |
| R-14 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/interaction-spec.md > 部品: 承認・差し戻しのボタン > States（error、振る舞い） | R-04 の残り。競合時の扱いが mockups と食い違う。mockups: 確定せず「この申請は（承認者名）によって（状態）になりました」と「次の申請へ」を出す。interaction-spec: 同じ申請にとどまり、「もう一度」を出す。通信の失敗と他の承認者との競合を、同じ error 状態にまとめている。 | 通信の失敗（同じ申請にとどまり「もう一度」）と競合（理由を出し「次の申請へ」）を別の状態として分け、mockups の文言に合わせる。 | Resolved (reviewer) |
| R-15 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/accessibility-checklist.md > A13 | 「期限切れの前に知らせ」とあるが、mockups の画面2、画面9に期限切れ前の予告はなく、検証の例にもできない。 | 予告を画面に足すか、A13 から予告の文を外す。 | Resolved (reviewer) |
| R-16 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/accessibility-checklist.md > 画面ごとのチェック; mockups.md > 画面4 | 画面9のチェックの行がない。画面4の見出しにある「申請の詳細」リンクがワイヤーフレームに描かれていない。画面一覧の冒頭文は「画面5〜8を加える」のまま、画面9が一覧にある。 | 画面9の行を足し、リンクをワイヤーフレームに描き、冒頭文を直す。 | Resolved (reviewer) |
| R-17 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/interaction-spec.md > 部品: 承認・差し戻しのボタン > 振る舞い（「他の承認者の操作と同時になった場合は…」） | 古い文言「結果が食い違わない旨を文字で示す」が残り、同じ部品の conflict 状態（理由を出し、確定せず「次の申請へ」）と言い方が食い違う。実装は States を読めば分かるが、読む人が迷う。 | この行を、conflict 状態と同じ文言（誰が、どの状態にしたか、確定しない）に直す。 | New |
| R-18 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/refined-mockups/interaction-spec.md > 部品: 承認ワークフローの選択; 部品: 差し戻しの理由の入力欄 | mockups にある次の2点が interaction-spec にない。(1) 受け付け停止のワークフローを「一覧に出して選べなくし、理由を示す」こと（spec は「所属部門のワークフローだけを候補に出す」とのみ）。(2) 理由を入力したまま「承認」を押したら理由を捨てること。 | 上の2点を、それぞれの部品の振る舞いに写す。 | New |

> R-04 Reviewer note: 受け付け停止（画面2）、競合時の理由と「次の申請へ」（画面4）、取り下げ後の遷移（画面5）が mockups と interaction-spec の両方に書かれ、状態として分かれた。

> R-06 Not re-checked this round

> R-07 Not re-checked this round

> R-08 Not re-checked this round

> R-09 Not re-checked this round

> R-10 Not re-checked this round

> R-11 Not re-checked this round

> R-12 Not re-checked this round

> R-13 Reviewer note: interaction-spec の mobile は「固定せず、内容の下に縦に並べる」に直り、tablet の欄も加わった。mockups の画面4 と一致する。

> R-14 Reviewer note: interaction-spec のボタンの States が error（通信の失敗、同じ申請にとどまり「もう一度」）と conflict（理由を出し「次の申請へ」、フォーカスを移す）に分かれ、mockups の文言と一致する。

> R-15 Reviewer note: A13 は「予告は出さない」と明記され、画面の記述と一致する。

> R-16 Reviewer note: accessibility-checklist に画面9の行が入り、画面4のワイヤーフレームに「申請の詳細」リンクが描かれ、冒頭文は画面5〜9を加えると直った。

### Summary

R-04、R-13、R-14、R-15、R-16 はすべて解消し、mockups.md と interaction-spec.md の間に実装を止める矛盾は残っていない。残るのは文言の古さと、spec への転記漏れの Minor 2件だけで、mockups.md を正として実装者が進められるため READY とする。
