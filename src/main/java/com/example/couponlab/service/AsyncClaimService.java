package com.example.couponlab.service;

import com.example.couponlab.dto.ClaimRequest;
import com.example.couponlab.entity.Activity;
import com.example.couponlab.entity.ClaimTask;
import com.example.couponlab.mapper.ActivityMapper;
import com.example.couponlab.mapper.ClaimTaskMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class AsyncClaimService {
    private final ActivityMapper activityMapper;
    private final ClaimTaskMapper claimTaskMapper;
    private final RabbitProducer rabbitProducer;

    public AsyncClaimService(
            ActivityMapper activityMapper,
            ClaimTaskMapper claimTaskMapper,
            RabbitProducer rabbitProducer
    ) {
        this.activityMapper = activityMapper;
        this.claimTaskMapper = claimTaskMapper;
        this.rabbitProducer = rabbitProducer;
    }

    public ClaimTask submit(Long activityId, ClaimRequest request ) {
        ClaimTask existing = claimTaskMapper.findByUserAndRequestKey(request.getUserId(), request.getRequestKey());

        if (existing != null) {
            return existing;
        }

        Activity activity = activityMapper.findById(activityId);

        if (activity == null) {
            throw new IllegalArgumentException("活动不存在");
        }

        ClaimTask task = new ClaimTask();
        task.setActivityId(activityId);
        task.setUserId(request.getUserId());
        task.setRequestKey(request.getRequestKey());

        try {
            claimTaskMapper.insert(task);
        } catch (DuplicateKeyException exception) {
            ClaimTask concurrentTask = claimTaskMapper.findByUserAndRequestKey(request.getUserId(), request.getRequestKey());

            if (concurrentTask != null) {
                return concurrentTask;
            }
            throw exception;
        }

        try {
            rabbitProducer.sendClaimTask(task.getId());
        } catch (RuntimeException exception) {
            claimTaskMapper.markFailed(task.getId(), "消息发送失败，请稍后重试");
            throw exception;
        }

        return claimTaskMapper.findById(task.getId());
    }

    public ClaimTask findById(Long taskId) {
        return claimTaskMapper.findById(taskId);
    }
}
