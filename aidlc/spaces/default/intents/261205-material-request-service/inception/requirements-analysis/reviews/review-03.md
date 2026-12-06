## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-06
**Iteration:** 3
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.3 と Open questions（承認者の範囲） | 承認者は要求者が自由に選ぶ（Q1=C）が、選べる範囲と上限が未決のままである。スコープ文書は「上長が承認する」としており、要求者が同僚や部下、退職者を承認者に選べると、内部統制（C-R1）の目的を満たさない。自己承認の禁止（FR1.3）だけでは、統制として足りるか判断できない。 | 承認者に選べる条件（例: 在籍中の従業員、要求者の上長を必ず含める、同部門に限る）と人数の上限を要件として決める。決められない場合は、未決事項のまま進めてよい根拠と、その影響（統制上のリスク）を明記する。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR1 | 成功指標（平均24時間から8時間以内）は、合否の判定条件が足りない。集計の対象期間、対象にする申請（差し戻し・再提出・取り下げを含めるか）、再提出のときの起点（最初の提出か、再提出か）が書かれていない。計測できるのは「提出日時」と「全承認者の承認日時」だけで、差し戻しを挟んだ申請の所要時間が定まらない。 | 平均の計算式を定める（対象の申請、除外する申請、再提出時の起点、評価する期間）。取り下げと、差し戻し後に承認された申請の扱いを明記し、合否が判定できる形にする。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR2, NFR3, NFR5, NFR6, FR10 | 非機能要求の多くが測れない。NFR2は「遅くならない」だけで、数値は前提（Assumptions）の「数秒以内を目安」にしかない。NFR3は時間帯が未決。NFR5は「規程を守る」だけで基準がない。FR10とNFR4の保管期間も未決である。受け入れ基準の書き方（合否が判定できる）に合わない。 | NFR2に、応答時間の値と測り方（例: 一覧の表示がp95で3秒以内）を入れる。NFR3は時間帯を決めるか、決められない理由と決める時期を明記する。NFR5とNFR6は、確認する規程の項目を挙げて合否に落とす。保管期間は、決める担当と期限を未決事項に書く。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR3, FR6, FR5.2（状態の遷移） | 申請の状態遷移が書かれていない。(a) 取り下げと承認が同時に起きたとき（FR3.7は差し戻しとの競合だけを扱う）、(b) 差し戻し後の申請を取り下げられるか、(c) 取り下げ後に承認者へ通知や表示がどうなるか、(d) 承認が1人でも出た後で、他の承認者が未承認の間に取り下げられるか（FR6の「承認される前」と前提の解釈が食い違う余地がある）が決まっていない。実装で推測が必要になる。 | 状態（承認待ち、承認済み、差し戻し、取り下げ）の遷移表を要件に追加し、禁止する遷移と、競合したときの結果を決める。FR3.7と同じ形の受け入れ基準を、取り下げの競合にも追加する。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.5, FR1.4, FR3.7, FR4.3, FR8, FR8.1, FR9, FR9.1, FR2 | 受け入れ基準（Given/When/Then）が付いていない要求がある。FR1.4（不備の表示）、FR1.5（二重提出）、FR3.7（同時操作）、FR8、FR9は、基準がない。チームの進め方（先に振る舞いの例を書く）と、inceptionのユーザーストーリー規則に合わない。 | 基準のない要求に、Given/When/Thenの例を足す（特にFR1.5の二重提出、FR3.7の同時承認、FR8.1の有効期限切れ）。 | Unresolved |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR2, 前提（物品の一覧） | 物品の一覧は、工場側の要求者なら誰でも追加・更新できる（Q15）。権限の制御や変更の記録の要件がない。一覧の変更は、承認者が見る物品名に影響するため、統制上の抜けになりうる。FR10の記録対象にも、一覧の変更が入っていない。 | 一覧の変更をFR10の記録対象にするか、対象外とする理由を書く。誰が変更できるかは、初版の前提として確認を取る。 | Unresolved |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR7.3 | 通知が失敗したときの「再送できる」は、誰が、どの画面で再送するかが決まっていない。承認者への通知の失敗は、24時間から8時間の成功指標に直接響く。 | 再送の担当と手段（自動の再試行か、運用者の手動か）を決める。承認者への通知の失敗を検知する方法も、要件に書く。 | Unresolved |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.2, FR9, 角のケース | 入力の上限（明細の件数、数量の最大値、理由の文字数）と、英語表示のときの扱い（物品名、通知の文面の言語）が決まっていない。 | 上限と言語の扱いを、要件か前提に書くか、範囲外とする。 | Unresolved |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > Out of scope（調達・総務の受付）、Open questions | 調達・総務は関係者だが、承認済みの申請を受ける機能がなく、承認の記録を見られるかも未決である。承認後の流れが切れており、利用者の価値が「承認まで」に限られる。 | 初版は承認までと割り切る判断を、スコープ上の判断として明記し、承認後の連絡方法（例: 要求者が調達・総務へ個別に連絡する）を前提に書く。 | Unresolved |
| R-10 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR11, FR11.1, Open questions（承認ワークフローの定義） | 承認者の候補は「指定された部門」と、その上位の部門の従業員で決まる。しかし、その部門を、誰が、どの申請に対して指定するのかが書かれていない。要求者の所属部門か、工事番号に紐づく部門か、申請ごとに選ぶのかが決まっていない。この対応が決まらないと、FR1.3の候補一覧を実装できない。未決事項には、定義の担当者と、ロールの管理場所だけが挙がっている。ただし、1件だけであり、後のステージ（ドメイン設計など）で決められる見込みがあるため、このレビューの判定は止めない。 | 申請から承認ワークフロー（部門）を決める規則を、要件か前提に1文で書く（例: 要求者の所属部門を指定部門とする）。決められない場合は、決める担当と時期を未決事項に書く。 | Resolved (reviewer) |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR6 | 本文は「通知の文面には、物品名・数量を除き、個人情報を含めない」とあるが、合否は「氏名・メールアドレス以外の個人情報が入っていない」である。氏名・メールアドレスを通知に入れてよいのかが、両者で食い違う。QAが合否を決められない。 | 通知の文面に入れてよい項目を列挙し（例: 申請者の氏名、物品名、数量、差し戻しの理由）、合否をそれに合わせる。 | Resolved (reviewer) |
| R-12 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > Assumptions の最後の項目、NFR2 | 前提の最後の項目に「数秒以内を目安にする。具体的な値は、後のステージで決める」とあるが、NFR2はすでに「95%の操作で3秒以内」と決めている。改訂前の記述が残っている。 | 前提の最後の項目を、NFR2の値に合わせて直すか、削除する。 | Resolved (reviewer) |
| R-13 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR6 本文と受け入れ基準、遷移表 | FR6の本文は「承認待ちの通知を受けた承認者」に取り下げを通知する、とある。受け入れ基準は「選ばれた承認者の全員」に送る、とある。対象が食い違う。また、差し戻し中の申請を取り下げたときに通知するかが書かれていない。 | 通知の対象を、どちらかに統一する。差し戻し中の取り下げで通知するかも、明記する。 | Resolved (reviewer) |
| R-14 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.3, FR3.5, FR11.2 | (a) 差し戻しの後に再提出するとき、承認者を変えられるかが書かれていない。(b) 提出後に承認者が退職・異動した場合の扱いは、FR11.2が新しい申請だけを対象にしていて、提出済みの申請は範囲外の記述にとどまる。(c) FR1.3の自己承認の禁止と、FR11.2に、受け入れ基準がない。 | 再提出時の承認者の変更可否を一文で決める。FR1.3の自己承認、FR11.2に、Given/When/Thenの例を足す。 | Resolved (reviewer) |
| R-15 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR1, NFR3 | NFR1の8時間は経過時間（時計の時間）か、NFR3の稼働時間（平日7:00〜20:00）内の時間かが書かれていない。夜間や休日をまたぐ申請が平均に入ると、合否がぶれる。 | 経過時間か、稼働時間内の時間かを、NFR1に明記する。 | Resolved (reviewer) |
| R-16 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.6 と FR1 の受け入れ基準 | 要求者の所属部門に承認ワークフローが1つも用意されていないときの挙動が決まっていない。選択肢が空になるはずだが、提出できないことの表示と、誰に頼めばよいかが書かれていない。要求者が複数の部門に所属する場合の扱いも書かれていない。 | 所属部門にワークフローがないとき、提出できず、その旨を表示する受け入れ基準を足す。複数部門の所属は、前提か未決事項に書く。 | New |
| R-17 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR6 の受け入れ基準（ワークフロー変更後の再提出） | 再提出でワークフローを変えたときの前の承認者の扱いが、取り下げの項目（FR6）に入っている。この振る舞いは再提出（FR3.5）と通知（FR7.2）の話であり、取り下げの基準としては探しにくい。内容の矛盾はない。 | この基準を FR3.5 または FR7.2 の基準へ移すか、そちらから参照する。 | New |

> R-05 Reviewer note: FR8、FR8.1、FR9、FR9.1 に受け入れ基準がない。意図的に後回しとされており、判定には影響しない。

> R-06 Reviewer note: 物品の一覧の変更が FR10 の記録対象に入っていない。後回しとされている。

> R-07 Reviewer note: 通知の再送の担当と手段が未決。後回しとされている。

> R-08 Reviewer note: 入力の上限と、英語表示時の通知の言語が未決。後回しとされている。

> R-09 Reviewer note: 調達・総務の受付と承認記録の閲覧は未決事項のまま。後回しとされている。

> R-10 Reviewer note: 承認ワークフローは部門ごとに用意し、要求者が自分の所属部門のものを選ぶ（FR1.6、FR11.1、Q20）。申請とワークフローの対応規則が決まり、FR1.3 の承認者も実装できる。

> R-11 Reviewer note: NFR6 の本文と合否が一致した。通知の文面に入れてよい項目が列挙されている。

> R-12 Reviewer note: 前提の最後の項目が NFR2 の値（95%の操作で3秒以内）に揃った。

> R-13 Reviewer note: FR6 の通知対象が「選ばれた承認者の全員」に統一された。差し戻し中の取り下げでは通知しないことと、ワークフロー変更後の前の承認者に通知しないことも、受け入れ基準にある。

> R-14 Reviewer note: 再提出時のワークフロー選び直しが FR3.5 にある。FR1.3 の自己承認の除外と FR11.2 に Given/When/Then がある。提出済みの申請の承認者が条件を外れた場合は、未決事項として明記された。

> R-15 Reviewer note: NFR1 に、夜間・休日を含む経過時間（時計の時間）で数えると明記された。現状の24時間も同じ数え方である。

### Summary

R-10〜R-15 はすべて解消した。承認者の決め方の変更（要求者は承認ワークフローを選ぶだけで、承認者はワークフローに登録済み）は、FR1.3、FR1.6、FR3.3〜FR3.6、FR5.3、FR7.2、FR11、状態遷移表、前提、未決事項、Sources、質問ファイル（Q1・Q17 は置き換えの注記つき）まで、食い違いなく反映されている。「要求者が承認者を選ぶ」という古い記述は残っていない。traceability.json の ID は、FR1.6、FR11、FR11.1、FR11.2 を含めて、要件の ID と一致している。残りは Minor のみで、未決事項（ワークフローの定義の担当、提出済み申請の承認者の異動）は明記されており、実装を止めない。助言のレビューであり、承認の判断は人が行う。

READY
