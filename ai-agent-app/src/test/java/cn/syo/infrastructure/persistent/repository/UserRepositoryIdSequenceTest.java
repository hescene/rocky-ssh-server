package cn.syo.infrastructure.persistent.repository;

import cn.syo.infrastructure.persistent.dao.IUserDao;
import cn.syo.infrastructure.persistent.redis.IRedisService;
import org.junit.jupiter.api.Test;
import org.redisson.api.RAtomicLong;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserRepositoryIdSequenceTest {

    private static RAtomicLong fakeRedisAtomicLong(AtomicLong backing) {
        RAtomicLong seq = mock(RAtomicLong.class);
        when(seq.get()).thenAnswer(inv -> backing.get());
        when(seq.compareAndSet(anyLong(), anyLong()))
                .thenAnswer(inv -> backing.compareAndSet(inv.getArgument(0), inv.getArgument(1)));
        when(seq.incrementAndGet()).thenAnswer(inv -> backing.incrementAndGet());
        return seq;
    }

    private static UserRepository newRepository(IUserDao userDao, IRedisService redisService) {
        UserRepository repo = new UserRepository();
        ReflectionTestUtils.setField(repo, "userDao", userDao);
        ReflectionTestUtils.setField(repo, "redisService", redisService);
        return repo;
    }

    @Test
    void startsFromBasePlusOneWhenDatabaseAndRedisAreEmpty() {
        IUserDao userDao = mock(IUserDao.class);
        when(userDao.queryMaxUserId()).thenReturn(null);
        IRedisService redis = mock(IRedisService.class);
        AtomicLong redisBacking = new AtomicLong(0);
        RAtomicLong seq = fakeRedisAtomicLong(redisBacking);
        when(redis.getAtomicLong(UserRepository.USER_ID_SEQ_KEY)).thenReturn(seq);

        UserRepository repo = newRepository(userDao, redis);
        assertEquals(200_001L, repo.nextUserId());
        assertEquals(200_002L, repo.nextUserId());
    }

    @Test
    void survivesRestartAndRedisResetUsingDatabaseMaxUserId() {
        IUserDao userDao = mock(IUserDao.class);
        when(userDao.queryMaxUserId()).thenReturn(200_005L);
        IRedisService redis = mock(IRedisService.class);
        // 模拟服务端重启且 Redis 序列被清空归零
        AtomicLong redisBacking = new AtomicLong(0);
        RAtomicLong seq = fakeRedisAtomicLong(redisBacking);
        when(redis.getAtomicLong(UserRepository.USER_ID_SEQ_KEY)).thenReturn(seq);

        UserRepository restartedRepo = newRepository(userDao, redis);
        assertEquals(200_006L, restartedRepo.nextUserId());
        assertEquals(200_007L, restartedRepo.nextUserId());
    }

    @Test
    void fallsBackToDatabaseFloorWhenRedisThrows() {
        IUserDao userDao = mock(IUserDao.class);
        when(userDao.queryMaxUserId()).thenReturn(200_010L);
        IRedisService redis = mock(IRedisService.class);
        when(redis.getAtomicLong(UserRepository.USER_ID_SEQ_KEY)).thenThrow(new RuntimeException("redis down"));

        UserRepository repo = newRepository(userDao, redis);
        assertEquals(200_011L, repo.nextUserId());
        assertEquals(200_012L, repo.nextUserId());
    }
}
