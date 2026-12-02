package com.example.couponlab.service;

import com.example.couponlab.config.RabbitConfig;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

@Service
public class RabbitProducer {
    private final RabbitTemplate rabbitTemplate;

    public RabbitProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void sendTestMessage(String text) {
        rabbitTemplate.convertAndSend(
                RabbitConfig.CLAIM_EXCHANGE,
                RabbitConfig.CLAIM_ROUTING_KEY,
                text
        );
    }

    public void sendClaimTask(Long taskId) {
        rabbitTemplate.convertAndSend(
                RabbitConfig.CLAIM_EXCHANGE,
                RabbitConfig.ASYNC_CLAIM_ROUTING_KEY,
                taskId.toString()
        );
    }
}
