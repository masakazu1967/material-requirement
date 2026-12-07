# インフラ設計の質問: u1 動く薄い一式

NFR の設計を、AWS のどのサービスで、どう動かすかを決めます。AWS の環境は、まだ手配されていません（外部の手配 X2）。ここで決めるのは設計であり、実際の作成は、手配のあとです。

## Q1. サーバーの実行の仕組み

A. コンテナを、サーバー管理なしで動かす仕組み（Amazon ECS on AWS Fargate）。複数 AZ、2 インスタンス以上、順に入れ替えるデプロイに向く
B. Kubernetes（Amazon EKS）。柔軟だが、運用が増える
C. 関数（AWS Lambda）。常駐の送信係や接続の溜まりと合いにくい
X. Other (please specify)

[Answer]: A

## Q2. 画面（React）の配信

A. 静的なファイルを S3 に置き、CloudFront で配信する。サーバーとは別に更新できる
B. サーバーのコンテナの中に、画面のファイルを入れて、一緒に配信する（部品が減るが、画面だけの更新ができない）
X. Other (please specify)

[Answer]: A

## Q3. データベース

A. Amazon RDS for PostgreSQL（複数 AZ のスタンバイ、時点の復元）。規模（年に申請 2 万件）に対して、費用が低い
B. Amazon Aurora PostgreSQL。切り替えが速く、将来の拡張に強いが、費用が高い
X. Other (please specify)

[Answer]: A

## Q4. 環境と AWS アカウントの分け方

A. ステージングと本番を、別々の AWS アカウントに分ける（開発は、ステージングを共用）
B. 1 つのアカウントの中で、環境を分ける（簡単だが、分離が弱い）
C. 開発、ステージング、本番を、すべて別のアカウントに分ける
X. Other (please specify)

[Answer]: A

## Q5. 知らせる先（メールとチャット）の仕組み

A. CloudWatch のアラームから SNS へ送り、メールと、AWS Chatbot 経由のチャット（Teams または Slack）へ知らせる
B. CloudWatch のアラームから SNS のメールだけにする（チャットは後で）
X. Other (please specify)

[Answer]: A

## Q6. インフラの定義の書き方（IaC）

A. AWS CDK（TypeScript）。チームが使う言語に近く、AWS の標準の部品が使える
B. AWS CDK（Kotlin または Java）。サーバーと同じ言語にそろえられるが、情報が少ない
C. Terraform
X. Other (please specify)

[Answer]: C

## Consolidated Summary Confirmation

お答えのまとめです。
- サーバーは、ECS on Fargate で、複数 AZ に 2 インスタンス以上を動かす（Q1）。
- 画面は、S3 に置いて、CloudFront で配信する（Q2）。
- データベースは、RDS for PostgreSQL（複数 AZ、時点の復元）とする（Q3）。
- ステージングと本番は、別々の AWS アカウントに分ける。開発は、ステージングを共用する（Q4）。
- 知らせるのは、CloudWatch のアラームから SNS へ送り、メールと AWS Chatbot 経由のチャットへ届ける（Q5）。
- インフラの定義は、Terraform で書く（Q6）。

Does this all look correct before I generate the artifact?

- Looks correct
- Request changes

[Answer]: Looks correct
