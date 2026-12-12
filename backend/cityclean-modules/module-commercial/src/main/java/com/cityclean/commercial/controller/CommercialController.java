package com.cityclean.commercial.controller;

import com.cityclean.commercial.entity.*;
import com.cityclean.commercial.service.CommercialService;
import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.security.feature.RequireFeature;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/commercial")
@RequireFeature(FeatureCode.COMMERCIAL_CLEANING)
@RequiredArgsConstructor
public class CommercialController {

    private final CommercialService commercialService;

    @GetMapping("/contracts")
    public Result<List<Map<String, Object>>> listContracts() {
        return Result.ok(commercialService.listContracts());
    }

    @PostMapping("/contracts")
    @PreAuthorize("hasAuthority('commercial:manage')")
    public Result<ServiceContract> createContract(@RequestBody ServiceContract req) {
        return Result.ok(commercialService.createContract(req));
    }

    @GetMapping("/projects")
    public Result<List<Map<String, Object>>> listProjects(@RequestParam(required = false) Long contractId) {
        return Result.ok(commercialService.listProjects(contractId));
    }

    @PostMapping("/projects")
    @PreAuthorize("hasAuthority('commercial:manage')")
    public Result<CleaningProject> createProject(@RequestBody CleaningProject req) {
        return Result.ok(commercialService.createProject(req));
    }

    @GetMapping("/projects/{id}/summary")
    public Result<Map<String, Object>> projectSummary(@PathVariable Long id) {
        return Result.ok(commercialService.getProjectMonthlySummary(id));
    }

    @GetMapping("/sites")
    public Result<List<ProjectSite>> listSites(@RequestParam(required = false) Long projectId) {
        return Result.ok(commercialService.listSites(projectId));
    }

    @PostMapping("/sites")
    @PreAuthorize("hasAuthority('commercial:manage')")
    public Result<ProjectSite> createSite(@RequestBody ProjectSite req) {
        return Result.ok(commercialService.createSite(req));
    }

    @GetMapping("/plans")
    public Result<List<ServicePlan>> listPlans(@RequestParam(required = false) Long projectId) {
        return Result.ok(commercialService.listPlans(projectId));
    }

    @PostMapping("/plans")
    @PreAuthorize("hasAuthority('commercial:manage')")
    public Result<ServicePlan> createPlan(@RequestBody ServicePlan req) {
        return Result.ok(commercialService.createPlan(req));
    }

    @PostMapping("/plans/generate-tasks")
    @PreAuthorize("hasAuthority('commercial:manage') or hasAuthority('task:dispatch')")
    public Result<Map<String, Object>> generateTasks(
            @RequestParam(required = false) Long planId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(defaultValue = "3") int days) {
        return Result.ok(commercialService.generateTasksForRange(planId, startDate, days));
    }

    @GetMapping("/inspections")
    public Result<List<InspectionRecord>> listInspections(@RequestParam(required = false) Long projectId) {
        return Result.ok(commercialService.listInspections(projectId));
    }

    @PostMapping("/inspections")
    @PreAuthorize("hasAuthority('quality:inspect')")
    public Result<Map<String, Object>> createInspection(@RequestBody CommercialService.CreateInspectionReq req) {
        return Result.ok(commercialService.createInspection(req));
    }

    @GetMapping("/rectifications")
    public Result<List<Rectification>> listRectifications(@RequestParam(required = false) Long projectId,
                                                          @RequestParam(required = false) String status) {
        return Result.ok(commercialService.listRectifications(projectId, status));
    }

    @PostMapping("/rectifications/{id}/recheck")
    @PreAuthorize("hasAuthority('quality:inspect')")
    public Result<Rectification> recheck(@PathVariable Long id, @RequestBody RecheckReq req) {
        return Result.ok(commercialService.recheckRectification(id, Boolean.TRUE.equals(req.getPassed()), req.getComment()));
    }

    @Data
    public static class RecheckReq {
        private Boolean passed;
        private String comment;
    }
}
