<!-- INVARIANT: examples are single-line HTML comments so a fresh template parses to total=0 (MEMORY_EMPTY). Do NOT un-comment or split across lines. t100 guards this. -->
> This file is kept up to date automatically while the stage runs.

## Interpretations
<!-- example: 2026-05-29T10:14:32Z — chose REST over GraphQL; the consuming team only needs CRUD, revisit if subscriptions land -->

## Deviations
<!-- example: 2026-05-29T10:14:32Z — skipped the optional caching layer the stage prose suggested; the dataset is small enough that it adds risk -->

## Tradeoffs
<!-- example: 2026-05-29T10:14:32Z — picked TDD over BDD this run; the team is unit-first and the domain is well-understood -->

## Open questions
<!-- example: 2026-05-29T10:14:32Z — confirm the retention window with compliance before the next stage hardens the schema -->
- 2026-12-10T09:50:00Z — レビューの持ち越し（Minor）: データベースの並びは COLLATE "C" を明示する。深いページ（5000ページ目）の応答は、NFR 設計で実測し、search_after などの方式と比べる。切り替え中の p99 の目標は、NFR 設計で置く。
- 2026-12-10T09:50:00Z — 質問 Q3（検索の専用サービス）は、費用の概算が許容を超えるとき、データベースの索引へ戻す条件を、tech-stack-decisions.md に置いた。
