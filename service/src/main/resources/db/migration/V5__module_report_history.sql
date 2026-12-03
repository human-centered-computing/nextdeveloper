-- Additive: existing pipeline stages remain compatible.
CREATE TABLE module_reports (
 report_id VARCHAR(128) PRIMARY KEY,
 task_id VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
 role VARCHAR(64) NOT NULL,
 source_revision VARCHAR(128) NOT NULL,
 author_id VARCHAR(128) NOT NULL,
 author_type VARCHAR(32) NOT NULL,
 content TEXT NOT NULL,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_module_reports_task ON module_reports(task_id, role, created_at);
CREATE TABLE module_report_decisions (
 report_id VARCHAR(128) PRIMARY KEY REFERENCES module_reports(report_id),
 reviewer_id VARCHAR(128) NOT NULL,
 approved BOOLEAN NOT NULL,
 rationale TEXT NOT NULL,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE TABLE factory_role_stage_history (
 snapshot_id VARCHAR(128) PRIMARY KEY,
 task_id VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
 stage_order INTEGER NOT NULL,
 role VARCHAR(64) NOT NULL,
 status VARCHAR(32) NOT NULL,
 artifact_content TEXT,
 provider_id VARCHAR(64),
 published_commit_sha VARCHAR(64),
 created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
-- Preserve currently available records before the first subsequent pipeline run.
INSERT INTO factory_role_stage_history
 SELECT stage_id, task_id, stage_order, role, status, artifact_content, provider_id,
 published_commit_sha, updated_at FROM factory_role_stages;
