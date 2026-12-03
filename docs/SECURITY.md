# 安全基线（草案）

本项目偏游戏服务器 SDK/运行时，默认建议把安全策略作为“可配置且可强制”的基线能力。

## 1) 传输加密：优先 TLS（wss://）

最佳实践：

- 生产环境优先使用 `wss://`（TLS）作为**默认**加密方案（证书校验、生态成熟、运维通用）。
- 应用层加密（`flags.ENCRYPT`）作为**可选**能力，仅在确有需求时启用（例如某些渠道环境限制、或需要端到端额外保障）。

建议策略（可配置）：

- `prod`：`requireTls=true`（拒绝明文 `ws://`）
- `dev/local`：可放开 `ws://` 便于抓包与调试，但务必限制 IP/环境

## 2) 鉴权与会话

- 鉴权 token 只在 `Login/Resume` 中携带，不建议每条业务消息都携带。
- 同连接允许切号时，必须启用 `sessionEpoch` 护栏（防异步回调串号）。
- 建议默认：同一 `playerId` 只允许一个活跃连接（新登录踢旧连接），避免多点登录带来的状态冲突。

踢人策略（最佳实践默认）：

- 默认：同 `playerId` 新登录 **踢旧连接**
- 可配置：拒绝新登录（少见，仅在特殊安全策略或“同账号多端”玩法中使用）

## 3) 防重放与幂等

Req/Resp 重试的最佳实践：

- 客户端重试必须复用同一个 `seq`
- 服务端对每条连接启用 `seq -> response` 去重缓存（LRU/TTL；缓存随连接建立，重连后重建）

对“高价值/有副作用”的业务请求（扣资源/发奖/交易）：

- 仍建议业务层引入幂等键（例如订单号/事务号），防止跨会话/跨服重复。

## 4) 限流与 DoS 防护

协议层硬限制（可配置；✅=当前版本已实现）：

- ✅ 最大 frame bytes（`max-frame-bytes`，默认 1MiB）
- ✅ 单帧最大 TLV 个数（`max-tlv-count`，默认 128，服务端与 TS/Unity 客户端一致）
- ✅ 单个 TLV value 的最大长度（`max-tlv-value-bytes`，默认 1MiB）
- ✅ 启用 gzip 时的解压输出上限（`gzip-max-decompressed-bytes`，默认 32MiB，超限拒绝请求）
- ✅ 每连接最大 in-flight 请求数（配合 `ClientHelloResp.maxInFlightReq`；`REQ(seq=0)` 的 fire-and-forget 请求单独计数、共享同一每连接上限）
- ❌ 每连接每秒最大请求数：**尚未内置限流器**。需要时请在外层网关/LB 做限流，或等待框架内置（frame/TLV/解压/in-flight 上限已能约束单请求与单连接的资源放大）

背压策略（最佳实践，默认）：

- 当触发背压（例如：连接的 in-flight 超限、或目标分片队列已满）时：
  - **拒绝当前请求并返回错误响应**（`flags.ERROR` + `Error(code=BACKPRESSURE|SERVER_BUSY, retryable=true)`）
  - 不建议默认断开连接（避免放大故障与用户体验抖动）

建议客户端行为：

- 对 `retryable=true` 的背压错误做指数退避重试
- 达到最大重试次数后提示“服务器繁忙”

in-flight 定义（用于背压）：

- `REQ(seq>0)`：统计“尚未完成响应（RESP）”的请求数，**包含已 `defer` 的请求**（即：handler 已返回但响应仍未完成）；当服务端写出 `RESP`（成功或错误）后，从 in-flight 中移除
- `REQ(seq=0)`（fire-and-forget，无响应、不去重）：单独计数，进入分片执行器前同样受每连接上限约束，handler 执行完毕即归还

## 5) 敏感信息处理

- token/credential 不应被写入 access log（或必须脱敏）
- 若启用压缩：注意压缩侧信道风险（敏感字段可选择不压缩，或仅在 TLS 下压缩）
