# 每次握手前使用登录凭证 POST /ai-agent/api/v1/ws_ticket?clientId=<设备标识> 换取新的 30 秒一次性票据。
# websocat -v "ws://localhost:8080/ws/agent"

# 第四节测试

# websocat -v "ws://localhost:8080/ws/agent?ticket=${ROCKY_WS_TICKET}"

#curl -i -N \
#  -H "Connection: Upgrade" -H "Upgrade: websocket" \
#  -H "Sec-WebSocket-Version: 13" -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
#  -H "Origin: tauri://localhost" \
#  "http://localhost:8080/ws/agent?ticket=${ROCKY_WS_TICKET}"

## 第五节测试

# 客户端的Hello消息
# {"v":1,"type":"hello","id":"1","protocolVersion":1,"clientId":"c1","sessions":[]}

# 带数据的Hello消息
# {"v":1,"type":"hello","id":"2","protocolVersion":1,"clientId":"c1","sessions":[{"sessionKey":"t1","name":"prod","connectionName":"prod-web-01","cwd":"/Users/example"}]}

# 不完整消息
# { this is not json

# 不符合的消息类型
# {"v":1,"type":"whatever","id":"3"}

# 版本不符
# {"v":2,"type":"hello","id":"4","protocolVersion":2,"clientId":"c"}

## 第六节测试

# websocat "ws://localhost:8080/ws/agent?ticket=${ROCKY_WS_TICKET}"
# websocat "ws://localhost:8080/ws/agent?ticket=${ROCKY_WS_TICKET}"

# {"v":1,"type":"hello","id":"1","protocolVersion":1,"clientId":"c1","sessions":[{"sessionKey":"t1","name":"prod","connectionName":"prod-web-01","cwd":"/Users/example"}]}

# {"v":1,"type":"session_update","id":"2","sessions":[{"sessionKey":"t3","name":"staging","connectionName":"bastion","cwd":"/root"}]}