## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-10T10:50:52Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/reliability-design.md > RL3 再試行、障害の場面と振る舞い | 再試行は 2、4、8…秒（上限5分）で最大10回、合計およそ18分で「失敗」になり、以後は手作業（再反映または全件の作り直し）でしか復旧しない。一方、障害の場面の表は、検索のサービスの停止で「反映待ちは、たまる。回復後に反映」と書く。検索のサービスが18分を超えて止まる（RTO は4時間）と、停止中の全件が「失敗」へ落ち、回復後に自動では反映されない。さらに「失敗が1件でもあれば知らせる」(OB3) が大量に鳴る。表の記述と再試行の設計が食い違う。 | 検索のサービスの停止（遮断が開いている間）は、試行回数を数えず、反映の処理を一時停止して、回復後に自動で再開する設計にする。「失敗」への移動は、検索のサービス自体は健全なのに特定の記録だけが失敗するときに限る。表の記述と合わせる。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/scalability-design.md > SC4、logical-components.md > 反映の処理、reliability-design.md > Assumptions | u1 の送信係に相乗りするとき、出来事の送信と物品の反映を「別々の件数の予算」で読むだけで、「片方が、もう片方を止めない」と書いている。件数の予算は時間の独占を防がない。検索のサービスの応答が遅い、または止まっているとき、同じ処理の中で順に呼ぶと、バルク書き込みの待ち（時間切れ未定義）が、出来事の送信（申請の提出など）を遅らせる。バルク書き込み側の時間切れ、実行の分離（別のスレッドや別の周期）、遮断との連動が、どこにも設計されていない。Q1 の A の主なリスクに、仕組みが答えていない。 | 検索への書き込みに時間切れ（例: 数秒）と、出来事の送信と別の実行枠（別のスレッド、または時間の予算）を置くと書く。検索のサービスの停止中は、反映の側だけを止め、出来事の送信を妨げないことを、設計の項目として明記する。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/reliability-design.md > RL3 反映、scalability-design.md > SC5 | 「外部の版番号を付け、古い版は拒否する。同じ書き込みの繰り返しは冪等」とあるが、同じ版の再書き込み（再試行、作り直しの追いつきの二重の書き込み、複数インスタンスの重複した読み取り）を、成功として扱うかが決まっていない。外部の版番号の方式は、通常、同じ版や古い版を競合（409）として拒否する。この結果を失敗として数えると、成功済みの記録が10回再試行されて「失敗」になる。また、複数のインスタンスが反映待ちを読むときの排他（同じ記録の二重処理、同じ物品の版の順序）も書かれていない。 | 版の競合（同じ版、または古い版）は、成功（上書きされた、または既に反映済み）として扱うと決める。同じ版を受け入れる方式を選ぶか、競合の応答を成功にする。複数インスタンスでの反映待ちの読み取りの排他（行の確保または代表の1つ）を設計に書く。 | Resolved (reviewer) |
| R-04 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/performance-design.md > PD4、PD1 | 深いページの番号指定は、並びの値だけを1万件ずつ最大10回（20万件で20回）つなぐ。1回ごとに通信と1万件の取得が要り、性能の予算の表にも、この道の見積もりがない。NFR2.1（95%が1秒以内、99%が2秒以内）は、5000ページ目だけでなく中間のページ（2500ページなど）にも当たるが、逆順の取得に置き換える代替は最後のページしか救えない。さらに、検索のサービスの呼び出しの時間切れ（1秒）が、連鎖全体にか、1回ごとにかが決まっておらず、全体にかかるなら深い移動が時間切れ、すなわち遮断の失敗として数えられ、全体の検索が不必要にデータベースへ切り替わりうる。 | 深い道の呼び出し回数と時間の見積もりを、予算の表に足す。時間切れを、連鎖全体にかけるか1回ごとにかけるかを決める。深い道の時間切れを、遮断の失敗率に数えるかを決める。中間のページが NFR2.1 を満たす根拠（キャッシュ、cursor 優先の誘導、または別の方式）を示す。 | Resolved (reviewer) |
| R-05 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/scalability-design.md > SC1、reliability-design.md > RL1 | 専用の管理ノードを置かず、データのノードを2つ（2つのゾーンに1つずつ）にする構成を、「1つのゾーンが止まっても、検索が応答を続ける」(NFR3.2) の根拠にしている。管理を担うノードが2つだけだと、1つの停止で過半数を失い、クラスターが止まりうる。NFR3.2 を満たすかどうかは、インフラ設計へ先送りされているのに、trace は「OK」としている。 | 管理の過半数の取り方（専用の管理ノード3つ、または3つのゾーン、または同等の構成）を、NFR3.2 を満たすことが分かる形でこの設計に書く。決められないときは、NFR3.2 の trace を未確定とし、インフラ設計で確かめる項目として明示する。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/performance-design.md > PD3 | n-gram の項目は、検索のときの分析器（n-gram で分割しない）を指定していない。指定がないと、1〜3文字の検索語も n-gram に分割され、「いずれかを含む」一致になり、データベースの実装（連続した部分一致）と食い違う。4文字以上の「3文字ずつ」も、重なりのある分割（長さ−2個）か分からない。複数の語（BR10.9: 語ごとに AND）での組み合わせも書かれていない。 | 検索のときの分析器を、n-gram で分割しないものに固定すると書く。3文字ずつを、重なりのある3文字の列（すべてを含む）と定義し、語ごとの AND を書く。2つの実装の一致の試験に、1、2、3、4文字と複数語の例を入れる。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/reliability-design.md > RL3 item_index_pending、scalability-design.md > SC5 | 作り直しは「反映待ちの位置（通し番号）」を使うが、item_index_pending の項目（itemId、version、操作、状態、試行回数、次の試行の日時）に通し番号がなく、反映済みの記録を残すかも決まっていない。また作り直しの間の二重の書き込みを、反映の処理が「作り直し中」と知る方法がない。 | 単調増加の通し番号と、反映済みの記録の保持の方針、作り直しの進行を示す状態の置き場所を、項目に足す。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/security-design.md > SD3、performance-design.md > PD4 | cursor の署名が、問い合わせ（q、category、status）に束縛されていないため、別の検索の cursor を流用すると、誤った結果になる。page と cursor が同時に来たときの優先も決まっていない。切り替えの間に cursor を使う場合の、データベース側の道（COLLATE "C" を付けた並びの複合の索引、深いページ）も SC3 で明記されていない。 | cursor に問い合わせの要約を含めて署名し、不一致は 400 とする。page と cursor の優先を決める。複合の索引に文字コード順の照合を指定することを SC3 に書く。 | Resolved (reviewer) |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.15、nfr-design/performance-design.md > Assumptions | NFR2.15 は、取得できる件数の上限を25万件以上へ上げる、と手段まで書く。設計は、質問 Q3 の B（人の選択）に従い、上限を上げず search_after を使うため、手段が変わる。変更は設計側の「前提」に書かれ、合否の基準が同じであることも説明されていて、逸脱の理由は十分である。ただし、上流の NFR2.15 の文言が残るため、実装者が2つを読んで食い違う。 | 上流の要件の注記（または設計の冒頭の「要件からの変更」の項）に、手段の変更と、Q3 の B による承認を、一箇所に明記する。 | Unresolved |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/reliability-design.md > RL1 可用性 | RL1 は「1つのゾーンが止まっても、検索が応答を続ける」と断定しているが、SC1 は、専用の管理ノードがない2ノード構成ではその保証が未確定だと書いている。同じ設計の中で、NFR3.2 の扱いが食い違う。 | RL1 の文を、SC1 の前提（管理の過半数の確認が済むまでは未確定）への参照つきの書き方に直す。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-design/performance-design.md > PD4、Assumptions | 500ページより深い直接の移動を NFR2.1 の分布の対象から外すのは、要件の適用範囲の変更であり、人の確認が済んでいない。確認まで、実装者は2秒の別目標を要件として扱ってよいか判断できない。 | 承認の場で、この適用範囲の変更を、人が確定する項目として明示する。確定後に、nfr-requirements の NFR2.1 へ追記する。 | New |

> R-01 Reviewer note: RL3「遮断中の扱い」で、書き込み用の遮断が開いている間は反映を一時停止し、試行回数を増やさず、「待ち」のまま、閉じたら通し番号順に自動再開する設計になった。「失敗」は個別の記録が拒否され続ける場合に限る。障害の場面の表とも整合する。

> R-02 Reviewer note: SC4 で、反映の枠と出来事の送信の枠を別のスレッドの組に分け、検索への書き込みに5秒の時間切れを付け、詰まるのは反映の枠だけと明記した。遮断との連動は RL3 に書かれている。

> R-03 Reviewer note: RL3「版の衝突の扱い」で、同じ版・古い版の拒否を成功として扱うと決めた。複数インスタンスは行のロック（スキップ読み）で排他する。物品ごとの版の順序の逆転も、衝突を成功とすることで最終状態は新しい版になる。

> R-04 Reviewer note: PD4 で、連鎖全体に2秒の時間切れを置き、遮断の失敗に数えず、データベースの実装へ切り替えると決めた。NFR2.1 の分布の対象を、cursor の道と500ページまでに限り、深い直接の移動は別の目標とした。予算の表にも行を足した。要件への追記は人の確認が必要と明記されている（下の新規 Minor を参照）。

> R-05 Reviewer note: SC1 で、専用の管理ノードの要否を NFR3.2 の前提条件とし、確認前は「未確定の前提」、確認できなければ3つのゾーンに管理ノードを置く構成とすると書いた。インフラ設計へ送る項目として明示されている。

> R-06 Reviewer note: PD3 で、検索時の分析器を索引時と同じものに固定し（畳まない）、3文字の重なりの定義と、語ごとの AND を書いた。

> R-07 Reviewer note: RL3 の item_index_pending に通し番号を足し、SC5 が作り直しの位置として使う。

> R-08 Reviewer note: SD3 で、cursor の署名を問い合わせの値に結びつけ、不一致は 400、cursor を page より優先すると決めた。SC3 と PD2 に `COLLATE "C"` が書かれた。

> R-09 Reviewer note: PD4 と Assumptions は、NFR2.15 の手段の変更の根拠（Q3 の B）を記録したが、上流の NFR2.15 の文言は変えないと書いており、実装者は2つを読んで食い違いに気づく。さらに Assumptions に、ほぼ同じ内容の項目が2つ重複している。ブロックしない。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| traceability sensor (`aidlc engine sensor fire traceability --stage nfr-design ...`) | `{"fire_id":"2e034ee5","sensor_id":"traceability","stage":"nfr-design","output_path":".../nfr-design/traceability.json","result":"passed","detail_path":null}` | 要件の対応づけは通っている。NFR3.2 と NFR2.1 は traceability.json に載っている。上の Minor は、本文の整合に関するもので、このセンサーの対象外。 |

### Summary

初回の Major 5件は、いずれも設計の項目として解消された（遮断中の一時停止、実行枠と時間切れの分離、版の衝突を成功とする扱いと行ロック、深いページの時間切れ、管理ノードの前提条件）。残るのは、要件の文言との食い違いに関する Minor だけで、実装者が追加の設計の質問なしに作れる。
