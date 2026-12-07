## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > インフラのサービス: IAM、AWS Secrets Manager、データベースの役割 | IAM の行は「タスクの役割は、秘密の読み取りに限る」とだけ書き、読める秘密の範囲を決めていない。Secrets Manager の行は、アプリ、送信係、移行の 3 つの DB 資格を同じ保管庫に置き、「タスクの起動時に環境の値として読む」としている。サーバーのタスク（アプリと送信係）が移行の資格を読めると、安全の設計 SD11（アプリの役割は表の作成や変更の資格を持たない。outbox_event は INSERT と SELECT のみ）が実質的に破れる。侵害されたアプリが、移行の役割で outbox_event を書き換えられる。また、ECS の「実行の役割（execution role）」と「タスクの役割（task role）」の区別、Flyway の 1 回限りのタスクの役割も書かれていない。 | 秘密ごとに、読める主体を表にする。サーバーのタスクはアプリと送信係の資格だけ、移行の資格は Flyway 用の 1 回限りのタスク（と、その実行の役割）だけにする。実行の役割と、タスクの役割の分担も書く。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > 入口（ヘルスチェックは準備の確認に向ける）と、ECS の行 / monitoring-design.md > 数値（ヘルスチェック、ECS のタスクの数） | ALB のヘルスチェックを、データベース接続を含む準備の確認（readiness）に向けている。ECS は、ALB が不健全と見たタスクを置き換える。RDS の Multi-AZ の切り替え（通常 60 秒から 120 秒ほど。NFR 設計は「数十秒」と置いている）のあいだ、全タスクが同時に不健全になり、ECS が全タスクを置き換え続けて、DB が戻った後も停止が延びるおそれがある。デプロイ中の切り替えでは、circuit breaker が誤って巻き戻す可能性もある。さらに、DB の切り替えのたびに、重大のアラーム（連続 3 回の失敗、健全なタスクが 2 未満）が鳴る。NFR 設計 RL1 の「1 つの AZ が止まってもサービスは続く」と、この構成は両立しない。ヘルスチェックの間隔、不健全の回数、ECS の猶予の時間（health check grace period）、停止の待ち時間（stopTimeout、deregistration delay）の数字もない。 | ALB と ECS が使うヘルスチェックと、DB を含む準備の確認を分ける。例として、ALB と ECS のコンテナの確認は生存の確認（liveness）に向け、DB を含む準備の確認はアラームと切り替えの判断にだけ使う。または、不健全と判断するまでの時間を DB の切り替えより長く置く。間隔、回数、猶予、停止の待ち時間を数字で決め、DB の切り替え中の重大のアラームの扱いも書く。 | Resolved (reviewer) |
| R-03 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/monitoring-design.md > アラーム（SLO の消費、バックアップ、出来事の遅れ）、SLI と SLO | 書かれたままでは、CloudWatch で作れないアラームがある。(1) 「30 日の窓で、エラーの許容の 50% を使った」は、標準のアラームの評価期間（最長 7 日相当）を超える。SLI の「業務時間帯（平日 7:00〜20:00）のみ」を数える方法（ALB の 5xx の指標は 24 時間分）も決まっていない。(2) 「24 時間以内の成功がない」は、イベントがないことを検知する形で、指標がない。出どころの「AWS Backup のイベント」も、RDS の自動バックアップとは別の仕組みである。(3) 未送信の出来事の経過時間は、アプリが出す自前の数値で、送信係やサーバーが止まると数値が途絶え、アラームが鳴らない。欠測データの扱い（treat missing data）が書かれていない。 | (1) SLO の計算の方法（CloudWatch Application Signals の SLO、指標の数式、定期の集計の指標など）と、業務時間帯の絞り方を決めて書く。(2) バックアップの成功は、RDS のイベント購読から作る指標か、RDS の最終の復元可能な時刻に基づく指標など、実際に出るもので定義する。(3) 途絶えの検知（欠測を「基準超え」とみなす、または、サーバーとは別の死活の指標を置く）を書く。 | Unresolved |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > 画面の配信、入口 | サーバーの API を、同じ CloudFront のドメインの /api にするか、別のドメインにするかを決めていない（「か」のまま）。どちらかで、ALB を CloudFront の背後に隠す方法（接続元の制限、秘密の見出し）、API の応答をキャッシュしない設定、Authorization 見出しの転送、CORS と CSP の中身が変わる。CloudFront の証明書は us-east-1 で作る必要があるが、リージョンを東京とする記述と並べて触れていない。WAF は、費用の見方では利用する前提、未確認の点では有無が未定、と食い違っている。 | API の経路を 1 つに決める。ALB への直接のアクセスの扱いと、証明書の作成場所、WAF の有無を、そろえて書く。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/cicd-pipeline.md > 流れ（段階 9、10）、デプロイの方式、環境の昇格 | (1) 段階 9 は、ステージングの ECR のイメージを、同じダイジェストで本番のアカウントへ渡すとしているが、ECR はアカウントごとであり、渡し方（クロスアカウントの複製か、取得の許可）と、本番のタスクの実行の役割の権限が書かれていない。(2) RL2 と NFR3.2 は、業務時間帯に停止を伴う作業をしないとしているが、本番の Terraform の適用（RDS のインスタンスの種類や、再起動が要るパラメータの変更は、停止を伴う）と DB の移行に、時間帯の制約も、`apply_immediately` を使わない決まりもない。ローリングは、サーバーの無停止しか保証しない。(3) 段階 10 の失敗の「前の版へ戻す」が、自動か手動か不明。 | イメージの本番への渡し方を決める。本番の適用に、停止を伴う変更は業務時間外にする決まりと、承認の確認項目を足す。段階 10 の戻し方を、自動か手動かで明記する。 | Unresolved |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > インフラのサービス: Amazon SNS、Amazon SQS、Amazon RDS | 開発者が推測せずに作るには、数字が足りない。SQS の可視性の時間切れと、DLQ へ移す受信の回数の上限は「決める」とだけあり、値がない（FIFO では、失敗した 1 件がそのグループを止める）。RDS は、削除の保護、最終スナップショット、バックアップの時間帯、自動のマイナー版の更新の扱いがない。S3 は、ロールバックが「版つき」を前提にしているのに、バージョニングの記載がない。KMS で暗号化した SNS と SQS には、鍵のポリシー（SNS から SQS、CloudWatch のアラームから通知用の SNS）の許可が要るが、触れていない。 | 値と設定を、表に足す。DLQ の受信の上限と可視性の時間切れは、送信係と受け手の処理時間から決める。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/monitoring-design.md > アラーム（エラー率、ECS のタスクの数）、数値 | (1) エラー率のアラームだけが「業務時間帯に」で、NFR 設計 OB6 の定義（時間帯の限定なし）と食い違う。1 日に数十件の量では、サンプルが少なく、1 件の 5xx が 1% を大きく超えるので、最低の呼び出し数の条件が要る。(2) 「健全なタスクが 2 未満」は重大だが、ステージングはタスクが 1〜2 のため、常に鳴りうる。環境ごとの基準が書かれていない。 | OB6 とそろえるか、差の理由を書く。最低の呼び出し数と、環境ごとの基準を決める。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/traceability.json > upstream_ids と coverage | 実際に資源や設定で実現している要件が、行として出ていない。NFR2.11（ログ 90 日）、NFR3.12（ヘルスチェック）、NFR3.11（出来事の数値）、NFR2.10（構造化ログ）、NFR6.3（ログに個人情報なし）、NFR8.2 と NFR8.3（CI の関門）は、monitoring-design.md と cicd-pipeline.md が直接参照している。また、NFR3.9 の N/A の理由に「ALB の idle timeout を 15 秒の上限より長くする」とあるが、infrastructure-specification.md には書かれていない。N/A の理由のうち、他の行（NFR5.2、NFR5.6、NFR5.8、NFR5.9、NFR3.5、NFR3.7、NFR3.8、NFR2.4、NFR6.2、NFR4.2）は妥当である。なお、この漏れは NFR 設計の traceability.json から引き継がれている。 | 上の要件の行を足す。ALB の idle timeout は、仕様書に書くか、N/A の理由から外す。 | Unresolved |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > インフラのサービス: AWS Secrets Manager、IAM | 秘密は「タスクの起動時に、環境の値として読む」（実行の役割による注入）とあるが、サーバーのタスクの役割にも秘密の読み取りがあり、どちらの方式か決まっていない。注入なら、タスクの役割に読み取りは要らず、アプリのコードが送信係の資格を読める余地も不要になる。また、移行用の 1 回限りのタスクの実行の役割が定義されていない。(2) の実行の役割は、アプリと送信係の資格だけを取得するため、同じ役割を使うと、移行の資格を注入できずにタスクが起動しない。 | 秘密を注入で渡すか、実行時に読むかを 1 つに決める。注入なら、タスクの役割から秘密の読み取りを外す。移行用のタスクに専用の実行の役割を置き、移行の資格だけを取得できると書く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/monitoring-design.md > 数値（バックアップの成功）、アラーム（バックアップ） | 数値の表は「26 時間成功の数値がない」、アラームの表は「24 時間以内の成功がない」と、基準が違う。バックアップは毎日 1 回（日本時間 5:00〜6:00）で、完了の時刻が日によって動くため、24 時間で、欠測を異常とみなすと、誤警報になりうる。 | 基準を 26 時間（または同等の値）に 1 つにそろえる。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/monitoring-design.md > アラーム（エラー率、SLO の消費） | エラー率のアラームは「呼び出しが 20 件以上のとき」だけ評価する。規模は 100 人、1 日に数十件（NFR2、SC7 の 50 件）で、5 分に 20 件は、まず満たされず、このアラームは実質ほとんど鳴らない。5xx の急な悪化は、ヘルスチェックと、日次の SLO の消費でしか見つからない。SLO の消費の集計も、30 日のパーセンタイルは日次の値を合成できないため、集計の処理が元の指標を直接問い合わせる必要があり、その形が決まっていない。 | 最低の呼び出し数を、実際の量に合う窓（例: 1 時間で 5 件など）と数に直すか、この規模では 5xx の件数そのものを基準にする、と決める。SLO の集計は、日次の処理を採用して、元の指標を問い合わせる形で書く。 | New |
| R-12 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > 画面の配信、入口、Amazon S3 と CloudFront / monitoring-design.md > ログとトレース | (1) /api の経路で、CloudFront のキャッシュを使わないことと、Authorization 見出しを ALB へ転送することが書かれていない。既定のままだと、認証の見出しが落ちるか、API の応答がキャッシュされうる。(2) ALB のアクセスログを S3 に置くが、その保管用の S3 が仕様書にない。ALB のアクセスログは、KMS の鍵による暗号化を受け付けず、S3 管理の鍵（SSE-S3）に限られるため、「S3 は KMS の鍵」とそろえると設定が通らない。 | (1) /api のキャッシュ無効と、Authorization の転送を書く。(2) ログ用の S3 を仕様書に足し、暗号化は SSE-S3 と書く（90 日で削除）。 | New |
| R-13 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > インフラのサービス: AWS KMS、Amazon RDS、Amazon CloudWatch / cicd-pipeline.md > 環境の昇格、流れ（段階 8、9） | (1) KMS の鍵のポリシーは「そのサービスと、サーバーのタスクの役割だけ」とあり、SNS から SQS への配信、CloudWatch のアラーム（と EventBridge）から通知用の SNS への発行に鍵の使用を許す文が、名指しされていない。通知用のトピックを暗号化するかも不明。(2) RDS の自動のマイナー版の更新の扱いがない。(3) 本番の Terraform の変更の確認（plan）の人による確認が、段階 8 の承認より後に位置するのに、流れに項目がない。 | (1) 鍵のポリシーに、SNS、CloudWatch、EventBridge、CloudWatch Logs のサービスの許可を名指しで足す。(2) 自動のマイナー版の更新の有無と、適用の時間帯（メンテナンスの時間帯）を書く。(3) 本番の plan の確認を、段階 9 の中の確認項目として置くか、段階 8 の承認の対象に plan を含める。停止を伴う変更を、夜間と休日に限る確認項目も、あわせて置く。 | New |

> R-01 Reviewer note: IAM の行が、サーバーのタスクの役割（アプリと送信係の資格のみ）、実行の役割、移行用のタスクの役割（移行の資格のみ）に分かれ、サーバーは移行の資格を読めなくなった。SD11 を破る経路は閉じた。残る細部（移行の 1 回限りのタスクの実行の役割が未定義）は、下の新しい指摘に移した。

> R-02 Reviewer note: ALB と ECS のヘルスチェックは生存の確認だけになり、間隔 15 秒、不健全 3 回、健全 2 回、猶予 120 秒、stopTimeout 30 秒が決まった。DB を含む準備の確認はアラームだけに使い、切り替え中の扱い（3 回で警告、5 分で重大）も書かれた。NFR 設計 OB5、RL1 と矛盾しない。ALB の登録解除の待ち（deregistration delay）の数字は未記載だが、既定値で動くため阻害しない。

> R-03 Reviewer note: (3) の途絶えの検知（欠測を異常とみなす）は解消した。(2) のバックアップは EventBridge の指標に置き換わったが、基準が 24 時間（アラーム表）と 26 時間（数値表）で食い違う（下の新しい指摘）。(1) の SLO の消費は、日次の集計の処理か指標の数式の「または」のままで、どちらかに決まっていない。指標の数式では、30 日の窓と業務時間帯の絞りを作れない。深刻度は Major から Minor に下げる。

> R-04 Reviewer note: /api を同じ CloudFront から ALB へ向ける経路が決まり、ALB への直接の呼び出しの拒否、us-east-1 の証明書、CORS なしが書かれた。WAF も、費用の見方と未確認の点で整合した。キャッシュと Authorization 見出しの扱いは、下の新しい指摘に移した。

> R-05 Reviewer note: (1) ECR のクロスアカウントの複製と、(3) 段階 10 の自動の戻しは解消した。(2) の停止を伴う作業の扱いは「夜間と休日にだけ」と書かれたが、強制の仕組みがない。段階 8 の承認は、段階 9 の Terraform の変更の確認（plan）より前にあり、「適用の前に変更の確認を人が見る（本番）」は流れの中に位置がない。`apply_immediately` を使わない決まりも書かれていない。

> R-06 Reviewer note: SQS の可視性 60 秒、受信 5 回、DLQ の保持 14 日、RDS の削除保護、最終スナップショット、バックアップの時間帯、S3 のバージョニング、KMS の鍵のポリシーの方針が書かれた。残る細部は、下の新しい指摘にまとめた。

> R-07 Reviewer note: OB6 とそろえて業務時間帯の外も監視する形にし、最低の呼び出し数（20 件）、本番のみのタスク数のアラームが入った。最低の呼び出し数が、この規模では厳しすぎる点は、下の新しい指摘に移した。

> R-08 Reviewer note: NFR3.9 の N/A の理由の ALB のアイドルの時間切れ（60 秒）は、仕様書に書かれて解消した。NFR2.10、NFR2.11、NFR3.11、NFR3.12、NFR6.3、NFR8.2、NFR8.3 の行は足されていない。理由（センサーの上流の一覧に、これらがない）は理解できるが、3 つの資料は ID を直接引いているため、トレーサビリティの欠けは残る。ブロックはしない。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に検証ツールの指定なし） | 未実行 | NFR 設計の observability-design.md（OB5、OB6、OB8）、reliability-design.md（RL1、RL3）、scalability-design.md と、3 つの資料、traceability.json を、手で突き合わせた。 |

### Summary

前回の 3 つの Major（秘密の読み取りの範囲、DB を含むヘルスチェックによる ECS の置き換え、作れないアラーム）は、実質的に解消した。修正による新しい矛盾は、バックアップの基準の 24 時間と 26 時間の食い違いなど、いずれも軽微である。Critical と Major はなく、実装を妨げる設計の穴はない。

READY
