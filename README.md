# CityClean — 家政与商业保洁多租户 SaaS 平台

面向 20～100 人规模家庭保洁与商业保洁企业的一站式数字化运营管理 SaaS 平台。

## 仓库结构

```text
cityclean/
├── backend/          # Java 21 + Spring Boot 3 + MyBatis-Plus 模块化单体后端
├── web-admin/        # Vue 3 + TypeScript + Element Plus（企业管理后台 + SaaS 平台管理端）
├── employee-mp/      # uni-app (Vue 3 + TypeScript) 员工移动端（支持微信小程序 & H5）
├── deploy/           # Docker Compose（基础中间件 + 可选监控栈）、Prometheus 告警规则与运维脚本
│   ├── monitoring/   # prometheus.yml / alert_rules.yml / grafana-dashboard.json
│   └── scripts/      # backup.sh / restore.sh / healthcheck.sh
└── docs/             # 架构与接口说明文档
```

## 已落地功能（阶段一 MVP + 阶段二运营完善 + 阶段三 SaaS 商业化 + 阶段四智能派单与 AI 经营分析）

- **多租户与四层权限**：Fail-Closed `tenant_id` SQL 隔离、SaaS 平台管理端、三档套餐门禁、RBAC + `ALL/DEPT/TEAM/SELF` 数据范围、员工与账号解耦
- **家庭保洁 10 态闭环**：自定义服务项目定价、预约/报价/不可变收款/多人分工派单/排班冲突检测/GPS 200m 围栏打卡/验收/自动算薪
- **商业保洁与月度自动账单**：合同 → 项目 → 站点 → 周期计划幂等生单 → 主管巡检整改 → 月度自动核算账单（真实人工 + 耗材出库 + 项目支出 = 真实毛利）与对公回款
- **客户投诉工单**：投诉登记、责任人追溯、一键派发返工整改任务、赔付记录与满意度闭环
- **库存耗材与设备领还**：耗材安全库存预警、出入库成本归集至商业项目、设备领用/归还/报修自动生维保任务
- **RabbitMQ 异步消息中心**：携带 `X-Tenant-Id` 租户透传，支持管理端与员工端站内消息通知与微信订阅消息投递桩
- **SaaS 商业化配额硬拦截**：按「套餐默认额度 + 平台增购配额」对员工建档与 MinIO 文件上传执行强拦截（返回 HTTP 403 / `4033 QUOTA_EXCEEDED`），同步记录 Micrometer 计数与管理员告警；配套租户配额自助看板与平台支持工单闭环
- **可观测性与生产运维脚本**：暴露 `/actuator/prometheus` 业务与 JVM 指标（`cityclean_tenants_active`、`cityclean_quota_rejections_total`），内置 Prometheus 告警规则与 Grafana 仪表盘模板，并提供 MySQL/Redis/MinIO 一键备份、SHA-256 校验安全恢复及健康巡检脚本
- **智能派单推荐引擎**：综合「时段与请假硬冲突校验 + 技能匹配（30%）+ GPS 距离（25%）+ 当日负载均衡（20%）+ 历史口碑与熟客优先（25%）」实时打分排序，支持家庭订单与统一任务池「一键采纳最优派单组合」
- **AI 经营分析中心（`ANALYTICS_ADVANCED` 企业版门禁）**：四维经营健康指数、商业项目毛利与风险诊断、员工人效与口碑榜、客户/合同流失预警、未来 30 天营收预测区间、AI 报告归档与自然语言经营问答（内置领域智能引擎，配置环境变量 `CITYCLEAN_AI_API_KEY` 后可自动切换外部 OpenAI 兼容大模型增强）

## 快速启动（本地开发）

### 1. 启动基础中间件（可选追加 `--profile monitoring` 启动 Prometheus 9090 与 Grafana 3000）
```bash
docker compose -f deploy/docker-compose.yml up -d
# 如需监控面板：
docker compose -f deploy/docker-compose.yml --profile monitoring up -d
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

## 运维备份与巡检脚本

```bash
# 1. 全栈健康检查（Docker 中间件 + Spring Boot Actuator + Prometheus 指标）
./deploy/scripts/healthcheck.sh

# 2. 一键生产备份（MySQL 一致性热备 + Redis RDB + MinIO 归档 + SHA-256 校验清单 + 14 天过期清理）
./deploy/scripts/backup.sh

# 3. 安全恢复演练（默认 --dry-run 校验哈希与 SQL 归档，加 --confirm 执行实库恢复）
./deploy/scripts/restore.sh deploy/backups/<TIMESTAMP> --dry-run
```

## 预置演示账号

| 入口 | 企业编码 | 账号 | 密码 | 说明 |
| --- | --- | --- | --- | --- |
| **SaaS 平台管理端** | *(平台入口)* | `platform_admin` | `Admin@123` | 管理全部租户、配额扩容、监控告警与客户工单 |
| **租户 A（蓝天家政）** | `blue-sky` | `admin` | `Admin@123` | 基础版套餐，仅开启家庭保洁模块（20 人 / 2 GB） |
| **租户 B（宏达物业保洁）** | `hongda-clean` | `admin` | `Admin@123` | 企业版套餐，家庭 + 商业双业务全开（100 人 / 50 GB） |
| **租户 B 主管** | `hongda-clean` | `supervisor1` | `Admin@123` | 班组主管（数据权限：本班组） |
| **租户 B 保洁员（员工端）** | `hongda-clean` | `13800138001` | `Admin@123` | 李阿姨（保洁员，用于员工移动端打卡执行） |
| **租户 B 保洁员（员工端）** | `hongda-clean` | `13800138002` | `Admin@123` | 王师傅（保洁员，用于多人协作派单演示） |
