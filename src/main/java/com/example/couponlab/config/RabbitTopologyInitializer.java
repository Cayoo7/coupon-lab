package com.example.couponlab.config;

import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.stereotype.Component;


@Component
public class RabbitTopologyInitializer implements ApplicationRunner {
    private final RabbitAdmin rabbitAdmin;

    public RabbitTopologyInitializer(RabbitAdmin rabbitAdmin) {
        this.rabbitAdmin = rabbitAdmin;
    }

    @Override
    public void run(ApplicationArguments args) {
        rabbitAdmin.initialize();
    }
}
