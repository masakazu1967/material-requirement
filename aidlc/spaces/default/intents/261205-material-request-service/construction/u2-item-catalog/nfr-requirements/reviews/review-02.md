## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-10T09:47:51Z
**Iteration:** 2
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/tech-stack-decisions.md > 影響（Consequences）、および reliability-requirements.md > Assumptions & Open Questions | 非同期の反映（F1 B）で直す必要があると明記しているのは BR10.6 と BR10.7 だけである。ところが rules.md の BR10.12 は「検索と getItemNames は、いつも保存されている今の名前を返す。更新に成功したあとの呼び出しは更新後の値を返す」と書いており、検索の結果に数十秒の遅れがある設計と直接食い違う。ストーリーの受け入れ基準 AC5.1.1（登録後、続けて申請の明細で選べる）と AC5.2.2（更新後、新しい物品名で選べる）も同じ前提で、これらを遅れ許容の形に直すことが NFR の文書にない。画面6の一覧が古い名前を出すことの扱い（BR10.8 の状態の絞り込み、使用停止にした物品が画面8に最大30秒出続けること）も書かれていない。 | 非同期の反映によって変更が必要な決まりを漏れなく一覧にする。対象は BR10.6、BR10.7、BR10.12、AC5.1.1、AC5.2.2、使用停止直後の画面8の候補の扱い。各項目について、新しい文言案、または「画面が直接選択に入れる」ことで満たす根拠、を書く。あわせて、契約の変更点（GET /items/{itemId} の追加、GET /items の 400 と 429 と 503 の応答、POST と PUT の 429）を、functional-design と contract-design のどちらで誰が直すかを決めて記録する。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.6、NFR2.2、NFR2.1 | 検索のサービスの時間切れ（2秒）のあとにデータベース検索（95%が3秒以内）へ切り替えると、最悪で約5秒になり、NFR2.2 の画面表示 95%が3秒以内、および NFR2.1 の検索 p95 1秒、と両立しない。NFR2.6 の例外が NFR2.1/2.2 のどちらに適用されるのかも書かれていない。10万件の部分一致をデータベースの全件走査で行う案（切り替え先）の負荷と応答は未実測のままで、Assumptions にも「確認していない」とある。検索のサービスが止まっている間、毎回2秒待ってから切り替える形になり、遮断（サーキットブレーカー）や、切り替えを続ける期間の定めもない。毎秒20回の検索が全件走査としてデータベースに流れると、申請の処理と同じデータベースを圧迫する。 | 切り替えの動作を測れる形で決める。検索のサービスの時間切れの短縮、または連続失敗での遮断と、一定時間はデータベース検索へ直行する規則を置く。切り替え中の目標（NFR2.1/2.2 の例外か、別の目標か）を明記する。データベース検索の方式（pg_trgm などの索引）と、10万件・毎秒20回での負荷の確認を、NFR 設計の必須項目として記録する。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.1、計測（最後のページ）、および tech-stack-decisions.md > 検索の照合 | 検索の方式は、OpenSearch が既定で持つ件数の上限（index.max_result_window=10,000 件）を考慮していない。10万件・20件ごとでは5000ページあり、BR10.10 の「page が totalPages を超えるときは空」「totalPages は件数を20で割って切り上げ」と、性能の試験の「最後のページへの移動」は、既定のままでは成立しない（10,000件を超える位置のページ、および正確な総件数の取得は、既定では取れない）。さらに、並びは「nameKey の昇順、次に itemNo の昇順」で、データベース（照合順序に依存）と検索のサービスで同じ順序になる保証がなく、切り替えの前後でページの内容がずれ得る。 | 深いページの方式（max_result_window の引き上げ、search_after、または結果の上限の仕様化）と、正確な総件数の取得方法を、NFR2.1 の前提として決めて記録する。並びを両方の方式で同一にする規則（nameKey の比較をバイト順の keyword 並びに揃える、など）と、その一致を確かめる試験を、NFR8.3 に加える。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/scalability-requirements.md > NFR2.10、NFR2.11、reliability-requirements.md > NFR3.5 | 再構築（全件の作り直し）の最中に起きた更新が失われない手順が書かれていない（別索引への作り直し後の切り替えの間の差分の取り込み、版番号による外部バージョニングで足りるのか）。NFR2.10 は10万件、NFR2.11 は20万件と、数字の前提が揃っていない。 | 再構築の方式（別索引と別名の切り替え、差分の再適用）を1行で決め、再構築中の更新の取りこぼしがないことを合否に加える。数字の前提を揃える。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.3、NFR2.7 | 登録・更新の p95 2秒は、人事の情報の読み取り（時間切れ3秒、再試行2回）に依存する。15分の使い回しが外れた呼び出しでは、目標を満たせない。p95 が使い回しの命中率に依存することが書かれていない。 | NFR2.3 に、使い回しの命中時の目標であること、外れたときの扱い（u1 の NFR2.3/2.4 の許す範囲）を明記する。 | Resolved (reviewer) |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/tech-stack-decisions.md > 影響（Consequences）、security-requirements.md > NFR5.8 | OpenSearch の費用は「インフラの設計で示す」と先送りされており、データベースだけで目標を満たせる可能性（退けた案の記述）に対して、2つのゾーンの管理型を置く判断の見直し条件がない。NFR5.8 の頻度の制限は、どの層（入り口、アプリ）で行うかが未定で、u1 の入り口の仕組みで足りるかも確認されていない。ただし、Q3 C はお客様の決定であり、この点は記録の補強にとどまる。 | 費用が基準（例えば、概算の月額の上限）を超えたときに、Q3 の判断を見直す条件を書く。頻度の制限を行う層を決める。 | Resolved (reviewer) |
| R-07 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/tech-stack-decisions.md > 検索の照合、nfr-requirements/performance-requirements.md > 計測 | 1文字からの部分一致の作り（n-gram の索引か、先頭ワイルドカードか）は、10万件での実測を前提に NFR 設計へ先送りされている。サーバーが nameKey を作る方針で、アプリと索引の畳み方の食い違いは避けられるが、同じ畳み方を保つ試験（アプリの畳み込みと、検索の結果の突き合わせ）が NFR8.3 にない。 | 部分一致の作りの決定期限と合否（10万件で NFR2.1）を NFR 設計の必須事項として固定し、畳み方の一致を確かめる試験を NFR8 に加える。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.14 | データベースの並びを「照合順序を指定しない設定」にするとあるが、PostgreSQL で指定しなければ、データベースの既定の照合順序（多くは en_US.UTF-8 などの言語順）になり、文字コード順にならない。このままでは、切り替え前後で並びが一致する、という合否が、設定の読み違いで崩れる。OpenSearch 側の keyword 並び（バイト順）との対応も書かれていない。 | 並びの定義を「文字コード（バイト）順」とし、データベース側は nameKey の列、または並べ替えで COLLATE "C" を明示する、と書く。NFR8.5 の共通の例に、全角、半角、記号、かな、漢字の混在の並びを含める。 | New |
| R-09 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.15、NFR2.1 | 取得上限を25万件にして、最後のページ（5000ページ）を from と size で取る方式は、深い位置の並べ替えと総件数の数え上げの負荷が高い。最後のページが、NFR2.1 の p95 1秒と p99 2秒を満たすかは、未実測である。切り替え先のデータベースでも、深い OFFSET の負荷は同様である。 | 性能の試験の最後のページを、NFR2.1 の対象に含めるか、別の緩い目標にするかを明記する。または、search_after などの代替を NFR 設計で比べる、と必須事項に入れる。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u2-item-catalog/nfr-requirements/performance-requirements.md > NFR2.6 | 切り替えた検索の目標は p95 だけで、p99 がない。最初の1回の最悪（約2.5秒）は p95 を前提にした値で、遮断が開くまでの最大 約10回の失敗の間は、p99 側で3秒を超え得る。 | 切り替え中の p99 の目標（例えば3秒以内）を置くか、NFR2.2 の例外の範囲として、p95 の目標であることを明記する。 | New |

> R-01 Reviewer note: rules.md の BR10.6、BR10.7、BR10.8、BR10.12 が、データベースの値と検索の値を分け、遅れを許す文言に直っている。AC5.1.1 と AC5.2.2 は、登録した物品の直接選択と、提出時に getItemNames で今の名前を取ることで満たす、と reliability-requirements.md の Assumptions に根拠がある。使用停止直後の画面8の扱いは、BR10.8 と提出時の U4 の拒否で書かれた。契約の変更（GET /items/{itemId} など）も反映済みと記載されている。

> R-02 Reviewer note: NFR2.6 で時間切れ1秒、遮断の規則（5秒の窓、5割超、10回以上、30秒、少数の呼び出しで試す）、切り替え先 p95 1.5秒、最初の1回の最悪 約2.5秒が測れる形になった。切り替え先の実測と pg_trgm は NFR 設計の確認事項として記録されている。

> R-03 Reviewer note: NFR2.15 で取得上限を25万件以上にし、5000ページ目と totalPages を合否にした。NFR2.14 で並びの一致を要件にし、NFR8.5 で3方式の一致試験を置いた。ただし並びの定義に残る曖昧さを、下の新しい指摘にまとめた。

> R-04 Reviewer note: NFR2.10 が別索引、別名の切り替え、開始位置からの再適用、版番号で古いものを捨てる、を定め、10万件15分、20万件30分と数字も揃った。

> R-05 Reviewer note: NFR2.3 が、使い回しの命中時の目標と、外れたときの最大10秒（対象外）に書き直された。

> R-06 Reviewer note: tech-stack-decisions.md の Consequences に、概算が許容を超えたときの見直し条件（データベースの索引へ戻す）が入り、NFR5.8 でアプリ内、利用者ごと、1人毎秒10回と層が決まった。

> R-07 Reviewer note: NFR8.5 が畳み方、部分一致、1文字、記号を共通の例で3方式に通す。部分一致の作りの実測は NFR 設計の必須事項として残っている。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| sensor fire traceability（nfr-requirements/traceability.json） | passed（fire_id 0b213b37） | NFR2.14、NFR2.15、NFR8.5 を含め、追跡の対応に欠落はない。 |

### Summary

前回の Major 3件と Minor 4件は、機能の設計、契約、NFR の各文書で解消が確認できた。残るのは、並びの照合順序の書き方、最後のページの性能、切り替え中の p99 という Minor 3件で、実装の妨げにはならないため READY とする。
