-- U1 の表。個人情報（氏名、所属、メールアドレス、チャットの識別子）は持たない。識別子だけを持つ。[SD10]

CREATE TABLE workflows (
    workflow_id      UUID PRIMARY KEY,
    name             TEXT        NOT NULL CHECK (length(name) > 0),
    department_id    TEXT        NOT NULL,
    accepting_status TEXT        NOT NULL DEFAULT 'accepting' CHECK (accepting_status IN ('accepting', 'stopped')),
    stop_reason      TEXT
);

CREATE TABLE workflow_approvers (
    workflow_approver_id UUID PRIMARY KEY,
    workflow_id          UUID    NOT NULL REFERENCES workflows (workflow_id) ON DELETE CASCADE,
    employee_id          TEXT    NOT NULL,
    order_no             INTEGER NOT NULL CHECK (order_no BETWEEN 1 AND 5),
    UNIQUE (workflow_id, employee_id),
    UNIQUE (workflow_id, order_no)
);

CREATE TABLE items (
    item_id    UUID PRIMARY KEY,
    name       TEXT        NOT NULL CHECK (length(name) > 0),
    category   TEXT        NOT NULL,
    unit       TEXT        NOT NULL CHECK (length(unit) > 0),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE requests (
    request_id            UUID PRIMARY KEY,
    applicant_id          TEXT        NOT NULL,
    construction_number   VARCHAR(10) NOT NULL CHECK (length(construction_number) BETWEEN 1 AND 10),
    desired_delivery_date DATE        NOT NULL,
    status                TEXT        NOT NULL CHECK (status IN ('pending', 'approved', 'returned', 'withdrawn')),
    version               INTEGER     NOT NULL DEFAULT 1 CHECK (version >= 1),
    submission_round      INTEGER     NOT NULL DEFAULT 1 CHECK (submission_round >= 1),
    first_submitted_at    TIMESTAMPTZ NOT NULL,
    latest_submitted_at   TIMESTAMPTZ NOT NULL,
    approved_at           TIMESTAMPTZ,
    workflow_id           UUID        NOT NULL,
    workflow_name         TEXT        NOT NULL,
    -- 出来事の連番の採番（SC4、BR8.1）。取引の中で、この行を増やして取る。
    event_seq             INTEGER     NOT NULL DEFAULT 0,
    CHECK ((status = 'approved') = (approved_at IS NOT NULL))
);
CREATE INDEX idx_requests_applicant ON requests (applicant_id, first_submitted_at DESC);
CREATE INDEX idx_requests_pending_due ON requests (status, desired_delivery_date, first_submitted_at);

CREATE TABLE request_lines (
    line_id    UUID PRIMARY KEY,
    request_id UUID          NOT NULL REFERENCES requests (request_id),
    line_no    INTEGER       NOT NULL CHECK (line_no BETWEEN 1 AND 100),
    item_id    UUID          NOT NULL,
    item_name  TEXT          NOT NULL,
    unit_name  TEXT          NOT NULL,
    quantity   NUMERIC(7, 2) NOT NULL CHECK (quantity BETWEEN 0.01 AND 99999.99),
    UNIQUE (request_id, line_no)
);
CREATE INDEX idx_request_lines_request ON request_lines (request_id);

CREATE TABLE approval_decisions (
    decision_id      UUID PRIMARY KEY,
    request_id       UUID        NOT NULL REFERENCES requests (request_id),
    submission_round INTEGER     NOT NULL CHECK (submission_round >= 1),
    approver_id      TEXT        NOT NULL,
    result           TEXT        NOT NULL DEFAULT 'pending' CHECK (result IN ('pending', 'approved', 'returned')),
    reason           TEXT CHECK (reason IS NULL OR length(reason) <= 1000),
    decided_at       TIMESTAMPTZ,
    UNIQUE (request_id, submission_round, approver_id),
    CHECK ((result = 'pending') = (decided_at IS NULL))
);
CREATE INDEX idx_decisions_approver ON approval_decisions (approver_id, result);

CREATE TABLE outbox_event (
    event_id         UUID PRIMARY KEY,
    request_id       UUID        NOT NULL REFERENCES requests (request_id),
    sequence         INTEGER     NOT NULL CHECK (sequence >= 1),
    kind             TEXT        NOT NULL CHECK (kind IN ('submitted', 'resubmitted', 'approved', 'returned', 'fullyApproved', 'withdrawn')),
    submission_round INTEGER     NOT NULL CHECK (submission_round >= 1),
    actor_id         TEXT        NOT NULL,
    recipient_ids    TEXT[]      NOT NULL,
    occurred_at      TIMESTAMPTZ NOT NULL,
    UNIQUE (request_id, sequence)
);

-- 渡しの状況は、追加のみの outbox_event から分ける。[SD11、SC4、RL6]
CREATE TABLE outbox_delivery (
    event_id        UUID PRIMARY KEY REFERENCES outbox_event (event_id),
    status          TEXT        NOT NULL DEFAULT 'unsent' CHECK (status IN ('unsent', 'sent')),
    attempts        INTEGER     NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until     TIMESTAMPTZ,
    sent_at         TIMESTAMPTZ
);
CREATE INDEX idx_outbox_delivery_pending ON outbox_delivery (status, next_attempt_at);

CREATE TABLE idempotency_records (
    actor_id        TEXT        NOT NULL,
    idempotency_key TEXT        NOT NULL,
    operation       TEXT        NOT NULL CHECK (operation IN ('submit', 'approve')),
    request_id      UUID,
    outcome         TEXT        NOT NULL CHECK (outcome IN ('inProgress', 'done')),
    response_status INTEGER,
    request_digest  TEXT        NOT NULL,
    response_body   TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (actor_id, idempotency_key)
);
CREATE INDEX idx_idempotency_created ON idempotency_records (created_at);
