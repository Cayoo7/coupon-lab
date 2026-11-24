package com.example.couponlab.service;

import com.example.couponlab.entity.Activity;
import com.example.couponlab.mapper.ActivityMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class ActivityCacheService {
    private static final String KEY_PREFIX = "activity:detail:";
    private static final Duration TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final ActivityMapper activityMapper;

    public ActivityCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            ActivityMapper activityMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.activityMapper = activityMapper;
    }

    public Activity findById(Long id) {
        String key = KEY_PREFIX + id;
        String cachedJson = redisTemplate.opsForValue().get(key);

        if (cachedJson != null) {
            try {
                return objectMapper.readValue(cachedJson, Activity.class);
            } catch (JsonProcessingException exception) {
                redisTemplate.delete(key);
            }
        }

        Activity activity = activityMapper.findById(id);
        if (activity != null) {
            try {
                String json = objectMapper.writeValueAsString(activity);
                redisTemplate.opsForValue().set(key, json, TTL);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("活动缓存序列化失败", exception);
            }
        }

        return activity;
    }

    public void evict(Long id) {
        redisTemplate.delete(KEY_PREFIX + id);
    }
}
