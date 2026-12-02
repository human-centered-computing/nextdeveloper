-- NextDeveloper Phase B: Persist exact-commit generated multi-file artifacts JSON
-- for durable inspection and authenticated ZIP bundle download.

ALTER TABLE factory_pipeline_runs ADD COLUMN generated_files_json TEXT;
