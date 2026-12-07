## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-requirements/reliability-requirements.md > NFR3.5 と「縮退」の表 | 「人事の情報を使わない操作（申請の一覧など）は続けられる」とあるが、どの呼び出しが人事の情報に依存するか一覧がない。機能の設計 BR6.3 は「人事の情報にいない人は利用できない」としており、権限の確認（BR6.1、役割の判定）は毎回の呼び出しで人事の情報（15分の使い回し）を必要とする。15分の使い回しが切れたあとに人事の情報が止まると、一覧を含むほぼ全部の呼び出しが 503 になりうる。縮退の表の「続けられること」は、この点で成り立たない可能性がある。承認待ちの一覧は氏名を出すため 503 とも書かれていて、NFR3.5 と食い違う。 | 呼び出しごとに「人事の情報に依存するか」の表を作る。権限の確認に人事の情報が要るかを BR6.3 と突き合わせて決める。使い回しの期限内と期限後で、続けられる操作を分けて書く。NFR3.5 と縮退の表をそろえる。 | New |
| R-02 | Major | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-requirements/security-requirements.md > NFR4.1 | 上流の NFR4 は「書き換えと削除ができないようにする」だが、NFR4.1 は「追加するだけで、書き換えない」のみで、削除の禁止が書かれていない。合否の目標も「取引が失敗したとき状態も出来事も残らない」で、改ざんや削除の防止を確かめるものになっていない。また、機能の設計 entities.md の出来事は deliveryStatus を更新する（書き換えない対象から除外）ため、「書き換えない」と食い違う。traceability.json は NFR4 を OK としているが、削除の防止が覆われていない。 | 出来事（操作の記録）の削除と書き換えの禁止を、確かめられる合否（例: アプリの権限で DELETE と、deliveryStatus 以外の UPDATE が拒否される）として書く。deliveryStatus の更新を例外として明記する。 | New |
| R-03 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-requirements/reliability-requirements.md > NFR3.7 | 質問の要約確認で置いた「冪等キーの記録は7日保持する」前提が、どの要件にも写されていない。NFR3.7 の合否（2回目が先の結果を返す）が、いつまで有効かが不明。契約の「処理が進行中のときの 409 と Retry-After」も要件にない。 | 冪等キーの保持期間（7日、前提として）を NFR3.7 に追記し、`[assumption]` を付ける。 | New |
| R-04 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-requirements/reliability-requirements.md > 縮退の表（EntraID）、NFR3.9 | EntraID の障害でも「ログイン済みで資格が有効な呼び出しは続く」とあるが、NFR5.1 の署名検証には署名の鍵の取得が要る。鍵を保持して使い回すかが書かれていない。EntraID への時間切れの値も、人事の情報（3秒）と違い、数字がない。 | 署名の鍵の保持（使い回し）の有無と期間、EntraID への時間切れの値を決めるか、設計に送ると明記する。 | New |
| R-05 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-requirements/performance-requirements.md > NFR2.2、NFR2.3 | NFR2.2（サーバー内で95%が2秒以内）と NFR2.3（人事の情報の読み取りで最大10秒待つ）の関係が書かれていない。失敗や再試行の経路を、NFR2.1、NFR2.2 の対象に含めるかが不明。 | NFR2.1、NFR2.2 は成功した呼び出しだけを対象とする（503 と再試行を除く）と明記するか、含めるなら別の目標を置く。 | New |
| R-06 | Minor | aidlc/spaces/default/intents/261205-material-request-service/construction/u1-skeleton/nfr-requirements/reliability-requirements.md > NFR3.1 | 「99.5%以上（約2時間の停止まで）」の計算が合わない。業務時間帯は1日13時間で、30日の窓では約280〜290時間であり、0.5%は約1.4時間である。 | 許容の停止時間を計算し直して書く（約1.4時間）。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| 要件 ID の重複確認（grep による手作業） | 重複なし。NFR2.x と NFR3.x は複数のファイルにまたがるが、番号は重ならない | ID の一意性は保たれている |
| 上流の NFR1〜NFR8 の対応確認（traceability.json と要件の突き合わせ） | NFR1〜NFR8 すべてに要件がある。NFR4 のみ削除の防止が不足 | 上の Major 2件目のとおり |
| 利用者の回答 Q1〜Q7 との照合 | 技術の選択、99.5%、RPO 15分、RTO 4時間、90日、15分の使い回しは回答どおり。矛盾なし | 回答と整合している |

### Summary

上流の NFR1〜NFR8 は、数値のある合否つきでおおむね覆われ、ID も一意で、利用者の回答とも整合している。ただし、人事の情報の障害時の縮退の主張が BR6.3 と合わない点と、監査の記録の削除の防止が抜けている点の 2 つの Major は、次の設計の前に直すことを勧める。

READY
