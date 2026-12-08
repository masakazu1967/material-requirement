-- データベースの役割（SD11）。ログインできる利用者は、運用の手順（秘密の保管庫の資格と一緒に）で作り、
-- 次の役割に所属させる。移行の役割（Flyway）は、表の持ち主として、この移行を実行する。
DO $$
BEGIN
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'mr_app') THEN
        CREATE ROLE mr_app NOLOGIN;
    END IF;
    IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'mr_relay') THEN
        CREATE ROLE mr_relay NOLOGIN;
    END IF;
END
$$;

-- アプリの役割：出来事の本体は、追加と読み取りだけ。書き換えと削除はできない。
GRANT SELECT, INSERT, UPDATE ON requests TO mr_app;
GRANT SELECT, INSERT ON request_lines TO mr_app;
GRANT SELECT, INSERT, UPDATE ON approval_decisions TO mr_app;
GRANT SELECT, INSERT ON outbox_event TO mr_app;
GRANT SELECT, INSERT ON outbox_delivery TO mr_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON idempotency_records TO mr_app;
GRANT SELECT, INSERT, UPDATE, DELETE ON workflows, workflow_approvers TO mr_app;
GRANT SELECT ON items TO mr_app;

-- 送信係の役割：出来事の読み取りと、渡しの状況の読み取りと更新だけ。
GRANT SELECT ON outbox_event TO mr_relay;
GRANT SELECT, UPDATE ON outbox_delivery TO mr_relay;
