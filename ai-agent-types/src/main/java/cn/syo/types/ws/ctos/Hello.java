package cn.syo.types.ws.ctos;

import java.util.List;

public record Hello(int protocolVersion, String clientId, List<SessionMeta> sessions) {
}
