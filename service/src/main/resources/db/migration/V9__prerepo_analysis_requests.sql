CREATE TABLE factory_analysis_requests (
    request_id            VARCHAR(36) PRIMARY KEY,
    institution_id        VARCHAR(36) NOT NULL,
    project_id            VARCHAR(36) NOT NULL,
    canonical_module      VARCHAR(76) NOT NULL,
    source_digest         VARCHAR(64) NOT NULL,
    requested_by_subject  VARCHAR(200) NOT NULL,
    request_key           VARCHAR(36) NOT NULL,
    status                VARCHAR(24) NOT NULL CHECK (status = 'REQUESTED'),
    requested_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    UNIQUE (institution_id, project_id, requested_by_subject, request_key)
);
