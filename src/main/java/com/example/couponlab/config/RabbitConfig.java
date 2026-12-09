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
import com.example.couponlab.service.ClaimTaskMessageRecoverer;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.retry.interceptor.RetryOperationsInterceptor;

@Configuration
public class RabbitConfig {
    public static final String CLAIM_QUEUE = "coupon.claim.queue";
    public static final String CLAIM_EXCHANGE = "coupon.exchange";
    public static final String CLAIM_ROUTING_KEY = "coupon.claim";

    public static final String ASYNC_CLAIM_QUEUE =
            "coupon.async.claim.v2.queue";
    public static final String ASYNC_CLAIM_ROUTING_KEY =
            "coupon.async.claim.v2";

    public static final String CLAIM_DLX =
            "coupon.async.claim.dlx";
    public static final String CLAIM_DLQ =
            "coupon.async.claim.dlq";
    public static final String CLAIM_DLQ_ROUTING_KEY =
            "coupon.async.claim.dead";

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

    /*
    @Bean
    public Queue asyncClaimQueue() {
        return QueueBuilder.durable(ASYNC_CLAIM_QUEUE).build();
    }


     */
    @Bean
    public Binding asyncClaimBinding() {
        return BindingBuilder
                .bind(asyncClaimQueue())
                .to(claimExchange())
                .with(ASYNC_CLAIM_ROUTING_KEY);
    }

    @Bean
    public Queue asyncClaimQueue() {
        return QueueBuilder.durable(ASYNC_CLAIM_QUEUE)
                .deadLetterExchange(CLAIM_DLX)
                .deadLetterRoutingKey(CLAIM_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public DirectExchange claimDeadLetterExchange() {
        return new DirectExchange(CLAIM_DLX, true, false);
    }

    @Bean
    public Queue claimDeadLetterQueue() {
        return QueueBuilder.durable(CLAIM_DLQ).build();
    }

    @Bean
    public Binding claimDeadLetterBinding() {
        return BindingBuilder.bind(claimDeadLetterQueue())
                .to(claimDeadLetterExchange())
                .with(CLAIM_DLQ_ROUTING_KEY);
    }

    @Bean
    public RetryOperationsInterceptor asyncClaimRetryInterceptor(
            ClaimTaskMessageRecoverer recoverer) {
        return RetryInterceptorBuilder.stateless()
                .maxAttempts(3)
                .backOffOptions(500, 2.0, 2000)
                .recoverer(recoverer)
                .build();
    }

    @Bean
    public SimpleRabbitListenerContainerFactory asyncClaimListenerContainerFactory(
            ConnectionFactory connectionFactory,
            RetryOperationsInterceptor asyncClaimRetryInterceptor) {
        SimpleRabbitListenerContainerFactory factory =
                new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setAdviceChain(asyncClaimRetryInterceptor);
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

}
