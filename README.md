# CloudToDo

自建私有云待办与日历时间轴应用（微软 To Do 平替）。单仓库包含：

- **`backend/`**：Cloudflare Workers + Hono + D1（SQLite），托管 REST API 与 Web/PWA 静态页面
- **`web/`**：React 19 + TypeScript + Vite + Tailwind CSS v4 + PWA（Service Worker / Manifest）
- **`android/`**：Kotlin + Jetpack Compose + Room 离线缓存 + `AlarmManager` 精准提醒 + Glance 桌面小组件

## 1. 快速本地验证

```bash
# 后端类型检查与单元测试
npm run build:backend
npm run test:backend

# 构建 Web/PWA 到 web/dist
npm run build:web
```

## 2. 部署到 Cloudflare Workers + D1

```bash
cd backend

# 1) 创建 D1 数据库并把返回的 database_id 填入 backend/wrangler.toml
npx wrangler d1 create cloudtodo-db

# 2) 执行数据库迁移
npx wrangler d1 migrations apply cloudtodo-db --remote

# 3) 配置首次初始化管理员口令（加密 Secret）
npx wrangler secret put ADMIN_SETUP_CODE

# 4) 构建 Web/PWA 并单项目部署
cd ..
npm run deploy
```

首次访问部署地址时，输入 `ADMIN_SETUP_CODE` 即可创建唯一管理员账号，初始化完成后该入口自动关闭。

## 3. Android 端打开与编译

使用 Android Studio 打开 `CloudToDo/android/` 目录即可同步 Gradle 并编译 APK。默认服务器地址已在 `app/build.gradle.kts` 中预填为：

```text
https://cloudtodo.cloudtodo.workers.dev
```

在 App 内「设置」中可随时修改服务器地址，并可点击「测试提醒」验证系统级通知渠道。
