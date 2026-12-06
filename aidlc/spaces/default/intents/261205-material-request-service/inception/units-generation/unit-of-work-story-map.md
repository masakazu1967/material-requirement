# Unit とストーリーの対応: 物品要求サービス

## 参照元

- ストーリーは、stories.md の34件である。 [stories: US1.1〜US6.4]
- Unit の定義は、unit-of-work.md にある。 [unit-of-work: Unit の一覧]
- 依存関係は、unit-of-work-dependency.md にある。 [unit-of-work-dependency: 依存関係（DAG）]
- 部品との対応は、ドメイン設計にある。 [components: 部品のまとめ]
- 機能の元は、要件にある。 [requirements: FR1〜FR11、NFR1〜NFR8]
- 画面は、詳細な画面の9つである。 [mockups: 画面一覧]

## 対応表

複数の Unit は `;` で区切る。名前を書いた Unit は、その行の受け入れ基準のうち、実装する部分を持つ。

| Story | Unit | Directory |
|-------|------|-----------|
| US1.1 | U1; U4 | u1-skeleton; u4-material-request |
| US1.2 | U1; U2; U4 | u1-skeleton; u2-item-catalog; u4-material-request |
| US1.3 | U1; U3; U4 | u1-skeleton; u3-approval-workflow; u4-material-request |
| US1.4 | U4 | u4-material-request |
| US1.5 | U4 | u4-material-request |
| US1.6 | U4 | u4-material-request |
| US1.7 | U4 | u4-material-request |
| US1.8 | U4 | u4-material-request |
| US2.1 | U1; U4 | u1-skeleton; u4-material-request |
| US2.2 | U1; U4 | u1-skeleton; u4-material-request |
| US2.3 | U1; U4 | u1-skeleton; u4-material-request |
| US2.4 | U4 | u4-material-request |
| US2.5 | U4 | u4-material-request |
| US2.6 | U4 | u4-material-request |
| US2.7 | U4 | u4-material-request |
| US2.8 | U4 | u4-material-request |
| US2.9 | U4 | u4-material-request |
| US2.10 | U4 | u4-material-request |
| US2.11 | U4 | u4-material-request |
| US3.1 | U1; U4 | u1-skeleton; u4-material-request |
| US3.2 | U4 | u4-material-request |
| US3.3 | U4 | u4-material-request |
| US4.1 | U5 | u5-notification |
| US4.2 | U5 | u5-notification |
| US4.3 | U5 | u5-notification |
| US4.4 | U5 | u5-notification |
| US5.1 | U2 | u2-item-catalog |
| US5.2 | U2; U4 | u2-item-catalog; u4-material-request |
| US5.3 | U3 | u3-approval-workflow |
| US5.4 | U3 | u3-approval-workflow |
| US6.1 | U6 | u6-audit-log |
| US6.2 | U1; U2; U3; U4 | u1-skeleton; u2-item-catalog; u3-approval-workflow; u4-material-request |
| US6.3 | U1 | u1-skeleton |
| US6.4 | U4 | u4-material-request |

## 複数の Unit にまたがる項目

- US6.2（日本語・英語、パソコン・スマートフォン、キーボード）は、画面を作る Unit のすべて（U1、U2、U3、U4）が、それぞれの画面で満たす。
- US1.1〜US1.3、US2.1〜US2.3、US3.1 は、最小の形を U1 が作り、完成を U4（と、U2、U3）が作る。完成のときは、最小の形を置き換える。
- US5.2 は、物品を更新する側（U2）と、明細へ名前を写す側（U4）の両方で成り立つ。 [decisions: ADR-005]

## 画面の担当

| 画面 | 担当する Unit |
|------|----------------|
| 1 自分の申請の一覧 | U1（最小）、U4（完成） |
| 2 申請の入力 | U1（最小）、U4（完成） |
| 3 承認待ちの一覧 | U1（最小）、U4（完成） |
| 4 確認と承認・差し戻し | U1（承認だけ）、U4（完成） |
| 5 申請の詳細 | U4 |
| 6 物品の管理 | U2 |
| 7 承認ワークフローの管理 | U3 |
| 8 物品の選択 | U2 |
| 9 利用できない状態 | U4 |

## Unit の中の順番について

Unit の中の作る順は、この資料では決めない。作る順は、次の配達の計画のステージで決める。 [unit-of-work-dependency: 依存関係（DAG）]

## 確認

- 34件のすべてのストーリーが、1つ以上の Unit に割り当てられている。
- 6つの Unit のすべてに、行がある（U1: 9行、U2: 4行、U3: 4行、U4: 25行、U5: 4行、U6: 1行）。
- 9つの画面のすべてを、責任に書いた Unit がある。

## Assumptions & Open Questions

- 画面の分担と、最小の形と完成の分け方（U1 と U4 など）は、私が置いた案であり、確認していない。 [assumption]
- U6 の担当が1行だけ（US6.1）であり、小さな Unit になっている。U4 や U1 にまとめるかは、レビューで見直せる。 [assumption]
- ストーリーにない要件（NFR2、NFR3、NFR6 など）は、NFR のステージで扱う。 [stories: Assumptions & Open Questions]
