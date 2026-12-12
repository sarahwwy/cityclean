-- V6: Global SaaS Packages and Permission Catalog

INSERT INTO tenant_package (id, package_code, package_name, monthly_price, max_employees, max_storage_mb, features_json, description, status)
VALUES
(1, 'BASIC', '基础版（家庭保洁）', 199.00, 20, 2048,
 '["CRM","HOME_CLEANING","WORKFORCE","FINANCE"]',
 '适合 1~20 人小型家庭保洁公司：客户管理、家庭订单、员工排班考勤与基础收款算薪', 'ACTIVE'),
(2, 'PRO', '专业版（家庭+商业）', 399.00, 50, 10240,
 '["CRM","HOME_CLEANING","COMMERCIAL_CLEANING","WORKFORCE","QUALITY","FINANCE"]',
 '适合 20~50 人综合保洁公司：全开家庭保洁与商业合同/项目/巡检/质量整改', 'ACTIVE'),
(3, 'ENTERPRISE', '企业版（旗舰多业务）', 799.00, 100, 51200,
 '["CRM","HOME_CLEANING","COMMERCIAL_CLEANING","WORKFORCE","QUALITY","FINANCE","ANALYTICS_ADVANCED"]',
 '适合 50~100 人中大型保洁企业：全功能模块 + 多部门数据隔离 + 高级经营分析', 'ACTIVE');

-- Global Permission Catalog (MENU & BUTTON/API)
INSERT INTO sys_permission (id, perm_code, perm_name, perm_type, parent_id, route_path, feature_code, sort_order) VALUES
(1,  'dashboard:view',      '工作台概览',     'MENU',   0, '/dashboard',       NULL,                  10),
(2,  'org:view',            '组织与员工',     'MENU',   0, '/org',             NULL,                  20),
(3,  'org:manage',          '组织与员工维护', 'BUTTON', 2, NULL,               NULL,                  21),
(4,  'crm:view',            '客户管理',       'MENU',   0, '/customers',       'CRM',                 30),
(5,  'crm:manage',          '客户增删改',     'BUTTON', 4, NULL,               'CRM',                 31),
(6,  'home:view',           '家庭保洁订单',   'MENU',   0, '/home-orders',     'HOME_CLEANING',       40),
(7,  'home:manage',         '家庭订单操作',   'BUTTON', 6, NULL,               'HOME_CLEANING',       41),
(8,  'home:service:manage', '家庭服务项目配置','BUTTON', 6, NULL,               'HOME_CLEANING',       42),
(9,  'commercial:view',     '商业保洁项目',   'MENU',   0, '/commercial',      'COMMERCIAL_CLEANING', 50),
(10, 'commercial:manage',   '合同项目计划维护','BUTTON', 9, NULL,               'COMMERCIAL_CLEANING', 51),
(11, 'quality:inspect',     '质量巡检与整改', 'BUTTON', 9, NULL,               'QUALITY',             52),
(12, 'task:view',           '任务与调度中心', 'MENU',   0, '/tasks',           'WORKFORCE',           60),
(13, 'task:dispatch',       '派单与调度',     'BUTTON', 12, NULL,              'WORKFORCE',           61),
(14, 'task:accept',         '任务验收',       'BUTTON', 12, NULL,              'WORKFORCE',           62),
(15, 'workforce:view',      '排班与GPS考勤',  'MENU',   0, '/workforce',       'WORKFORCE',           70),
(16, 'workforce:approve',   '考勤与请假审批', 'BUTTON', 15, NULL,              'WORKFORCE',           71),
(17, 'finance:view',        '财务与结算',     'MENU',   0, '/finance',         'FINANCE',             80),
(18, 'finance:manage',      '收款退款与算薪', 'BUTTON', 17, NULL,              'FINANCE',             81),
(19, 'system:view',         '角色与权限设置', 'MENU',   0, '/system',          NULL,                  90),
(20, 'system:manage',       '用户角色维护',   'BUTTON', 19, NULL,              NULL,                  91);
