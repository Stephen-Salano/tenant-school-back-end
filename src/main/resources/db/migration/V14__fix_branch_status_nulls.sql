-- V14__fix_branch_status_nulls.sql
-- Fixes the null status issue in branches table and enforces NOT NULL constraint

-- 1. Populate existing null statuses with 'ACTIVE'
UPDATE branches SET status = 'ACTIVE' WHERE status IS NULL;

-- 2. Enforce NOT NULL constraint
ALTER TABLE branches ALTER COLUMN status SET NOT NULL;

-- 3. Set a default value for new rows (matching Hibernate @Builder.Default)
ALTER TABLE branches ALTER COLUMN status SET DEFAULT 'ACTIVE';

-- 4. Ensure there is a check constraint (if not already handled by Hibernate)
-- Note: Hibernate typically handles the 'status in (...)' check, but it's safer to have it in SQL
-- DROP CONSTRAINT IF EXISTS branches_status_check;
-- ALTER TABLE branches ADD CONSTRAINT branches_status_check CHECK (status IN ('ACTIVE', 'INACTIVE'));
