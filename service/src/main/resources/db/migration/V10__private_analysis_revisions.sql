CREATE TABLE factory_analysis_revisions (
    request_id          VARCHAR(36) NOT NULL REFERENCES factory_analysis_requests(request_id),
    revision_no         INTEGER NOT NULL CHECK (revision_no > 0),
    author_subject      VARCHAR(200) NOT NULL,
    body_text           TEXT NOT NULL,
    body_digest         VARCHAR(64) NOT NULL,
    created_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (request_id, revision_no)
);

CREATE TABLE factory_analysis_reviews (
    request_id          VARCHAR(36) NOT NULL,
    revision_no         INTEGER NOT NULL,
    reviewer_subject    VARCHAR(200) NOT NULL,
    decision            VARCHAR(24) NOT NULL CHECK (decision IN ('ANALYSIS_APPROVED','CHANGES_REQUESTED')),
    reviewed_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    PRIMARY KEY (request_id, revision_no),
    FOREIGN KEY (request_id, revision_no) REFERENCES factory_analysis_revisions(request_id, revision_no)
);
