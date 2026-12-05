package learning.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.password=${TEST_DB_PASSWORD}"
})
public class LuaScriptTest {
    @Autowired
    private StringRedisTemplate redisTemplate;

    private static final DefaultRedisScript<Long> SCRIPT=new DefaultRedisScript<>("""
            local count=redis.call('INCR',KEYS[1])
            if count==1 then
                redis.call('EXPIRE',KEYS[1],ARGV[1])
            end
            return count
            
            """,Long.class);

    @Test
    void executeLuaTest() throws InterruptedException {
        String key="w28:test:lua:"+UUID.randomUUID();
        try{
            Long first=redisTemplate.execute(SCRIPT,List.of(key),"60");
            Long ttl1=redisTemplate.getExpire(key,TimeUnit.MILLISECONDS);

            Thread.sleep(1000);

            Long second = redisTemplate.execute(SCRIPT, List.of(key), "60");
            Long ttl2 = redisTemplate.getExpire(key, TimeUnit.MILLISECONDS);

            System.out.println("first = " + first);
            System.out.println("ttl1 = " + ttl1);
            System.out.println("second = " + second);
            System.out.println("ttl2 = " + ttl2);

            assertEquals(1L, first);
            assertEquals(2L, second);

            assertNotNull(ttl1);
            assertNotNull(ttl2);

            assertTrue(ttl1 > 0);
            assertTrue(ttl2 > 0);
            assertTrue(ttl2 < ttl1);
        }finally{
            redisTemplate.delete(key);
        }
    }

    @Test
    void fixedWindowTest() {
        FixedWindowRateLimiter rateLimiter=new FixedWindowRateLimiter(redisTemplate);
        String userId = UUID.randomUUID().toString();
        String key = "w28:test:limit:" + userId;

        try{
            for(int i=1;i<=7;++i) {
                boolean allowed=rateLimiter.tryAcquire(userId);
                System.out.println("Request " + i + ": " + allowed);
                assertEquals(i<=5, allowed);
            }

            assertEquals("7",redisTemplate.opsForValue().get(key));
            Long ttl = redisTemplate.getExpire(key, TimeUnit.MILLISECONDS);
            assertNotNull(ttl);
            assertTrue(ttl > 0 && ttl <= 10000);
        }finally{
            redisTemplate.delete(key);
        }
    }

    @Test
    void concurrentLimitTest() throws Exception {
        FixedWindowRateLimiter rateLimiter=new FixedWindowRateLimiter(redisTemplate);
        String userId=UUID.randomUUID().toString();
        String key = "w28:test:limit:" + userId;
        int threadCount=20;
        ExecutorService executor=Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready=new CountDownLatch(threadCount);
        CountDownLatch start=new CountDownLatch(1);
        List<Future<Boolean>> futures=new ArrayList<>();

        try{
            for(int i=0;i<threadCount;++i) {
                futures.add(executor.submit(()->{
                    ready.countDown();
                    start.await();
                    return rateLimiter.tryAcquire(userId);
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            long begin=System.nanoTime();
            start.countDown();

            int allowed = 0;
            int rejected = 0;
            for (Future<Boolean> future : futures) {
                if (future.get(5, TimeUnit.SECONDS)) {
                    allowed++;
                } else {
                    rejected++;
                }
            }

            String count = redisTemplate.opsForValue().get(key);

            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);

            System.out.println("Allowed = " + allowed);
            System.out.println("Rejected = " + rejected);
            System.out.println("Redis count = " + count);
            System.out.println("Elapsed = " + elapsed + "ms");

            assertTrue(elapsed < 10000);
            assertEquals(5, allowed);
            assertEquals(15, rejected);
            assertEquals("20", count);
        }finally{
            executor.shutdownNow();
            if (executor.awaitTermination(5, TimeUnit.SECONDS)) {
                redisTemplate.delete(key);
            }
        }
    }

    @Test
    void windowResetTest() throws InterruptedException {

        FixedWindowRateLimiter rateLimiter = new FixedWindowRateLimiter(redisTemplate);

        String userId = UUID.randomUUID().toString();
        String key = "w28:test:limit:" + userId;

        try {
            for (int i = 0; i < 5; i++) {
                assertTrue(rateLimiter.tryAcquire(userId));
            }

            assertFalse(rateLimiter.tryAcquire(userId));

            assertEquals(
                    "6",
                    redisTemplate.opsForValue().get(key)
            );

            System.out.println("Before expiration: rejected");

            Thread.sleep(11000);

            assertFalse(redisTemplate.hasKey(key));

            assertTrue(rateLimiter.tryAcquire(userId));

            assertEquals(
                    "1",
                    redisTemplate.opsForValue().get(key)
            );

            Long ttl = redisTemplate.getExpire(
                    key, TimeUnit.MILLISECONDS
            );

            assertNotNull(ttl);
            assertTrue(ttl > 0 && ttl <= 10000);

            System.out.println("After expiration: allowed");
            System.out.println("New count = 1");
            System.out.println("New TTL = " + ttl);

        } finally {
            redisTemplate.delete(key);
        }
    }
}
