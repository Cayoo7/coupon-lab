package com.example.couponlab.controller;

import com.example.couponlab.entity.ClaimTask;
import com.example.couponlab.service.AsyncClaimService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/claim-tasks")
public class ClaimTaskController {
    private final AsyncClaimService asyncClaimService;

    public ClaimTaskController(AsyncClaimService asyncClaimService) {
        this.asyncClaimService = asyncClaimService;
    }

    @GetMapping("/{taskId}")
    public ResponseEntity<ClaimTask> findById(@PathVariable Long taskId) {
        ClaimTask task = asyncClaimService.findById(taskId);
        if (task == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(task);
    }
}
