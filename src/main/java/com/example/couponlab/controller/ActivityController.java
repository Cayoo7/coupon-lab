package com.example.couponlab.controller;

import com.example.couponlab.dto.ClaimRequest;
import com.example.couponlab.entity.Activity;
import com.example.couponlab.service.ActivityService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.example.couponlab.dto.ActivityCreateRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import com.example.couponlab.entity.ClaimRecord;
import com.example.couponlab.entity.ClaimTask;
import com.example.couponlab.service.AsyncClaimService;

@RestController
@RequestMapping("/api/activities")
public class ActivityController {
    private final ActivityService activityService;
    private final AsyncClaimService asyncClaimService;

    public ActivityController(
            ActivityService activityService,
            AsyncClaimService asyncClaimService) {
        this.activityService = activityService;
        this.asyncClaimService = asyncClaimService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<Activity> findById(@PathVariable Long id) {
        Activity activity = activityService.findById(id);

        if (activity == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(activity);
    }

    @PostMapping
    public ResponseEntity<Activity> create(
            @Valid @RequestBody ActivityCreateRequest request) {
        Activity activity = activityService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(activity);
    }

    @PostMapping("/{id}/claims")
    public ResponseEntity<ClaimRecord> claim(
            @PathVariable Long id,
            @Valid @RequestBody ClaimRequest request) {
        ClaimRecord record = activityService.claim(id, request);
        return ResponseEntity.ok(record);
    }

    @GetMapping("/{activityId}/claims/{userId}")
    public ResponseEntity<ClaimRecord> findClaim(
            @PathVariable Long activityId,
            @PathVariable Long userId) {

        ClaimRecord record =
                activityService.findClaim(activityId, userId);

        if (record == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(record);
    }

    @PostMapping("/{id}/claims/async")
    public ResponseEntity<?> submitAsyncClaim(
            @PathVariable Long id,
            @Valid @RequestBody ClaimRequest request) {
        ClaimTask task = asyncClaimService.submit(id, request);

        return ResponseEntity.accepted().body(
                java.util.Map.of(
                        "taskId", task.getId(),
                        "status", task.getStatus()
                )
        );
    }
}
