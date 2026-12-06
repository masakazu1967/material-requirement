# Unit の依存関係: 物品要求サービス

何が何に依存できるかの形だけを示す。作る順番や、重要な経路は、次の配達の計画のステージで決める。

## 参照元

- Unit の定義は、unit-of-work.md にある。 [unit-of-work: Unit の一覧]
- 部品の依存（誰が誰を呼ぶか）は、ドメイン設計にある。 [components: 部品の図]
- 出来事を渡す形（アウトボックス）は、判断の記録にある。 [decisions: ADR-006]
- 並行して作ることを許す。 [Q4]
- 最初の Unit は、端から端まで動く最小の薄い一式である。 [Q3][team-practices: Walking Skeleton]
- 画面の分担は、詳細な画面にある。 [mockups: 画面一覧]
- 機能と受け入れ基準は、要件とストーリーにある。 [requirements: FR1〜FR11][stories: US1.1〜US6.4]

## 依存関係（DAG）

U2〜U6 は、U1 にだけ依存する。U2〜U6 の間には、依存がない。

```mermaid
graph TD
  u2-item-catalog --> u1-skeleton
  u3-approval-workflow --> u1-skeleton
  u4-material-request --> u1-skeleton
  u5-notification --> u1-skeleton
  u6-audit-log --> u1-skeleton
```

図を読めない場合: u2、u3、u4、u5、u6 は、それぞれ u1 に依存する。互いには依存しない。

```yaml
units:
  - name: u1-skeleton
    kind: service
    depends_on: []
  - name: u2-item-catalog
    kind: service
    depends_on: [u1-skeleton]
  - name: u3-approval-workflow
    kind: service
    depends_on: [u1-skeleton]
  - name: u4-material-request
    kind: service
    depends_on: [u1-skeleton]
  - name: u5-notification
    kind: service
    depends_on: [u1-skeleton]
  - name: u6-audit-log
    kind: service
    depends_on: [u1-skeleton]
```

## 依存の理由

| Unit | 依存する Unit | 理由 |
|------|---------------|------|
| u2-item-catalog | u1-skeleton | u1 の最小の物品の窓口を、完全な機能で置き換え、画面6と8を足すため |
| u3-approval-workflow | u1-skeleton | u1 の最小の承認ワークフローの窓口を、完全な機能で置き換え、画面7を足すため |
| u4-material-request | u1-skeleton | u1 の最小の申請と承認、アウトボックス、最小の画面を、完成させるため |
| u5-notification | u1-skeleton | u1 のアウトボックスの出来事を受けて送るため |
| u6-audit-log | u1-skeleton | u1 のアウトボックスの出来事を受けて追記するため |

u2〜u6 は、それぞれ、自分の Unit のコードとテストを、u1 と、プロジェクトの現状だけで通せるようにする。他の同時に作る Unit の作業がなくても、通る必要がある。 [Q4]

## 結合の点

| 結合の点 | 方式 | 提供する Unit | 使う Unit |
|----------|------|----------------|-----------|
| 物品の検索、物品の名前の取得 | 同期の呼び出し | u1（最小）、u2（完成） | u4、画面 |
| 承認ワークフローの取得、受け付けの確認、承認者の取得 | 同期の呼び出し | u1（最小）、u3（完成） | u4、画面 |
| 申請と承認の呼び出し | 同期の呼び出し | u1（最小）、u4（完成） | 画面 |
| 申請の中身を読む窓口（requestId と submissionRound から、項目、明細、承認者ごとの決定、差し戻しの理由を、読むだけで返す） | 同期の呼び出し（読むだけ） | u1（形と最小の実装）、u4（完成） | u5、u6 |
| 出来事（種類は提出、再提出、承認、差し戻し、承認完了、取り下げの6つ。項目は eventId、種類、requestId、submissionRound、actorId、recipientIds、occurredAt）の受け渡し | アウトボックスと、少なくとも1回の受け渡し | u1（種類、項目、宛先の決まり、保存）。u4 は、定められた種類を出すだけで、種類や項目を変えない | u5、u6 |
| 画面2への物品の選択（画面8）の組み込み、「見つかりません」から画面6への移動 | 画面の部品の呼び出し | u1（呼び出しの形）、u2（部品と画面6）、u4（画面2に組み込む） | u4 |
| 窓口のテスト用の代わり（複数のワークフロー、承認者、受け付け停止、承認者が0人など） | テスト用の実装 | u1 | u2、u3、u4 |
| 人事の情報の読み出し | 同期の呼び出し（読むだけ） | 外部 | u3、u4、u5、u2 |
| ログインの確認 | 同期の呼び出し（資格の検証） | 外部（EntraID） | u1〜u6 |

## 並行して作れる組み合わせ

- u1 が完成した後は、u2、u3、u4、u5、u6 を、同時に作れる。複数の並べ方が成り立つ。 [Q4]
- 最初の Unit は u1 である。u1 は、後の Unit が足される前でも、端から端まで動く（固定の承認者と固定の物品で、申請の提出から承認まで）。 [Q3]

## Assumptions & Open Questions

- u2〜u6 が、u1 の窓口だけを使い、互いに依存しないという形は、窓口の定義が十分かに左右される案である。同じファイルを複数の Unit が変えるときの衝突は、配達の計画で扱う。 [Q4][assumption]
- u4 は、u2 や u3 の完成版に依存せず、u1 の窓口とテスト用の代わりで、コードとテストを通す。u2、u3 の完成版との結合は、各 Unit を合わせたときの検証で確かめる。この形は、レビューの指摘（R-02、R-03）を受けて置いた案であり、確認していない。 [assumption]
