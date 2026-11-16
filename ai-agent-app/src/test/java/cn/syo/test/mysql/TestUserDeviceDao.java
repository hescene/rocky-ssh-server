package cn.syo.test.mysql;

import cn.syo.infrastructure.persistent.dao.IUserDeviceDao;
import cn.syo.infrastructure.persistent.po.UserDevice;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit4.SpringRunner;

@Slf4j
@RunWith(SpringRunner.class)
@SpringBootTest
public class TestUserDeviceDao {

    @Resource
    private IUserDeviceDao userDeviceDao;

    @Test
    public void test_visitUserDeviceTable() {
        UserDevice macbook = userDeviceDao.queryUserClient(100001L, "mac-book");
        log.info("测试结果：{}", macbook);
    }
}
