-- Non-destructive schema verification and migration script for RevenueLens (MySQL 8+)
-- Preserves all existing tables and records. Does NOT drop or recreate the database.

USE revenuelens;

DROP PROCEDURE IF EXISTS revenuelens_add_column_if_missing;

DELIMITER $$
CREATE PROCEDURE revenuelens_add_column_if_missing(
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_definition VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM information_schema.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_column, '` ', p_definition);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL revenuelens_add_column_if_missing('sales_transactions', 'status', "VARCHAR(50) DEFAULT 'Completed'");
CALL revenuelens_add_column_if_missing('sales_transactions', 'payment_method', 'VARCHAR(50) NULL');
CALL revenuelens_add_column_if_missing('sales_transactions', 'customer_name', 'VARCHAR(255) NULL');
CALL revenuelens_add_column_if_missing('sales_transactions', 'product_name', 'VARCHAR(255) NULL');

CALL revenuelens_add_column_if_missing('products', 'stock', 'INT DEFAULT 0');
CALL revenuelens_add_column_if_missing('products', 'description', 'VARCHAR(1000) NULL');
CALL revenuelens_add_column_if_missing('customers', 'type', "VARCHAR(50) DEFAULT 'Individual'");
CALL revenuelens_add_column_if_missing('customers', 'location', 'VARCHAR(255) NULL');
CALL revenuelens_add_column_if_missing('data_imports', 'import_type', "VARCHAR(50) DEFAULT 'Sales'");
CALL revenuelens_add_column_if_missing('businesses', 'location', 'VARCHAR(255) NULL');
CALL revenuelens_add_column_if_missing('businesses', 'description', 'VARCHAR(1000) NULL');

-- Non-destructively widen businesses.description to 1000 characters if smaller
ALTER TABLE `businesses` MODIFY COLUMN `description` VARCHAR(1000) NULL;

-- RevenueLens Copilot conversation & message tables (Phase 1)
CREATE TABLE IF NOT EXISTS `copilot_conversations` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `title` VARCHAR(150) NOT NULL DEFAULT 'New Conversation',
    `active_business_id` BIGINT NULL,
    `current_page` VARCHAR(120) NULL,
    `last_route` VARCHAR(50) NULL DEFAULT 'GENERAL_CHAT',
    `created_at` DATETIME(6) NOT NULL,
    `updated_at` DATETIME(6) NOT NULL,
    `user_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_copilot_conv_user_updated` (`user_id`, `updated_at`),
    CONSTRAINT `fk_copilot_conv_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS `copilot_messages` (
    `id` BIGINT NOT NULL AUTO_INCREMENT,
    `role` VARCHAR(20) NOT NULL,
    `content` LONGTEXT NOT NULL,
    `intent_route` VARCHAR(50) NULL DEFAULT 'GENERAL_CHAT',
    `page_context` VARCHAR(120) NULL,
    `business_id_context` BIGINT NULL,
    `created_at` DATETIME(6) NOT NULL,
    `conversation_id` BIGINT NOT NULL,
    PRIMARY KEY (`id`),
    KEY `idx_copilot_msg_conv_created` (`conversation_id`, `created_at`),
    CONSTRAINT `fk_copilot_msg_conv` FOREIGN KEY (`conversation_id`) REFERENCES `copilot_conversations` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CALL revenuelens_add_column_if_missing('copilot_messages', 'sources_json', 'LONGTEXT NULL');
CALL revenuelens_add_column_if_missing('copilot_messages', 'trace_json', 'LONGTEXT NULL');
CALL revenuelens_add_column_if_missing('copilot_messages', 'visuals_json', 'LONGTEXT NULL');
CALL revenuelens_add_column_if_missing('copilot_messages', 'data_badges_json', 'VARCHAR(500) NULL');

DROP PROCEDURE IF EXISTS revenuelens_add_column_if_missing;

-- Verify resulting columns
SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME IN ('users', 'businesses', 'products', 'customers', 'sales_transactions', 'data_imports', 'copilot_conversations', 'copilot_messages')
ORDER BY TABLE_NAME, ORDINAL_POSITION;
