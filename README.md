# 订阅门户

用户通过邮箱验证码注册，登录后领取自己名下的订阅。管理员按邮箱发放、绑定、续期、停用与恢复订阅。已有领取链接可按用户归属绑定。

MySQL 保存用户、会话和订阅绑定。Pages 的 D1 保存订阅有效期和节点凭据。Clash、Base64 订阅下载和现有节点的连接仍由 Pages 提供。

## 本地启动

1. 使用 `.env.example` 创建本地 `.env`，填写独立的数据库密码、至少 32 字节的认证密钥、管理员邮箱和 SMTP 授权码。邮箱通过注册验证后获得管理员权限。
2. 在项目目录启动 MySQL。容器默认绑定本机端口 33317，数据保存在 Compose 命名卷中。

```sh
docker compose up -d --wait
```

3. 将同一份配置导入后端进程环境，使用 JDK 17 和 Maven 启动。Flyway 启动时自动创建数据库表。

```sh
set -a
. ./.env
set +a
cd backend
mvn spring-boot:run
```

4. 使用 Node.js 22.12 或更高版本启动 H5。开发代理把同源的 `/api` 转发至后端。后端端口变更时设置 `VITE_API_TARGET`。

```sh
cd frontend
npm ci
npm run dev -- --port 5185
```

## Pages 接入和部署

Pages 项目须已应用 `0002_portal_management.sql` 并部署新的服务端管理接口。Pages 的 `PORTAL_SERVICE_TOKEN` 和 Java 的 `PORTAL_PAGES_TOKEN` 使用同一随机值。为共享同一个 D1 的不同门户数据库配置不同的 `PORTAL_OWNER_NAMESPACE`，防止独立数据库生成的相同用户编号共用订阅。

生产环境使用 `mvn package` 生成 Java 应用，`npm run build` 生成 `frontend/dist/build/h5`。在同一个 HTTPS 域名下提供前端文件和 `/api` 反向代理。设置真实 `PORTAL_ORIGIN`，启用 `PORTAL_COOKIE_SECURE=true`。SMTP 和数据库密码通过运行环境注入。
