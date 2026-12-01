-- NextDeveloper Phase A (ND-02/ND-03/ND-04) persistent schema
-- Compatible with PostgreSQL 17 and H2 (PostgreSQL compatibility mode in unit tests).

CREATE TABLE actors (
    actor_id        VARCHAR(128) PRIMARY KEY,
    display_name    VARCHAR(256) NOT NULL,
    actor_type      VARCHAR(32)  NOT NULL,
    token_hash      VARCHAR(64)  NOT NULL,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE permission_grants (
    grant_id                VARCHAR(128) PRIMARY KEY,
    actor_id                VARCHAR(128) NOT NULL REFERENCES actors(actor_id),
    project_id              VARCHAR(128) NOT NULL,
    role                    VARCHAR(64)  NOT NULL,
    allowed_actions_json    TEXT         NOT NULL,
    allowed_classes_json    TEXT         NOT NULL,
    assignment_id           VARCHAR(128),
    issued_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked                 BOOLEAN      NOT NULL DEFAULT FALSE,
    issued_by_human_id      VARCHAR(128) NOT NULL
);

CREATE INDEX idx_grants_actor_project ON permission_grants(actor_id, project_id);

CREATE TABLE factory_tasks (
    task_id                      VARCHAR(128) PRIMARY KEY,
    request_id                   VARCHAR(128) NOT NULL,
    project_id                   VARCHAR(128) NOT NULL,
    repository_ref               VARCHAR(256) NOT NULL,
    source_revision              VARCHAR(128) NOT NULL,
    title                        VARCHAR(256) NOT NULL,
    natural_language_need        TEXT         NOT NULL,
    purpose                      TEXT         NOT NULL,
    benefit_hypothesis           TEXT         NOT NULL,
    acceptance_criteria          TEXT         NOT NULL,
    acceptance_criteria_version  VARCHAR(64)  NOT NULL,
    data_classification          VARCHAR(32)  NOT NULL,
    approved_scope               TEXT         NOT NULL,
    budget_limit_usd             NUMERIC(12,4) NOT NULL,
    time_limit_minutes           INTEGER      NOT NULL,
    accountable_human_id         VARCHAR(128) NOT NULL,
    required_role                VARCHAR(64)  NOT NULL,
    security_policy_revision     VARCHAR(128) NOT NULL,
    required_checks_json         TEXT         NOT NULL,
    human_approval_required      BOOLEAN      NOT NULL,
    state                        VARCHAR(32)  NOT NULL,
    state_reason                 TEXT         NOT NULL,
    current_revision_id          VARCHAR(128),
    created_at                   TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at                   TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE task_assignments (
    assignment_id          VARCHAR(128) PRIMARY KEY,
    task_id                VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id             VARCHAR(128) NOT NULL,
    mode                   VARCHAR(32)  NOT NULL,
    participants_json      TEXT         NOT NULL,
    accountable_human_id   VARCHAR(128) NOT NULL,
    assigned_by_actor_id   VARCHAR(128) NOT NULL,
    assigned_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at             TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE artifact_revisions (
    revision_id               VARCHAR(128) NOT NULL,
    task_id                   VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    artifact_id               VARCHAR(128) NOT NULL,
    content_digest            VARCHAR(128) NOT NULL,
    parent_revision_id        VARCHAR(128),
    submitted_by_uploader_id  VARCHAR(128) NOT NULL,
    uploader_actor_type       VARCHAR(32)  NOT NULL,
    contributors_json         TEXT         NOT NULL,
    summary                   TEXT         NOT NULL,
    submitted_at              TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (task_id, revision_id)
);

CREATE TABLE independent_checks (
    evidence_id          VARCHAR(128) PRIMARY KEY,
    event_id             VARCHAR(128) NOT NULL,
    task_id              VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id           VARCHAR(128) NOT NULL,
    artifact_id          VARCHAR(128) NOT NULL,
    revision_id          VARCHAR(128) NOT NULL,
    check_type           VARCHAR(64)  NOT NULL,
    outcome              VARCHAR(32)  NOT NULL,
    reviewer_actor_id    VARCHAR(128) NOT NULL,
    reviewer_actor_type  VARCHAR(32)  NOT NULL,
    reviewer_role        VARCHAR(64)  NOT NULL,
    summary              TEXT         NOT NULL,
    reproducible_command TEXT,
    payload_digest       VARCHAR(64)  NOT NULL,
    recorded_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE human_decisions (
    decision_id        VARCHAR(128) PRIMARY KEY,
    event_id           VARCHAR(128) NOT NULL,
    task_id            VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id         VARCHAR(128) NOT NULL,
    revision_id        VARCHAR(128),
    decision_type      VARCHAR(32)  NOT NULL,
    approver_actor_id  VARCHAR(128) NOT NULL,
    rationale          TEXT         NOT NULL,
    limitations        TEXT,
    payload_digest     VARCHAR(64)  NOT NULL,
    decided_at         TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE contribution_evidence (
    evidence_id               VARCHAR(128) PRIMARY KEY,
    event_id                  VARCHAR(128) NOT NULL UNIQUE,
    task_id                   VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id                VARCHAR(128) NOT NULL,
    artifact_id               VARCHAR(128) NOT NULL,
    revision_id               VARCHAR(128) NOT NULL,
    uploader_actor_id         VARCHAR(128) NOT NULL,
    uploader_actor_type       VARCHAR(32)  NOT NULL,
    contributor_segments_json TEXT         NOT NULL,
    ai_assisted               BOOLEAN      NOT NULL,
    classification            VARCHAR(32)  NOT NULL,
    security_policy_revision  VARCHAR(128) NOT NULL,
    recorded_at               TIMESTAMP WITH TIME ZONE NOT NULL,
    ledger_status_note        VARCHAR(128) NOT NULL
);

CREATE TABLE contribution_receipts (
    receipt_id           VARCHAR(128) PRIMARY KEY,
    evidence_id          VARCHAR(128) NOT NULL REFERENCES contribution_evidence(evidence_id),
    event_id             VARCHAR(128) NOT NULL UNIQUE,
    status               VARCHAR(64)  NOT NULL,
    mode_disclosure      VARCHAR(256) NOT NULL,
    recorded_at          TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE audit_events (
    seq_id          BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    event_id        VARCHAR(128) NOT NULL,
    task_id         VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id      VARCHAR(128) NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    actor_id        VARCHAR(128) NOT NULL,
    actor_type      VARCHAR(32)  NOT NULL,
    from_state      VARCHAR(32),
    to_state        VARCHAR(32)  NOT NULL,
    revision_id     VARCHAR(128),
    summary         TEXT         NOT NULL,
    payload_digest  VARCHAR(64)  NOT NULL,
    occurred_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE processed_events (
    task_id         VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    event_id        VARCHAR(128) NOT NULL,
    payload_digest  VARCHAR(64)  NOT NULL,
    processed_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (task_id, event_id)
);

CREATE TABLE outbox_events (
    outbox_id       VARCHAR(128) PRIMARY KEY,
    event_id        VARCHAR(128) NOT NULL,
    task_id         VARCHAR(128) NOT NULL,
    project_id      VARCHAR(128) NOT NULL,
    event_type      VARCHAR(64)  NOT NULL,
    payload_json    TEXT         NOT NULL,
    status          VARCHAR(32)  NOT NULL DEFAULT 'PENDING',
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE ai_executions (
    execution_id              VARCHAR(128) PRIMARY KEY,
    request_id                VARCHAR(128) NOT NULL,
    task_id                   VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id                VARCHAR(128) NOT NULL,
    actor_id                  VARCHAR(128) NOT NULL,
    provider_id               VARCHAR(64)  NOT NULL,
    model_version             VARCHAR(64)  NOT NULL,
    mock_execution            BOOLEAN      NOT NULL,
    attempts_used             INTEGER      NOT NULL,
    estimated_cost_usd        NUMERIC(12,4) NOT NULL,
    proposed_artifact_summary TEXT         NOT NULL,
    proposed_content_digest   VARCHAR(128) NOT NULL,
    limitations               TEXT         NOT NULL,
    completed_at              TIMESTAMP WITH TIME ZONE NOT NULL
);
