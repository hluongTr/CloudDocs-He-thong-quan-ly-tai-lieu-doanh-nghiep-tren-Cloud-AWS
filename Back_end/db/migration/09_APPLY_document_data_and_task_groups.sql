-- Run once after 08 on the intended database, after backup and schema precheck.
-- MySQL DDL auto-commits. This script is not executed automatically by Spring.
-- Existing tasks remain single-recipient assignments (group_key NULL).
-- Existing document hashes remain NULL until the user explicitly scans content.
ALTER TABLE documents
  ADD COLUMN content_hash VARCHAR(64) NULL,
  ADD INDEX idx_documents_owner_hash (owner_id, content_hash);

-- One group_key identifies a single job distributed to multiple people.
-- Each existing work_tasks row remains an independently versioned assignment,
-- preserving individual reports, notifications, review and deletion rules.
ALTER TABLE work_tasks
  ADD COLUMN group_key VARCHAR(36) NULL,
  ADD UNIQUE INDEX uk_work_tasks_group_assignee (group_key, assignee_id);
