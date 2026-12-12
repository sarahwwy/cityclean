package com.cityclean.crm.controller;

import com.cityclean.common.api.Result;
import com.cityclean.common.enums.FeatureCode;
import com.cityclean.crm.entity.Customer;
import com.cityclean.crm.entity.ServiceLocation;
import com.cityclean.crm.service.CustomerService;
import com.cityclean.security.feature.RequireFeature;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tenant/customers")
@RequireFeature(FeatureCode.CRM)
@RequiredArgsConstructor
public class CustomerController {

    private final CustomerService customerService;

    @GetMapping
    public Result<List<Customer>> list(@RequestParam(required = false) String type,
                                       @RequestParam(required = false) String keyword) {
        return Result.ok(customerService.listCustomers(type, keyword));
    }

    @GetMapping("/{id}")
    public Result<Customer> get(@PathVariable Long id) {
        return Result.ok(customerService.getCustomer(id));
    }

    @PostMapping
    @PreAuthorize("hasAuthority('crm:manage')")
    public Result<Customer> create(@RequestBody Customer customer) {
        return Result.ok(customerService.createCustomer(customer));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('crm:manage')")
    public Result<Customer> update(@PathVariable Long id, @RequestBody Customer customer) {
        return Result.ok(customerService.updateCustomer(id, customer));
    }

    @GetMapping("/{id}/locations")
    public Result<List<ServiceLocation>> listLocations(@PathVariable Long id) {
        return Result.ok(customerService.listLocations(id));
    }

    @PostMapping("/{id}/locations")
    @PreAuthorize("hasAuthority('crm:manage')")
    public Result<ServiceLocation> addLocation(@PathVariable Long id, @RequestBody ServiceLocation loc) {
        return Result.ok(customerService.addLocation(id, loc));
    }
}
