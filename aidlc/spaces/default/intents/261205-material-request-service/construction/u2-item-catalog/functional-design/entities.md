# 実体: u2 物品の管理と検索

U2（物品の管理と検索）が持つ、データの形を決める。技術や保存の方式には触れない。形の元は、部品の一覧の Item であり、U2 は、その属性を完成させる。U1 が置いた固定の物品（使い捨て）は、この実体に置き換える。 [unit-of-work: U1 使い捨てと残すもの]

## 参照元

- 実体と持ち主は、部品の一覧にある。物品は、ItemCatalog だけが持つ。 [components: 実体の持ち主]
- 物品の責任と境界は、Unit の定義にある。申請の中身（RequestLine）には触れない。 [unit-of-work: U2]
- 物品の経路と入力の形は、契約にある。 [contract-summary: C1 /items、ItemInput、ItemPage]
- 物品の窓口（ItemPort）は、契約にある。 [contract-summary: C4]
- 物品の種類、状態、単位、検索、同名、名前の決まり、同時更新は、質問への回答による。 [Q1][Q2][Q3][Q4][Q5][Q6][Q7]
- 数量の単位は、U1 の追加の質問で決まった。 [functional-design(u1): F2]

## 実体の一覧（機械が読める形）

```yaml
entities:
  - name: Item
    owner: ItemCatalog
    description: 申請の明細で選べる物品の1件。名前、種類、単位、状態を持つ。削除はしない（使わなくするときは、使用停止にする）。
    attributes:
      - { name: itemId, type: identifier, required: true, unique: true, note: 外から見て意味を持たない文字列。申請の明細が指す }
      - { name: itemNo, type: integer, required: true, unique: true, min: 1, note: 登録の順に1ずつ増える物品番号。欠番を再利用しない。同じ名前の物品を見分けるために画面に出す（契約の identifier） }
      - { name: name, type: text, required: true, min: 1, max: 200, note: 前後の空白を除いた物品名。同じ名前の物品があってもよい }
      - { name: nameKey, type: text, required: true, note: 検索のための、物品名の照合用の形。全角と半角、大文字と小文字、ひらがなとカタカナの違いをなくしたもの。利用者には見せない。name から求める }
      - { name: category, type: text, required: true, min: 1, max: 50, note: 前後の空白を除いた種類の名前。登録済みの種類と照合用の形が同じときは、その種類の綴りを使う }
      - { name: categoryKey, type: text, required: true, note: 種類の照合用の形（nameKey と同じ求め方）。種類の絞り込みと、同名の判定に使う }
      - { name: unit, type: text, required: true, allowed: 設定の単位の一覧, note: 個、m、kg など。申請の数量の横に出す }
      - { name: status, type: enum, required: true, allowed: [active, inactive], default: active, note: active は使用中、inactive は使用停止 }
      - { name: version, type: integer, required: true, min: 1, default: 1, note: 更新に成功するたびに1ずつ増え、減らない。同時の更新の判定に使う（ETag） }
      - { name: createdAt, type: timestamp, required: true }
      - { name: createdBy, type: identifier, required: true, references: Employee（人事の情報、読むだけ） }
      - { name: updatedAt, type: timestamp, required: true, note: 登録のときは createdAt と同じ }
      - { name: updatedBy, type: identifier, required: true, references: Employee（人事の情報、読むだけ） }
    constraints:
      - name は、前後の空白を除いて1文字以上200文字以下である
      - category は、前後の空白を除いて1文字以上50文字以下である
      - unit は、設定の単位の一覧に含まれる
      - itemNo は一意で、登録の順に増える。同じ名前の物品があっても、itemNo は異なる
      - 同じ categoryKey の物品は、同じ綴りの category を持つ
      - version は、更新に成功するときに限って増え、減らない
      - updatedAt は createdAt 以後である
      - 物品は削除されない
    relationships:
      - { to: RequestLine, cardinality: "1 対 0..n", direction: RequestLine から Item を指す。物品は、自分を指す明細を知らない。明細へ写した名前と単位は、物品の更新で変わらない }

  - name: UnitOfMeasure
    owner: ItemCatalog
    description: 数量の単位の一覧。設定で用意する、値のまとまり（この Unit に、足す・直す機能はない）。物品の unit は、この一覧の1つである。
    attributes:
      - { name: unit, type: text, required: true, unique: true, min: 1, max: 10 }
      - { name: orderNo, type: integer, required: true, min: 1, note: 画面で選ぶときの並び }
    constraints:
      - 単位の一覧は、1つ以上である
      - 一覧は、起動のときに設定から読み、実行中は変わらない
      - 一覧から外した単位を持つ既存の物品は、そのまま残る。その物品を更新するときは、一覧にある単位へ直す
    relationships:
      - { to: Item, cardinality: "1 対 0..n", direction: Item から UnitOfMeasure の値を持つ（保存は文字として持つ。外部キーにしない） }
```

物品の種類（category）は、独立した実体にしない。登録済みの物品が使っている綴りの集まりを、種類の一覧として扱う。種類だけを管理する画面は作らない。 [Q1]

## 実体のまとめ

| 実体 | 持ち主 | 識別子 | 要点 |
|------|--------|--------|------|
| Item | ItemCatalog | itemId（人が見る番号は itemNo） | 名前、種類、単位、状態、版番号。削除しない |
| UnitOfMeasure | ItemCatalog | unit | 設定で用意した単位の一覧。この Unit は変えない |

## Sources

- 部品と実体: components.md の ItemCatalog、実体の持ち主
- 契約: contract-summary.md の C1（/items）、C4（ItemPort）
- 質問への回答: functional-design-questions.md の Q1〜Q7
- u1 の追加の質問: u1-skeleton の functional-design-questions.md の F2

## Assumptions & Open Questions

- 物品番号（itemNo）を、契約の identifier（同名の物品を見分ける表示）として使う案は、確認していない。契約の identifier の意味は決まっていなかった。 [contract-summary: ItemPage][assumption]
- 種類の長さの上限（50文字）は、案であり、確認していない。 [assumption]
- 単位の一覧の初期の値（個、本、枚、m、kg、L、箱、セット など）は、コードの生成のときに、設定の初期値として置く案であり、現場に確認していない。 [Q3][assumption]
- 一覧から外した単位を持つ既存の物品の扱い（残す。更新のときに直す）は、案であり、確認していない。 [assumption]
- 物品の削除を設けない。誤って登録した物品は、使用停止にする。 [Q2][assumption]
