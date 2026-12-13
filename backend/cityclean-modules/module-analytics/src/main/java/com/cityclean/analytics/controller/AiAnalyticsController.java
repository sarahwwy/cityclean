package com.cityclean.analytics.controller;

import com.cityclean.analytics.entity.AiInsightReport;
import com.cityclean.analytics.service.AiBusinessAnalyticsService;
import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.security.feature.RequireFeature;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/ai/analytics")
@RequireFeature(FeatureCode.ANALYTICS_ADVANCED)
@RequiredArgsConstructor
public class AiAnalyticsController {

    private final AiBusinessAnalyticsService aiService;

    @GetMapping("/overview")
    public Result<Map<String, Object>> overview() {
        return Result.ok(aiService.getExecutiveAnalytics());
    }

    @PostMapping("/ask")
    public Result<Map<String, Object>> ask(@RequestBody AskReq req) {
        return Result.ok(aiService.askAssistant(req.getQuestion()));
    }

    @GetMapping("/reports")
    public Result<List<AiInsightReport>> listReports() {
        return Result.ok(aiService.listReports());
    }

    @PostMapping("/reports/generate")
    public Result<AiInsightReport> generateReport() {
        return Result.ok(aiService.generateAndSaveReport());
    }

    @Data
    public static class AskReq {
        private String question;
    }
}
