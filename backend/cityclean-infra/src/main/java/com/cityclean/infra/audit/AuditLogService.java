package com.cityclean.infra.audit;

import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.model.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final OperationLogMapper operationLogMapper;

    public void record(String module, String action, String targetType, Object targetId, String detail) {
        try {
            LoginUser user = SecurityContextHelper.getCurrentUserOrNull();
            OperationLog entry = new OperationLog();
            entry.setTenantId(user != null && user.getTenantId() != null ? user.getTenantId() : 0L);
            entry.setOperatorUserId(user != null ? user.getUserId() : 0L);
            entry.setOperatorName(user != null ? user.getRealName() : "SYSTEM");
            entry.setModule(module);
            entry.setAction(action);
            entry.setTargetType(targetType);
            entry.setTargetId(targetId != null ? String.valueOf(targetId) : null);
            entry.setDetail(detail);
            operationLogMapper.insert(entry);
        } catch (Exception e) {
            log.warn("Failed to record operation audit log: {}", e.getMessage());
        }
    }
}
