package com.zhixing.dao.mapper;

import com.zhixing.dao.entity.AgentRun;
import com.zhixing.dao.entity.QaSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** owner-scoped CAS 真库验证：并发恰好一次、错误属主零行、重复恢复零行。 */
@SpringBootTest
class ConfirmConcurrencyTest {

    private static final long OWNER_ID = 42L;

    @Autowired
    private AgentRunMapper runMapper;
    @Autowired
    private QaSessionMapper sessionMapper;

    private long seededId;
    private long seededSessionId;

    private long seedWaitingRun() {
        seededSessionId = IdGen.next();
        QaSession session = new QaSession();
        session.setId(seededSessionId);
        session.setUserId(OWNER_ID);
        session.setCreatedAt(LocalDateTime.now());
        session.setUpdatedAt(LocalDateTime.now());
        sessionMapper.insert(session);

        AgentRun run = new AgentRun();
        run.setId(IdGen.next());
        run.setSessionId(seededSessionId);
        run.setUserId(OWNER_ID);
        run.setKbId(1L);
        run.setInput("并发验证");
        run.setStatus("WAITING_CONFIRM");
        run.setIterations(1);
        run.setMessagesSnapshot("[]");
        run.setPendingTool("{}");
        run.setCreatedAt(LocalDateTime.now());
        run.setUpdatedAt(LocalDateTime.now());
        runMapper.insert(run);
        seededId = run.getId();
        return seededId;
    }

    @AfterEach
    void cleanup() {
        if (seededId != 0) {
            runMapper.deleteById(seededId);
            seededId = 0;
        }
        if (seededSessionId != 0) {
            sessionMapper.deleteById(seededSessionId);
            seededSessionId = 0;
        }
    }

    @Test
    void 并发双confirm恰好一个抢占成功() throws Exception {
        seedWaitingRun();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            AtomicInteger wins = new AtomicInteger();
            Future<Integer> first = pool.submit(() -> {
                start.await();
                return runMapper.resumeFromConfirm(seededId, OWNER_ID);
            });
            Future<Integer> second = pool.submit(() -> {
                start.await();
                return runMapper.resumeFromConfirm(seededId, OWNER_ID);
            });
            start.countDown();
            wins.addAndGet(first.get(10, TimeUnit.SECONDS));
            wins.addAndGet(second.get(10, TimeUnit.SECONDS));

            assertThat(wins.get()).as("两个并发 confirm 必须恰好一个 CAS 成功").isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void 非等待状态恢复返回零行() {
        long id = seedWaitingRun();

        assertThat(runMapper.resumeFromConfirm(id, OWNER_ID)).isEqualTo(1);
        assertThat(runMapper.resumeFromConfirm(id, OWNER_ID)).isZero();
    }

    @Test
    void 错误属主恢复返回零行() {
        long id = seedWaitingRun();

        assertThat(runMapper.resumeFromConfirm(id, OWNER_ID + 1)).isZero();
    }

    private static final class IdGen {
        private static volatile long seq = System.currentTimeMillis() * 1000;

        static synchronized long next() {
            return ++seq;
        }
    }
}
