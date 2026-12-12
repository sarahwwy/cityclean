# CityClean — 家政与商业保洁多租户 SaaS 平台

面向 20～100 人规模家庭保洁与商业保洁企业的一站式数字化运营管理 SaaS 平台。

## 仓库结构

```text
cityclean/
├── backend/          # Java 21 + Spring Boot 3 + MyBatis-Plus 模块化单体后端
├── web-admin/        # Vue 3 + TypeScript + Element Plus（企业管理后台 + SaaS 平台管理端）
├── employee-mp/      # uni-app (Vue 3 + TypeScript) 员工移动端（支持微信小程序 & H5）
├── deploy/           # Docker Compose（MySQL 8 / Redis 7 / MinIO）与 Nginx 配置
└── docs/             # 架构与接口说明文档
```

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
