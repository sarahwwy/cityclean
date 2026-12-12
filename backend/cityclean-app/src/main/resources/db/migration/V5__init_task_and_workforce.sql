-- V5: Unified Task Center, Multi-Cleaner Assignments, Checklists, Schedules & GPS Attendance

CREATE TABLE service_task (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    task_no VARCHAR(50) NOT NULL,
    source_type VARCHAR(30) NOT NULL COMMENT 'HOME_ORDER, COMMERCIAL_PLAN, QUALITY_RECTIFICATION, EQUIPMENT_MAINTENANCE',
    source_id BIGINT NOT NULL,
    title VARCHAR(160) NOT NULL,
    customer_id BIGINT NULL,
    project_id BIGINT NULL,
    site_id BIGINT NULL,
    address VARCHAR(255) NOT NULL,
    latitude DECIMAL(10,6),
    longitude DECIMAL(10,6),
    geofence_radius_meters INT NOT NULL DEFAULT 200,
    scheduled_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    plan_slot_key VARCHAR(120) NULL COMMENT 'Idempotency key for recurring plan generation',
    task_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_ASSIGN',
    dept_id BIGINT NULL,
    team_id BIGINT NULL,
    supervisor_employee_id BIGINT NULL,
    completion_notes VARCHAR(500),
    version INT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_task_no (tenant_id, task_no),
    UNIQUE KEY uk_tenant_plan_slot (tenant_id, plan_slot_key),
    KEY idx_tenant_task_date_status (tenant_id, scheduled_date, task_status),
    KEY idx_tenant_task_source (tenant_id, source_type, source_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE task_assignment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    assigned_area VARCHAR(100) DEFAULT '全区域',
    is_leader TINYINT NOT NULL DEFAULT 0,
    accept_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, ACCEPTED, REJECTED',
    reject_reason VARCHAR(255),
    responded_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_tenant_task_emp (tenant_id, task_id, employee_id),
    KEY idx_tenant_assign_emp (tenant_id, employee_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE task_checklist_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    area_name VARCHAR(80) NOT NULL DEFAULT '通用区域',
    item_title VARCHAR(180) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    completed TINYINT NOT NULL DEFAULT 0,
    completed_by_employee_id BIGINT NULL,
    completed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_chk_task (tenant_id, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE task_media (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    employee_id BIGINT NULL,
    media_stage VARCHAR(20) NOT NULL DEFAULT 'AFTER' COMMENT 'BEFORE, AFTER, ISSUE, INSPECTION',
    file_id BIGINT NULL,
    file_url VARCHAR(500) NOT NULL,
    caption VARCHAR(255),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_media_task (tenant_id, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE task_event_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    task_id BIGINT NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    detail VARCHAR(500),
    operator_user_id BIGINT,
    operator_name VARCHAR(80),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_task_log (tenant_id, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE work_schedule (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    schedule_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    schedule_type VARCHAR(30) NOT NULL COMMENT 'HOME_TASK, COMMERCIAL_SHIFT, LEAVE',
    ref_id BIGINT NULL,
    title VARCHAR(160),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE, CANCELLED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_sched_emp_date (tenant_id, employee_id, schedule_date, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE leave_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    leave_type VARCHAR(30) NOT NULL DEFAULT 'PERSONAL',
    leave_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    reason VARCHAR(255),
    approval_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING, APPROVED, REJECTED',
    approver_user_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_leave_emp (tenant_id, employee_id, leave_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE attendance_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    employee_id BIGINT NOT NULL,
    task_id BIGINT NULL,
    project_id BIGINT NULL,
    home_order_id BIGINT NULL,
    schedule_id BIGINT NULL,
    attendance_date DATE NOT NULL,
    check_in_time DATETIME NULL,
    check_in_lat DECIMAL(10,6) NULL,
    check_in_lng DECIMAL(10,6) NULL,
    check_in_distance_m DECIMAL(10,2) NULL,
    check_out_time DATETIME NULL,
    check_out_lat DECIMAL(10,6) NULL,
    check_out_lng DECIMAL(10,6) NULL,
    work_minutes INT NOT NULL DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL, ABNORMAL_PENDING, APPROVED, REJECTED',
    exception_reason VARCHAR(255),
    exception_photo_url VARCHAR(500),
    approver_user_id BIGINT NULL,
    approval_comment VARCHAR(255),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_att_emp_date (tenant_id, employee_id, attendance_date),
    KEY idx_tenant_att_task (tenant_id, task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
