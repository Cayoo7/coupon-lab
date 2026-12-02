package com.example.couponlab.controller;

import com.example.couponlab.service.RabbitProducer;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/rabbit")
public class RabbitTestController {
    private final RabbitProducer rabbitProducer;

    public RabbitTestController(RabbitProducer rabbitProducer) {
        this.rabbitProducer = rabbitProducer;
    }

    @PostMapping("/test")
    public ResponseEntity<Map<String,String>> send(
            @RequestParam String text
    ) {
        rabbitProducer.sendTestMessage(text);

        return ResponseEntity.accepted().body(Map.of("status", "message sent"));
    }
}
