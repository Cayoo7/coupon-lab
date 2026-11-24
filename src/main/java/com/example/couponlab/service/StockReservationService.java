package com.example.couponlab.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class StockReservationService {
    private static final String KEY_PREFIX = "coupon:stock:";

    private static final DefaultRedisScript<Long> RESERVE_SCRIPT;

    static {
        RESERVE_SCRIPT = new DefaultRedisScript<>();
        RESERVE_SCRIPT.setResultType(Long.class);
        RESERVE_SCRIPT.setScriptText("""
                local stock = redis.call('GET', KEYS[1])
                if not stock then
                    stock = ARGV[1]
                    redis.call('SET', KEYS[1], stock)
                end

                if tonumber(stock) <= 0 then
                    return 0
                end

                redis.call('DECR', KEYS[1])
                return 1
                """);
    }

    private final StringRedisTemplate redisTemplate;

    public StockReservationService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public boolean reserve(Long activityId, Integer initialStock) {
        Long result = redisTemplate.execute(
                RESERVE_SCRIPT,
                List.of(KEY_PREFIX + activityId),
                initialStock.toString()
        );

        return Long.valueOf(1L).equals(result);
    }

    public void restore(Long activityId) {
        redisTemplate.opsForValue().increment(KEY_PREFIX + activityId);
    }

    public String keyFor(Long activityId) {
        return KEY_PREFIX + activityId;
    }
}