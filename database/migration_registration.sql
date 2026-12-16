-- Adds members.status for self-registration. Keeps all data; safe to re-run.
USE chama_manager;

SET @has_status := (SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'members'
      AND COLUMN_NAME = 'status');

SET @ddl := IF(@has_status = 0,
    'ALTER TABLE members
        ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT ''APPROVED'' AFTER date_joined,
        ADD CONSTRAINT chk_members_status CHECK (status IN (''PENDING'', ''APPROVED''))',
    'SELECT ''status column already exists'' AS note');

PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
