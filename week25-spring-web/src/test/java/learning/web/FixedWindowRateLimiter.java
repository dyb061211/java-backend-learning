package learning.web;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
import java.util.List;

public class FixedWindowRateLimiter {
    private final StringRedisTemplate redisTemplate;

    private static final DefaultRedisScript<Long> SCRIPT=new DefaultRedisScript<>("""
            local count=redis.call('INCR',KEYS[1])
            if count==1 then
                redis.call('EXPIRE',KEYS[1],ARGV[1])
            end
            if count<=tonumber(ARGV[2]) then
                return 1
            end
            return 0
            """,Long.class);

    public FixedWindowRateLimiter(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean tryAcquire(String userId) {
        String key = "w28:test:limit:" + userId;
        Long result=redisTemplate.execute(
                SCRIPT,
                List.of(key),
                "10",
                "5"
        );
        if(result==null) {
            throw new IllegalStateException("Rate limiter returned null");
        }
        return result==1L;
    }


}
