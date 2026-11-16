package cn.syo.test.mysql;

import cn.syo.infrastructure.persistent.dao.IUserRefreshTokenDao;
import cn.syo.infrastructure.persistent.po.UserRefreshToken;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TestUserRefreshToken {
    @Resource
    private IUserRefreshTokenDao userRefreshTokenDao;

    @Test
    public void test_visitUserRefreshTokenTable() {
        UserRefreshToken userRefreshToken = userRefreshTokenDao.queryUserToken(100001L);
        log.info("测试结果：{}", userRefreshToken);
    }
}
