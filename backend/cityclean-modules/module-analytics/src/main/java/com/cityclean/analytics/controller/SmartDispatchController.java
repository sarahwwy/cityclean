package com.cityclean.analytics.controller;

import com.cityclean.analytics.service.SmartDispatchService;
import com.cityclean.common.api.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/dispatch")
@RequiredArgsConstructor
public class SmartDispatchController {

    private final SmartDispatchService smartDispatchService;

    @GetMapping("/recommend/home-order/{orderId}")
    public Result<Map<String, Object>> recommendForHomeOrder(@PathVariable Long orderId) {
        return Result.ok(smartDispatchService.recommendForHomeOrder(orderId));
    }

    @GetMapping("/recommend/task/{taskId}")
    public Result<Map<String, Object>> recommendForTask(@PathVariable Long taskId) {
        return Result.ok(smartDispatchService.recommendForTask(taskId));
    }

    @PostMapping("/recommend/preview")
    public Result<Map<String, Object>> recommendPreview(@RequestBody SmartDispatchService.RecommendRequest req) {
        return Result.ok(smartDispatchService.recommend(req));
    }
}
