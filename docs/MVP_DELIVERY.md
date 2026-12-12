# CityClean Phase 1 MVP 工程交付说明

## 已交付内容概览

1. **Docker 基础设施 (`deploy/docker-compose.yml`)**
   - MySQL 8.0 (`cityclean-mysql`, 端口 `3306`)
   - Redis 7 (`cityclean-redis`, 端口 `6379`)
   - MinIO S3 对象存储 (`cityclean-minio`, 端口 `9000` / `9001`，默认桶 `cityclean`)
   - Nginx 生产反代配置 (`deploy/nginx/default.conf`) 与前后端多阶段 `Dockerfile`

2. **Java 21 + Spring Boot 3 模块化单体后端 (`backend/`)**
   - `cityclean-common`：统一响应、错误码、10 态家庭订单状态机、任务事件、Haversine GPS 距离算法
   - `cityclean-tenant`：Fail-Closed `TenantLineInnerInterceptor`、`TenantContextHolder`、`TenantRedisHelper`（带租户前缀与分布式派单锁）
   - `cityclean-security`：JWT 认证过滤器（严格隔离 `/api/v1/platform/**` 与 `/api/v1/tenant/**`）、RBAC、四级数据范围（`ALL`/`DEPT`/`TEAM`/`SELF`）、`@RequireFeature` 实时套餐功能门禁
   - `cityclean-infra`：MinIO 租户目录隔离文件上传/读取（带本地兜底）、`operation_log` 审计服务
   - `module-platform`：租户管理、三档套餐（`BASIC`/`PRO`/`ENTERPRISE`）、订阅变更与停启用
   - `module-system`：平台登录、企业登录、新企业自助注册（自动初始化 6 大内置角色）、移动端登录与微信绑定登录接口、动态菜单（`套餐功能 ∩ 角色权限`）、员工一键开通登录账号
   - `module-org` & `module-crm`：部门/班组/员工档案（与账号解耦，数据范围隔离）、个人/企业客户与一客多址（含经纬度）
   - `module-task`：统一任务中心（多人分工 + 组长标识 + Redis 锁排班冲突检测 + GPS 200 米围栏打卡与超距异常审批 + 检查清单 + 现场照片 + 主管验收 + 移动端 API）
   - `module-home`：自定义服务项目计价、家庭保洁 10 态生命周期、改期/加项/取消退款变更记录、不可变收款/退款流水账本、任务事件联动同步、自动算薪预览与结单
   - `module-commercial`：商业合同 → 项目 → 站点 → 周期计划（`planSlotKey` 幂等生成）→ 主管现场巡检（不合格自动生成整改单与统一整改任务）→ 复检关闭 → 项目月度经营毛利分析
   - `module-analytics` & `cityclean-job`：经营工作台 KPI、每日多租户安全周期任务生成 Job
   - Flyway `V1`～`V6` 建表与元数据脚本 + `DemoDataSeeder`（预置平台管理员 + 蓝天家政基础版 + 宏达物业企业版）

3. **Vue 3 + TypeScript + Element Plus 管理后台 (`web-admin/`)**
   - 统一登录与新企业自助注册（含快捷演示账号一键填入）
   - SaaS 平台运营管理端 (`/platform/tenants`)
   - 企业管理后台：工作台、组织员工（一键开账号）、CRM 多地址客户、家庭保洁 10 态订单、商业保洁项目与质量巡检、统一任务中心、排班与 GPS 考勤、不可变财务与薪资、RBAC 角色与审计日志

4. **uni-app (Vue 3 + TypeScript) 员工移动端 (`employee-mp/`)**
   - 同时支持 **H5 实时预览 (`dev:h5` / `build:h5`)** 与 **微信小程序编译 (`build:mp-weixin` -> `dist/build/mp-weixin`)**
   - 完整实现：员工登录与微信绑定入口、今日任务与工时工作台、多人分工详情、隐私合规单次 GPS 围栏打卡（含超距异常说明提交）、清单实时勾选、现场照片上传、完工签退与个人考勤记录
