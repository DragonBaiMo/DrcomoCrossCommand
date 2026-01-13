# DrcomoCrossCommand 通信协议规范 v1

本文档定义了 Proxy 端（Velocity）与 Bridge 端（Bukkit/Paper）之间的 WebSocket 通信协议规范。
两端开发必须严格遵循本规范以确保互操作性。

---

## 1. 连接规范

### 1.1 传输层
- **协议**: WebSocket (RFC 6455)
- **端口**: 默认 `3363`（可配置）
- **消息格式**: JSON (UTF-8 编码)
- **库选型**: `org.java-websocket:Java-WebSocket:1.5.6`

### 1.2 连接方向
- Bridge 端主动连接 Proxy 端
- Proxy 端作为 WebSocket Server 监听
- Bridge 端作为 WebSocket Client 连接

### 1.3 连接生命周期
```
Bridge                                  Proxy
   |                                      |
   |------- WebSocket Connect ----------->|
   |                                      | (state: AUTHENTICATING)
   |------- hello(token, serverName) ---->|
   |                                      | (验证 token)
   |<------ hello_ack(ok, message) -------|
   |                                      | (state: READY)
   |                                      |
   |<------ exec(requestId, commands) ----|
   |                                      |
   |------- result(requestId, ok, ...) -->|
   |                                      |
```

---

## 2. 消息格式规范

### 2.1 通用字段
所有消息必须包含以下字段：
```json
{
  "type": "<消息类型>",
  "protocolVersion": 1
}
```

### 2.2 消息类型枚举

| type       | 方向             | 说明           |
|------------|------------------|----------------|
| `hello`    | Bridge → Proxy   | 注册认证请求   |
| `hello_ack`| Proxy → Bridge   | 认证响应       |
| `exec`     | Proxy → Bridge   | 执行命令请求   |
| `result`   | Bridge → Proxy   | 执行结果响应   |
| `heartbeat`| 双向（可选）     | 心跳保活       |

---

## 3. 消息定义

### 3.1 hello (Bridge → Proxy)
Bridge 连接后第一条消息，用于认证和注册。

```json
{
  "type": "hello",
  "protocolVersion": 1,
  "token": "SHARED_SECRET_TOKEN",
  "serverName": "survival",
  "bridgeVersion": "1.0.0"
}
```

| 字段            | 类型   | 必填 | 说明                           |
|-----------------|--------|------|--------------------------------|
| type            | string | 是   | 固定值 `"hello"`               |
| protocolVersion | int    | 是   | 协议版本，当前为 `1`           |
| token           | string | 是   | 共享认证口令                   |
| serverName      | string | 是   | 子服名称（与 Velocity 注册一致）|
| bridgeVersion   | string | 是   | Bridge 插件版本                |

### 3.2 hello_ack (Proxy → Bridge)
Proxy 对 hello 的响应。

```json
{
  "type": "hello_ack",
  "protocolVersion": 1,
  "ok": true,
  "message": "READY",
  "errorCode": null
}
```

| 字段            | 类型    | 必填 | 说明                                      |
|-----------------|---------|------|-------------------------------------------|
| type            | string  | 是   | 固定值 `"hello_ack"`                      |
| protocolVersion | int     | 是   | 协议版本                                  |
| ok              | boolean | 是   | 认证是否成功                              |
| message         | string  | 是   | 状态消息（成功时为 `"READY"`）            |
| errorCode       | string  | 否   | 失败时的错误码（见错误码表）              |

### 3.3 exec (Proxy → Bridge)
Proxy 向 Bridge 发送的执行命令请求。

```json
{
  "type": "exec",
  "protocolVersion": 1,
  "requestId": "REQ-20260111-000001",
  "serverName": "survival",
  "commands": [
    "say Hello World",
    "give @p diamond 1"
  ],
  "timeoutMs": 10000,
  "issuedAt": 1736570000000
}
```

| 字段            | 类型     | 必填 | 说明                              |
|-----------------|----------|------|-----------------------------------|
| type            | string   | 是   | 固定值 `"exec"`                   |
| protocolVersion | int      | 是   | 协议版本                          |
| requestId       | string   | 是   | 请求唯一标识符                    |
| serverName      | string   | 是   | 目标服务器名称                    |
| commands        | string[] | 是   | 待执行的命令列表                  |
| timeoutMs       | int      | 是   | 超时时间（毫秒）                  |
| issuedAt        | long     | 是   | 请求发起时间戳（毫秒）            |

### 3.4 result (Bridge → Proxy)
Bridge 对 exec 的执行结果响应。

```json
{
  "type": "result",
  "protocolVersion": 1,
  "requestId": "REQ-20260111-000001",
  "serverName": "survival",
  "ok": true,
  "errorCode": "OK",
  "errorMessage": "",
  "outputTail": [],
  "finishedAt": 1736570001234
}
```

| 字段            | 类型     | 必填 | 说明                                    |
|-----------------|----------|------|-----------------------------------------|
| type            | string   | 是   | 固定值 `"result"`                       |
| protocolVersion | int      | 是   | 协议版本                                |
| requestId       | string   | 是   | 对应的请求 ID                           |
| serverName      | string   | 是   | 执行服务器名称                          |
| ok              | boolean  | 是   | 是否全部执行成功                        |
| errorCode       | string   | 是   | 错误码（见错误码表）                    |
| errorMessage    | string   | 是   | 面向管理员的简短错误说明                |
| outputTail      | string[] | 是   | 执行输出尾部（最多 N 行）               |
| finishedAt      | long     | 是   | 执行完成时间戳（毫秒）                  |

### 3.5 heartbeat (可选，双向)
用于保持连接活跃。

```json
{
  "type": "heartbeat",
  "protocolVersion": 1,
  "timestamp": 1736570000000
}
```

---

## 4. 错误码表

| 错误码                    | 产生端       | 说明                           |
|---------------------------|--------------|--------------------------------|
| `OK`                      | Bridge       | 执行成功                       |
| `EXEC_FAIL`               | Bridge       | dispatchCommand 返回 false     |
| `EXCEPTION`               | Bridge       | 执行过程抛出异常               |
| `BUSY`                    | Bridge       | 并发执行限制触发               |
| `AUTH_REQUIRED`           | Proxy/Bridge | 未认证状态收到非 hello 消息    |
| `AUTH_FAILED`             | Proxy        | token 验证失败                 |
| `BAD_REQUEST`             | Proxy/Bridge | JSON 格式错误或字段缺失        |
| `PROTOCOL_MISMATCH`       | Proxy/Bridge | protocolVersion 不匹配        |
| `NOT_CONNECTED`           | Proxy        | 目标服务器未连接（仅 Proxy）   |
| `TIMEOUT`                 | Proxy        | 等待响应超时（仅 Proxy）       |
| `CONFIG_TOKEN_MISSING`    | Proxy/Bridge | token 配置缺失                 |
| `CONFIG_PROXY_URL_INVALID`| Bridge       | proxy.url 配置无效             |
| `LISTEN_PORT_IN_USE`      | Proxy        | 监听端口被占用                 |
| `SERVER_NAME_CONFLICT`    | Proxy        | 服务器名称冲突（旧连接被踢）   |

---

## 5. 会话状态机

### 5.1 Bridge 端状态
```
DISCONNECTED ──(connect)──> AUTHENTICATING ──(hello_ack ok)──> READY
                                   │                             │
                                   │ (hello_ack fail)            │ (close/error)
                                   v                             v
                             DISCONNECTED <──────────────────────┘
```

### 5.2 Proxy 端会话状态
```
(new connection) ──> AUTHENTICATING ──(valid hello)──> READY ──(close)──> (removed)
                           │
                           │ (invalid hello / timeout)
                           v
                        (close + removed)
```

---

## 6. 并发与超时

### 6.1 Proxy 端
- `dispatch_timeout_ms`: 默认 10000ms，单次跨服执行总超时
- 超时后将未响应的服务器标记为 `TIMEOUT`
- 聚合状态在完成或超时后立即释放

### 6.2 Bridge 端
- `max_concurrent_exec`: 默认 1，超过直接返回 `BUSY`
- 命令执行必须在 Bukkit 主线程
- 执行结果异步回传

---

## 7. 请求 ID 规范

格式: `REQ-{YYYYMMDD}-{6位序号}`
示例: `REQ-20260111-000001`

生成规则:
- Proxy 端生成，全局唯一
- 每日序号从 000001 开始
- 用于请求-响应匹配和日志审计

---

## 8. 重连机制

### Bridge 端重连策略
- `auto_reconnect`: 默认 true
- `reconnect_interval_seconds`: 默认 5 秒
- 固定间隔重连（非指数退避）
- 重连过程不阻塞 Bukkit 主线程

---

## 9. Java 类映射

### 9.1 共享 DTO 类

```java
// 基础消息接口
public interface ProtocolMessage {
    String getType();
    int getProtocolVersion();
}

// Hello 消息
public class HelloMessage implements ProtocolMessage {
    private String type = "hello";
    private int protocolVersion = 1;
    private String token;
    private String serverName;
    private String bridgeVersion;
}

// HelloAck 消息
public class HelloAckMessage implements ProtocolMessage {
    private String type = "hello_ack";
    private int protocolVersion = 1;
    private boolean ok;
    private String message;
    private String errorCode;
}

// Exec 消息
public class ExecMessage implements ProtocolMessage {
    private String type = "exec";
    private int protocolVersion = 1;
    private String requestId;
    private String serverName;
    private List<String> commands;
    private int timeoutMs;
    private long issuedAt;
}

// Result 消息
public class ResultMessage implements ProtocolMessage {
    private String type = "result";
    private int protocolVersion = 1;
    private String requestId;
    private String serverName;
    private boolean ok;
    private String errorCode;
    private String errorMessage;
    private List<String> outputTail;
    private long finishedAt;
}
```

---

## 10. 安全约束

1. **Token 验证**: Bridge 的 hello 必须携带正确的 token
2. **首条消息限制**: 未认证连接只能发送 hello，其他消息拒绝并关闭
3. **重复 serverName 处理**: 新连接覆盖旧连接，旧连接强制断开
4. **协议版本检查**: protocolVersion 不匹配立即拒绝连接

---

## 11. 配置文件结构

### 11.1 Proxy 端 (config.yml)
```yaml
token: "CHANGE_ME_TO_A_LONG_RANDOM_TOKEN"
listen:
  host: "0.0.0.0"
  port: 3363
allow_raw_send: false
confirm_for_multi_target: true
confirm_timeout_seconds: 30
dispatch_timeout_ms: 10000
result_detail_level: "summary"
groups: {}
macros: {}
confirm_keywords: []
```

### 11.2 Bridge 端 (config.yml)
```yaml
token: "CHANGE_ME_TO_MATCH_PROXY_TOKEN"
proxy:
  url: "ws://127.0.0.1:3363"
server_name: ""
auto_reconnect: true
reconnect_interval_seconds: 5
execution_output_tail_lines: 8
max_concurrent_exec: 1
```

---

## 12. 依赖坐标

### WebSocket 库
```xml
<dependency>
    <groupId>org.java-websocket</groupId>
    <artifactId>Java-WebSocket</artifactId>
    <version>1.5.6</version>
</dependency>
```

### JSON 序列化
- Velocity 端: 使用 Gson (已内置)
- Bridge 端: 使用 DrcomoCoreLib 的 JsonUtil

---

## 版本历史

| 版本 | 日期       | 说明           |
|------|------------|----------------|
| 1    | 2026-01-11 | 初始版本       |
