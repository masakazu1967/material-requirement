## Review

**Verdict:** READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-06
**Iteration:** 2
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
| R-10 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR11, FR11.1, Open questions（承認ワークフローの定義） | 承認者の候補は「指定された部門」と、その上位の部門の従業員で決まる。しかし、その部門を、誰が、どの申請に対して指定するのかが書かれていない。要求者の所属部門か、工事番号に紐づく部門か、申請ごとに選ぶのかが決まっていない。この対応が決まらないと、FR1.3の候補一覧を実装できない。未決事項には、定義の担当者と、ロールの管理場所だけが挙がっている。ただし、1件だけであり、後のステージ（ドメイン設計など）で決められる見込みがあるため、このレビューの判定は止めない。 | 申請から承認ワークフロー（部門）を決める規則を、要件か前提に1文で書く（例: 要求者の所属部門を指定部門とする）。決められない場合は、決める担当と時期を未決事項に書く。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR6 | 本文は「通知の文面には、物品名・数量を除き、個人情報を含めない」とあるが、合否は「氏名・メールアドレス以外の個人情報が入っていない」である。氏名・メールアドレスを通知に入れてよいのかが、両者で食い違う。QAが合否を決められない。 | 通知の文面に入れてよい項目を列挙し（例: 申請者の氏名、物品名、数量、差し戻しの理由）、合否をそれに合わせる。 | New |
| R-12 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > Assumptions の最後の項目、NFR2 | 前提の最後の項目に「数秒以内を目安にする。具体的な値は、後のステージで決める」とあるが、NFR2はすでに「95%の操作で3秒以内」と決めている。改訂前の記述が残っている。 | 前提の最後の項目を、NFR2の値に合わせて直すか、削除する。 | New |
| R-13 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR6 本文と受け入れ基準、遷移表 | FR6の本文は「承認待ちの通知を受けた承認者」に取り下げを通知する、とある。受け入れ基準は「選ばれた承認者の全員」に送る、とある。対象が食い違う。また、差し戻し中の申請を取り下げたときに通知するかが書かれていない。 | 通知の対象を、どちらかに統一する。差し戻し中の取り下げで通知するかも、明記する。 | New |
| R-14 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.3, FR3.5, FR11.2 | (a) 差し戻しの後に再提出するとき、承認者を変えられるかが書かれていない。(b) 提出後に承認者が退職・異動した場合の扱いは、FR11.2が新しい申請だけを対象にしていて、提出済みの申請は範囲外の記述にとどまる。(c) FR1.3の自己承認の禁止と、FR11.2に、受け入れ基準がない。 | 再提出時の承認者の変更可否を一文で決める。FR1.3の自己承認、FR11.2に、Given/When/Thenの例を足す。 | New |
| R-15 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR1, NFR3 | NFR1の8時間は経過時間（時計の時間）か、NFR3の稼働時間（平日7:00〜20:00）内の時間かが書かれていない。夜間や休日をまたぐ申請が平均に入ると、合否がぶれる。 | 経過時間か、稼働時間内の時間かを、NFR1に明記する。 | New |

> R-01 Reviewer note: 承認者は1人以上5人以下、要求者本人は不可、候補は承認ワークフロー（FR11）で定義した範囲に限る、と決まった。受け入れ基準もある（6人で拒否、ロールなし・下位部門は候補に出ない）。ただし、ワークフローをどの申請にどう当てはめるかは未決で、新規の指摘として下に挙げる。

> R-02 Reviewer note: NFR1に、起点（最初の提出）、終点（全員承認）、対象（評価期間内に承認済みになった申請）、除外（取り下げ、期間末に未完了）、評価期間（運用開始から3か月）、合否（平均8時間以下）が入った。合否を判定できる。

> R-03 Reviewer note: NFR2はp95相当（95%の操作で3秒以内）、NFR3は平日7:00〜20:00、NFR5とNFR6は合否の書き方、保管期間は担当部門と時期付きの未決事項になった。測れる形になっている。NFR6の合否の書き方の食い違いは、新規の指摘として下に挙げる。

> R-04 Reviewer note: 状態遷移表が加わり、取り下げと承認の競合、差し戻し後の取り下げ、一部承認後の取り下げが決まった。取り下げの競合の受け入れ基準もある。

> R-05 Reviewer note: FR1.4、FR1.5、FR3.7には基準が付いた。FR8、FR8.1、FR9、FR9.1にはまだない。意図的に後回しとされており、判定には影響しない。

> R-06 Reviewer note: 物品の一覧の変更が、FR10の記録対象に入っていない。後回しとされている。

> R-07 Reviewer note: 通知の再送の担当と手段が、まだ決まっていない。後回しとされている。

> R-08 Reviewer note: 入力の上限と、英語表示のときの通知の言語が、まだ決まっていない。後回しとされている。

> R-09 Reviewer note: 調達・総務の受付と、承認の記録の閲覧は、未決事項のままである。後回しとされている。

### Summary

R-01〜R-04の4件は、いずれも解消した。承認者の範囲と人数、成功指標の計算式、非機能要求の測定値、状態遷移表が入り、実装前の質問は大きく減った。トレーサビリティの一覧（FR11、FR11.1、FR11.2を含む）は、要件のIDと一致している。新しく入った承認ワークフロー（FR11）に、申請との対応規則という抜けが1件ある（Major）が、1件のため判定は止めない。それ以外は軽微（Minor）である。助言のレビューであり、承認の判断は人が行う。

READY
