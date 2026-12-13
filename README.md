# CityClean — 家政与商业保洁多租户 SaaS 平台

面向 20～100 人规模家庭保洁与商业保洁企业的一站式数字化运营管理 SaaS 平台。

## 仓库结构

```text
cityclean/
├── backend/          # Java 21 + Spring Boot 3 + MyBatis-Plus 模块化单体后端
├── web-admin/        # Vue 3 + TypeScript + Element Plus（企业管理后台 + SaaS 平台管理端）
├── employee-mp/      # uni-app (Vue 3 + TypeScript) 员工移动端（支持微信小程序 & H5）
├── deploy/           # Docker Compose（MySQL 8 / Redis 7 / MinIO / RabbitMQ）与 Nginx 配置
└── docs/             # 架构与接口说明文档
```

## 已落地功能（阶段一 MVP + 阶段二运营完善）

- **多租户与四层权限**：Fail-Closed `tenant_id` SQL 隔离、SaaS 平台管理端、三档套餐门禁、RBAC + `ALL/DEPT/TEAM/SELF` 数据范围、员工与账号解耦
- **家庭保洁 10 态闭环**：自定义服务项目定价、预约/报价/不可变收款/多人分工派单/排班冲突检测/GPS 200m 围栏打卡/验收/自动算薪
- **商业保洁与月度自动账单**：合同 → 项目 → 站点 → 周期计划幂等生单 → 主管巡检整改 → 月度自动核算账单（真实人工 + 耗材出库 + 项目支出 = 真实毛利）与对公回款
- **客户投诉工单**：投诉登记、责任人追溯、一键派发返工整改任务、赔付记录与满意度闭环
- **库存耗材与设备领还**：耗材安全库存预警、出入库成本归集至商业项目、设备领用/归还/报修自动生维保任务
- **RabbitMQ 异步消息中心**：携带 `X-Tenant-Id` 租户透传，支持管理端与员工端站内消息通知与微信订阅消息投递桩

## 快速启动（本地开发）

### 1. 启动基础中间件
```bash
docker compose -f deploy/docker-compose.yml up -d
```

### 2. 启动后端（端口 8080，自动执行 Flyway 迁移与演示种子数据）
```bash
mvn -f backend/pom.xml -pl cityclean-app -am spring-boot:run
```

### 3. 启动 Web 管理后台（端口 5173）
```bash
pnpm --dir web-admin install
pnpm --dir web-admin dev
```

### 4. 启动员工移动端（H5 预览端口 5174 / 微信小程序编译）
```bash
pnpm --dir employee-mp install
pnpm --dir employee-mp dev:h5
# 微信小程序编译：pnpm --dir employee-mp build:mp-weixin
```

## 预置演示账号

| 入口 | 企业编码 | 账号 | 密码 | 说明 |
| --- | --- | --- | --- | --- |
| **SaaS 平台管理端** | *(平台入口)* | `platform_admin` | `Admin@123` | 管理全部租户、套餐与订阅 |
| **租户 A（蓝天家政）** | `blue-sky` | `admin` | `Admin@123` | 基础版套餐，仅开启家庭保洁模块 |
| **租户 B（宏达物业保洁）** | `hongda-clean` | `admin` | `Admin@123` | 企业版套餐，家庭 + 商业双业务全开 |
| **租户 B 主管** | `hongda-clean` | `supervisor1` | `Admin@123` | 班组主管（数据权限：本班组） |
| **租户 B 保洁员（员工端）** | `hongda-clean` | `13800138001` | `Admin@123` | 李阿姨（保洁员，用于员工移动端打卡执行） |
| **租户 B 保洁员（员工端）** | `hongda-clean` | `13800138002` | `Admin@123` | 王师傅（保洁员，用于多人协作派单演示） |
