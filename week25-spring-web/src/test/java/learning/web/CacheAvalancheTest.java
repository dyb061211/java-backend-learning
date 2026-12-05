package learning.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

@SpringBootTest
@TestPropertySource(properties={
        "spring.datasource.url=jdbc:mysql://127.0.0.1:3306/week26_catalog_test",
        "spring.datasource.username=backend_user",
        "spring.datasource.password=${TEST_DB_PASSWORD}",
        "catalog.cache.prefix=w28:test:product:"
})
public class CacheAvalancheTest {

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void randomTtlTest() throws InterruptedException {
        String prefix="w28:lab:ttl:"+UUID.randomUUID()+":";

        List<String> fixedKeys=new ArrayList<>();
        List<String> randomKeys=new ArrayList<>();

        try{
            for(int i=0;i<10;++i) {
                String fixedKey=prefix + "fixed:" + i;
                String randomKey=prefix + "random:" + i;

                fixedKeys.add(fixedKey);
                randomKeys.add(randomKey);

                redisTemplate.opsForValue().set(
                        fixedKey,
                        "product",
                        Duration.ofSeconds(5)
                );

                int ttl=ThreadLocalRandom.current().nextInt(5,16);
                redisTemplate.opsForValue().set(
                        randomKey,
                        "product",
                        Duration.ofSeconds(ttl)
                );
                System.out.println("Random TTL: " + ttl);
            }
            printStatus(fixedKeys, randomKeys);

            Thread.sleep(6000);
            printStatus(fixedKeys, randomKeys);

            Thread.sleep(10000);
            printStatus(fixedKeys, randomKeys);

        }finally{
            redisTemplate.delete(fixedKeys);
            redisTemplate.delete(randomKeys);
        }
    }

    private void printStatus(List<String> fixedKeys,List<String> randomKeys) {
        System.out.println("--------------------");
        printGroup("Fixed", fixedKeys);
        printGroup("Random", randomKeys);

    }

    private void printGroup(String name,List<String> keys) {
        int alive=0;
        List<Long> ttls=new ArrayList<>();
        for(String key:keys){
            Long ttl=redisTemplate.getExpire(key,TimeUnit.MILLISECONDS);
            ttls.add(ttl);
            if(ttl!=null&&(ttl>=0||ttl==-1)) {
                alive++;
            }
        }

        System.out.println(name + " TTL(ms): " + ttls);
        System.out.println(name + " alive: " + alive);
    }

}
