## Review

**Verdict:** READY
**Reviewer:** aidlc-architecture-reviewer-agent
**Date:** 2026-12-08
**Iteration:** 1
**Verdict Dictated:** no

### Findings

| ID | Severity | Location | Finding | Required action | Status |
|---|---|---|---|---|---|
| R-01 | Major | backend/src/main/kotlin/app/materialrequest/adapter/WorkflowAndItemAdapters.kt > FixedWorkflowSynchronizer.run / sync | 起動時の反映は `run()` から同じクラスの `sync()` を直接呼ぶため、`@Transactional` が効かない（自己呼び出しではプロキシを通らない）。`workflow_approvers` の DELETE、`workflows` の DELETE、INSERT が、1 文ずつ自動確定で実行される。ローリングデプロイでは、旧タスクが動いている間に承認者が 0 人または一部だけの状態が見える。その間の提出は、BR2.5 で誤って拒否されるか、承認者が欠けた状態で承認の決定に写され（BR2.3、NFR5.9）、全員承認の条件が緩くなる。複数タスクが同時に起動すると、UNIQUE 違反で片方の起動が失敗しうる。試験は `synchronizer.sync(...)` を、プロキシ経由で外から呼ぶため、この欠陥は見つからない。 | `run()` の中で `TransactionTemplate` を使って `sync` 全体を 1 つの取引にする。または反映を別の Bean に移して、プロキシ経由で呼ぶ。承認者は「全削除と再挿入」ではなく差分で更新する。起動経路（`run()`）で取引が効くことを確かめる試験を足す。 | New |
| R-02 | Minor | backend/src/main/kotlin/app/materialrequest/service/RequestCommands.kt > ApproveService.approve（`parseVersion`） | BR4.4 は判定の順を「資格と権限、入力、状態、版番号」と定める。実装は If-Match の形の検査（400）を、申請の取得と 403/404 の判定より前に行う。そのため、承認者でない人が If-Match を付けずに呼ぶと、403 ではなく 400 が返る。 | If-Match の解析を `applyApproval` の中で、権限の判定のあと、状態の判定の前に行う。順序の試験（権限がなく、If-Match もない場合は 403）を足す。 | New |
| R-03 | Minor | backend/src/main/kotlin/app/materialrequest/config/InfrastructureConfig.kt > relayDataSource、backend/src/main/resources/application.yml > app.relay | `RELAY_DB_*` が空のとき、送信係は業務用の資格（`mr_app`）にフォールバックする。`mr_app` は `outbox_delivery` の UPDATE を持たないため、送信係は毎秒失敗し、ログにエラーが出るだけで起動は成功する。NFR4.1 の権限分離を保つための設定が、欠けても気づけない。また `DatabaseRoleTest` は `SET ROLE` で権限の拒否だけを確かめ、`mr_app`/`mr_relay` で実際の業務の流れ（提出、承認、送信）が通ることは確かめていない。 | `relay.enabled` が true で `RELAY_DB_*` が空の場合は、本番のプロファイルで起動を失敗させるか、警告を明示する。`mr_app` と `mr_relay` の資格で、提出、承認、送信係の 1 巡が通る結合試験を 1 件足す。 | New |
| R-04 | Minor | backend/src/main/kotlin/app/materialrequest/web/Problems.kt > ProblemExceptionHandler.api（409 の氏名の取得） | 409 のとき、変えた人の氏名を `hr.getEmployeeNames` で読む。この人は使い回しに無いことが多く、人事の情報が止まっていると、全体の期限（最大約 10 秒）まで 409 の応答が遅れる。NFR2.2（2 秒）を超えるが、結果は氏名を省いた 409 になる。 | 氏名の取得に短い専用の期限（例: 1 秒）を置くか、遮断中は読まない。 | New |
| R-05 | Minor | backend/config/detekt/detekt.yml、aidlc/.../code-generation/code-summary.md > 計画からのずれ 6 | detekt の緩和のうち、`TooGenericExceptionCaught` の無効化、`ReturnCount`/`ThrowsCount` を 4 にしたこと、`LongParameterList` の閾値の変更は、code-summary に書かれていない（書かれているのは MagicNumber、MaxLineLength、CyclomaticComplexMethod、TooManyFunctions、UseCheckOrError）。緩和そのものは妥当だが、開示が不完全である。JaCoCo 80% と画面の 80% の閾値は、除外なしで保たれていることを確認した。 | code-summary の緩和の一覧に、上の 3 件を足す。 | New |
| R-06 | Minor | aidlc/.../code-generation/traceability.json > NFR5.6、BR9.1 | NFR5.6（識別子を推測できない）の対象が `domain/Models.kt` で、そこには UUID の型宣言しかない。識別子を作るのは `RequestCommands.kt`（`UUID.randomUUID()`）である。BR9.1 の対象が `web/Controllers.kt` だが、内容は `RequestQueries.kt` の `InternalReadService` にある（試験は `s5_events.feature`）。 | 対象を実際の実装または試験（`RequestCommands.kt`、`s3_lists.feature` の NFR5.6、`s5_events.feature`）へ直す。 | New |
| R-07 | Minor | リポジトリのルート > .gitignore（code-summary の Gaps に開示済み） | `.tools/`、`backend/build`、`backend/.gradle`、`frontend/node_modules`、`frontend/dist`、`frontend/coverage` などが追跡の対象外になっていない。開示はされているが、誤ってコミットすると、サイズと内容（スクラッチ）の問題になる。 | コミットの前に `.gitignore` へ足す。 | New |

### Validation Tool Results

| Tool | Result | Interpretation |
|---|---|---|
| フルの試験（Gradle、Vitest、Playwright） | 実行していない | この環境では実行せず、コードと試験の読み取りだけで確認した。code-summary の件数（130、39、5）と JaCoCo 92.9% は、報告のとおりで、再現していない。 |
| 読み取りによる確認: 規則 | 一致 | BR1.1〜1.4（検証と上限）、BR2.3〜2.5（承認者の写し）、BR3.1/BR4.5/BR8.2（状態と出来事が 1 つの取引、`event_seq` の採番で連番）、BR4.4（状態 409、版番号 412 の順）、BR3.2（inProgress、done、再利用、別の内容は 400、失敗時は削除、60 秒の引き継ぎ、7 日で削除）、BR6.1/6.3/6.4（401/403/503）、人事の情報の窓口（3 秒、再試行 2 回、全体 10 秒、遮断が再試行の外側、`expireAfterWrite` 15 分で、期限切れは使わない）、送信係（`FOR UPDATE OF d SKIP LOCKED`、貸し出し、同じ申請の先行が未送信なら後続を止める、指数の後退で上限 5 分、送信は取引の外）。 |
| 読み取りによる確認: NFR4.1 の権限 | 成立（V3） | V3 で `mr_app` は `outbox_event` に SELECT と INSERT だけ、`mr_relay` は `outbox_delivery` の SELECT と UPDATE だけ。`DatabaseRoleTest` が UPDATE/DELETE の拒否を検証。ただし、実際に効くのは、サービスがログインの役割（`mr_app` のメンバー）で接続する場合だけで、その役割の作成は未自動化（code-summary に開示済み）。 |
| 読み取りによる確認: セキュリティ | 問題なし | JWT の署名、発行者、宛先、期限（時計のずれ 60 秒）、JWK の取得に 3 秒の期限。`/internal/**` は役割で保護。秘密の値のハードコードなし（環境の値）。CORS なし、CSP/HSTS/Referrer/frame の見出し、テストで確認。ログは JSON で、Bearer、JWT、メールアドレスを伏せる。出来事と冪等の応答は識別子だけ。 |
| 試験の質 | 実質的 | シナリオは状態コード、状態、出来事の順、再試行、遮断、期限切れ後の不使用を実際に検証している。常に通る試験は見つからなかった。冪等キーの進行中、別の内容、古い記録の引き継ぎ、取引の失敗の注入の試験もある。 |
| traceability.json の抜き取り（14 行: BR3.2、BR4.4、BR8.2、BR4.1、BR2.3、NFR3.6、NFR4.1、NFR5.8、NFR5.9、NFR3.9、NFR2.12、NFR6.3、NFR5.6、BR9.1） | 12 行は妥当 | NFR5.6 と BR9.1 は、対象が不正確（Minor）。ほかは、対象が主張した振る舞いを含む。 |

### Summary

承認者の写し、状態と出来事の同一取引、冪等、409/412 の順、人事の情報の窓口、送信係、INSERT 限定の権限、品質の閾値は、設計どおりに実装され、試験も実質的である。重大な欠陥は、起動時のワークフロー反映が取引にならない 1 件（Major）で、承認者の写しの完全性に関わるため、Build and Test の前に直す価値がある。それ以外は Minor のみのため、READY とする。

READY
