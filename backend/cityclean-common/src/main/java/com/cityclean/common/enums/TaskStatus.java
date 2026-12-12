package com.cityclean.common.enums;

public enum TaskStatus {
    PENDING_ASSIGN("待派单"),
    ASSIGNED("已派单"),
    ACCEPTED("已接单"),
    IN_PROGRESS("进行中"),
    SUBMITTED("待验收"),
    COMPLETED("已完成"),
    REJECTED("需返工"),
    CANCELLED("已取消");

    private final String label;

    TaskStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
