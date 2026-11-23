package com.example.couponlab.service;

import com.example.couponlab.dto.ActivityCreateRequest;
import com.example.couponlab.dto.ClaimRequest;
import com.example.couponlab.entity.Activity;
import com.example.couponlab.entity.ClaimRecord;
import com.example.couponlab.mapper.ActivityMapper;
import com.example.couponlab.mapper.ClaimMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class ActivityService {
    private final ActivityMapper activityMapper;
    private final ClaimMapper claimMapper;
    private final ClaimTransactionService claimTransactionService;

    public ActivityService(
            ActivityMapper activityMapper,
            ClaimMapper claimMapper,
            ClaimTransactionService claimTransactionService
    ) {
        this.activityMapper = activityMapper;
        this.claimMapper = claimMapper;
        this.claimTransactionService = claimTransactionService;
    }

    public Activity findById(Long id) {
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
            return claimTransactionService.createClaim(activityId, request);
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
}