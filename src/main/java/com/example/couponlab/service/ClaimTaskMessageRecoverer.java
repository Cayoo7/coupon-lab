package com.example.couponlab.service;

import com.example.couponlab.mapper.ClaimTaskMapper;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Component
public class ClaimTaskMessageRecoverer implements MessageRecoverer {
    private final ClaimTaskMapper claimTaskMapper;

    public ClaimTaskMessageRecoverer(ClaimTaskMapper claimTaskMapper) {
        this.claimTaskMapper = claimTaskMapper;
    }

    @Override
    public void recover(Message message, Throwable cause) {
        String body = new String(
                message.getBody(),
                StandardCharsets.UTF_8
        );

        try {
            long taskId = Long.parseLong(body);
            String reason = "系统异常，自动重试耗尽："
                    + cause.getClass().getSimpleName();

            claimTaskMapper.markFailed(taskId, reason);
        } catch (NumberFormatException ignored) {
            // 消息体不是任务 ID 时仍送入死信队列，供排查。
        }

        throw new AmqpRejectAndDontRequeueException(
                "领取任务重试耗尽，转入死信队列",
                cause
        );
    }
}
