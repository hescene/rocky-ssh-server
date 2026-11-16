package cn.syo.test.mysql;

import cn.syo.infrastructure.persistent.dao.IUserDao;
import cn.syo.infrastructure.persistent.po.User;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TestUserDAO {

    @Resource
    private IUserDao userDao;

    @Test
    public void test_visitUserTable() {
        User syo = userDao.queryUserByUsername("syo");
        log.info("测试结果：{}", syo);
    }
}
