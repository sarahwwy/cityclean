-- V7: Phase 2 - Customer Complaints, Inventory & Equipment, Project Expenses, Commercial Monthly Bills, Async Notifications

CREATE TABLE customer_complaint (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    complaint_no VARCHAR(50) NOT NULL,
    customer_id BIGINT NOT NULL,
    biz_type VARCHAR(30) NOT NULL DEFAULT 'HOME_ORDER' COMMENT 'HOME_ORDER, COMMERCIAL_PROJECT',
    biz_id BIGINT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'MEDIUM' COMMENT 'LOW, MEDIUM, HIGH, CRITICAL',
    title VARCHAR(160) NOT NULL,
    description TEXT NOT NULL,
    responsible_employee_id BIGINT NULL,
    handler_user_id BIGINT NULL,
    rectification_task_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN, INVESTIGATING, RESOLVED, CLOSED',
    resolution_notes TEXT NULL,
    compensation_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    customer_satisfied TINYINT NULL,
    resolved_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_complaint_no (tenant_id, complaint_no),
    KEY idx_tenant_complaint_status (tenant_id, status, severity)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE inventory_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    item_code VARCHAR(40) NOT NULL,
    item_name VARCHAR(120) NOT NULL,
    category VARCHAR(30) NOT NULL DEFAULT 'CLEANER' COMMENT 'CLEANER, DISINFECTANT, CONSUMABLE, TOOL',
    unit VARCHAR(20) NOT NULL DEFAULT '瓶',
    unit_cost DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    current_stock DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    min_stock DECIMAL(10,2) NOT NULL DEFAULT 10.00,
    storage_location VARCHAR(100),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_item_code (tenant_id, item_code),
    KEY idx_tenant_item_cat (tenant_id, category)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE stock_transaction (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    item_id BIGINT NOT NULL,
    tx_type VARCHAR(20) NOT NULL COMMENT 'IN, OUT, ADJUST',
    quantity DECIMAL(10,2) NOT NULL,
    unit_cost DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    total_cost DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    project_id BIGINT NULL COMMENT 'Linked commercial project for material cost accounting',
    employee_id BIGINT NULL COMMENT 'Employee who drew or returned consumables',
    reference_no VARCHAR(80),
    remark VARCHAR(255),
    operator_user_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_stock_item (tenant_id, item_id),
    KEY idx_tenant_stock_proj (tenant_id, project_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE equipment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    asset_code VARCHAR(40) NOT NULL,
    equipment_name VARCHAR(120) NOT NULL,
    model VARCHAR(80),
    purchase_date DATE NULL,
    purchase_cost DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    current_holder_employee_id BIGINT NULL,
    current_project_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' COMMENT 'AVAILABLE, IN_USE, MAINTENANCE, RETIRED',
    last_maintenance_date DATE NULL,
    next_maintenance_date DATE NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_asset_code (tenant_id, asset_code),
    KEY idx_tenant_equip_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE equipment_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    equipment_id BIGINT NOT NULL,
    action_type VARCHAR(30) NOT NULL COMMENT 'CHECKOUT, RETURN, REPAIR_REPORT, MAINTENANCE_DONE',
    employee_id BIGINT NULL,
    project_id BIGINT NULL,
    maintenance_task_id BIGINT NULL,
    cost_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    notes VARCHAR(500),
    operator_user_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_eqlog_eq (tenant_id, equipment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE expense_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    project_id BIGINT NULL,
    category VARCHAR(30) NOT NULL DEFAULT 'OTHER' COMMENT 'MATERIAL, EQUIPMENT, SUBCONTRACT, OTHER',
    amount DECIMAL(12,2) NOT NULL,
    expense_date DATE NOT NULL,
    remark VARCHAR(255),
    operator_user_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_exp_proj_date (tenant_id, project_id, expense_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE commercial_monthly_bill (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    bill_no VARCHAR(50) NOT NULL,
    project_id BIGINT NOT NULL,
    contract_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    bill_month VARCHAR(7) NOT NULL COMMENT 'YYYY-MM',
    contract_revenue DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    labor_cost DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    material_cost DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    other_expense DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    gross_profit DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    gross_margin_pct DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    total_work_hours DECIMAL(8,2) NOT NULL DEFAULT 0.00,
    task_completion_rate DECIMAL(6,2) NOT NULL DEFAULT 100.00,
    avg_quality_score DECIMAL(6,2) NOT NULL DEFAULT 100.00,
    paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    bill_status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT, ISSUED, PARTIAL_PAID, PAID',
    issued_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_bill_no (tenant_id, bill_no),
    UNIQUE KEY uk_tenant_proj_month (tenant_id, project_id, bill_month),
    KEY idx_tenant_bill_month_status (tenant_id, bill_month, bill_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE notification (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    recipient_user_id BIGINT NULL COMMENT 'NULL means tenant-wide management broadcast',
    recipient_employee_id BIGINT NULL,
    category VARCHAR(30) NOT NULL DEFAULT 'SYSTEM' COMMENT 'TASK_DISPATCH, COMPLAINT, LOW_STOCK, BILLING, ATTENDANCE, SYSTEM',
    channel VARCHAR(30) NOT NULL DEFAULT 'IN_APP' COMMENT 'IN_APP, WECHAT_SUBSCRIBE',
    title VARCHAR(160) NOT NULL,
    content VARCHAR(600) NOT NULL,
    biz_type VARCHAR(40),
    biz_id BIGINT NULL,
    is_read TINYINT NOT NULL DEFAULT 0,
    read_at DATETIME NULL,
    delivery_status VARCHAR(20) NOT NULL DEFAULT 'DELIVERED' COMMENT 'QUEUED, DELIVERED, FAILED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_notif_user (tenant_id, recipient_user_id, is_read),
    KEY idx_tenant_notif_emp (tenant_id, recipient_employee_id, is_read)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Phase 2 Menu & Button Permissions
INSERT INTO sys_permission (id, perm_code, perm_name, perm_type, parent_id, route_path, feature_code, sort_order) VALUES
(21, 'complaint:view',   '客户投诉工单',     'MENU',   0,  '/complaints', 'CRM',       55),
(22, 'complaint:manage', '投诉受理与闭环',   'BUTTON', 21, NULL,          'CRM',       56),
(23, 'resource:view',    '物资与设备管理',   'MENU',   0,  '/resources',  'WORKFORCE', 75),
(24, 'resource:manage',  '库存与设备操作',   'BUTTON', 23, NULL,          'WORKFORCE', 76);

-- Grant Phase 2 permissions to existing tenant built-in roles automatically
INSERT IGNORE INTO sys_role_permission (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.id IN (21, 22, 23, 24)
WHERE r.role_code IN ('TENANT_ADMIN', 'OPS_MANAGER');

INSERT IGNORE INTO sys_role_permission (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.id IN (21, 22)
WHERE r.role_code = 'CS_STAFF';

INSERT IGNORE INTO sys_role_permission (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, p.id
FROM sys_role r
JOIN sys_permission p ON p.id IN (23, 24)
WHERE r.role_code = 'SUPERVISOR';
