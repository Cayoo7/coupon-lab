package com.example.couponlab.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;

@Configuration
public class RabbitConfig {
    public static final String CLAIM_QUEUE = "coupon.claim.queue";
    public static final String CLAIM_EXCHANGE = "coupon.exchange";
    public static final String CLAIM_ROUTING_KEY = "coupon.claim";
    public static final String ASYNC_CLAIM_QUEUE =
            "coupon.async.claim.queue";
    public static final String ASYNC_CLAIM_ROUTING_KEY =
            "coupon.async.claim";

    @Bean
    public Queue claimQueue() {
        return QueueBuilder.durable(CLAIM_QUEUE).build();
    }

    @Bean
    public DirectExchange claimExchange() {
        return new DirectExchange(CLAIM_EXCHANGE, true, false);
    }

    @Bean
    public Binding claimBinding() {
        return BindingBuilder
                .bind(claimQueue())
                .to(claimExchange())
                .with(CLAIM_ROUTING_KEY);
    }

    @Bean
    public RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    @Bean
    public Queue asyncClaimQueue() {
        return QueueBuilder.durable(ASYNC_CLAIM_QUEUE).build();
    }

    @Bean
    public Binding asyncClaimBinding() {
        return BindingBuilder
                .bind(asyncClaimQueue())
                .to(claimExchange())
                .with(ASYNC_CLAIM_ROUTING_KEY);
    }

}
