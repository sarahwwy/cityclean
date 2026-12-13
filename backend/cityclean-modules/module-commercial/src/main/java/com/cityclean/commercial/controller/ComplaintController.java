package com.cityclean.commercial.controller;

import com.cityclean.commercial.entity.CustomerComplaint;
import com.cityclean.commercial.service.ComplaintService;
import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.security.feature.RequireFeature;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/tenant/complaints")
@RequireFeature(FeatureCode.CRM)
@RequiredArgsConstructor
public class ComplaintController {

    private final ComplaintService complaintService;

    @GetMapping
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) String status,
                                                  @RequestParam(required = false) String severity) {
        return Result.ok(complaintService.listComplaints(status, severity));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('complaint:manage')")
    public Result<Map<String, Object>> create(@RequestBody ComplaintService.CreateComplaintReq req) {
        return Result.ok(complaintService.createComplaint(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('complaint:manage')")
    public Result<CustomerComplaint> update(@PathVariable Long id,
                                            @RequestBody ComplaintService.ResolveComplaintReq req) {
        return Result.ok(complaintService.updateComplaintStatus(id, req));
    }
}
