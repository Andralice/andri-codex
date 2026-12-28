# 玖玖 ↔ Andri 联动（实验分支）

此模块复用现有账号 HTTPS 服务与 Android 的 SSH/Codex 连接。它**不是公网 SSH 代理，也不提供通用 shell、文件下载、点按任意控件或手机系统控制**。

## 每台服务器独立授权

1. 玖玖在自己的受保护环境中生成 256-bit 随机 token，仅把其 SHA-256 显示为配对码：
   `python codex/dot_bridge_client.py --token-file PRIVATE_TOKEN_PATH pair-code`。
   服务器只保存哈希，勿把 token 文件、SSH 私钥或密码提交到仓库或发到聊天。
2. 所有者在 Android 连接目标服务器后，打开「设置 → 玖玖联动」，粘贴配对码并明确授权读取、发送、页面操作。每个服务器使用独立配对码，授权绑定登录 session 与 profile，7 天过期，可撤销。
3. 手机当前 profile 必须与授权一致，并处于前台、已连接。切换服务器会暂停之前的联动；选择新 profile 后可启用该 profile 的授权。此版不自动切换 SSH，也不保证手机后台/关机时可执行。
4. 使用已核验的 HTTPS 认证服务 origin，必要时提供可信 CA PEM；不关闭 TLS 证书校验。

## API

Dot token 使用 `Authorization: Bearer TOKEN`（与登录 token 不同）。发起请求前先生成并保存一个 32 位小写十六进制 ID：`python codex/dot_bridge_client.py --new-id`。

- `POST /v1/dot-bridge/commands`: `{"id":"<32 hex>","action":"list_threads","params":{}}`
- `GET /v1/dot-bridge/commands/{id}`: 查询请求状态。
- 操作：`list_threads` 当前服务器会话列表（第一屏，最多 50 条）；`read_thread` 参数 `threadId`，只返回近期有界用户/助手文字；`send_message` 参数 `threadId,text`，向当前服务器已就绪、非忙碌、无待处理队列的已有会话发送文字（既有权限设定不变）；`open_page` 参数 `page,threadId`，仅允许 chat/workspace（绑定会话）或 threads（无 threadId）。

示例（使用自己的安全 token 文件）：

    python codex/dot_bridge_client.py --base https://AUTH_ORIGIN --token-file PRIVATE_TOKEN_PATH submit list_threads --id REQUEST_ID
    python codex/dot_bridge_client.py --base https://AUTH_ORIGIN --token-file PRIVATE_TOKEN_PATH status REQUEST_ID

202/pending 仅表示接收请求，claimed 仅表示手机领取；succeeded 才有实际结果。send_message 的 succeeded 表示 Codex 接受回合（不是任务完成）；页面 succeeded 表示 Andri 已核对自身页面与会话。unknown/expired/rejected 应重新核对，不自动重发付费操作。服务器一次只下发一条，已领取但断线的请求不会二次领取；授权撤销后不再下发，已提交的 Codex 回合不会被远程强制停止。相同 ID 与请求内容重试返回原状态，不同内容被拒绝。

设备接口仍使用原账号的短期 access token：创建/查看/撤销授权、claim/complete 均按登录 session、账号和 profile 校验。朋友账号不能启用此功能。请求保留在认证数据库内（每个授权最多 1000 条，12 条待处理），不可将数据库公开；替换或撤销授权时清理相关内容。正式部署前须补充长期数据清理策略与限速监控。

## 验证与发布边界

    python -B -m unittest discover -s codex/checks -p test_dot_bridge.py -v
    ./gradlew :app:testDebugUnitTest --tests '*DotBridgePresentationCheck' :app:assembleDebug

本分支不部署认证服务、不开放新端口、不更新正式 APK。需在真实双服务器环境验证配对、切换 profile、发送回合、页面确认、取消授权和登录会话变化后，才可用于正式任务。不应在真实账号环境中重试不明结果的任务。下一阶段如需手机离线时并行访问多个服务器，应在各服务器上安装单独、最小权限的 Andri worker，由相同授权服务路由，而不是复用手机 SSH 私钥或放开通用端口。
