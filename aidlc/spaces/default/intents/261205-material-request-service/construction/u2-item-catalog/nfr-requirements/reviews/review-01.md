## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-10T09:44:58Z
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/tech-stack-decisions.md > 影響（Consequences）、および reliability-requirements.md > Assumptions & Open Questions | 非同期の反映（F1 B）で直す必要があると明記しているのは BR10.6 と BR10.7 だけである。ところが rules.md の BR10.12 は「検索と getItemNames は、いつも保存されている今の名前を返す。更新に成功したあとの呼び出しは更新後の値を返す」と書いており、検索の結果に数十秒の遅れがある設計と直接食い違う。ストーリーの受け入れ基準 AC5.1.1（登録後、続けて申請の明細で選べる）と AC5.2.2（更新後、新しい物品名で選べる）も同じ前提で、これらを遅れ許容の形に直すことが NFR の文書にない。画面6の一覧が古い名前を出すことの扱い（BR10.8 の状態の絞り込み、使用停止にした物品が画面8に最大30秒出続けること）も書かれていない。 | 非同期の反映によって変更が必要な決まりを漏れなく一覧にする。対象は BR10.6、BR10.7、BR10.12、AC5.1.1、AC5.2.2、使用停止直後の画面8の候補の扱い。各項目について、新しい文言案、または「画面が直接選択に入れる」ことで満たす根拠、を書く。あわせて、契約の変更点（GET /items/{itemId} の追加、GET /items の 400 と 429 と 503 の応答、POST と PUT の 429）を、functional-design と contract-design のどちらで誰が直すかを決めて記録する。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.6、NFR2.2、NFR2.1 | 検索のサービスの時間切れ（2秒）のあとにデータベース検索（95%が3秒以内）へ切り替えると、最悪で約5秒になり、NFR2.2 の画面表示 95%が3秒以内、および NFR2.1 の検索 p95 1秒、と両立しない。NFR2.6 の例外が NFR2.1/2.2 のどちらに適用されるのかも書かれていない。10万件の部分一致をデータベースの全件走査で行う案（切り替え先）の負荷と応答は未実測のままで、Assumptions にも「確認していない」とある。検索のサービスが止まっている間、毎回2秒待ってから切り替える形になり、遮断（サーキットブレーカー）や、切り替えを続ける期間の定めもない。毎秒20回の検索が全件走査としてデータベースに流れると、申請の処理と同じデータベースを圧迫する。 | 切り替えの動作を測れる形で決める。検索のサービスの時間切れの短縮、または連続失敗での遮断と、一定時間はデータベース検索へ直行する規則を置く。切り替え中の目標（NFR2.1/2.2 の例外か、別の目標か）を明記する。データベース検索の方式（pg_trgm などの索引）と、10万件・毎秒20回での負荷の確認を、NFR 設計の必須項目として記録する。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.1、計測（最後のページ）、および tech-stack-decisions.md > 検索の照合 | 検索の方式は、OpenSearch が既定で持つ件数の上限（index.max_result_window=10,000 件）を考慮していない。10万件・20件ごとでは5000ページあり、BR10.10 の「page が totalPages を超えるときは空」「totalPages は件数を20で割って切り上げ」と、性能の試験の「最後のページへの移動」は、既定のままでは成立しない（10,000件を超える位置のページ、および正確な総件数の取得は、既定では取れない）。さらに、並びは「nameKey の昇順、次に itemNo の昇順」で、データベース（照合順序に依存）と検索のサービスで同じ順序になる保証がなく、切り替えの前後でページの内容がずれ得る。 | 深いページの方式（max_result_window の引き上げ、search_after、または結果の上限の仕様化）と、正確な総件数の取得方法を、NFR2.1 の前提として決めて記録する。並びを両方の方式で同一にする規則（nameKey の比較をバイト順の keyword 並びに揃える、など）と、その一致を確かめる試験を、NFR8.3 に加える。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/scalability-requirements.md > NFR2.10、NFR2.11、reliability-requirements.md > NFR3.5 | 再構築（全件の作り直し）の最中に起きた更新が失われない手順が書かれていない（別索引への作り直し後の切り替えの間の差分の取り込み、版番号による外部バージョニングで足りるのか）。NFR2.10 は10万件、NFR2.11 は20万件と、数字の前提が揃っていない。 | 再構築の方式（別索引と別名の切り替え、差分の再適用）を1行で決め、再構築中の更新の取りこぼしがないことを合否に加える。数字の前提を揃える。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.3、NFR2.7 | 登録・更新の p95 2秒は、人事の情報の読み取り（時間切れ3秒、再試行2回）に依存する。15分の使い回しが外れた呼び出しでは、目標を満たせない。p95 が使い回しの命中率に依存することが書かれていない。 | NFR2.3 に、使い回しの命中時の目標であること、外れたときの扱い（u1 の NFR2.3/2.4 の許す範囲）を明記する。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/tech-stack-decisions.md > 影響（Consequences）、security-requirements.md > NFR5.8 | OpenSearch の費用は「インフラの設計で示す」と先送りされており、データベースだけで目標を満たせる可能性（退けた案の記述）に対して、2つのゾーンの管理型を置く判断の見直し条件がない。NFR5.8 の頻度の制限は、どの層（入り口、アプリ）で行うかが未定で、u1 の入り口の仕組みで足りるかも確認されていない。ただし、Q3 C はお客様の決定であり、この点は記録の補強にとどまる。 | 費用が基準（例えば、概算の月額の上限）を超えたときに、Q3 の判断を見直す条件を書く。頻度の制限を行う層を決める。 | New |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/tech-stack-decisions.md > 検索の照合、nfr-requirements/performance-requirements.md > 計測 | 1文字からの部分一致の作り（n-gram の索引か、先頭ワイルドカードか）は、10万件での実測を前提に NFR 設計へ先送りされている。サーバーが nameKey を作る方針で、アプリと索引の畳み方の食い違いは避けられるが、同じ畳み方を保つ試験（アプリの畳み込みと、検索の結果の突き合わせ）が NFR8.3 にない。 | 部分一致の作りの決定期限と合否（10万件で NFR2.1）を NFR 設計の必須事項として固定し、畳み方の一致を確かめる試験を NFR8 に加える。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| aidlc engine sensor fire traceability --stage nfr-requirements | passed (fire_id a0c890bc) | traceability.json は NFR1〜NFR8 を宣言している。NFR1 と NFR4 は N/A で理由があり、他は OK で、ID が各文書に存在する。ID の重複は見つからなかった。 |

### Summary

NFR1〜NFR8 の宣言、測れる目標、OpenSearch の記録と DB への切り替え、個人情報を検索に置かない点は、おおむね整っている。ただし、非同期の反映が BR10.12 と受け入れ基準（AC5.1.1、AC5.2.2）へ及ぶことが拾われていないこと、切り替えの最悪時間が画面の目標と両立しないこと、OpenSearch の深いページの上限が検討されていないことの3点が Major であり、このままでは実装者が推測せずに作れないため NOT-READY とする。
