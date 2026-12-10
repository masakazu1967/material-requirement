-- U2（物品の管理と検索）: items を拡張する。U1 の固定の物品は、畳んだ形と物品番号を計算して残す。
-- [BR10.2、BR10.3、BR10.5、BR10.7〜BR10.10、NFR 設計 SC3]
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- 物品番号（連番。欠番を再利用しない）。
CREATE SEQUENCE item_no_seq AS BIGINT START WITH 1;

ALTER TABLE items
    ADD COLUMN item_no       BIGINT,
    ADD COLUMN name_key      TEXT,
    ADD COLUMN category_key  TEXT,
    ADD COLUMN status        TEXT        NOT NULL DEFAULT 'active',
    ADD COLUMN version       INTEGER     NOT NULL DEFAULT 1,
    ADD COLUMN created_at    TIMESTAMPTZ,
    ADD COLUMN created_by    TEXT,
    ADD COLUMN updated_by    TEXT;

-- 畳む関数（アプリの Fold.kt）と同じ結果にする: NFKC、小文字化、カタカナ（30A1-30F6、30FD-30FE）をひらがなへ。
DO $$
DECLARE
    kata TEXT := '';
    hira TEXT := '';
    c    INTEGER;
BEGIN
    FOR c IN 12449..12534 LOOP
        kata := kata || chr(c);
        hira := hira || chr(c - 96);
    END LOOP;
    FOR c IN 12541..12542 LOOP
        kata := kata || chr(c);
        hira := hira || chr(c - 96);
    END LOOP;
    UPDATE items
       SET name_key     = btrim(translate(lower(normalize(name, NFKC)), kata, hira)),
           category_key = btrim(translate(lower(normalize(category, NFKC)), kata, hira)),
           created_at   = updated_at,
           created_by   = 'system',
           updated_by   = 'system';
END
$$;

UPDATE items SET item_no = numbered.n
  FROM (SELECT item_id, row_number() OVER (ORDER BY item_id) AS n FROM items) AS numbered
 WHERE items.item_id = numbered.item_id;
SELECT setval('item_no_seq', GREATEST((SELECT COALESCE(max(item_no), 0) FROM items), 1), (SELECT count(*) > 0 FROM items));

ALTER TABLE items
    ALTER COLUMN item_no       SET NOT NULL,
    ALTER COLUMN name_key      SET NOT NULL,
    ALTER COLUMN category_key  SET NOT NULL,
    ALTER COLUMN created_at    SET NOT NULL,
    ALTER COLUMN created_by    SET NOT NULL,
    ALTER COLUMN updated_by    SET NOT NULL,
    ALTER COLUMN item_no       SET DEFAULT nextval('item_no_seq'),
    ADD CONSTRAINT items_item_no_key UNIQUE (item_no),
    ADD CONSTRAINT items_status_check CHECK (status IN ('active', 'inactive')),
    ADD CONSTRAINT items_version_check CHECK (version >= 1),
    ADD CONSTRAINT items_name_length CHECK (char_length(name) BETWEEN 1 AND 200),
    ADD CONSTRAINT items_category_length CHECK (char_length(category) BETWEEN 1 AND 50);

-- 部分一致（1〜2 文字は三つ組の索引が使えず、走査になる。切り替え先の目標は実測で確かめる）。
CREATE INDEX idx_items_name_trgm ON items USING gin (name_key gin_trgm_ops);
CREATE INDEX idx_items_category_status ON items (category_key, status);
-- 並び（nameKey の文字コードの順、物品番号）。cursor の比較にも使う。
CREATE INDEX idx_items_sort ON items ((name_key COLLATE "C"), item_no);
-- 同名の確認用。
CREATE INDEX idx_items_duplicate ON items (name_key, category_key);
