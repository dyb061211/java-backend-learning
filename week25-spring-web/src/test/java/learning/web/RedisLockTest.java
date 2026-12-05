package learning.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.password=${TEST_DB_PASSWORD}"
})
public class RedisLockTest {
    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void mutualExclusionTest() throws Exception{
        SimpleRedisLock lockA=new SimpleRedisLock(redisTemplate);
        SimpleRedisLock lockB=new SimpleRedisLock(redisTemplate);
        String key = "w28:test:lock:" + UUID.randomUUID();
        AtomicInteger businessCount = new AtomicInteger(0);
        ExecutorService executor=Executors.newSingleThreadExecutor();
        Callable<Boolean> businessB=()->{
            String tokenB=lockB.tryLock(key,Duration.ofSeconds(30));
            if(tokenB==null) {
                return false;
            }
            try{
                businessCount.incrementAndGet();
                return true;
            }finally{
                lockB.unLock(key,tokenB);
            }
        };
        try {
            String tokenA = lockA.tryLock(key, Duration.ofSeconds(30));
            assertNotNull(tokenA);
            try {
                businessCount.incrementAndGet();
                boolean firstAttempt = executor
                        .submit(businessB)
                        .get(5, TimeUnit.SECONDS);

                System.out.println("B acquired = " + firstAttempt);
                System.out.println("Business count = " + businessCount.get());

                assertFalse(firstAttempt);
                assertEquals(1, businessCount.get());

            } finally {
                assertTrue(lockA.unLock(key, tokenA));
            }
            boolean secondAttempt = executor
                    .submit(businessB)
                    .get(5, TimeUnit.SECONDS);

            System.out.println("B acquired again = " + secondAttempt);
            System.out.println("Business count = " + businessCount.get());

            assertTrue(secondAttempt);
            assertEquals(2, businessCount.get());
            assertFalse(redisTemplate.hasKey(key));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void expiredLockReleaseTest() throws InterruptedException{
        SimpleRedisLock lockA=new SimpleRedisLock(redisTemplate);
        SimpleRedisLock lockB=new SimpleRedisLock(redisTemplate);
        String key = "w28:test:lock:" + UUID.randomUUID();

        try{
            String tokenA=lockA.tryLock(key,Duration.ofSeconds(1));
            assertNotNull(tokenA);
            Thread.sleep(1500);
            assertFalse(redisTemplate.hasKey(key));

            String tokenB=lockB.tryLock(key,Duration.ofSeconds(30));
            assertNotNull(tokenB);
            assertNotEquals(tokenA, tokenB);

            boolean releasedA=lockA.unLock(key,tokenA);
            System.out.println("A released = " + releasedA);
            assertFalse(releasedA);

            assertEquals(redisTemplate.opsForValue().get(key),tokenB);
            System.out.println("B lock still exists = true");

            boolean releasedB = lockB.unLock(key, tokenB);
            System.out.println("B released = " + releasedB);

            assertTrue(releasedB);
            assertFalse(redisTemplate.hasKey(key));
        }finally{
            redisTemplate.delete(key);
        }
    }
}
