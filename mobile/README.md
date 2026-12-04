# Lab Master 移动端

基于 uni-app + Vue 3 的微信小程序本地版本，复用现有 Spring Boot 后端、MySQL80 和账号体系。

完整启动、配置、功能范围与验证结果见 [移动端说明](../文档/移动端说明-2026-11-24.md)。
预约与报修功能的最新验收范围见 [移动端预约报修验收](../文档/移动端预约报修验收-2026-11-25.md)。

在 CMD 中进入本目录：

```cmd
npm ci
npm run build:mp-weixin
```

在微信开发者工具导入 `dist\build\mp-weixin`。已配置 AppID `wx16f427295ecad90a`，使用该小程序管理员或已授权开发者微信登录工具。微信登录和订阅消息功能尚未接入。

浏览器预览：

```cmd
npm run dev:h5
```

打开 `http://127.0.0.1:5174`，后端需先启动在 8080。H5 预览不等于微信真机验证。

## 目录

- `src/pages`：16 个页面，首页、设备、预约、我的四个主入口；同批预约合并展示，可一键签到或统一改签。管理员可处理预约审批、报修接单与完工；预约日历显示设备占用。
- `src/services/api.js`：统一请求、令牌和错误处理。
- `src/services/reader.mjs`：阅读计时与会话竞争处理。
- `src/services/reminders.js`：前台预约临近提醒。
- `src/composables/usePage.js`：分页、刷新与过时响应隔离。
- `tests/reader.test.mjs`：阅读状态和计时测试。
- `package-lock.json`：锁定依赖，正常安装使用 `npm ci`。

修改源文件后须重新构建；不要直接编辑 `dist`。
