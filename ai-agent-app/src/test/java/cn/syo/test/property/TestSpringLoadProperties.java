package cn.syo.test.property;

import cn.syo.config.WebSocketAutoConfig;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

import javax.annotation.Resource;

@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TestSpringLoadProperties {

    @Resource
    private WebSocketAutoConfig.WebSocketProperties webSocketProperties;

    @Test
    public void test_loadWebSocketProperties() {
        log.info("测试结果：{}", webSocketProperties);
    }
}
