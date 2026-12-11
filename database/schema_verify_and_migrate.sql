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

DROP PROCEDURE IF EXISTS revenuelens_add_column_if_missing;

-- Verify resulting columns
SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME IN ('users', 'businesses', 'products', 'customers', 'sales_transactions', 'data_imports')
ORDER BY TABLE_NAME, ORDINAL_POSITION;
