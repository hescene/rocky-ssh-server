package cn.syo.domain.agent.service.armory.matter.mcp.impl;

import cn.syo.domain.agent.model.valobj.AiAgentConfigTableVO.AgentModule.ToolMcp;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.context.support.StaticApplicationContext;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 单个 MCP 抛出没有 cause 的异常时只跳过它自己，不影响其余工具。 */
class ToolMcpCreateFailureTest {

    @Test
    void missingLocalProviderIsSkipped() {
        StaticApplicationContext context = new StaticApplicationContext();
        ToolCallback tool = new StubTool("local_ok");
        context.getBeanFactory().registerSingleton("good", ToolCallbackProvider.from(tool));
        LocalToolMcpCreateService service = new LocalToolMcpCreateService();
        service.applicationContext = context;

        var missing = new ToolMcp.LocalServerParameters();
        missing.setName("missing");
        var good = new ToolMcp.LocalServerParameters();
        good.setName("good");
        ToolMcp toolMcp = new ToolMcp();
        toolMcp.setLocal(List.of(missing, good));

        assertEquals(List.of(tool), service.buildToolCallbacks(toolMcp));
    }

    @Test
    void invalidSseAddressIsSkipped() {
        var invalid = new ToolMcp.SSEServerParameters();
        invalid.setName("invalid");
        invalid.setBaseUri("not-a-url");
        ToolMcp toolMcp = new ToolMcp();
        toolMcp.setSse(List.of(invalid));

        assertTrue(new SseToolMcpCreateService().buildToolCallbacks(toolMcp).isEmpty());
    }

    @Test
    void incompleteStdioConfigIsSkipped() {
        var incomplete = new ToolMcp.StdioServerParameters();
        incomplete.setName("incomplete");
        ToolMcp toolMcp = new ToolMcp();
        toolMcp.setStdio(List.of(incomplete));

        assertTrue(new StdioToolMcpCreateService().buildToolCallbacks(toolMcp).isEmpty());
    }

    @Test
    void invalidStreamHttpServerDoesNotDropHealthyOne() throws Exception {
        HttpServer server = startMcpServer();
        try {
            ToolMcp toolMcp = new ToolMcp();
            toolMcp.setStreamHttp(List.of(
                    streamHttp("invalid", null),
                    streamHttp("good", "http://127.0.0.1:" + server.getAddress().getPort())));

            List<ToolCallback> tools = new StreamHttpToolMcpCreateService().buildToolCallbacks(toolMcp);

            assertEquals(1, tools.size());
            assertTrue(tools.get(0).getToolDefinition().name().contains("remote_ok"));
        } finally {
            server.stop(0);
        }
    }

    private static ToolMcp.StreamHttpSeverParameters streamHttp(String name, String uri) {
        var config = new ToolMcp.StreamHttpSeverParameters();
        config.setName(name);
        config.setUri(uri);
        config.setHttpEndpoint("/mcp");
        config.setApiKey("test");
        config.setConnectTimeout(5);
        config.setRequestTimeout(5);
        return config;
    }

    private static HttpServer startMcpServer() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
        server.createContext("/mcp", exchange -> {
            try (exchange) {
                if (!"POST".equals(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                JsonNode request = mapper.readTree(exchange.getRequestBody());
                String result = switch (request.path("method").asText()) {
                    case "initialize" -> """
                            {"protocolVersion":%s,"capabilities":{"tools":{}},"serverInfo":{"name":"test","version":"1"}}"""
                            .formatted(request.path("params").path("protocolVersion"));
                    case "tools/list" -> """
                            {"tools":[{"name":"remote_ok","description":"ok","inputSchema":{"type":"object","properties":{}}}]}""";
                    default -> null;
                };
                if (result == null) {
                    exchange.sendResponseHeaders(202, -1);
                    return;
                }
                byte[] body = "{\"jsonrpc\":\"2.0\",\"id\":%s,\"result\":%s}"
                        .formatted(request.path("id"), result).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
            }
        });
        server.start();
        return server;
    }

    private record StubTool(String name) implements ToolCallback {
        @Override
        public ToolDefinition getToolDefinition() {
            return ToolDefinition.builder().name(name).description(name).inputSchema("{}").build();
        }

        @Override
        public String call(String input) {
            return "ok";
        }
    }
}
