package com.cityclean.security.model;

import com.cityclean.common.enums.DataScopeType;
import com.cityclean.common.enums.UserType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginUser {
    private Long userId;
    private Long tenantId;
    private String tenantCode;
    private String username;
    private String realName;
    private UserType userType;
    private Long employeeId;
    private Long deptId;
    private Long teamId;
    private DataScopeType dataScope;
    private Set<String> roles;
    private Set<String> permissions;
    private Set<String> features;
}
