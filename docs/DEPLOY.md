# 部署教程（Cloudflare）

网页端 + 后端是同一个 Cloudflare Worker（静态资源由 Worker 托管），数据库为 D1（`cloudtodo-db`）。

## 一、手动部署（本机）

```bash
npm ci --prefix web && npm ci --prefix backend   # 首次
export CLOUDFLARE_API_TOKEN=...                  # 见下方“获取密钥”
export CLOUDFLARE_ACCOUNT_ID=...
npm run build:web                                # tsc && vite build -> web/dist
npm --prefix backend run deploy                  # wrangler deploy
```

部署后访问 https://cloudtodo.cloudtodo.workers.dev 验证。

> `web/public/download/*.apk` 会随静态资源一起上传，请保持最新 APK 文件存在（已被 git 跟踪），否则下载链接失效。

## 二、获取密钥

- `CLOUDFLARE_ACCOUNT_ID`：Cloudflare 控制台 → Workers & Pages，右侧栏 “Account ID”。
- `CLOUDFLARE_API_TOKEN`：控制台 → My Profile → API Tokens → Create Token，使用 “Edit Cloudflare Workers” 模板，并额外添加 `Account → D1 → Edit` 权限。

## 三、GitHub Actions 自动部署

工作流：`.github/workflows/deploy-cloudflare.yml`，推送到 `main` 且改动了 `web/`、`backend/`、`package.json` 时自动执行，也可在 Actions 页手动运行。

配置一次即可：仓库 Settings → Secrets and variables → Actions → New repository secret，添加：

| 名称 | 值 |
| --- | --- |
| `CLOUDFLARE_API_TOKEN` | 上面创建的 Token |
| `CLOUDFLARE_ACCOUNT_ID` | 账号 ID |

之后每次 `git push origin main` 即自动编译并部署。

## 四、安卓 APK

由 `.github/workflows/build-android.yml` 编译。下载产物后放入 `web/public/download/CloudToDo-vX.Y.Z.apk`（删除旧版本），提交并推送（或手动部署）即可发布。

## 五、注意

- 数据库结构变更不会自动迁移，需要手动执行 `wrangler d1 migrations apply` 或相应 SQL。
- 不要把令牌写入仓库或日志。
