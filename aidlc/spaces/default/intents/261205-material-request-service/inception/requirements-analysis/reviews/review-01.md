## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-product-lead-agent
**Date:** 2026-12-06
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.3 と Open questions（承認者の範囲） | 承認者は要求者が自由に選ぶ（Q1=C）が、選べる範囲と上限が未決のままである。スコープ文書は「上長が承認する」としており、要求者が同僚や部下、退職者を承認者に選べると、内部統制（C-R1）の目的を満たさない。自己承認の禁止（FR1.3）だけでは、統制として足りるか判断できない。 | 承認者に選べる条件（例: 在籍中の従業員、要求者の上長を必ず含める、同部門に限る）と人数の上限を要件として決める。決められない場合は、未決事項のまま進めてよい根拠と、その影響（統制上のリスク）を明記する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR1 | 成功指標（平均24時間から8時間以内）は、合否の判定条件が足りない。集計の対象期間、対象にする申請（差し戻し・再提出・取り下げを含めるか）、再提出のときの起点（最初の提出か、再提出か）が書かれていない。計測できるのは「提出日時」と「全承認者の承認日時」だけで、差し戻しを挟んだ申請の所要時間が定まらない。 | 平均の計算式を定める（対象の申請、除外する申請、再提出時の起点、評価する期間）。取り下げと、差し戻し後に承認された申請の扱いを明記し、合否が判定できる形にする。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > NFR2, NFR3, NFR5, NFR6, FR10 | 非機能要求の多くが測れない。NFR2は「遅くならない」だけで、数値は前提（Assumptions）の「数秒以内を目安」にしかない。NFR3は時間帯が未決。NFR5は「規程を守る」だけで基準がない。FR10とNFR4の保管期間も未決である。受け入れ基準の書き方（合否が判定できる）に合わない。 | NFR2に、応答時間の値と測り方（例: 一覧の表示がp95で3秒以内）を入れる。NFR3は時間帯を決めるか、決められない理由と決める時期を明記する。NFR5とNFR6は、確認する規程の項目を挙げて合否に落とす。保管期間は、決める担当と期限を未決事項に書く。 | New |
| R-04 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR3, FR6, FR5.2（状態の遷移） | 申請の状態遷移が書かれていない。(a) 取り下げと承認が同時に起きたとき（FR3.7は差し戻しとの競合だけを扱う）、(b) 差し戻し後の申請を取り下げられるか、(c) 取り下げ後に承認者へ通知や表示がどうなるか、(d) 承認が1人でも出た後で、他の承認者が未承認の間に取り下げられるか（FR6の「承認される前」と前提の解釈が食い違う余地がある）が決まっていない。実装で推測が必要になる。 | 状態（承認待ち、承認済み、差し戻し、取り下げ）の遷移表を要件に追加し、禁止する遷移と、競合したときの結果を決める。FR3.7と同じ形の受け入れ基準を、取り下げの競合にも追加する。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.5, FR1.4, FR3.7, FR4.3, FR8, FR8.1, FR9, FR9.1, FR2 | 受け入れ基準（Given/When/Then）が付いていない要求がある。FR1.4（不備の表示）、FR1.5（二重提出）、FR3.7（同時操作）、FR8、FR9は、基準がない。チームの進め方（先に振る舞いの例を書く）と、inceptionのユーザーストーリー規則に合わない。 | 基準のない要求に、Given/When/Thenの例を足す（特にFR1.5の二重提出、FR3.7の同時承認、FR8.1の有効期限切れ）。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR2, 前提（物品の一覧） | 物品の一覧は、工場側の要求者なら誰でも追加・更新できる（Q15）。権限の制御や変更の記録の要件がない。一覧の変更は、承認者が見る物品名に影響するため、統制上の抜けになりうる。FR10の記録対象にも、一覧の変更が入っていない。 | 一覧の変更をFR10の記録対象にするか、対象外とする理由を書く。誰が変更できるかは、初版の前提として確認を取る。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR7.3 | 通知が失敗したときの「再送できる」は、誰が、どの画面で再送するかが決まっていない。承認者への通知の失敗は、24時間から8時間の成功指標に直接響く。 | 再送の担当と手段（自動の再試行か、運用者の手動か）を決める。承認者への通知の失敗を検知する方法も、要件に書く。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > FR1.2, FR9, 角のケース | 入力の上限（明細の件数、数量の最大値、理由の文字数）と、英語表示のときの扱い（物品名、通知の文面の言語）が決まっていない。 | 上限と言語の扱いを、要件か前提に書くか、範囲外とする。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/requirements-analysis/requirements.md > Out of scope（調達・総務の受付）、Open questions | 調達・総務は関係者だが、承認済みの申請を受ける機能がなく、承認の記録を見られるかも未決である。承認後の流れが切れており、利用者の価値が「承認まで」に限られる。 | 初版は承認までと割り切る判断を、スコープ上の判断として明記し、承認後の連絡方法（例: 要求者が調達・総務へ個別に連絡する）を前提に書く。 | New |

### Summary

機能の範囲と出典の追跡はよくできているが、承認者の選択の統制、成功指標（NFR1）の計測の定義、非機能要求の測定値、申請の状態遷移の4点が、実装前に決まっていない。Major が3件を超えるため NOT-READY とする（助言のレビューであり、承認の判断は人が行う）。

NOT-READY
