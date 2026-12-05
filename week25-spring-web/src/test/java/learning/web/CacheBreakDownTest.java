package learning.web;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class CacheBreakDownTest {
    private final ConcurrentHashMap<String,String> cache=new ConcurrentHashMap<>();
    private final AtomicInteger queryCount=new AtomicInteger(0);

    private String loadFromDatabase(String sku) throws InterruptedException {
        queryCount.incrementAndGet();
        Thread.sleep(200);
        return "Product-"+sku;
    }

    private String findBySku(String sku) throws InterruptedException {
        String value=cache.get(sku);
        if(value!=null) {
            return value;
        }
        value=loadFromDatabase(sku);
        cache.put(sku, value);
        return value;
    }

    private String findBySkuWithLock(String sku) throws InterruptedException {
        String value=cache.get(sku);
        if(value!=null) {
            return value;
        }
        synchronized(this) {
            value=cache.get(sku);
            if(value!=null) {
                return value;
            }
            value=loadFromDatabase(sku);
            cache.put(sku, value);
            return value;
        }
    }

    private void runConcurrent(boolean useLock) throws Exception {
        int taskCount=10;
        ExecutorService pool=Executors.newFixedThreadPool(taskCount);

        CountDownLatch ready=new CountDownLatch(taskCount);
        CountDownLatch start=new CountDownLatch(1);

        List<Future<String>> futures=new ArrayList<>();

        try{
            for(int i=0;i<taskCount;i++){
                futures.add(pool.submit(()->{
                    ready.countDown();
                    start.await();
                    if (useLock) {
                        return findBySkuWithLock("SKU001");
                    }

                    return findBySku("SKU001");
                }));
            }

            assertTrue(ready.await(5,TimeUnit.SECONDS));
            start.countDown();

            for (Future<String> future:futures){
                assertEquals(future.get(5,TimeUnit.SECONDS),"Product-SKU001");
            }

            System.out.println("Task count: " + taskCount);
            System.out.println("Query count: " + queryCount.get());
            if (useLock) {
                assertEquals(1, queryCount.get());
            }
        }finally{
            pool.shutdownNow();
        }
    }

    @Test
    void withoutLock() throws Exception {
        runConcurrent(false);
    }

    @Test
    void withLock() throws Exception {
        runConcurrent(true);
    }

    @Test
    void differentServiceInstances() throws Exception {

        CountDownLatch bothMissed = new CountDownLatch(2);
        class LocalService {

            String find(String sku) throws InterruptedException {

                String value = cache.get(sku);
                if (value != null) {
                    return value;
                }

                synchronized (this) {

                    value = cache.get(sku);

                    if (value != null) {
                        return value;
                    }

                    bothMissed.countDown();

                    assertTrue(bothMissed.await(5, TimeUnit.SECONDS));

                    value = loadFromDatabase(sku);

                    cache.put(sku, value);

                    return value;
                }
            }
        }

        LocalService serviceA = new LocalService();
        LocalService serviceB = new LocalService();

        ExecutorService pool = Executors.newFixedThreadPool(2);

        try {
            Future<String> a = pool.submit(() -> serviceA.find("SKU001"));
            Future<String> b = pool.submit(() -> serviceB.find("SKU001"));

            assertEquals("Product-SKU001", a.get(10, TimeUnit.SECONDS));
            assertEquals("Product-SKU001", b.get(10, TimeUnit.SECONDS));

            System.out.println("Query count: " + queryCount.get());

            assertEquals(2, queryCount.get());

        } finally {
            pool.shutdownNow();
        }
    }
}

