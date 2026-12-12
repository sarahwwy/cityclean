-- V3: Residential Cleaning (Services, 10-Stage Orders, Change Logs, Immutable Finance Ledger)

CREATE TABLE cleaning_service (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    service_code VARCHAR(40) NOT NULL,
    service_name VARCHAR(100) NOT NULL,
    pricing_mode VARCHAR(20) NOT NULL DEFAULT 'FIXED' COMMENT 'FIXED, HOURLY, PER_SQM',
    base_price DECIMAL(10,2) NOT NULL,
    estimated_hours DECIMAL(5,2) NOT NULL DEFAULT 2.00,
    required_staff INT NOT NULL DEFAULT 1,
    default_checklist_json JSON,
    description VARCHAR(255),
    bookable TINYINT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_service_code (tenant_id, service_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE home_order (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    order_no VARCHAR(50) NOT NULL,
    customer_id BIGINT NOT NULL,
    location_id BIGINT NOT NULL,
    service_id BIGINT NOT NULL,
    scheduled_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    area_sqm DECIMAL(10,2),
    required_staff INT NOT NULL DEFAULT 1,
    special_requirements TEXT,
    quoted_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    discount_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    payable_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    paid_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    refunded_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    order_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_CONFIRM',
    dept_id BIGINT NULL,
    team_id BIGINT NULL,
    created_by_user_id BIGINT NULL,
    customer_rating TINYINT NULL,
    customer_feedback VARCHAR(500),
    version INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_order_no (tenant_id, order_no),
    KEY idx_tenant_order_date_status (tenant_id, scheduled_date, order_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE home_order_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    item_name VARCHAR(120) NOT NULL,
    pricing_mode VARCHAR(20) NOT NULL DEFAULT 'FIXED',
    unit_price DECIMAL(10,2) NOT NULL,
    quantity DECIMAL(10,2) NOT NULL DEFAULT 1.00,
    subtotal_amount DECIMAL(10,2) NOT NULL,
    is_addon TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_order_item (tenant_id, order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_status_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    operator_user_id BIGINT,
    operator_name VARCHAR(80),
    remark VARCHAR(500),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_status_log (tenant_id, order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE order_change_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    order_id BIGINT NOT NULL,
    change_type VARCHAR(30) NOT NULL COMMENT 'RESCHEDULE, ADDON, CANCEL, REFUND, EXCEPTION',
    detail VARCHAR(500) NOT NULL,
    amount_delta DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    operator_user_id BIGINT,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_order_change (tenant_id, order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE payment_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    biz_type VARCHAR(30) NOT NULL COMMENT 'HOME_ORDER, COMMERCIAL_CONTRACT',
    biz_id BIGINT NOT NULL,
    record_type VARCHAR(20) NOT NULL COMMENT 'PAYMENT, REFUND, ADJUSTMENT',
    amount DECIMAL(10,2) NOT NULL COMMENT 'Positive for payment, negative for refund/reversal',
    payment_method VARCHAR(30) NOT NULL DEFAULT 'WECHAT_TRANSFER',
    reference_no VARCHAR(80),
    remark VARCHAR(255),
    operator_user_id BIGINT,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_pay_biz (tenant_id, biz_type, biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE salary_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    biz_type VARCHAR(30) NOT NULL COMMENT 'HOME_ORDER, COMMERCIAL_MONTHLY',
    biz_id BIGINT NOT NULL,
    work_hours DECIMAL(6,2) NOT NULL DEFAULT 0.00,
    base_wage DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    commission_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    total_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    settlement_status VARCHAR(20) NOT NULL DEFAULT 'SETTLED',
    remark VARCHAR(255),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_sal_biz (tenant_id, biz_type, biz_id),
    KEY idx_tenant_sal_emp (tenant_id, employee_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
