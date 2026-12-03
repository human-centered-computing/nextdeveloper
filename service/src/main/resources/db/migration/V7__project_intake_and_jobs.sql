CREATE TABLE factory_project_bindings (
 task_id VARCHAR(128) PRIMARY KEY REFERENCES factory_tasks(task_id),
 project_id VARCHAR(128) NOT NULL,
 institution_id VARCHAR(128) NOT NULL,
 source_revision VARCHAR(128) NOT NULL,
 source_digest VARCHAR(128) NOT NULL,
 source_need TEXT NOT NULL,
 source_baseline TEXT NOT NULL,
 source_title TEXT NOT NULL,
 clarification TEXT,
 canonical_module VARCHAR(96) NOT NULL,
 workspace_path VARCHAR(128) NOT NULL DEFAULT '',
 imported_by VARCHAR(128) NOT NULL,
 request_key VARCHAR(128) NOT NULL,
 request_digest VARCHAR(128) NOT NULL,
 imported_at TIMESTAMP WITH TIME ZONE NOT NULL,
 UNIQUE (institution_id,imported_by,request_key)
);
CREATE TABLE factory_jobs (
 job_id VARCHAR(128) PRIMARY KEY,
 task_id VARCHAR(128) NOT NULL REFERENCES factory_tasks(task_id),
 request_key VARCHAR(128) NOT NULL,
 request_digest VARCHAR(128) NOT NULL,
 operation VARCHAR(32) NOT NULL,
 state VARCHAR(32) NOT NULL,
 actor_id VARCHAR(128) NOT NULL REFERENCES actors(actor_id),
 actor_name VARCHAR(256) NOT NULL,
 producer VARCHAR(128), reviewer VARCHAR(128), max_rounds INTEGER NOT NULL,
 grant_id VARCHAR(128) NOT NULL REFERENCES permission_grants(grant_id),
 owner_id VARCHAR(64), cancel_requested BOOLEAN NOT NULL DEFAULT FALSE,
 result_json TEXT, error_code VARCHAR(96), error_message TEXT,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL,
 updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
 UNIQUE(task_id,request_key)
);
CREATE INDEX idx_factory_jobs_queue ON factory_jobs(state,created_at);
