package com.cityclean.common.enums;

public enum TaskSourceType {
    HOME_ORDER("家庭订单"),
    COMMERCIAL_PLAN("商业周期计划"),
    QUALITY_RECTIFICATION("质量整改"),
    EQUIPMENT_MAINTENANCE("设备维护");

    private final String label;

    TaskSourceType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
