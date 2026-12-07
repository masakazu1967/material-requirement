## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > インフラのサービス: IAM、AWS Secrets Manager、データベースの役割 | IAM の行は「タスクの役割は、秘密の読み取りに限る」とだけ書き、読める秘密の範囲を決めていない。Secrets Manager の行は、アプリ、送信係、移行の 3 つの DB 資格を同じ保管庫に置き、「タスクの起動時に環境の値として読む」としている。サーバーのタスク（アプリと送信係）が移行の資格を読めると、安全の設計 SD11（アプリの役割は表の作成や変更の資格を持たない。outbox_event は INSERT と SELECT のみ）が実質的に破れる。侵害されたアプリが、移行の役割で outbox_event を書き換えられる。また、ECS の「実行の役割（execution role）」と「タスクの役割（task role）」の区別、Flyway の 1 回限りのタスクの役割も書かれていない。 | 秘密ごとに、読める主体を表にする。サーバーのタスクはアプリと送信係の資格だけ、移行の資格は Flyway 用の 1 回限りのタスク（と、その実行の役割）だけにする。実行の役割と、タスクの役割の分担も書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > 入口（ヘルスチェックは準備の確認に向ける）と、ECS の行 / monitoring-design.md > 数値（ヘルスチェック、ECS のタスクの数） | ALB のヘルスチェックを、データベース接続を含む準備の確認（readiness）に向けている。ECS は、ALB が不健全と見たタスクを置き換える。RDS の Multi-AZ の切り替え（通常 60 秒から 120 秒ほど。NFR 設計は「数十秒」と置いている）のあいだ、全タスクが同時に不健全になり、ECS が全タスクを置き換え続けて、DB が戻った後も停止が延びるおそれがある。デプロイ中の切り替えでは、circuit breaker が誤って巻き戻す可能性もある。さらに、DB の切り替えのたびに、重大のアラーム（連続 3 回の失敗、健全なタスクが 2 未満）が鳴る。NFR 設計 RL1 の「1 つの AZ が止まってもサービスは続く」と、この構成は両立しない。ヘルスチェックの間隔、不健全の回数、ECS の猶予の時間（health check grace period）、停止の待ち時間（stopTimeout、deregistration delay）の数字もない。 | ALB と ECS が使うヘルスチェックと、DB を含む準備の確認を分ける。例として、ALB と ECS のコンテナの確認は生存の確認（liveness）に向け、DB を含む準備の確認はアラームと切り替えの判断にだけ使う。または、不健全と判断するまでの時間を DB の切り替えより長く置く。間隔、回数、猶予、停止の待ち時間を数字で決め、DB の切り替え中の重大のアラームの扱いも書く。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/monitoring-design.md > アラーム（SLO の消費、バックアップ、出来事の遅れ）、SLI と SLO | 書かれたままでは、CloudWatch で作れないアラームがある。(1) 「30 日の窓で、エラーの許容の 50% を使った」は、標準のアラームの評価期間（最長 7 日相当）を超える。SLI の「業務時間帯（平日 7:00〜20:00）のみ」を数える方法（ALB の 5xx の指標は 24 時間分）も決まっていない。(2) 「24 時間以内の成功がない」は、イベントがないことを検知する形で、指標がない。出どころの「AWS Backup のイベント」も、RDS の自動バックアップとは別の仕組みである。(3) 未送信の出来事の経過時間は、アプリが出す自前の数値で、送信係やサーバーが止まると数値が途絶え、アラームが鳴らない。欠測データの扱い（treat missing data）が書かれていない。 | (1) SLO の計算の方法（CloudWatch Application Signals の SLO、指標の数式、定期の集計の指標など）と、業務時間帯の絞り方を決めて書く。(2) バックアップの成功は、RDS のイベント購読から作る指標か、RDS の最終の復元可能な時刻に基づく指標など、実際に出るもので定義する。(3) 途絶えの検知（欠測を「基準超え」とみなす、または、サーバーとは別の死活の指標を置く）を書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > 画面の配信、入口 | サーバーの API を、同じ CloudFront のドメインの /api にするか、別のドメインにするかを決めていない（「か」のまま）。どちらかで、ALB を CloudFront の背後に隠す方法（接続元の制限、秘密の見出し）、API の応答をキャッシュしない設定、Authorization 見出しの転送、CORS と CSP の中身が変わる。CloudFront の証明書は us-east-1 で作る必要があるが、リージョンを東京とする記述と並べて触れていない。WAF は、費用の見方では利用する前提、未確認の点では有無が未定、と食い違っている。 | API の経路を 1 つに決める。ALB への直接のアクセスの扱いと、証明書の作成場所、WAF の有無を、そろえて書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/cicd-pipeline.md > 流れ（段階 9、10）、デプロイの方式、環境の昇格 | (1) 段階 9 は、ステージングの ECR のイメージを、同じダイジェストで本番のアカウントへ渡すとしているが、ECR はアカウントごとであり、渡し方（クロスアカウントの複製か、取得の許可）と、本番のタスクの実行の役割の権限が書かれていない。(2) RL2 と NFR3.2 は、業務時間帯に停止を伴う作業をしないとしているが、本番の Terraform の適用（RDS のインスタンスの種類や、再起動が要るパラメータの変更は、停止を伴う）と DB の移行に、時間帯の制約も、`apply_immediately` を使わない決まりもない。ローリングは、サーバーの無停止しか保証しない。(3) 段階 10 の失敗の「前の版へ戻す」が、自動か手動か不明。 | イメージの本番への渡し方を決める。本番の適用に、停止を伴う変更は業務時間外にする決まりと、承認の確認項目を足す。段階 10 の戻し方を、自動か手動かで明記する。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/infrastructure-specification.md > インフラのサービス: Amazon SNS、Amazon SQS、Amazon RDS | 開発者が推測せずに作るには、数字が足りない。SQS の可視性の時間切れと、DLQ へ移す受信の回数の上限は「決める」とだけあり、値がない（FIFO では、失敗した 1 件がそのグループを止める）。RDS は、削除の保護、最終スナップショット、バックアップの時間帯、自動のマイナー版の更新の扱いがない。S3 は、ロールバックが「版つき」を前提にしているのに、バージョニングの記載がない。KMS で暗号化した SNS と SQS には、鍵のポリシー（SNS から SQS、CloudWatch のアラームから通知用の SNS）の許可が要るが、触れていない。 | 値と設定を、表に足す。DLQ の受信の上限と可視性の時間切れは、送信係と受け手の処理時間から決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/monitoring-design.md > アラーム（エラー率、ECS のタスクの数）、数値 | (1) エラー率のアラームだけが「業務時間帯に」で、NFR 設計 OB6 の定義（時間帯の限定なし）と食い違う。1 日に数十件の量では、サンプルが少なく、1 件の 5xx が 1% を大きく超えるので、最低の呼び出し数の条件が要る。(2) 「健全なタスクが 2 未満」は重大だが、ステージングはタスクが 1〜2 のため、常に鳴りうる。環境ごとの基準が書かれていない。 | OB6 とそろえるか、差の理由を書く。最低の呼び出し数と、環境ごとの基準を決める。 | New |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/infrastructure-design/traceability.json > upstream_ids と coverage | 実際に資源や設定で実現している要件が、行として出ていない。NFR2.11（ログ 90 日）、NFR3.12（ヘルスチェック）、NFR3.11（出来事の数値）、NFR2.10（構造化ログ）、NFR6.3（ログに個人情報なし）、NFR8.2 と NFR8.3（CI の関門）は、monitoring-design.md と cicd-pipeline.md が直接参照している。また、NFR3.9 の N/A の理由に「ALB の idle timeout を 15 秒の上限より長くする」とあるが、infrastructure-specification.md には書かれていない。N/A の理由のうち、他の行（NFR5.2、NFR5.6、NFR5.8、NFR5.9、NFR3.5、NFR3.7、NFR3.8、NFR2.4、NFR6.2、NFR4.2）は妥当である。なお、この漏れは NFR 設計の traceability.json から引き継がれている。 | 上の要件の行を足す。ALB の idle timeout は、仕様書に書くか、N/A の理由から外す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に検証ツールの指定なし） | 未実行 | 参照の確認は、NFR 設計の 5 資料、logical-components.md、NFR 要件の ID の一覧と、手で突き合わせた。 |

### Summary

NFR 設計の主要な決定（複数 AZ、送信係の別の役割と接続の溜まり、SNS と SQS の FIFO と DLQ、ローリングと自動の巻き戻し、OIDC、PITR の RPO と RTO）は、資源として実現されており、チームの決まり（GitHub Actions、ステージングは自動、本番は手動の承認、80% の関門）とも矛盾しない。ただし、秘密の読み取りの範囲が SD11 を破りうること、DB を含む準備の確認で ECS が置き換えを繰り返しうること、一部のアラームが CloudWatch で作れないことの 3 つの Major があるため、修正が要る。

NOT-READY
