-- ============================================================
-- CityClean Phase 4: Smart Dispatch & AI Business Analytics
-- ============================================================

CREATE TABLE ai_insight_report (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    report_period VARCHAR(20) NOT NULL COMMENT 'e.g. 2026-12',
    health_score INT NOT NULL DEFAULT 80,
    summary_text TEXT NOT NULL,
    insights_json JSON NOT NULL,
    generated_by VARCHAR(60) NOT NULL DEFAULT 'CITYCLEAN_DOMAIN_AI',
    operator_name VARCHAR(64) DEFAULT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_tenant_ai_report (tenant_id, report_period, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Phase 4 Menu Permission (gated by ANALYTICS_ADVANCED feature code)
INSERT INTO sys_permission (id, perm_code, perm_name, perm_type, parent_id, route_path, feature_code, sort_order) VALUES
(25, 'ai:analytics', 'AI 经营分析', 'MENU', 0, '/ai-analytics', 'ANALYTICS_ADVANCED', 15);

-- Grant Phase 4 AI Analytics menu to existing tenant management roles
INSERT IGNORE INTO sys_role_permission (tenant_id, role_id, permission_id)
SELECT r.tenant_id, r.id, 25
FROM sys_role r
WHERE r.role_code IN ('TENANT_ADMIN', 'OPS_MANAGER', 'FINANCE');
