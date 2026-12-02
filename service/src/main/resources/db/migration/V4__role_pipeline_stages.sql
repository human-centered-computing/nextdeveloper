-- NextDeveloper Phase C: 12-Role Sequential Factory Stages & Per-Workspace GitHub/Docker Evidence.

CREATE TABLE factory_role_stages (
    stage_id              VARCHAR(128) PRIMARY KEY,
    task_id               VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
    project_id            VARCHAR(128) NOT NULL,
    stage_order           INTEGER      NOT NULL,
    role                  VARCHAR(64)  NOT NULL,
    workspace_name        VARCHAR(128) NOT NULL,
    repository_ref        VARCHAR(256) NOT NULL,
    target_path           VARCHAR(256) NOT NULL,
    status                VARCHAR(32)  NOT NULL,
    provider_id           VARCHAR(64),
    artifact_summary      TEXT,
    artifact_content      TEXT,
    published_branch      VARCHAR(256),
    published_commit_sha  VARCHAR(64),
    published_url         TEXT,
    updated_at            TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (task_id, stage_order)
);

CREATE INDEX idx_role_stages_task ON factory_role_stages(task_id, stage_order);
