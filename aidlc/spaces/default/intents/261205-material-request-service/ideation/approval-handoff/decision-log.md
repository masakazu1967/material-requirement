# 決定の記録（Ideation）: 物品要求サービス

| ID | ステージ | 決定 | Source |
|----|----------|------|--------|
| D-1 | Market Research | 社内の従業員向けツールで外部市場での位置づけがないため、スキップした | [intent-statement: Target Customer] |
| D-2 | Team Formation | 開発に携わるのが1〜3人の少人数のため、スキップした | [approval-handoff-questions: Q3] |
| D-3 | Intent Capture | 初版では、在庫管理・自動補充、発注・支払い連携、予算・会計連携を対象にしない | [intent-statement: Initial Scope Signal] |
| D-4 | Intent Capture | 範囲と優先順位の決定者は業務部門の責任者で、工場部門が影響者である | [stakeholder-map: Decision-makers vs. Influencers] |
| D-5 | Feasibility | ログインは既存のシングルサインオン（EntraID）を使い、Microsoft Azure で動かす想定とする | [constraint-register: C-T1, C-T2] |
| D-6 | Feasibility | 守る規程は、内部統制、個人情報、情報セキュリティの3種類である | [constraint-register: C-R1, C-R2, C-R3] |
| D-7 | Scope Definition | 初版の必須機能は、要求（申請）、承認・差し戻し、申請状況の確認、結果の通知である | [scope-document][intent-backlog] |
| D-8 | Scope Definition | 納品の通知は初版では行わない | [scope-document: 対象に含まないもの] |
| D-9 | Scope Definition | 成功指標の目標は、要求から承認までを現状の平均24時間から8時間以内にすることである | [scope-document: 成功指標] |
| D-10 | Scope Definition | 機能を作る順序は、価値優先とする | [intent-backlog] |
| D-11 | Rough Mockups | 1回の物品要求で同じ工事番号の複数の物品を要求でき、工事番号と希望納期はヘッダで指定する | [wireframes] |
| D-12 | Rough Mockups | 承認者の連続操作では、承認、差し戻し、パス、終了を選べる | [wireframes] |
| D-13 | Rough Mockups | 一覧の項目に、物品要求の1行目の明細の物品名を表示する | [wireframes] |
| D-14 | Approval & Handoff | 通知の内容、差し戻し後の画面、承認者の決め方は、次のフェーズで決める | [approval-handoff-questions: Q5] |
| D-15 | Approval & Handoff | 関係者は合意し、リスクを認識しており、人員・予算も確保済みで、次のフェーズへ進む | [approval-handoff-questions: Q1, Q2, Q3, Q6] |

## Assumptions & Open Questions

None.
