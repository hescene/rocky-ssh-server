package cn.syo.trigger.ws.registry;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import java.lang.management.ManagementFactory;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ClientRegistrySweepTest {
    private static final long GRACE = TimeUnit.SECONDS.toNanos(10);
    private long now;
    private final ClientRegistry registry = new ClientRegistry(() -> now);

    @Test
    void newConnectionHasTimeToSendHello() {
        var socket = new TestSocket("fresh");
        registry.attach(socket.session);
        registry.sweepUnregistered();
        now = GRACE - 1;
        registry.sweepUnregistered();
        assertEquals(0, socket.closes);
        assertTrue(registry.bind("client", socket.session, 1, List.of()));
        now += GRACE;
        registry.sweepUnregistered();
        assertEquals(0, socket.closes);
    }

    @Test
    void onlyExpiredSocketIsRemovedAndClosedOnceOutsideLock() {
        var expired = new TestSocket("expired");
        var fresh = new TestSocket("recent");
        registry.attach(expired.session);
        now = GRACE;
        registry.attach(fresh.session);
        registry.sweepUnregistered();
        registry.sweepUnregistered();

        assertEquals(1, expired.closes);
        assertFalse(expired.closedUnderLock);
        assertFalse(registry.bind("client", expired.session, 1, List.of()));
        assertEquals(0, fresh.closes);
        assertTrue(registry.bind("client", fresh.session, 2, List.of()));
    }

    @Test
    void helloWhileSweepWaitsForSocketLockWins() throws Exception {
        var socket = new TestSocket("racing");
        sweepAfterSelection(socket, () -> assertTrue(registry.bind("client", socket.session, 1, List.of())));
        assertEquals(0, socket.closes);
        assertEquals(socket.id, registry.all().get("client").socketId());
    }

    @Test
    void detachWhileSweepWaitsForSocketLockPreventsAnotherClose() throws Exception {
        var socket = new TestSocket("detached");
        sweepAfterSelection(socket, () -> registry.detach(socket.id));
        assertEquals(0, socket.closes);
    }

    private void sweepAfterSelection(TestSocket socket, Runnable whileWaiting) throws Exception {
        registry.attach(socket.session);
        now = GRACE;
        var sweep = new FutureTask<>(registry::sweepUnregistered, null);
        var thread = new Thread(sweep, "sweep-unregistered");
        thread.setDaemon(true);
        // 先让清理线程选中这条连接并等锁，再在持锁线程中完成 hello 或 detach。
        synchronized (socket.id.intern()) {
            thread.start();
            awaitSocketLock(thread, socket.id.intern());
            whileWaiting.run();
        }
        sweep.get(5, TimeUnit.SECONDS);
    }

    private static void awaitSocketLock(Thread thread, String lock) throws InterruptedException {
        var threads = ManagementFactory.getThreadMXBean();
        long start = System.nanoTime();
        while (thread.isAlive() && System.nanoTime() - start < TimeUnit.SECONDS.toNanos(5)) {
            var info = threads.getThreadInfo(thread.getId());
            if (info != null && info.getThreadState() == Thread.State.BLOCKED
                    && info.getLockInfo().getIdentityHashCode() == System.identityHashCode(lock)) return;
            Thread.sleep(1);
        }
        fail("清理线程未等候目标 socket 锁");
    }

    private static final class TestSocket {
        final String id;
        final WebSocketSession session;
        int closes;
        boolean closedUnderLock;

        TestSocket(String id) {
            this.id = id;
            session = (WebSocketSession) Proxy.newProxyInstance(WebSocketSession.class.getClassLoader(),
                    new Class<?>[]{WebSocketSession.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "getId" -> id;
                        // 模拟底层尚未关闭，迟到 hello 必须因注册表已摘除而失败。
                        case "isOpen" -> true;
                        case "close" -> {
                            closes++;
                            closedUnderLock = Thread.holdsLock(id.intern());
                            yield null;
                        }
                        default -> throw new UnsupportedOperationException(method.getName());
                    });
        }
    }
}
