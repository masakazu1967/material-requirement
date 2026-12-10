-- データベースの役割に、物品の権限を足す（SD11 の分離を保つ）。
-- アプリの役割: 物品の読み書きと、反映待ちの追加（物品と同じ取引で保存する）。物品の削除はできない。
GRANT SELECT, INSERT, UPDATE ON items TO mr_app;
GRANT USAGE ON SEQUENCE item_no_seq TO mr_app;
GRANT SELECT, INSERT ON item_index_pending TO mr_app;
GRANT USAGE ON SEQUENCE item_index_pending_seq_seq TO mr_app;

-- 送信係の役割（反映）: 反映待ちの読み取りと更新と削除、反映のために物品を読む。
GRANT SELECT, UPDATE, DELETE ON item_index_pending TO mr_relay;
GRANT SELECT ON items TO mr_relay;
