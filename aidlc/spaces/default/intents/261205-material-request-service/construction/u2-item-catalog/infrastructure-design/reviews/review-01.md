## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-10T11:20:12Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > インフラのサービス（Amazon EC2 ASG、Amazon EBS） | ノード故障時に「同じ AZ で新しいインスタンスが同じディスクを付け直す」としているが、その仕組みが書かれていない。ASG は EBS ボリュームを自動では付け直さず、「終了時もディスクを残す」だけでは新しいインスタンスが空のボリュームを新規に作る。ECS の EC2 起動でタスクが同じ AZ の同じボリュームを bind する方法（起動時の attach 処理、ライフサイクルフック、AZ 固定の配置）も、rolling 更新時の minimumHealthyPercent と、1インスタンス1タスクの制約の関係も未定である。これは NFR3.2 を「OK」とする根拠の中心であり、「確かめる」とだけ仮定に置かれている。 | ボリュームを ASG と独立した資源として定義し、起動時にそのボリュームを attach して mount する方式（user-data またはライフサイクルフック）を決めて書く。ECS サービスのデプロイ設定（AZ ごとに1サービスか、最小健全割合と最大割合）、cluster.initial_cluster_manager_nodes と AZ 属性（node.attr.zone）の設定方針、Cloud Map の登録方法も示す。ボリュームが新規に作られた場合に複製から再同期されることも書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/reliability-design.md > RL1、および nfr-design/logical-components.md > 検索のサービス行と図 | 仕様の「設計への影響」の一覧に RL1 と logical-components が含まれていない。RL1 は「2つのゾーンにデータのノードを1つずつ」、logical-components は「Amazon OpenSearch Service、2つのゾーンに2ノード」、図は「OpenSearch 2AZ」のままである。3ノード・3 AZ の自前構成と矛盾し、NFR3.2 の根拠の記述が食い違う。SD2、SD8、RL5、SC1 は直っているが、この2か所が残っている。 | RL1 を3ノード・3 AZ・管理の過半数（2/3）の記述に直し、logical-components の表と図を自前の OpenSearch（ECS の EC2 起動）、3 AZ、Cloud Map に直す。仕様の「設計への影響」の一覧にも2件を足す。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/monitoring-design.md > 数値と指標、知らせる | 自前運用の故障モード（ノード喪失、ディスク満杯、ヒープ枯渇、証明書の期限切れ）に対し、知らせの閾値はあるが、対応手順の設計がない。「手順は後の段階で置く」と先送りされている。証明書の期限は「30日前に知らせる」とあるのに、その値を出す指標がない。ディスクは7割で知らせるだけで、Lucene の水位線（85% 以降の割り当て停止、読み取り専用化）への対処がない。健全性の確認が「サーバーまたは小さな処理」に依存し、確認元が止まると全部の知らせが消える（デッドマンの検知がない）。年1回の証明書の入れ替えは全ノードのローリング再起動を伴うが、その手順の概要もない。 | 次を示す。(1) 証明書の残日数の指標と、確認の仕組み。(2) ノード喪失、ディスク満杯と水位線、ヒープ、証明書の入れ替えの運用手順の項目と持ち主（概要でよい）。(3) 確認元が止まったときの検知（指標の欠測を知らせる）。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > ネットワーク | u1 の VPC は2 AZ だが、3つ目の AZ の非公開サブネットの出口（NAT）の経路が書かれていない。NAT が u1 の2 AZ にしかなければ、第3 AZ のノードはどれかの NAT を AZ をまたいで使うか、出口がない。ECR のイメージ取得、Secrets Manager、CloudWatch Logs への経路が、NAT の AZ の停止で途切れる。VPC エンドポイントの要否も未定である。 | 第3 AZ のサブネットのルートの方針（NAT の置き方、または ECR、Secrets Manager、Logs 用の VPC エンドポイント）と、その費用を書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-specification.md > 費用の見方 | 費用は「確かではない」と明示されており、その点は誠実である。ただし、配置の表で「マネージドより低い見込み」と言い切り、比較対象のマネージド版（3〜6万円）も未確認の記憶に基づく。バースト型の t4g のクレジット切れ（CPU 使用率が高いと制限される）、NAT・Cloud Map・ログ・運用の人件費も合計に入っていない。 | 比較の文言を「未確認」に揃え、含めていない費用の項目を明記する。コードの生成の前の計算機での確認を、完了条件として書く。t4g のクレジット方針（無制限モードなど）も決める。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/cicd-pipeline.md > 試験（段階2）、性能の試験 | Testcontainers の OpenSearch が、本番と同じ TLS（自己署名の認証局）と基本認証、arm64 のイメージの構成で動くか不明である。本番の認証経路（証明書の検証と信頼）が試験されない。ノード喪失とローリング更新（複製への切り替え）の試験もない。10万件の夜間の性能試験の実行環境（メモリ、runner）も未定である。 | 認証つきの接続を含めた試験の範囲を決める。ステージング（1ノード）では再現できないノード喪失の確認を、どこで行うかを書く。性能試験の実行環境を決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/infrastructure-design/infrastructure-design-questions.md > Q1〜Q3 | 質問の文書が、マネージドの OpenSearch Service を前提にした選択肢のままで、[Answer] が空である。仕様は [Q1] の B（自前の OpenSearch）に基づくと書くが、この文書からは決定内容が読めず、Q3（費用の許容）の回答も確認できない。 | 質問の文書に、決定（自前の OpenSearch、ECS の EC2 起動）と回答、Q2 の扱い、Q3 の状態を反映する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor fire traceability (infrastructure-design) | `{"fire_id":"42d4fdd5","result":"passed"}` | 上流の NFR の ID は漏れなく OK または理由つきの N/A になっている。N/A の理由も妥当（u1 の資源、サーバーの中の処理、画面の設計）。 |

### Summary

3 ノード・3 AZ・全ノードが管理の資格を持つ構成は、NFR3.2 の管理の過半数については妥当である。ただし、その成否を決める EBS の付け直しの仕組みが未設計であること、NFR 設計の RL1 と logical-components が旧構成のまま残っていること、自前運用の故障モードの手順と証明書の指標がないことの3点が Major であり、NOT-READY とする。必須セクション（Sources、Assumptions & Open Questions）はあり、IaC の全文も含まれていない。
