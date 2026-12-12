-- V2: Organization, Employees, Customers, Multi-Service Locations

CREATE TABLE department (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    dept_code VARCHAR(40) NOT NULL,
    dept_name VARCHAR(80) NOT NULL,
    parent_id BIGINT NOT NULL DEFAULT 0,
    manager_employee_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_dept_code (tenant_id, dept_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE team (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    team_code VARCHAR(40) NOT NULL,
    team_name VARCHAR(80) NOT NULL,
    dept_id BIGINT NOT NULL,
    leader_employee_id BIGINT NULL,
    service_area VARCHAR(120),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_team_code (tenant_id, team_code),
    KEY idx_tenant_team_dept (tenant_id, dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE employee (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    emp_no VARCHAR(40) NOT NULL,
    full_name VARCHAR(80) NOT NULL,
    phone VARCHAR(30) NOT NULL,
    job_title VARCHAR(60) NOT NULL DEFAULT '保洁员',
    dept_id BIGINT NULL,
    team_id BIGINT NULL,
    skills_csv VARCHAR(255) COMMENT 'Comma-separated skill tags',
    certifications VARCHAR(255),
    hourly_rate DECIMAL(10,2) NOT NULL DEFAULT 45.00,
    piece_commission_rate DECIMAL(5,2) NOT NULL DEFAULT 30.00 COMMENT 'Percentage 0-100',
    hire_date DATE,
    employment_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE, ON_LEAVE, RESIGNED',
    user_id BIGINT NULL COMMENT 'Optional linked sys_user id (employee != sys_user)',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_emp_no (tenant_id, emp_no),
    KEY idx_tenant_emp_org (tenant_id, dept_id, team_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE customer (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    customer_code VARCHAR(50) NOT NULL,
    customer_type VARCHAR(20) NOT NULL COMMENT 'HOME, ENTERPRISE',
    customer_name VARCHAR(120) NOT NULL,
    contact_name VARCHAR(80),
    phone VARCHAR(30) NOT NULL,
    level_tag VARCHAR(40) DEFAULT 'NORMAL' COMMENT 'NORMAL, VIP, KEY_ACCOUNT',
    source_channel VARCHAR(60),
    notes TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_customer_code (tenant_id, customer_code),
    KEY idx_tenant_customer_type (tenant_id, customer_type, customer_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE service_location (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    label VARCHAR(80) NOT NULL,
    address VARCHAR(255) NOT NULL,
    district VARCHAR(80),
    area_sqm DECIMAL(10,2),
    latitude DECIMAL(10,6),
    longitude DECIMAL(10,6),
    service_preferences VARCHAR(255),
    is_default TINYINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_loc_cust (tenant_id, customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
