## Review

**Verdict:** NOT-READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-06
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work-dependency.md > 結合の点（出来事の行）、unit-of-work.md > U1 / U4 / U5 / U6 の責任 | 出来事の「種類」を増やすのは U4 とされている（「u1（形と保存）、u4（種類を増やす）」）が、U5（US4.1 結果、US4.2 承認待ち、US4.3 取り下げの通知）と U6（US6.1）は U1 にしか依存しない。U5 と U6 が受け取る出来事の種類の一覧（差し戻し、承認、取り下げ、再提出など）と、種類ごとの宛先・操作した人の決め方が、どの Unit の成果物にも書かれていない。同時に作る U5/U6 は、U4 がまだ出していない種類をテストで使えず、U4 が後から決めた形と食い違うおそれがある。unit-of-work.md の「U1 の窓口を変えずに足せる」とも矛盾する。 | 出来事の種類の一覧と、種類ごとの必須項目（宛先の決め方を含む）を U1 の責任として確定させ、U4 は一覧に従って出すだけにする。または U5/U6 を U4 に依存させる。どちらかを選び、DAG の理由欄と責任の両方に書く。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > 画面の担当（画面2と画面8）、unit-of-work-dependency.md > 依存の理由（u4） | 画面8は「画面2の部品」（mockups.md の画面一覧）であり、画面6への「見つかりません」の流れもある（interaction-spec.md の画面2の行）。画面2の完成版は U4 が作り、画面8と画面6は U2 が作るが、U4 は U1 にしか依存しない。U4 の画面2は、U2 の完成版の物品の選択（検索と絞り込み、US1.2 の AC1.2.1〜AC1.2.4）を組み込む担当が決まっていない。ストーリー対応表の US1.2 は U1、U2、U4 と書くだけで、論理（U2）と画面の入口（U4）をつなぐ Unit が空いている。 | 画面2へ画面8を組み込み、画面6へ移る流れをつなぐ責任を、どの Unit に置くか決めて書く。U2 が画面8を提供する部品の形（U1 で定義）を使うなら、その形を U1 の窓口の定義に含め、U4 は U2 に依存しないことの根拠として示す。または U4 を U2 に依存させる。 | New |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work-dependency.md > Assumptions & Open Questions（「u4 が u2 や u3 の完成版に依存しない…確認していない」）、unit-of-work.md > U1（固定の1つの承認者）と U4 の責任 | U4 の責任の多くは、複数のワークフローと承認者の条件を前提にする（US1.3 のワークフロー選択、US1.6 の選び直し、受け付け停止の拒否、申請者を承認者から除く、承認者が0人になる提出の拒否、連続操作の順序）。U1 は「固定の1つの承認者」しか持たないため、U4 はこれらを U1 の最小版だけでは通せない。依存の文書自身が、この前提を「確認していない」と認めている。U3 の完成版を使う結合（ワークフローの取得、受け付けの確認、承認者の取得）の担当 Unit も、検証の方法も書かれていない。 | U4 が使うワークフローの窓口の形と、複数のワークフロー、受け付け停止、承認者の種々の場合を作れるテスト用の差し替えを、U1 の成果物に含めると明記する。または U4 を U3 に依存させる。いずれの場合も、U3 の完成版と U4 を結ぶ担当 Unit を決めて書く。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 の責任（最小の画面1〜4）、U2/U3/U4 の責任 | U1 が最小の画面1〜4、最小の物品、最小のワークフロー、最小の申請と承認を作り、U2、U3、U4 が「置き換える」ため、同じ画面、同じサーバー側の配線のファイルを U2〜U4 が同時に別の複製で変更する。この衝突は依存の文書の注記で配達の計画に送られているが、U1 の作りがどこまで後で作り直されるか（作り直し前提の範囲）が責任に示されていない。 | U1 のどの部分が使い捨て（置き換える）で、どの部分が窓口として残るかを一覧にし、置き換え先の Unit を書く。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work-story-map.md > Unit ごとの作る順（Unit の中） | 各 Unit の中の実装の順番（「→」の連なり）が書かれている。作る順は配達の計画のステージで決めるという方針（unit-of-work.md の冒頭、依存の文書の冒頭）と食い違う。 | この節を削除するか、順番ではなく「含む機能の分類」として書き直す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| Manual check: story coverage | 34件すべてが対応表にある。行数は U1:9、U2:4、U3:4、U4:25、U5:4、U6:1 で、確認欄の数と一致する。 | 対応漏れなし。 |
| Manual check: screens 1-9 | 画面1〜9のすべてに担当 Unit がある（unit-of-work.md の画面の担当と一致）。 | 担当者はいるが、画面2と画面8の結合の担当は未定（2つ目の指摘）。 |
| Manual check: DAG | yaml の辺は u2〜u6 が u1 へのみ。循環なし。 | 構造は非循環。ただし十分性に3つの指摘がある。 |
| Manual check: story-map と traceability.json | 34件の upstream_ids と coverage の target は、いずれも対応表の同じ行に含まれる（複数 Unit の行は代表の1つを target にしている）。 | 整合している。 |
| Manual check: Q1-Q4 と ADR | Q1（2つのデプロイ）、Q2（6つ）、Q3（u1 が提出から承認まで）、Q4（並行）と整合。ADR-007 の成功指標を U4 に置く点も整合。 | 矛盾なし。 |

### Summary

構造（34件の対応、9画面の担当、非循環の DAG、traceability との整合）は整っている。ただし、U4/U5/U6 が U1 だけに依存するという主張は、出来事の種類の定義、画面2と画面8の結合、複数ワークフローの検証の3点で十分でなく、同時に作る前提を満たさないため、NOT-READY とする。
