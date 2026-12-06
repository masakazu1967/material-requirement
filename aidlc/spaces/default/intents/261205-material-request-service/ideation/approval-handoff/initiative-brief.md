# イニシアチブ概要: 物品要求サービス

## 意図と課題

- 物品の要求がメール・紙・口頭などバラバラに行われており、申請状況が追えない。現行の運用が限界に来ている。 [intent-statement: Problem Statement]
- 主な利用者は物品を要求する従業員で、承認者（上長）と調達・総務が関係者である。 [intent-statement: Target Customer][stakeholder-map: Key Stakeholders]
- 成功指標は、要求から承認までの所要時間を、現状の平均24時間から8時間以内にすることである。 [scope-document: 成功指標]

## 市場の確認

- 社内の従業員向けツールで、外部の市場での位置づけがないため、市場調査は実施していない。 [decision-log: D-1]

## 実現可能性とリスクの要点

- 技術面に大きな障害は見えていないが、連携先の仕様と規程の具体的な要件を確認するまでは仮説である。 [feasibility-assessment: 実現可能性の総括]
- 制約は、既存のシングルサインオン（EntraID）、Microsoft Azure、Java / Kotlin のスキル、社員マスタ・組織情報とメール・チャットとの連携、3種類の規程（内部統制、個人情報、情報セキュリティ）である。 [constraint-register]
- 主なリスクは、利用部門の協力を得にくいこと、規程の要件が想定より重いこと、既存システムとの連携ができないことである。関係者はこれらを認識しており、進めてよいとしている。 [feasibility-assessment: 主なリスクと確認事項][approval-handoff-questions: Q2]

## スコープの境界（初版）

| 区分 | 内容 | Source |
|------|------|--------|
| 含む | 物品の要求（申請）、承認・差し戻し、申請状況の確認、結果の通知 | [scope-document][intent-backlog: 初版（Must）] |
| 後に回す | 申請履歴の検索・一覧、過去の申請の複製、承認者の代理設定 | [intent-backlog: 初版の後（Should / Could）] |
| 含まない | 在庫管理・自動補充、発注・支払い連携、予算・会計連携、納品の通知 | [scope-document: 対象に含まないもの] |

## 概念図（ラフなモックアップ）

- 4画面（自分の申請の一覧、申請の入力、承認待ちの一覧、確認と承認・差し戻し）を、ラフに描いている。 [wireframes]
- 申請の入力と承認の確認は、1回の物品要求の単位で扱う。工事番号と希望納期はヘッダで指定し、複数の物品を要求できる。 [wireframes][approval-handoff-questions: Q4]
- 承認者の連続操作では、承認、差し戻し、パス、終了を選べる。 [wireframes][approval-handoff-questions: Q4]
- 一覧の項目に、物品要求の1行目の明細の物品名を表示する。 [wireframes][approval-handoff-questions: Q4]

## チーム計画

- 開発に携わるのは1〜3人の少人数で、チーム編成のステージは実施していない。 [decision-log: D-2]
- 人員と予算は、両方確保済みである。 [approval-handoff-questions: Q3]
- 機能を作る順序は、価値優先である。 [intent-backlog]

## 合意の状況

- 決定者（業務部門の責任者）と影響者（工場部門）は、意図と初版の範囲に合意している。 [approval-handoff-questions: Q1][stakeholder-map: Decision-makers vs. Influencers]

## 次のフェーズに引き継ぐ未決事項

- 結果の通知の内容と手段、差し戻し後の画面、承認者（上長）の決め方は、次のフェーズ（要件の整理）で決める。 [approval-handoff-questions: Q5]
- 調達・総務による承認済み要求の受け付けは、初版の範囲外として扱っており、確認していない。 [scope-document: Assumptions & Open Questions]
- 申請の項目の詳細（工事番号が必須かなど）と、承認の段階数は確認していない。 [scope-document: Assumptions & Open Questions][wireframes: Assumptions & Open Questions]
- 規程の具体的な条文と基準、連携先の連携方式、Microsoft Azure での稼働の詳細は確認していない。 [constraint-register: Assumptions & Open Questions][feasibility-assessment: Assumptions & Open Questions]

## 実施の判断（Go / No-go）

- 推奨は Go（次のフェーズへ進む）である。範囲は合意済みで、人員と予算が確保されており、主なリスクを認識しているため。 [approval-handoff-questions: Q1, Q2, Q3]

## Assumptions & Open Questions

- Go の推奨は、上記の未決事項を次のフェーズで解消できることを前提にしている。 [assumption]
