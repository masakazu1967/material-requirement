-- 検索への反映待ちの記録。物品と同じ取引で保存する（アウトボックスと同じ考え方）。[NFR3.4、NFR3.6、NFR 設計 RL3]
-- 成功した記録は削除する。failed は、運用の手順（再反映、または全件の作り直し）で復旧する。
CREATE TABLE item_index_pending (
    seq             BIGSERIAL PRIMARY KEY,
    item_id         UUID        NOT NULL,
    version         INTEGER     NOT NULL CHECK (version >= 1),
    operation       TEXT        NOT NULL DEFAULT 'upsert' CHECK (operation IN ('upsert', 'delete')),
    status          TEXT        NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'failed')),
    attempts        INTEGER     NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_item_index_pending_due ON item_index_pending (status, next_attempt_at, seq);
CREATE INDEX idx_item_index_pending_item ON item_index_pending (item_id);
