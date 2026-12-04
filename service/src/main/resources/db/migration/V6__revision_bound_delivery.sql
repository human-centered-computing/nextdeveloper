CREATE TABLE delivery_tasks (
 task_id VARCHAR(128) PRIMARY KEY REFERENCES factory_tasks(task_id),
 profile VARCHAR(128) NOT NULL,
 profile_digest VARCHAR(128) NOT NULL,
 environment_name VARCHAR(128) NOT NULL,
 development_mode VARCHAR(16) NOT NULL DEFAULT 'AI',
 source_revision VARCHAR(128) NOT NULL,
 busy BOOLEAN NOT NULL DEFAULT FALSE,
 busy_operation VARCHAR(32),
 busy_owner VARCHAR(64),
 candidate_owner VARCHAR(64),
 initialized_by VARCHAR(128),
 release_actor VARCHAR(128),
 candidate_busy BOOLEAN NOT NULL DEFAULT FALSE,
 candidate_context VARCHAR(128),
 verified_run_id VARCHAR(128),
 verification_json TEXT,
 publication_json TEXT,
 release_status VARCHAR(32) NOT NULL DEFAULT 'NOT_STARTED',
 release_request_id VARCHAR(128),
 release_json TEXT,
 updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);
ALTER TABLE module_reports ADD COLUMN context_digest VARCHAR(128);
ALTER TABLE module_reports ADD COLUMN candidate_revision VARCHAR(128);

CREATE TABLE delivery_human_proposals (
 proposal_id VARCHAR(128) PRIMARY KEY,
 task_id VARCHAR(128) NOT NULL REFERENCES delivery_tasks(task_id),
 author_id VARCHAR(128) NOT NULL REFERENCES actors(actor_id),
 bundle_json TEXT NOT NULL,
 planning_context VARCHAR(128) NOT NULL,
 consumed BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
