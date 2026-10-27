websocat -v "ws://localhost:8080/ws/agent"

# websocat -v "ws://localhost:8080/ws/agent?token=${ROCKY_WS_TOKEN}"

#curl -i -N \
#  -H "Connection: Upgrade" -H "Upgrade: websocket" \
#  -H "Sec-WebSocket-Version: 13" -H "Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==" \
#  -H "Origin: tauri://localhost" \
#  "http://localhost:8080/ws/agent?token=${ROCKY_WS_TOKEN}"