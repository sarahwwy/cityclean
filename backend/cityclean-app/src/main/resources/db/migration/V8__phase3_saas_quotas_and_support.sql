-- V8: Phase 3 - SaaS Commercialization (Quota Add-ons & Support Tickets)

ALTER TABLE tenant_subscription
    ADD COLUMN extra_employees INT NOT NULL DEFAULT 0 COMMENT 'Purchased extra employee seats on top of package limit',
    ADD COLUMN extra_storage_mb INT NOT NULL DEFAULT 0 COMMENT 'Purchased extra storage quota in MB';

CREATE TABLE support_ticket (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    ticket_no VARCHAR(50) NOT NULL,
    category VARCHAR(30) NOT NULL DEFAULT 'SUPPORT' COMMENT 'UPGRADE, QUOTA, BUG, SUPPORT',
    subject VARCHAR(160) NOT NULL,
    content TEXT NOT NULL,
    submitter_user_id BIGINT NOT NULL,
    submitter_name VARCHAR(80),
    status VARCHAR(20) NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN, IN_PROGRESS, RESOLVED, CLOSED',
    platform_reply TEXT NULL,
    replied_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_ticket_no (ticket_no),
    KEY idx_ticket_tenant_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
