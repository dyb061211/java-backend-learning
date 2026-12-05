package learning.web;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

public class SimpleRedisLock {
    private final StringRedisTemplate redisTemplate;

    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT=new DefaultRedisScript<>("""
            if redis.call('GET',KEYS[1])==ARGV[1] then
                return redis.call('DEL',KEYS[1])
            end
            return 0
            """,Long.class);

    public SimpleRedisLock(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public String tryLock(String key,Duration leaseTime) {
        String token=UUID.randomUUID().toString();
        Boolean acquired=redisTemplate.opsForValue().setIfAbsent(key,token,leaseTime);
        if(Boolean.TRUE.equals(acquired)){
            return token;
        }
        return null;
    }

    public boolean unLock(String key,String token){
        Long result=redisTemplate.execute(UNLOCK_SCRIPT,List.of(key),token);
        return Long.valueOf(1L).equals(result);
    }
}
