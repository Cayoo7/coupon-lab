package com.example.couponlab.service;

import com.example.couponlab.dto.ActivityCreateRequest;
import com.example.couponlab.dto.ClaimRequest;
import com.example.couponlab.entity.Activity;
import com.example.couponlab.entity.ClaimRecord;
import com.example.couponlab.mapper.ActivityMapper;
import com.example.couponlab.mapper.ClaimMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;

@Service
public class ActivityService {
    private final ActivityMapper activityMapper;
    private final ClaimMapper claimMapper;
    private final ClaimTransactionService claimTransactionService;
    private final ActivityCacheService activityCacheService;

    @Value("${app.cache.activity.enabled:false}")
    private boolean activityCacheEnabled;

    @Value("${app.claim.stock-strategy:mysql}")
    private String stockStrategy;

    private final StockReservationService stockReservationService;

    public ActivityService(
            ActivityMapper activityMapper,
            ClaimMapper claimMapper,
            ClaimTransactionService claimTransactionService,
            ActivityCacheService activityCacheService,
            StockReservationService stockReservationService
    ) {
        this.activityMapper = activityMapper;
        this.claimMapper = claimMapper;
        this.claimTransactionService = claimTransactionService;
        this.activityCacheService = activityCacheService;
        this.stockReservationService = stockReservationService;
    }

    public Activity findById(Long id) {
        if (activityCacheEnabled) {
            return activityCacheService.findById(id);
        }
        return activityMapper.findById(id);
    }


    public Activity create(ActivityCreateRequest request) {
        if (!request.getEndAt().isAfter(request.getStartAt())) {
            throw new IllegalArgumentException("结束时间必须晚于开始时间");
        }

        Activity activity = new Activity();
        activity.setName(request.getName());
        activity.setTotalStock(request.getTotalStock());
        activity.setRemainingStock(request.getTotalStock());
        activity.setStartAt(request.getStartAt());
        activity.setEndAt(request.getEndAt());

        activityMapper.insert(activity);
        return activity;
    }

    public ClaimRecord findClaim(Long activityId, Long userId) {
        return claimMapper.findByActivityAndUser(activityId,userId);
    }

    public ClaimRecord claim(Long activityId, ClaimRequest request) {
        ClaimRecord existing = claimMapper.findByUserAndRequestKey(
                request.getUserId(),
                request.getRequestKey()
        );

        if (existing != null) {
            if (!existing.getActivityId().equals(activityId)) {
                throw new IllegalArgumentException(
                        "同一个请求编号不能用于不同活动"
                );
            }

            return existing;
        }

        try {
            ClaimRecord record = createClaimByStrategy(activityId, request);
            // 领取成功后库存发生变化，清除活动详情缓存
            if (activityCacheEnabled) {
                activityCacheService.evict(activityId);
            }

            return record;
        } catch (DuplicateKeyException exception) {
            // 并发重试时，另一个事务可能刚刚写入了相同请求编号。
            ClaimRecord concurrentResult = claimMapper.findByUserAndRequestKey(
                    request.getUserId(),
                    request.getRequestKey()
            );

            if (concurrentResult != null && concurrentResult.getActivityId().equals(activityId)) {
                return concurrentResult;
            }
            // 例如用户已用另一个请求编号领取过，仍按重复领取处理。
            throw exception;
        }
    }

    private ClaimRecord createClaimByStrategy(
            Long activityId,
            ClaimRequest request
    ) {
        if ("mysql".equalsIgnoreCase(stockStrategy)) {
            return claimTransactionService.createClaim(activityId, request);
        }

        if ("redis-lua".equalsIgnoreCase(stockStrategy)
                || "redis-lua-sync".equalsIgnoreCase(stockStrategy)) {

            Activity activity = activityMapper.findById(activityId);

            if (activity == null) {
                throw new IllegalStateException("活动不存在");
            }

            LocalDateTime now = LocalDateTime.now();
            if (now.isBefore(activity.getStartAt())
                    || !now.isBefore(activity.getEndAt())) {
                throw new IllegalStateException("活动未开放或已结束");
            }

            boolean reserved = stockReservationService.reserve(
                    activityId,
                    activity.getRemainingStock()
            );

            if (!reserved) {
                throw new IllegalStateException("库存不足");
            }

            try {
                if ("redis-lua-sync".equalsIgnoreCase(stockStrategy)) {
                    // Redis 预扣成功后，事务内同时扣 MySQL 库存并写领取记录
                    return claimTransactionService.createClaim(activityId, request);
                }

                // Redis-only 组：Redis 扣库存，MySQL 只保存领取记录
                return claimTransactionService.createClaimRecord(activityId, request);
            } catch (RuntimeException exception) {
                // 数据库事务失败时补回 Redis 预扣库存
                stockReservationService.restore(activityId);
                throw exception;
            }
        }
        throw new IllegalStateException(
                "未知库存策略：" + stockStrategy
        );
    }
}
