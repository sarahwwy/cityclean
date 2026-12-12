package com.cityclean.org.controller;

import com.cityclean.common.api.Result;
import com.cityclean.org.entity.Department;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.entity.Team;
import com.cityclean.org.service.OrganizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tenant/org")
@RequiredArgsConstructor
public class OrgController {

    private final OrganizationService organizationService;

    @GetMapping("/departments")
    public Result<List<Department>> listDepartments() {
        return Result.ok(organizationService.listDepartments());
    }

    @PostMapping("/departments")
    @PreAuthorize("hasAuthority('org:manage')")
    public Result<Department> createDepartment(@RequestBody Department dept) {
        return Result.ok(organizationService.createDepartment(dept));
    }

    @GetMapping("/teams")
    public Result<List<Team>> listTeams(@RequestParam(required = false) Long deptId) {
        return Result.ok(organizationService.listTeams(deptId));
    }

    @PostMapping("/teams")
    @PreAuthorize("hasAuthority('org:manage')")
    public Result<Team> createTeam(@RequestBody Team team) {
        return Result.ok(organizationService.createTeam(team));
    }

    @GetMapping("/employees")
    public Result<List<Employee>> listEmployees(@RequestParam(required = false) Long deptId,
                                                @RequestParam(required = false) Long teamId,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String skill) {
        return Result.ok(organizationService.listEmployees(deptId, teamId, keyword, skill));
    }

    @PostMapping("/employees")
    @PreAuthorize("hasAuthority('org:manage')")
    public Result<Employee> createEmployee(@RequestBody Employee employee) {
        return Result.ok(organizationService.createEmployee(employee));
    }

    @PutMapping("/employees/{id}")
    @PreAuthorize("hasAuthority('org:manage')")
    public Result<Employee> updateEmployee(@PathVariable Long id, @RequestBody Employee employee) {
        return Result.ok(organizationService.updateEmployee(id, employee));
    }
}
