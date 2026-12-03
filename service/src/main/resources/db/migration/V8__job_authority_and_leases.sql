ALTER TABLE factory_jobs ADD COLUMN lease_expires_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE factory_jobs ADD COLUMN task_revision VARCHAR(128);
ALTER TABLE factory_jobs ADD COLUMN task_state VARCHAR(32);
-- V7 jobs did not capture an exact revision or a live session. Do not replay them.
UPDATE permission_grants SET revoked=TRUE WHERE grant_id IN (SELECT grant_id FROM factory_jobs);
UPDATE factory_jobs SET state='INTERRUPTED',error_code='AUTHORIZATION_UPGRADE',error_message='Reauthorize after job security upgrade' WHERE state IN ('QUEUED','RUNNING');
