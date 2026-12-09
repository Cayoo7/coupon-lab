package com.example.couponlab.service;

import com.example.couponlab.config.RabbitConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import com.example.couponlab.dto.ClaimRequest;
import com.example.couponlab.entity.ClaimTask;
import com.example.couponlab.mapper.ClaimTaskMapper;
import org.springframework.beans.factory.annotation.Value;

@Component
public class RabbitConsumer {
    private final ClaimTaskMapper claimTaskMapper;
    private final ActivityService activityService;
    private final boolean retryTestEnabled;

    public RabbitConsumer(
            ClaimTaskMapper claimTaskMapper,
            ActivityService activityService,
            @Value("${app.claim.retry-test.enabled:false}")
            boolean retryTestEnabled
    ) {
        this.claimTaskMapper = claimTaskMapper;
        this.activityService = activityService;
        this.retryTestEnabled = retryTestEnabled;
    }

    @RabbitListener(queues = RabbitConfig.CLAIM_QUEUE)
    public void receive(String message) {
        System.out.println("RabbitMQ 收到消息：" + message);
    }

    /*
    @RabbitListener(queues = RabbitConfig.ASYNC_CLAIM_QUEUE)
    public void processClaimTask(String taskIdText) {
        Long taskId = Long.valueOf(taskIdText);
        ClaimTask task = claimTaskMapper.findById(taskId);

        if (task == null || !"PENDING".equals(task.getStatus())) {
            return;
        }

        if (claimTaskMapper.markProcessing(taskId) == 0) {
            return;
        }

        try {
            ClaimRequest request = new ClaimRequest();
            request.setUserId(task.getUserId());
            request.setRequestKey(task.getRequestKey());

            activityService.claim(task.getActivityId(), request);
            claimTaskMapper.markSuccess(taskId);
        } catch (RuntimeException exception) {
            String message = exception.getMessage();
            if (message == null || message.isBlank()) {
                message = "领取处理失败";
            }
            claimTaskMapper.markFailed(taskId, message);
        }
    }
     */

    @RabbitListener(
            queues = RabbitConfig.ASYNC_CLAIM_QUEUE,
            containerFactory = "asyncClaimListenerContainerFactory"
    )
    public void processClaimTask(String taskIdText) {
        Long taskId = Long.valueOf(taskIdText);
        ClaimTask task = claimTaskMapper.findById(taskId);

        if (task == null || "SUCCESS".equals(task.getStatus()) || "FAILED".equals(task.getStatus())) {
            return;
        }

        // 首次投递时从 PENDING 改为 PROCESSING。
        // 重试时状态可能已经是 PROCESSING，此时继续处理。
        if ("PENDING".equals(task.getStatus()) && claimTaskMapper.markProcessing(taskId) == 0) {
            return;
        }

        try {
            ClaimRequest request = new ClaimRequest();
            request.setUserId(task.getUserId());
            request.setRequestKey(task.getRequestKey());

            if (retryTestEnabled && task.getRequestKey().startsWith("retry-test-")) {
                throw new RuntimeException("模拟系统异常：用于验证重试和 DLQ");
            }

            activityService.claim(task.getActivityId(), request);
            claimTaskMapper.markSuccess(taskId);
        } catch (IllegalStateException
                 | org.springframework.dao.DuplicateKeyException
                 | IllegalArgumentException exception) {
            // 库存不足、重复领取、非法业务请求属于确定的业务失败，不重试。
            claimTaskMapper.markFailed(
                    taskId,
                    safeMessage(exception)
            );
        } catch (RuntimeException exception) {
            // 数据库连接等暂时性系统错误交给 RabbitMQ 重试。
            throw exception;
        }
    }

    private String safeMessage(Exception exception) {
        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            message = "领取处理失败";
        }

        return message.length() > 500 ? message.substring(0,500) : message;
    }
}
