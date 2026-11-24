package com.example.couponlab.service;

import com.example.couponlab.dto.ClaimRequest;
import com.example.couponlab.entity.ClaimRecord;
import com.example.couponlab.mapper.ActivityMapper;
import com.example.couponlab.mapper.ClaimMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimTransactionService {
    private final ActivityMapper activityMapper;
    private final ClaimMapper claimMapper;

    public ClaimTransactionService(
            ActivityMapper activityMapper,
            ClaimMapper claimMapper) {
        this.activityMapper = activityMapper;
        this.claimMapper = claimMapper;
    }

    @Transactional
    public ClaimRecord createClaim(Long activityId, ClaimRequest request) {
        int updated = activityMapper.decreaseStock(activityId);

        if (updated == 0) {
            throw new IllegalStateException("活动不存在、未开放或库存不足");
        }

        claimMapper.insert(
                activityId,
                request.getUserId(),
                request.getRequestKey()
        );

        return claimMapper.findByActivityAndUser(
                activityId,
                request.getUserId()
        );
    }

    @Transactional
    public ClaimRecord createClaimRecord(
            Long activityId,
            ClaimRequest request) {
        claimMapper.insert(
                activityId,
                request.getUserId(),
                request.getRequestKey()
        );

        return claimMapper.findByActivityAndUser(
                activityId,
                request.getUserId()
        );
    }
}
