-- V4: Commercial Cleaning (Contracts, Projects, Sites, Recurring Plans, Inspections, Rectifications)

CREATE TABLE service_contract (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    contract_no VARCHAR(50) NOT NULL,
    customer_id BIGINT NOT NULL,
    contract_name VARCHAR(150) NOT NULL,
    total_amount DECIMAL(12,2) NOT NULL,
    monthly_amount DECIMAL(12,2) NOT NULL,
    billing_cycle VARCHAR(20) NOT NULL DEFAULT 'MONTHLY',
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    service_standard TEXT,
    headcount INT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'DRAFT, ACTIVE, EXPIRED, TERMINATED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_contract_no (tenant_id, contract_no),
    KEY idx_tenant_contract_cust (tenant_id, customer_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE cleaning_project (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    contract_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    project_code VARCHAR(50) NOT NULL,
    project_name VARCHAR(150) NOT NULL,
    dept_id BIGINT NULL,
    team_id BIGINT NULL,
    manager_employee_id BIGINT NULL,
    supervisor_employee_id BIGINT NULL,
    monthly_budget DECIMAL(12,2) NOT NULL DEFAULT 0.00,
    headcount INT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_project_code (tenant_id, project_code),
    KEY idx_tenant_proj_contract (tenant_id, contract_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE project_site (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    site_name VARCHAR(120) NOT NULL,
    address VARCHAR(255) NOT NULL,
    latitude DECIMAL(10,6),
    longitude DECIMAL(10,6),
    geofence_radius_meters INT NOT NULL DEFAULT 200,
    area_summary VARCHAR(255),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_site_proj (tenant_id, project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE service_plan (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    site_id BIGINT NOT NULL,
    plan_name VARCHAR(120) NOT NULL,
    area_name VARCHAR(100) NOT NULL,
    service_content VARCHAR(255) NOT NULL,
    frequency VARCHAR(20) NOT NULL DEFAULT 'DAILY' COMMENT 'DAILY, WEEKLY, MONTHLY',
    week_days_csv VARCHAR(40) COMMENT 'e.g. 1,2,3,4,5',
    month_day INT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    checklist_json JSON,
    default_team_id BIGINT NULL,
    default_employee_ids_csv VARCHAR(120) NULL,
    enabled TINYINT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_plan_proj (tenant_id, project_id, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE inspection_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    site_id BIGINT NOT NULL,
    task_id BIGINT NULL,
    inspector_employee_id BIGINT NULL,
    inspector_name VARCHAR(80),
    score INT NOT NULL,
    passed TINYINT NOT NULL DEFAULT 1,
    issues_found TEXT,
    photo_urls_json JSON,
    inspected_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_insp_proj (tenant_id, project_id, inspected_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE rectification (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    inspection_id BIGINT NOT NULL,
    project_id BIGINT NOT NULL,
    site_id BIGINT NOT NULL,
    assignee_employee_id BIGINT NULL,
    issue_description TEXT NOT NULL,
    due_at DATETIME NOT NULL,
    rectification_task_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN, SUBMITTED, VERIFIED, CLOSED',
    recheck_comment VARCHAR(500),
    rechecked_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_rect_proj (tenant_id, project_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
