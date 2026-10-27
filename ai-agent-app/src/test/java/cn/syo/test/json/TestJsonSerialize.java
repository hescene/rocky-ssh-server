package cn.syo.test.json;

import cn.syo.types.ws.ctos.Hello;
import cn.syo.types.ws.ctos.Pong;
import cn.syo.types.ws.ctos.SessionMeta;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;

@Slf4j
public class TestJsonSerialize {

    @Test
    public void test_WebSocketProtocolObjSerialize() {
        JSONObject p  = (JSONObject) JSON.parse("{ ts: 100 }");
        log.info("测试结果：{}", p.get("ts"));

        String row = """
        {
            "protocolVersion": 1,
            "clientId": "1001",
            "sessions": [
                {
                    "sessionKey": "123",
                    "name": "123",
                    "connectionName": "123",
                    "cwd": "123"
                }
            ]
        }
        """;

        JSONObject parse = (JSONObject) JSON.parse(row);
        Hello hello = parse.toJavaObject(Hello.class);
        log.info("测试结果：{}", parse);
        log.info("测试结果：{}", hello);

    }

}
