## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-10T11:22:44Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > インフラのサービス（Amazon EC2 ASG、Amazon EBS） | ノード故障時に「同じ AZ で新しいインスタンスが同じディスクを付け直す」としているが、その仕組みが書かれていない。ASG は EBS ボリュームを自動では付け直さず、「終了時もディスクを残す」だけでは新しいインスタンスが空のボリュームを新規に作る。ECS の EC2 起動でタスクが同じ AZ の同じボリュームを bind する方法（起動時の attach 処理、ライフサイクルフック、AZ 固定の配置）も、rolling 更新時の minimumHealthyPercent と、1インスタンス1タスクの制約の関係も未定である。これは NFR3.2 を「OK」とする根拠の中心であり、「確かめる」とだけ仮定に置かれている。 | ボリュームを ASG と独立した資源として定義し、起動時にそのボリュームを attach して mount する方式（user-data またはライフサイクルフック）を決めて書く。ECS サービスのデプロイ設定（AZ ごとに1サービスか、最小健全割合と最大割合）、cluster.initial_cluster_manager_nodes と AZ 属性（node.attr.zone）の設定方針、Cloud Map の登録方法も示す。ボリュームが新規に作られた場合に複製から再同期されることも書く。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/reliability-design.md > RL1、および nfr-design/logical-components.md > 検索のサービス行と図 | 仕様の「設計への影響」の一覧に RL1 と logical-components が含まれていない。RL1 は「2つのゾーンにデータのノードを1つずつ」、logical-components は「Amazon OpenSearch Service、2つのゾーンに2ノード」、図は「OpenSearch 2AZ」のままである。3ノード・3 AZ の自前構成と矛盾し、NFR3.2 の根拠の記述が食い違う。SD2、SD8、RL5、SC1 は直っているが、この2か所が残っている。 | RL1 を3ノード・3 AZ・管理の過半数（2/3）の記述に直し、logical-components の表と図を自前の OpenSearch（ECS の EC2 起動）、3 AZ、Cloud Map に直す。仕様の「設計への影響」の一覧にも2件を足す。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/monitoring-design.md > 数値と指標、知らせる | 自前運用の故障モード（ノード喪失、ディスク満杯、ヒープ枯渇、証明書の期限切れ）に対し、知らせの閾値はあるが、対応手順の設計がない。「手順は後の段階で置く」と先送りされている。証明書の期限は「30日前に知らせる」とあるのに、その値を出す指標がない。ディスクは7割で知らせるだけで、Lucene の水位線（85% 以降の割り当て停止、読み取り専用化）への対処がない。健全性の確認が「サーバーまたは小さな処理」に依存し、確認元が止まると全部の知らせが消える（デッドマンの検知がない）。年1回の証明書の入れ替えは全ノードのローリング再起動を伴うが、その手順の概要もない。 | 次を示す。(1) 証明書の残日数の指標と、確認の仕組み。(2) ノード喪失、ディスク満杯と水位線、ヒープ、証明書の入れ替えの運用手順の項目と持ち主（概要でよい）。(3) 確認元が止まったときの検知（指標の欠測を知らせる）。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > ネットワーク | u1 の VPC は2 AZ だが、3つ目の AZ の非公開サブネットの出口（NAT）の経路が書かれていない。NAT が u1 の2 AZ にしかなければ、第3 AZ のノードはどれかの NAT を AZ をまたいで使うか、出口がない。ECR のイメージ取得、Secrets Manager、CloudWatch Logs への経路が、NAT の AZ の停止で途切れる。VPC エンドポイントの要否も未定である。 | 第3 AZ のサブネットのルートの方針（NAT の置き方、または ECR、Secrets Manager、Logs 用の VPC エンドポイント）と、その費用を書く。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > 費用の見方 | 費用は「確かではない」と明示されており、その点は誠実である。ただし、配置の表で「マネージドより低い見込み」と言い切り、比較対象のマネージド版（3〜6万円）も未確認の記憶に基づく。バースト型の t4g のクレジット切れ（CPU 使用率が高いと制限される）、NAT・Cloud Map・ログ・運用の人件費も合計に入っていない。 | 比較の文言を「未確認」に揃え、含めていない費用の項目を明記する。コードの生成の前の計算機での確認を、完了条件として書く。t4g のクレジット方針（無制限モードなど）も決める。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/cicd-pipeline.md > 試験（段階2）、性能の試験 | Testcontainers の OpenSearch が、本番と同じ TLS（自己署名の認証局）と基本認証、arm64 のイメージの構成で動くか不明である。本番の認証経路（証明書の検証と信頼）が試験されない。ノード喪失とローリング更新（複製への切り替え）の試験もない。10万件の夜間の性能試験の実行環境（メモリ、runner）も未定である。 | 認証つきの接続を含めた試験の範囲を決める。ステージング（1ノード）では再現できないノード喪失の確認を、どこで行うかを書く。性能試験の実行環境を決める。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-design-questions.md > Q1〜Q3 | 質問の文書が、マネージドの OpenSearch Service を前提にした選択肢のままで、[Answer] が空である。仕様は [Q1] の B（自前の OpenSearch）に基づくと書くが、この文書からは決定内容が読めず、Q3（費用の許容）の回答も確認できない。 | 質問の文書に、決定（自前の OpenSearch、ECS の EC2 起動）と回答、Q2 の扱い、Q3 の状態を反映する。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > Assumptions & Open Questions（EC2 起動の ECS と EBS の付け直し） | 「ノードが故障したとき、同じ AZ で、同じディスクを付け直す」と書かれたままで、配置の表の「ディスクの付け直しは、しない」と矛盾する。読み手が旧方式を実装する恐れがある。 | この項目を、複製による復旧（空のディスクで参加して再複製）を、コードの生成の最初に確かめる、という内容に書き直す。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/monitoring-design.md > 知らせる、数値と指標 | 「確認元の健康」の心拍が来ない場合の知らせが、知らせの表にない。また、クラスターが全停止して確認の処理が接続できないとき、「ノード数」の指標が欠測になり「3未満」の知らせが発火しない恐れがある（接続失敗を0として出すか、欠測を異常とするかの規定がない）。 | 知らせの表に心拍の欠測の行を足す。接続できないときは、ノード数0を出す（または欠測を異常とする）と決めて書く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/monitoring-design.md > 自前の運用の手順（クラスター全体の喪失） | 初回の形成の後は initial_cluster_manager_nodes を外す方針のため、3ノードすべてを失ったあとの再起動で、再び形成の設定が要るかどうかが書かれていない。インスタンスの大きさの変更の入れ替え（ASG の更新）の手順の概要もない。ECS の Cloud Map 登録に必要なネットワークの方式（awsvpc）も未記載。 | 全体喪失のときの再形成の設定、インスタンスの種類変更の手順、ネットワークの方式を、運用の要約か仕様に一行ずつ足す（コードの生成の最初に確かめる項目でもよい）。 | New |

> R-01 Reviewer note: ノードの復旧は複製による方式に変わり、ASG（AZ ごとに最小1、最大1）、AZ ごとの ECS サービス、デプロイの最小0%、最大100%、複製2、終了時にディスクを消す設定、Cloud Map の固定名、seed_hosts、初回のみの initial_cluster_manager_nodes が仕様に書かれた。ただし仕様の「Assumptions & Open Questions」に、旧方式（同じディスクを付け直す）の記述が残っており、新方式と矛盾する（新しい指摘を参照）。

> R-02 Reviewer note: reliability-design RL1 と logical-components の表と図は、3ノード、3 AZ、自前の OpenSearch に直っている。

> R-03 Reviewer note: 運用手順の表、証明書の残り日数の指標、確認元の心拍と欠測の扱いが足された。ただし、知らせの表に心拍の欠測の行がない点が残る（新しい指摘を参照）。

> R-04 Reviewer note: 第3 AZ は u1 の NAT を使い、AZ 障害時の影響と S3 のゲートウェイ型エンドポイントが書かれた。

> R-05 Reviewer note: 費用の文言を「確かめていない」に揃え、含めていない項目を足した。t4g のクレジットは標準と決めた。計算機での確認は前提として書かれている。

> R-06 Reviewer note: TLS と基本認証での試験、ノード喪失の手動の訓練、性能試験の実行環境が書かれた。

> R-07 Reviewer note: 質問の文書の下部に、Q1 から Q3 の回答と扱いが記録された。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability（`aidlc engine sensor fire traceability --stage infrastructure-design`） | `"result":"passed"`（fire_id 7ad6f5f8） | 追跡の対応に問題はない。 |

### Summary

前回の Major 3件（ノード復旧の方式、RL1 と logical-components の食い違い、運用手順の欠落）は解消され、複製による復旧と3 AZ の構成が一貫している。残るのは、旧方式の記述の残り、心拍の知らせ、全体喪失時の再形成の記述という Minor のみで、実装を妨げないため READY とする。
