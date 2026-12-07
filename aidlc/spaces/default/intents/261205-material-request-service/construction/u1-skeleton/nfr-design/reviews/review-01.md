## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/scalability-design.md > SC4、SC5 / reliability-design.md > RL6 | 出来事の送信係が、申請ごとの順序を守れる形になっていない。(1) 失敗した出来事が再試行の待ち（最大5分）に入ったとき、同じ申請の後続の出来事を止める（先頭で詰まらせる）決まりがない。止めないと、sequence 2 が 1 より先に SNS FIFO へ入る。(2) 100件を先に読んでから申請ごとに助言ロックを取る流れだと、別インスタンスが読み済みの古い一覧で、送信済みの出来事を再び送る。SNS FIFO の重複排除は5分の窓なので、最大5分の再試行間隔や障害のあとでは、窓の外の重複と並べ替えが起きる。(3) pg_try_advisory_xact_lock は取引の終わりまで続く。送信（時間切れ3秒）と送信済みの更新を同じ取引に入れる必要があり、接続を外への呼び出しの間ずっと握る。RL8 の「取引の中で外を待たない」、PD3 の接続10本、論理的な部品の「短い取引だけ」と矛盾する。SNS が遅いと、接続の溜まりが枯れて業務の呼び出しに響く。(4) 契約 C3 の未決事項「sequence を申請ごとに採番する方法」を、この設計が決めていない。 | 送信係の1回の処理を明文化する。ロックを取った後に、その申請の未送信を sequence 順に読み直し、先頭の失敗で後続を送らない。申請ごとに次の再試行の時刻を持つ。ロックと接続を保持する時間の上限と、送信の取引の分け方（ロック中に SNS を呼ぶかどうか）を決め、RL8 と PD3 と矛盾しない形にする。受け手の eventId と sequence による重複・並べ替えの吸収を、NFR の前提として書く。sequence の採番方法（版番号で守られた同じ取引の中で採番する、など）を決める。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/performance-design.md > Assumptions & Open Questions（1つ目）、PD4、PD5、時間の割り当て | NFR2.2（95%が2秒以内）を満たす根拠が成り立たない。使い回しに外れた呼び出しを95パーセンタイルの対象から外すと書くが、監視の SLI（OB8）は全呼び出しを対象にしており、目標の読み替えになっている。「使い回しに当たる呼び出しが95%を十分に超える」という見込みも怪しい。15分で期限が切れる使い回しはインスタンスごとに別で、申請は1日に数十件、利用者100人、2〜4インスタンスなので、1人あたりの操作は少なく、多くの呼び出しが外れる。さらに、一覧（PD1の1ページ分）が申請者などの氏名を表示する場合、外れた従業員ごとに人事の情報を呼ぶ。そのまとめ読み、並列の上限、一覧全体の期限が設計にない。人事の情報の実際の応答時間は未確認で、時間切れ3秒が唯一の上限である。 | 当たり率を、利用の頻度から見積もるか、1回目で測る前提にして、目標を満たせない場合の対策（複数従業員の一括の読み取り、期限切れ前の先読み、使い回し期間は NFR5.8 の15分を超えない範囲での設計）を決める。一覧の氏名の解決の方法（一括、並列の上限）を決める。95パーセンタイルの対象の定義を、要件と監視の SLI と揃える。揃えられないときは、要件の変更を、人に確認してもらう。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/performance-design.md > PD1 | 一覧の1ページを「50件まで」としているが、契約 C1 と規模の要件は「20件ごと」である（契約 C1 の未決事項でも20件と書かれている）。契約と食い違う数値を、NFR の設計が独自に置いている。 | PD1 を20件に直す。50件にしたい場合は、契約の持ち主（C1）に変更を依頼し、その結果を反映する。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/observability-design.md > OB6、OB8 | OB8 は「知らせる基準は目標を割る手前に置く」と書くが、応答時間の知らせる基準は2.5秒超で、同じ文書の SLO（95パーセンタイル2秒）より緩い。5xx 1% も可用性の許容の0.5%より緩い。また、アラートは全呼び出しの値で、SLO は一覧と内容だけの値で、対象が違う。 | 基準を SLO の手前（例: 2秒超、5xx 0.5%超）に直すか、窓の違いを理由にして緩い値を選ぶ根拠を書く。対象の呼び出しを揃える。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/reliability-design.md > RL4 | サーキットブレーカーの条件が、件数の窓（直近10回）で、利用が少ない（1日に数十件）このサービスでは、数時間前の失敗が残る。再試行の3回を1回ずつ数えると、論理的には失敗2回前後で遮断する。再試行がブレーカーの内側か外側かも未定義。再試行の合計で10秒に収まるのは9.6秒で、そのあとの取引（文2秒）を含む呼び出し全体（RL9: 10秒）を超えうる。 | 最小の呼び出し数、時間ベースの窓、再試行の位置を決める。10秒の全体の期限が、人事の情報の読み取りだけの期限か、呼び出し全体かを揃える。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/reliability-design.md > RL5、security-design.md > SD1 | 署名の鍵（JWKS）の扱いが不足している。未知の kid が来るたびに鍵を取りに行く攻撃への対策（再取得の間隔の下限、否定の使い回し）がない。標準の Spring Security の設定では、使い回しの期限が切れたあとの取得失敗で、保持した鍵で続ける動きにならないことがあり、RL5 の「取得が失敗しても保持した鍵で続ける」には明示の設定が要る。 | 鍵の使い回しの期限、再取得の最小間隔、取得失敗時の動きを決め、RL5 と SD1 に書く。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/security-design.md > SD11、Assumptions & Open Questions / reliability-design.md > RL7 | (1) 送信係はアプリと同じ接続の役割で動く（論理的な部品: サーバーの中）ので、「送信係だけが outbox_delivery を更新する」は、データベースの権限では守れない。(2) 機能の設計の OutboxEvent は deliveryStatus を持ち、IdempotencyRecord は responseStatus と版番号だけを持つ。NFR の設計は表の分割と「保存した応答」を決めているが、実体の更新は「コード生成のとき」へ先送りしている。(3) outbox_event と outbox_delivery の紐付け（同じ取引で未送信の行を作るか）が明記されていない。 | SD11 の文言を実際に守れる範囲に直す（アプリの役割は outbox_delivery の UPDATE だけを持つ、など）。機能の設計との差分（deliveryStatus の分割、冪等の応答の中身）を、整合の課題として記録し、保存する応答に氏名などの個人情報を含めないことを明記する。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に検証ツールの指定なし） | 該当なし | traceability.json の34件の NFR ID は、設計の ID に対応づけ済みで、突き合わせは手作業で行った |

### Summary

NFR ID の対応と暗号化、認証、監査の改ざん防止（SD11）の方向は妥当である。ただし、出来事の送信係の順序の保証と取引の扱い、人事の情報の使い回しの当たり率に頼った 2 秒の目標、契約と食い違う一覧の件数の3点が、実装前に直す必要のある Major で、NOT-READY とする。

NOT-READY
