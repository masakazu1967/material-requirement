# 実現可能性と制約: 質問

## Q1. [プロダクトオーナー] 予算と期間の制約

物品要求サービスの開発に、予算や期限の制約はありますか？（実現できる範囲の見極めに使います）

A. 期限が決まっている（時期は Other に記入）
B. 予算の上限が決まっている（金額は Other に記入）
C. 期限・予算ともに特に決まっていない
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: C

## Q2. [プロダクトオーナー] 組織上の障壁

進めるうえで障壁になりそうなことはありますか？（複数選択可）

A. 他の優先案件と開発の人員が競合している
B. 期間限定の変更凍結（決算期など）がある
C. 利用部門（工場部門など）の協力を得にくい
D. 特にない
E. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: C

## Q3. [プロダクトオーナー] 法規制・社内規程の要件

このサービスで守る必要のある法規制や社内規程はありますか？（複数選択可）

A. 内部統制（承認の証跡を残す、職務分離など）
B. 個人情報の取り扱いに関する規程
C. 情報セキュリティ規程（社内で定められたもの）
D. 特にない
E. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A, B, C

## Q4. [情報システム担当] 連携が必要な既存システム

このサービスが連携する必要のある既存システムはありますか？（複数選択可。ここでは初版で連携が必要かどうかを聞いています）

A. 社員マスタ・組織情報（申請者や上長の情報を取得する）
B. メールやチャットツール（通知の送信に使う）
C. 連携は不要（単独で動かす）
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A, B

## Q5. [情報システム担当] 利用者の認証方法

利用者のログインは、どの方法を想定していますか？

A. 社内の既存のシングルサインオンを使う
B. このサービス専用のIDとパスワードを使う
C. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Q6. [情報システム担当] 稼働環境

このサービスを動かす環境について、決まっていることはありますか？

A. AWS を使う（既存のアカウントがある）
B. AWS を使う（アカウントはこれから用意する）
C. 社内のサーバー（オンプレミス）で動かす
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: X. EntraIDを使用します。既存アカウントがあります。

## Q7. [開発者] 開発チームの技術とスキル

開発チームが使い慣れている技術はありますか？（実現方法の選択に影響します）

A. Web アプリケーション開発（TypeScript / JavaScript）
B. Web アプリケーション開発（Java / Kotlin）
C. Web アプリケーション開発（Python / Ruby / PHP など）
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: B

## Q8. [情報システム担当] サービスを動かす場所（Q6 の追加確認）

Q6 で「EntraID を使用し、既存アカウントがある」と答えていただきました。EntraID はログインの仕組み（Q5 のシングルサインオン）にあたるため、サービス自体をどこで動かすかはまだ決まっていません。どこで動かす想定ですか？

A. Microsoft Azure（クラウド）
B. AWS（クラウド）
C. 社内のサーバー（オンプレミス）
D. Not yet defined（まだ決まっていない）
X. Other (please specify)

[Answer]: A

## Consolidated Summary Confirmation

- Looks correct
- Request changes

[Answer]: Looks correct
