package com.cityclean.common.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或令牌已失效"),
    FORBIDDEN(403, "无访问权限"),
    FEATURE_NOT_ENABLED(4031, "当前企业套餐未开通此功能模块"),
    TENANT_DISABLED(4032, "企业租户已停用或订阅已过期"),
    QUOTA_EXCEEDED(4033, "已超出当前套餐配额上限，请升级套餐或增购配额"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "业务状态或排班冲突"),
    INTERNAL_ERROR(500, "系统内部错误");

    private final int code;
    private final String defaultMessage;

    ErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }
}
