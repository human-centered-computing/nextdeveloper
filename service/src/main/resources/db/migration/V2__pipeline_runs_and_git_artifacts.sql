-- NextDeveloper Phase A3/A4: Persistent autonomous factory pipeline runs,
-- isolated Git branch commits, unified diffs, test logs, and bounded correction loop records.

CREATE TABLE factory_pipeline_runs (
    run_id                    VARCHAR(128) PRIMARY KEY,
    task_id                   VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id                VARCHAR(128) NOT NULL,
    triggered_by_actor_id     VARCHAR(128) NOT NULL,
    producer_provider_id      VARCHAR(64)  NOT NULL,
    reviewer_provider_id      VARCHAR(64)  NOT NULL,
    workspace_mode            VARCHAR(64)  NOT NULL,
    branch_name               VARCHAR(256) NOT NULL,
    base_commit_sha           VARCHAR(64)  NOT NULL,
    final_commit_sha          VARCHAR(64),
    final_revision_id         VARCHAR(128),
    rounds_executed           INTEGER      NOT NULL,
    max_rounds                INTEGER      NOT NULL,
    status                    VARCHAR(64)  NOT NULL,
    pr_proposal_title         VARCHAR(256) NOT NULL,
    pr_proposal_summary       TEXT         NOT NULL,
    unified_diff              TEXT         NOT NULL,
    test_command              TEXT         NOT NULL,
    test_output               TEXT         NOT NULL,
    security_scan_json        TEXT         NOT NULL,
    independent_review_notes  TEXT         NOT NULL,
    limitations               TEXT         NOT NULL,
    started_at                TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at              TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_pipeline_runs_task ON factory_pipeline_runs(task_id, started_at DESC);
