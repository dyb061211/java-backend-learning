package learning.web;

import org.junit.jupiter.api.Test;
import org.redisson.Redisson;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.redisson.config.Config;
import org.redisson.api.RLock;
import org.redisson.api.RMap;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class RedissonLockTest {
    @Test
    void connectionTest() {
        Config config=new Config();
        config.useSingleServer().setAddress("redis://127.0.0.1:6379");
        RedissonClient redisson=Redisson.create(config);
        String key = "w28:test:redisson:" + UUID.randomUUID();

        try{
            RBucket<String>bucket=redisson.getBucket(key,StringCodec.INSTANCE);
            bucket.set("hello redisson",Duration.ofSeconds(30));
            String value=bucket.get();

            System.out.println("Value = " + value);
            assertEquals("hello redisson", value);
            assertTrue(bucket.delete());
        }finally{
            redisson.shutdown();
        }
    }

    private RedissonClient createClient() {
        Config config=new Config();
        config.useSingleServer().setAddress("redis://127.0.0.1:6379");
        RedissonClient redisson=Redisson.create(config);
        return redisson;
    }

    @Test
    void mutualExclusionTest() {
        RedissonClient clientA=createClient();
        try{
            RedissonClient clientB=createClient();
            try{
                String key = "w28:test:redisson:lock:" + UUID.randomUUID();
                RLock lockA=clientA.getLock(key);
                RLock lockB=clientB.getLock(key);

                assertTrue(lockA.tryLock());
                try{
                    boolean acquiredB=lockB.tryLock();
                    System.out.println("B acquired = " + acquiredB);
                    assertFalse(acquiredB);
                    assertTrue(lockB.isLocked());
                    assertFalse(lockB.isHeldByCurrentThread());
                }finally{
                    lockA.unlock();
                }
                boolean acquiredB=lockB.tryLock();
                System.out.println("B acquired again = " + acquiredB);
                assertTrue(acquiredB);
                try{
                    assertTrue(lockB.isHeldByCurrentThread());
                }finally{
                    lockB.unlock();
                }
                assertFalse(lockB.isLocked());
            }finally{
                clientB.shutdown();
            }
        }finally{
            clientA.shutdown();
        }
    }

    @Test
    void waitAndLeaseTimeTest() throws InterruptedException {
        RedissonClient clientA=createClient();
        try{
            RedissonClient clientB=createClient();
            try{
                String key = "w28:test:redisson:lock:"+ UUID.randomUUID();
                RLock lockA=clientA.getLock(key);
                RLock lockB=clientB.getLock(key);

                lockA.lock(30,TimeUnit.SECONDS);
                try{
                    long begin=System.nanoTime();
                    boolean acquired=lockB.tryLock(2,10,TimeUnit.SECONDS);
                    long elapsed=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-begin);
                    System.out.println("B acquired = " + acquired);
                    System.out.println("Wait time = " + elapsed + "ms");
                    assertFalse(acquired);
                }finally{
                    lockA.unlock();
                }
                assertTrue(lockB.tryLock(2,3,TimeUnit.SECONDS));
                System.out.println("B acquired again = true");
                assertTrue(lockB.isHeldByCurrentThread());

                Thread.sleep(3500);

                System.out.println("B isLocked = " + lockB.isLocked());
                assertFalse(lockB.isLocked());
                assertFalse(lockB.isHeldByCurrentThread());
            }finally{
                clientB.shutdown();
            }
        }finally{
            clientA.shutdown();
        }
    }

    @Test
    void reentrantLockTest() {
        RedissonClient client=createClient();
        try{
            String key = "w28:test:redisson:lock:"+ UUID.randomUUID();
            RLock lock=client.getLock(key);
            RMap<String,String> hash=client.getMap(key,StringCodec.INSTANCE);
            lock.lock(60,TimeUnit.SECONDS);
            try{
                System.out.println("First lock: "+hash.readAllMap());
                assertEquals(1,lock.getHoldCount());
                assertTrue(hash.containsValue("1"));

                lock.lock(60, TimeUnit.SECONDS);
                try{
                    System.out.println("Second lock: " + hash.readAllMap());
                    assertEquals(2, lock.getHoldCount());
                    assertTrue(hash.containsValue("2"));
                }finally{
                    lock.unlock();
                }
                System.out.println("First unlock: " + hash.readAllMap());
                assertEquals(1, lock.getHoldCount());
                assertTrue(lock.isLocked());
            }finally{
                lock.unlock();
            }
            System.out.println("Second unlock: " + hash.readAllMap());
            assertEquals(0, lock.getHoldCount());
            assertFalse(lock.isLocked());
            assertTrue(hash.isEmpty());
        }finally{
            client.shutdown();
        }
    }

    @Test
    void watchdogTest() throws InterruptedException {
        Config config=new Config();
        config.setLockWatchdogTimeout(6000);
        config.useSingleServer().setAddress("redis://127.0.0.1:6379");
        RedissonClient client=Redisson.create(config);

        try{
            String key = "w28:test:redisson:watchdog:"+ UUID.randomUUID();
            RLock lock=client.getLock(key);
            lock.lock();

            try{
                long previousTTL=lock.remainTimeToLive();
                boolean renewed=false;
                System.out.println("Initial TTL = " + previousTTL);

                for(int i=0;i<8;++i) {
                    Thread.sleep(1000);
                    long ttl=lock.remainTimeToLive();
                    System.out.println("Second " + i + ": TTL = " + ttl);
                    assertTrue(ttl>0);
                    if(ttl>previousTTL) {
                        renewed=true;
                    }
                    previousTTL = ttl;
                }
                assertTrue(renewed);
                assertTrue(lock.isHeldByCurrentThread());
            }finally{
                if(lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
            assertFalse(lock.isLocked());
        }finally{
            client.shutdown();
        }
    }

    private String findProduct(
            RedissonClient client,
            String cacheKey,
            String lockKey,
            AtomicInteger dbCount,
            CountDownLatch bothMissed
    ) throws InterruptedException{
        RBucket<String> cache=client.getBucket(cacheKey,StringCodec.INSTANCE);
        String product=cache.get();
        if(product!=null) {
            return product;
        }
        bothMissed.countDown();
        assertTrue(bothMissed.await(5,TimeUnit.SECONDS));

        RLock lock=client.getLock(lockKey);
        boolean acquired=lock.tryLock(5,TimeUnit.SECONDS);
        if(!acquired) {
            throw new IllegalStateException("Lock timeout");
        }

        try{
            product=cache.get();
            if(product!=null) {
                return product;
            }
            dbCount.incrementAndGet();
            product = "SKU001";
            cache.set(product,Duration.ofSeconds(30));
            return product;
        }finally{
            lock.unlock();
        }
    }

    @Test
    void cacheBreakDownProtectionTest() throws Exception {
        RedissonClient clientA=createClient();
        try{
            RedissonClient clientB=createClient();
            try{
                String id = UUID.randomUUID().toString();
                String cacheKey = "w28:test:redisson:cache:" + id;
                String lockKey = "w28:test:redisson:lock:" + id;
                AtomicInteger dbCount = new AtomicInteger(0);
                CountDownLatch bothMissed = new CountDownLatch(2);
                ExecutorService executor=Executors.newFixedThreadPool(2);

                try{
                    Future<String>resultA=executor.submit(()->{
                        return findProduct(clientA,cacheKey,lockKey,dbCount,bothMissed);
                    });
                    Future<String>resultB=executor.submit(()->
                            findProduct(clientB, cacheKey, lockKey, dbCount, bothMissed)
                    );

                    assertEquals("SKU001", resultA.get(10, TimeUnit.SECONDS));
                    assertEquals("SKU001", resultB.get(10, TimeUnit.SECONDS));

                    System.out.println("DB count = " + dbCount.get());
                    assertEquals(1, dbCount.get());
                }finally{
                    executor.shutdown();
                    if(executor.awaitTermination(5,TimeUnit.SECONDS)) {
                        clientA.getBucket(cacheKey).delete();
                    }
                }
            }finally{
                clientB.shutdown();
            }
        }finally{
            clientA.shutdown();
        }
    }
}
