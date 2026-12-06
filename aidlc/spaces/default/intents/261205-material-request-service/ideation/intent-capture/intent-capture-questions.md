# 意図の整理とフレーミング: 質問

## Sources

- [desc] Initial description: "物品要求サービスを作る"
- [scope] Workflow-selected scope: `feature`.

## Q1. [プロダクトオーナー] 解決したい業務上の課題

「物品要求サービス」で最初に解決したい課題はどれに近いですか？（この答えが以降のすべての土台になります）

A. 物品の要求がメール・紙・口頭などバラバラで、申請状況が追えない
B. 要求から承認・発注・受け取りまでの手続きに時間がかかりすぎる
C. 在庫や予算の把握ができておらず、重複発注や過剰在庫が起きている
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q2. [プロダクトオーナー] 主な利用者

このサービスを最も頻繁に使う人は誰ですか？

A. 社内の従業員（物品を要求する人）
B. 社内の承認者・管理者（要求を承認する人）
C. 調達・総務担当（発注・在庫管理を行う人）
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q3. [プロダクトオーナー] 成功の指標

このサービスがうまくいったと判断する、測れる目安は何ですか？

A. 要求から承認までの所要時間が短縮される（具体的な目標値があれば Other に記入）
B. 要求の申請状況を問い合わせる件数が減る
C. 重複発注や過剰在庫が減る
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q4. [プロダクトオーナー] 取り組むきっかけ

なぜ今この取り組みを始めるのですか？

A. 現行の運用（メール・紙・表計算など）が限界に来ている
B. 内部統制・監査への対応が必要になった
C. 組織の拡大や拠点の増加で運用が回らなくなった
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q5. [プロダクトオーナー] 主なステークホルダーと関心事

このサービスに関わる主な関係者は誰で、それぞれ何を重視しますか？（複数選択可: 該当する文字をカンマ区切りで記入してください）

A. 要求者（従業員）: 手軽に申請でき、進捗が分かること
B. 承認者（上長）: 内容を確認して素早く承認できること
C. 調達・総務: 発注・納品・在庫を漏れなく管理できること
D. 経理・監査: 予算管理と証跡が確保されること
E. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A, B, C

## Q6. [プロダクトオーナー] 範囲や優先順位の決定者

機能の範囲や優先順位を最終的に決めるのは誰ですか？

A. 業務部門の責任者（総務・調達部門など）
B. 情報システム部門の責任者
C. 経営層・予算責任者
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q7. [プロダクトオーナー] 報告・コミュニケーションの要件

関係者への進捗報告や、利用者への通知について、決まっていることはありますか？

A. 定期的な進捗報告が必要（頻度は Other に記入）
B. 利用者への通知（申請・承認・納品など）が必要
C. 特にない
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: B

## Q8. [プロダクトオーナー] 最初のバージョンでやらないこと

最初のバージョンでは対象にしないものはありますか？（複数選択可。ここで聞いているのは製品の範囲であり、ワークフローの進め方ではありません）

A. 在庫管理・在庫の自動補充
B. 取引先への発注や支払い（購買システムとの連携）
C. 予算管理・会計システムとの連携
D. 特になし
E. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A, B, C

## Consolidated Summary Confirmation

- Looks correct
- Request changes

[Answer]: Looks correct

## Assumption Confirmation

成果物に、次の前提（未確認の内容）が含まれています。

- 範囲や優先順位に影響を与える人（決定者以外）は、質問で確認されていない。
- 関係者への定期的な進捗報告の要否と頻度は、質問で確認されていない。

A. Accept assumptions
B. Convert to follow-up questions

[Answer]: B. Convert to follow-up questions

## Q9. [プロダクトオーナー] 範囲や優先順位に影響を与える人

決定者（業務部門の責任者）以外に、範囲や優先順位に意見を出す・影響を与える人はいますか？（複数選択可）

A. 情報システム部門
B. 経営層・予算責任者
C. 経理・監査部門
D. 特にいない
E. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: X. 工場部門

## Q10. [プロダクトオーナー] 関係者への定期的な進捗報告

開発の進捗を関係者に定期的に報告する必要はありますか？

A. 週次で報告する
B. 月次で報告する
C. 節目（ステージの承認時など）のみで十分
D. 報告は不要
E. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: C
