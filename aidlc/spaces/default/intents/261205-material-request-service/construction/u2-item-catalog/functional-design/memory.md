<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->
- 2026-12-10T09:30:00Z — 承認者だけの役割の人も、人事の情報にいる従業員なので、物品の登録・更新ができると解釈した（要件は「要求者（工場側）」）。確認していない。
- 2026-12-10T09:30:00Z — 契約の ItemPage の identifier を、物品番号（itemNo）として設計した。

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->
- 2026-12-10T09:31:00Z — 質問 Q7（版番号で守る）の答えが、承認済みの契約（PUT /items に If-Match がない）と食い違うため、contract-summary.md に追加を反映した（経路 /items/options、status、confirmDuplicate、If-Match、duplicate-item、item-not-found、duplicates）。u1 で数量の小数を直したときと同じ扱い。

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->
- 2026-12-10T09:32:00Z — 種類を独立した実体にせず、登録済みの物品の綴りの集まりにした（質問 Q1 の B）。管理画面を作らずに済むが、種類の名前の直しは、この Unit ではできない。

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-10T09:40:00Z — レビューの指摘（READY のまま持ち越し）: PUT で status を省略したときは、今の状態を保つと決めて、コードの生成で実装する（契約の ItemInput.status の「省略は active」は登録のときだけ）。
- 2026-12-10T09:40:00Z — レビューの指摘: 同時の二重の登録（ほぼ同時、再送の重なり）は、同名の確認だけでは1件にならない。冪等キーを足すか、保証の範囲を限るかを、コードの生成の計画で決める。
- 2026-12-10T09:40:00Z — レビューの指摘: 一覧から外した単位の物品は、状態だけの更新を許す案を、コードの生成で検討する。1万件の検索の応答（NFR2）は、NFR のステージへ引き継ぐ。
- 2026-12-10T09:33:00Z — 使用停止の物品が下書きの明細にあるときの提出の扱いは、U4 が決める。
- 2026-12-10T09:33:00Z — 単位の一覧の初期の値を、現場に確認する必要がある。
