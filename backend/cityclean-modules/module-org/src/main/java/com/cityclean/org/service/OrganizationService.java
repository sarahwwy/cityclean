package com.cityclean.org.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.org.entity.Department;
import com.cityclean.org.entity.Employee;
import com.cityclean.org.entity.Team;
import com.cityclean.org.mapper.DepartmentMapper;
import com.cityclean.org.mapper.EmployeeMapper;
import com.cityclean.org.mapper.TeamMapper;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.feature.TenantQuotaChecker;
import com.cityclean.security.model.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class OrganizationService {

    private final DepartmentMapper departmentMapper;
    private final TeamMapper teamMapper;
    private final EmployeeMapper employeeMapper;
    private final ObjectProvider<TenantQuotaChecker> quotaCheckerProvider;

    public List<Department> listDepartments() {
        return departmentMapper.selectList(new LambdaQueryWrapper<Department>().orderByAsc(Department::getId));
    }

    public Department createDepartment(Department dept) {
        if (!StringUtils.hasText(dept.getDeptCode())) {
            dept.setDeptCode("DEPT-" + System.currentTimeMillis() % 100000);
        }
        if (dept.getParentId() == null) dept.setParentId(0L);
        if (!StringUtils.hasText(dept.getStatus())) dept.setStatus("ACTIVE");
        departmentMapper.insert(dept);
        return dept;
    }

    public List<Team> listTeams(Long deptId) {
        LambdaQueryWrapper<Team> qw = new LambdaQueryWrapper<>();
        if (deptId != null) qw.eq(Team::getDeptId, deptId);
        return teamMapper.selectList(qw.orderByAsc(Team::getId));
    }

    public Team createTeam(Team team) {
        if (!StringUtils.hasText(team.getTeamCode())) {
            team.setTeamCode("TEAM-" + System.currentTimeMillis() % 100000);
        }
        if (!StringUtils.hasText(team.getStatus())) team.setStatus("ACTIVE");
        teamMapper.insert(team);
        return team;
    }

    public List<Employee> listEmployees(Long deptId, Long teamId, String keyword, String skill) {
        LambdaQueryWrapper<Employee> qw = new LambdaQueryWrapper<>();
        // Apply row-level Data Scope
        LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
        if (user != null) {
            DataScopeType scope = user.getDataScope();
            if (scope == DataScopeType.DEPT && user.getDeptId() != null) {
                qw.eq(Employee::getDeptId, user.getDeptId());
            } else if (scope == DataScopeType.TEAM && user.getTeamId() != null) {
                qw.eq(Employee::getTeamId, user.getTeamId());
            } else if (scope == DataScopeType.SELF) {
                qw.eq(Employee::getId, user.getEmployeeId() != null ? user.getEmployeeId() : -1L);
            }
        }
        if (deptId != null) qw.eq(Employee::getDeptId, deptId);
        if (teamId != null) qw.eq(Employee::getTeamId, teamId);
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(Employee::getFullName, keyword)
                    .or().like(Employee::getPhone, keyword)
                    .or().like(Employee::getEmpNo, keyword));
        }
        if (StringUtils.hasText(skill)) {
            qw.like(Employee::getSkillsCsv, skill);
        }
        return employeeMapper.selectList(qw.orderByDesc(Employee::getId));
    }

    public Employee getEmployeeById(Long id) {
        Employee emp = employeeMapper.selectById(id);
        if (emp == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "员工档案不存在");
        }
        return emp;
    }

    public Employee createEmployee(Employee emp) {
        TenantQuotaChecker checker = quotaCheckerProvider.getIfAvailable();
        if (checker != null) {
            checker.checkEmployeeQuota(SecurityContextHelper.getTenantId());
        }
        if (!StringUtils.hasText(emp.getEmpNo())) {
            emp.setEmpNo("EMP" + (1000 + (int) (Math.random() * 9000)));
        }
        if (!StringUtils.hasText(emp.getJobTitle())) emp.setJobTitle("保洁员");
        if (emp.getHourlyRate() == null) emp.setHourlyRate(new BigDecimal("45.00"));
        if (emp.getPieceCommissionRate() == null) emp.setPieceCommissionRate(new BigDecimal("30.00"));
        if (emp.getHireDate() == null) emp.setHireDate(LocalDate.now());
        if (!StringUtils.hasText(emp.getEmploymentStatus())) emp.setEmploymentStatus("ACTIVE");
        employeeMapper.insert(emp);
        return emp;
    }

    public Employee updateEmployee(Long id, Employee req) {
        Employee existing = getEmployeeById(id);
        if (StringUtils.hasText(req.getFullName())) existing.setFullName(req.getFullName());
        if (StringUtils.hasText(req.getPhone())) existing.setPhone(req.getPhone());
        if (StringUtils.hasText(req.getJobTitle())) existing.setJobTitle(req.getJobTitle());
        if (req.getDeptId() != null) existing.setDeptId(req.getDeptId());
        if (req.getTeamId() != null) existing.setTeamId(req.getTeamId());
        if (req.getSkillsCsv() != null) existing.setSkillsCsv(req.getSkillsCsv());
        if (req.getCertifications() != null) existing.setCertifications(req.getCertifications());
        if (req.getHourlyRate() != null) existing.setHourlyRate(req.getHourlyRate());
        if (req.getPieceCommissionRate() != null) existing.setPieceCommissionRate(req.getPieceCommissionRate());
        if (StringUtils.hasText(req.getEmploymentStatus())) existing.setEmploymentStatus(req.getEmploymentStatus());
        employeeMapper.updateById(existing);
        return existing;
    }

    public void bindUserId(Long employeeId, Long userId) {
        Employee emp = getEmployeeById(employeeId);
        emp.setUserId(userId);
        employeeMapper.updateById(emp);
    }
}
