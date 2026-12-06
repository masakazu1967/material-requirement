## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-06
**Iteration:** 3
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work-dependency.md > 結合の点（出来事の行）、unit-of-work.md > U1 / U4 / U5 / U6 の責任 | 出来事の「種類」を増やすのは U4 とされている（「u1（形と保存）、u4（種類を増やす）」）が、U5（US4.1 結果、US4.2 承認待ち、US4.3 取り下げの通知）と U6（US6.1）は U1 にしか依存しない。U5 と U6 が受け取る出来事の種類の一覧（差し戻し、承認、取り下げ、再提出など）と、種類ごとの宛先・操作した人の決め方が、どの Unit の成果物にも書かれていない。同時に作る U5/U6 は、U4 がまだ出していない種類をテストで使えず、U4 が後から決めた形と食い違うおそれがある。unit-of-work.md の「U1 の窓口を変えずに足せる」とも矛盾する。 | 出来事の種類の一覧と、種類ごとの必須項目（宛先の決め方を含む）を U1 の責任として確定させ、U4 は一覧に従って出すだけにする。または U5/U6 を U4 に依存させる。どちらかを選び、DAG の理由欄と責任の両方に書く。 | Resolved (reviewer) |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > 画面の担当（画面2と画面8）、unit-of-work-dependency.md > 依存の理由（u4） | 画面8は「画面2の部品」（mockups.md の画面一覧）であり、画面6への「見つかりません」の流れもある（interaction-spec.md の画面2の行）。画面2の完成版は U4 が作り、画面8と画面6は U2 が作るが、U4 は U1 にしか依存しない。U4 の画面2は、U2 の完成版の物品の選択（検索と絞り込み、US1.2 の AC1.2.1〜AC1.2.4）を組み込む担当が決まっていない。ストーリー対応表の US1.2 は U1、U2、U4 と書くだけで、論理（U2）と画面の入口（U4）をつなぐ Unit が空いている。 | 画面2へ画面8を組み込み、画面6へ移る流れをつなぐ責任を、どの Unit に置くか決めて書く。U2 が画面8を提供する部品の形（U1 で定義）を使うなら、その形を U1 の窓口の定義に含め、U4 は U2 に依存しないことの根拠として示す。または U4 を U2 に依存させる。 | Resolved (reviewer) |
| R-03 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work-dependency.md > Assumptions & Open Questions（「u4 が u2 や u3 の完成版に依存しない…確認していない」）、unit-of-work.md > U1（固定の1つの承認者）と U4 の責任 | U4 の責任の多くは、複数のワークフローと承認者の条件を前提にする（US1.3 のワークフロー選択、US1.6 の選び直し、受け付け停止の拒否、申請者を承認者から除く、承認者が0人になる提出の拒否、連続操作の順序）。U1 は「固定の1つの承認者」しか持たないため、U4 はこれらを U1 の最小版だけでは通せない。依存の文書自身が、この前提を「確認していない」と認めている。U3 の完成版を使う結合（ワークフローの取得、受け付けの確認、承認者の取得）の担当 Unit も、検証の方法も書かれていない。 | U4 が使うワークフローの窓口の形と、複数のワークフロー、受け付け停止、承認者の種々の場合を作れるテスト用の差し替えを、U1 の成果物に含めると明記する。または U4 を U3 に依存させる。いずれの場合も、U3 の完成版と U4 を結ぶ担当 Unit を決めて書く。 | Resolved (reviewer) |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 の責任（最小の画面1〜4）、U2/U3/U4 の責任 | U1 が最小の画面1〜4、最小の物品、最小のワークフロー、最小の申請と承認を作り、U2、U3、U4 が「置き換える」ため、同じ画面、同じサーバー側の配線のファイルを U2〜U4 が同時に別の複製で変更する。この衝突は依存の文書の注記で配達の計画に送られているが、U1 の作りがどこまで後で作り直されるか（作り直し前提の範囲）が責任に示されていない。 | U1 のどの部分が使い捨て（置き換える）で、どの部分が窓口として残るかを一覧にし、置き換え先の Unit を書く。 | Resolved (reviewer) |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work-story-map.md > Unit ごとの作る順（Unit の中） | 各 Unit の中の実装の順番（「→」の連なり）が書かれている。作る順は配達の計画のステージで決めるという方針（unit-of-work.md の冒頭、依存の文書の冒頭）と食い違う。 | この節を削除するか、順番ではなく「含む機能の分類」として書き直す。 | Resolved (reviewer) |
| R-06 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 責任「出来事の取り決め」、U6 責任 | 出来事の種類が4つ（承認依頼、承認完了、差し戻し、取り下げ）で、承認者が1人ずつ承認する操作（承認者の識別子、日時、承認という操作の種類）に当たる出来事がない。承認完了は全員が承認したときだけである。また、提出と再提出は同じ「承認依頼」になり、区別できない。US6.1 の AC6.1.1 と AC6.1.3 が求める「誰がいつ何を（申請、承認、差し戻し、取り下げ）」を、U6 は、この取り決めだけから作れない。U6 は u1 の取り決めを変えずに使う前提なので、後から直せない。 | U1 の出来事の取り決めに、個々の承認（承認者ごと）と、提出か再提出かの区別を持たせる。例えば、種類に「承認」と「提出」「再提出」を足す。または、種類は4つのまま、操作の種類を示す項目を足す。足した内容に合わせて、U5 の宛先の決まりも書き直す。 | Resolved (reviewer) |
| R-07 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U5 責任、U1 責任「出来事の取り決め」。unit-of-work-dependency.md > 結合の点 | US4.1 の AC4.1.2 と AC4.1.3 は、通知に、差し戻しの理由、物品名、数量、希望納期、承認者の氏名を入れると求める。しかし出来事の項目は ID と日時だけで、これらを持たない。U5 は、人事の情報だけを読むとされ、申請の中身を読む窓口は、結合の点の表にもない。u5 が u1 だけに依存する前提のまま、申請の中身や差し戻しの理由を、どこから得るのか決まっていない。 | 次のどちらかを決めて書く。(a) 出来事に、通知と記録に必要な内容（理由、明細の要約など）を持たせる。(b) U1 の窓口に、申請の中身を読む呼び出しを加え、結合の点の表に u5 の利用を書き、テスト用の代わりにも入れる。 | Resolved (reviewer) |
| R-08 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 責任「出来事の取り決め」（取り下げの宛先） | 取り下げの宛先が「承認依頼を受けて、まだ決定していない承認者」で、AC4.3.1 の「選ばれた承認者の全員」と文言が違う。決定済みの承認者を外す意図なのか、ストーリーに合わせるのか、はっきりしない。 | ストーリー側か Unit 側のどちらかに合わせ、理由を一言書く。 | Resolved (reviewer) |
| R-09 | Major | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 責任「窓口のテスト用の代わり」、U1 境界、U5 責任 | テスト用の代わりの一覧に、申請の中身を読む窓口と、6種類の出来事（差し戻し、再提出、取り下げ、承認ごとなど）を作るものが入っていない。U1 の実装は提出から承認までの最小の流れだけで、差し戻しの理由や取り下げの出来事を作れない。U5 と U6 は U1 だけに依存して同時に作る前提（Q4）なので、AC4.1.2（差し戻しの理由を含む通知）、AC4.3.1/4.3.2、AC6.1.3 を、U4 の完成を待たずに通すことができない。 | U1 のテスト用の代わりに、6種類すべての出来事の見本（取り下げの宛先が空になる場合を含む）と、窓口の見本（差し戻しの理由、複数の承認者の決定を返すもの）を加えると書く。 | New |
| R-10 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 責任「出来事の取り決め」（取り下げ、承認、承認完了） | AC4.3.2（差し戻しの申請の取り下げでは通知しない）のとき、取り下げの出来事を出すか、出すなら recipientIds が空かが書かれていない。また、最後の承認者が承認したとき、承認と承認完了の2件を出すかも書かれていない。U6 が AC6.1.1 を満たすには2件が必要で、U5 の重複の捨て方にも関わる。 | 差し戻し状態の取り下げは宛先が空の出来事とすること、最後の承認では承認と承認完了の両方を出すことを、取り決めに一文で足す。 | New |
| R-11 | Minor | aidlc/spaces/default/intents/261205-material-request-service/inception/units-generation/unit-of-work.md > U1 責任（窓口の読み出し） | 出来事は ID だけを持ち、中身は後で窓口から読むため、出来事を出したあとに内容が変わりうる場合（取り下げ後など）に、通知や記録がどの時点の中身を見るかが決まっていない。 | 窓口が返す中身は、submissionRound の時点のもので、決定済みの決定は変わらないことを一言書くか、後のステージの検討事項として記す。 | New |

> R-06 Reviewer note: 種類が6つ（提出、再提出、承認、差し戻し、承認完了、取り下げ）になり、承認者ごとの承認（宛先なし、記録用）と提出・再提出の区別が持てた。US6.1 の AC6.1.1（承認）と AC6.1.3（申請、差し戻し、取り下げ）に対応する種類が揃い、US4.1/4.2 の宛先（申請者、新しい回の承認者）とも一致する。unit-of-work.md と unit-of-work-dependency.md の結合の点の記述も同じ。

> R-07 Reviewer note: 申請の中身を読む窓口（requestId と submissionRound を渡して、項目、明細、承認者ごとの決定、差し戻しの理由を返す。読むだけ）が U1 の窓口として定義され、結合の点の表に u5、u6 の利用が書かれた。AC4.1.2、AC4.1.3 の文面の材料に届く。ただし、下の新しい指摘 1 を参照。

> R-08 Reviewer note: 取り下げの宛先が「選ばれた承認者の全員」になり、AC4.3.1 と一致した。

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 手作業の確認（出来事の種類とストーリー US4.1〜4.3、US6.1 の照合） | 種類と宛先は US4.1、US4.2、US4.3 と整合。US6.1 の3つの基準に対応する種類あり。ストーリー対応表は US4.x が U5、US6.1 が U6。DAG は u1 を根とし非循環。 | 構造は整合。残るのは、テスト用の代わりの範囲（Major 1件）と細部の取り決め（Minor）。 |

### Summary

R-06〜R-08 は解消し、出来事の6種類は US4.1〜4.3 と US6.1 の受け入れ基準と整合する。残る Major は1件（U5/U6 が U4 を待たずにテストするための、出来事と窓口のテスト用の代わりの不足）で、READY の上限以内だが、次のステージに入る前に補うのが望ましい。
