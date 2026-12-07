## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/scalability-design.md > SC4、SC5 / reliability-design.md > RL6 | 出来事の送信係が、申請ごとの順序を守れる形になっていない。(1) 失敗した出来事が再試行の待ち（最大5分）に入ったとき、同じ申請の後続の出来事を止める（先頭で詰まらせる）決まりがない。止めないと、sequence 2 が 1 より先に SNS FIFO へ入る。(2) 100件を先に読んでから申請ごとに助言ロックを取る流れだと、別インスタンスが読み済みの古い一覧で、送信済みの出来事を再び送る。SNS FIFO の重複排除は5分の窓なので、最大5分の再試行間隔や障害のあとでは、窓の外の重複と並べ替えが起きる。(3) pg_try_advisory_xact_lock は取引の終わりまで続く。送信（時間切れ3秒）と送信済みの更新を同じ取引に入れる必要があり、接続を外への呼び出しの間ずっと握る。RL8 の「取引の中で外を待たない」、PD3 の接続10本、論理的な部品の「短い取引だけ」と矛盾する。SNS が遅いと、接続の溜まりが枯れて業務の呼び出しに響く。(4) 契約 C3 の未決事項「sequence を申請ごとに採番する方法」を、この設計が決めていない。 | 送信係の1回の処理を明文化する。ロックを取った後に、その申請の未送信を sequence 順に読み直し、先頭の失敗で後続を送らない。申請ごとに次の再試行の時刻を持つ。ロックと接続を保持する時間の上限と、送信の取引の分け方（ロック中に SNS を呼ぶかどうか）を決め、RL8 と PD3 と矛盾しない形にする。受け手の eventId と sequence による重複・並べ替えの吸収を、NFR の前提として書く。sequence の採番方法（版番号で守られた同じ取引の中で採番する、など）を決める。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/performance-design.md > Assumptions & Open Questions（1つ目）、PD4、PD5、時間の割り当て | NFR2.2（95%が2秒以内）を満たす根拠が成り立たない。使い回しに外れた呼び出しを95パーセンタイルの対象から外すと書くが、監視の SLI（OB8）は全呼び出しを対象にしており、目標の読み替えになっている。「使い回しに当たる呼び出しが95%を十分に超える」という見込みも怪しい。15分で期限が切れる使い回しはインスタンスごとに別で、申請は1日に数十件、利用者100人、2〜4インスタンスなので、1人あたりの操作は少なく、多くの呼び出しが外れる。さらに、一覧（PD1の1ページ分）が申請者などの氏名を表示する場合、外れた従業員ごとに人事の情報を呼ぶ。そのまとめ読み、並列の上限、一覧全体の期限が設計にない。人事の情報の実際の応答時間は未確認で、時間切れ3秒が唯一の上限である。 | 当たり率を、利用の頻度から見積もるか、1回目で測る前提にして、目標を満たせない場合の対策（複数従業員の一括の読み取り、期限切れ前の先読み、使い回し期間は NFR5.8 の15分を超えない範囲での設計）を決める。一覧の氏名の解決の方法（一括、並列の上限）を決める。95パーセンタイルの対象の定義を、要件と監視の SLI と揃える。揃えられないときは、要件の変更を、人に確認してもらう。 | Unresolved |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/performance-design.md > PD1 | 一覧の1ページを「50件まで」としているが、契約 C1 と規模の要件は「20件ごと」である（契約 C1 の未決事項でも20件と書かれている）。契約と食い違う数値を、NFR の設計が独自に置いている。 | PD1 を20件に直す。50件にしたい場合は、契約の持ち主（C1）に変更を依頼し、その結果を反映する。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/observability-design.md > OB6、OB8 | OB8 は「知らせる基準は目標を割る手前に置く」と書くが、応答時間の知らせる基準は2.5秒超で、同じ文書の SLO（95パーセンタイル2秒）より緩い。5xx 1% も可用性の許容の0.5%より緩い。また、アラートは全呼び出しの値で、SLO は一覧と内容だけの値で、対象が違う。 | 基準を SLO の手前（例: 2秒超、5xx 0.5%超）に直すか、窓の違いを理由にして緩い値を選ぶ根拠を書く。対象の呼び出しを揃える。 | Unresolved |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/reliability-design.md > RL4 | サーキットブレーカーの条件が、件数の窓（直近10回）で、利用が少ない（1日に数十件）このサービスでは、数時間前の失敗が残る。再試行の3回を1回ずつ数えると、論理的には失敗2回前後で遮断する。再試行がブレーカーの内側か外側かも未定義。再試行の合計で10秒に収まるのは9.6秒で、そのあとの取引（文2秒）を含む呼び出し全体（RL9: 10秒）を超えうる。 | 最小の呼び出し数、時間ベースの窓、再試行の位置を決める。10秒の全体の期限が、人事の情報の読み取りだけの期限か、呼び出し全体かを揃える。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/reliability-design.md > RL5、security-design.md > SD1 | 署名の鍵（JWKS）の扱いが不足している。未知の kid が来るたびに鍵を取りに行く攻撃への対策（再取得の間隔の下限、否定の使い回し）がない。標準の Spring Security の設定では、使い回しの期限が切れたあとの取得失敗で、保持した鍵で続ける動きにならないことがあり、RL5 の「取得が失敗しても保持した鍵で続ける」には明示の設定が要る。 | 鍵の使い回しの期限、再取得の最小間隔、取得失敗時の動きを決め、RL5 と SD1 に書く。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/security-design.md > SD11、Assumptions & Open Questions / reliability-design.md > RL7 | (1) 送信係はアプリと同じ接続の役割で動く（論理的な部品: サーバーの中）ので、「送信係だけが outbox_delivery を更新する」は、データベースの権限では守れない。(2) 機能の設計の OutboxEvent は deliveryStatus を持ち、IdempotencyRecord は responseStatus と版番号だけを持つ。NFR の設計は表の分割と「保存した応答」を決めているが、実体の更新は「コード生成のとき」へ先送りしている。(3) outbox_event と outbox_delivery の紐付け（同じ取引で未送信の行を作るか）が明記されていない。 | SD11 の文言を実際に守れる範囲に直す（アプリの役割は outbox_delivery の UPDATE だけを持つ、など）。機能の設計との差分（deliveryStatus の分割、冪等の応答の中身）を、整合の課題として記録し、保存する応答に氏名などの個人情報を含めないことを明記する。 | Resolved (reviewer) |
| R-08 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/performance-design.md > PD1、時間の割り当て（使い回しに外れる行）、Assumptions & Open Questions（1 つ目） | 承認待ちの一覧は、最大 20 人の別々の申請者の氏名を解決する。使い回しはインスタンスごと、15 分、1 日に数十件なので、一覧を開く時点で多くが外れる。人事の情報への読み取りは、契約 C4 の HrDirectoryPort で getEmployee の 1 件ずつだけで、まとめ読みの口はない。PD1 の並行 5 件と、前提の通常の応答 0.5 秒では、20 件で 4 回に分かれ、約 2 秒かかる。データベースの 0.5 秒を足すと約 2.5 秒になり、割り当て表の「外れたとき 1 秒以内」と NFR2.2（95% が 2 秒以内）の両方を超える。この一覧は、前提の「時間切れに達するのは 5% 未満」では救えない、平常の遅さである。 | 数字を合わせる。選択肢は、一覧の氏名の並行数を上げる、一覧で氏名の解決を一覧の応答から外す（画面が別に非同期で読む）、使い回しの先読み、HrDirectoryPort にまとめ読みを足す契約変更の依頼、のいずれか。割り当て表の行を、その結果の一覧の見積りに直す。どれも取れない場合は、NFR2.2 の対象の読み替えを人に確認する。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/scalability-design.md > SC4（取り出し、記録）、reliability-design.md > RL6 | 取り出しの条件に、貸し出しの期限が切れていること（または未貸し出し）が書かれておらず、貸し出し中のものを次の 1 秒の周期で別のインスタンスが取り直せるように読める。また、記録の取引は「成功したものを送信済みにする」だけで、失敗時の回数と次の送信の時刻（RL6 の最大 5 分の間隔）を書く場所がない。貸し出しの期限切れのあとに、遅れた元のインスタンスが送ると、順序が入れ替わりうるが、受け手が sequence で並べ直す前提（契約 C3）の明記もない。 | SC4 に、取り出しの条件として「貸し出しの期限が切れている」を足す。記録の取引に、失敗時の回数と次の送信の時刻の更新を書く。受け手が eventId と sequence で重複と並べ替えを吸収する前提を、SC5 に一文で書く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/performance-design.md > 時間の割り当て（うち データベース の備考） | 備考に「1 ページ 50 件で足りる想定」が残っており、PD1 と契約 C1 の 20 件と食い違う。 | 「1 ページ 20 件」に直す。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-design/reliability-design.md > Assumptions & Open Questions（1 つ目） | 「直近 10 回、50%、30 秒、試す 3 回」と書いているが、RL4 は時間で数える直近 5 分、最低 5 回に変わっており、前提の欄が古い。 | 前提の欄の数字を RL4 に合わせる。 | New |

> R-01 Reviewer note: event_seq の採番（SC4、契約 C3 の未決事項に回答）、3 つの短い取引、同じ申請の小さい連番の未送信が残るものは取り出さない条件、送信の取引外化、別の役割と別の溜まり（SD11、論理的な部品の共有の資源）で、RL8、PD3 との矛盾は解消した。細かい残りは新規の指摘に記載した。

> R-02 Reviewer note: 目標を全呼び出しに含め、前提を測る約束にした点は改善した。しかし、一覧の氏名の解決（PD1: 並行 5 件）と時間の割り当て表（使い回しに外れる分は 1 秒以内）が数字の上で成り立たない。詳細は新規の指摘 1。OB8 の SLI の対象の食い違いは R-04 に残る。

> R-03 Reviewer note: PD1 は 20 件になり、契約 C1 と一致した。時間の割り当て表に古い「50 件」が残っている。新規の指摘 3。

> R-04 Reviewer note: OB8 に、短い窓の基準は別の物差しという理由を書き、OB9 も足したので、基準値の緩さは理由つきで許容できる。残るのは、SLO の対象の定義が、要件 NFR2.2（一覧、内容、提出、承認、/me の各呼び出し）と違い、OB8 は一覧と内容だけである点。

> R-05 Reviewer note: 時間ベースの窓、最低 5 回、再試行の外側、全体 15 秒（RL9）で整合した。古い数字が前提の欄に残っている。新規の指摘 4。

> R-06 Reviewer note: RL5 に、取得の時間切れ、24 時間の保持、未知の kid の再取得は 5 分に 1 回、を明記した。

> R-07 Reviewer note: SD11 は、アプリの役割と送信係の役割を分け、outbox_event と未送信の outbox_delivery を同じ取引で追加すると明記した。deliveryStatus の分割と保存する応答に個人情報を含めないこと（RL7）も記録されている。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| なし（この段階に検証ツールの指定なし） | 該当なし | traceability.json の NFR ID と、設計の ID（PD、SD、SC、RL、OB）の対応を手作業で突き合わせた。参照先はすべて存在する。NFR2.12 などの対象に OB9 は含まれないが、OB8 の補足なので影響はない。 |

### Summary

iteration 1 の出来事の送信係、一覧の件数、ブレーカー、JWKS、権限の指摘は実質的に解消し、新しい矛盾は小さな残りだけである。未解決の Major は 1 件（承認待ちの一覧の氏名の解決が 2 秒の目標に収まらない）で、READY の条件（Major が 2 件以下、Critical なし）を満たすが、実装前に数字の整合を取ることを推奨する。

READY
