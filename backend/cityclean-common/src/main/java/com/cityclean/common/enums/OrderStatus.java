package com.cityclean.common.enums;

import java.util.Map;
import java.util.Set;

/**
 * 家庭保洁订单 10 态完整生命周期 + 取消/退款终态
 */
public enum OrderStatus {
    PENDING_CONFIRM("待确认"),
    PENDING_QUOTE("待报价"),
    PENDING_PAYMENT("待付款"),
    PENDING_DISPATCH("待派单"),
    DISPATCHED("已派单"),
    PENDING_SERVICE("待服务"),
    IN_SERVICE("服务中"),
    PENDING_ACCEPTANCE("待验收"),
    COMPLETED("已完成"),
    SETTLED("已结算"),
    CANCELLED("已取消"),
    REFUNDED("已退款");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.ofEntries(
            Map.entry(PENDING_CONFIRM, Set.of(PENDING_QUOTE, PENDING_DISPATCH, CANCELLED)),
            Map.entry(PENDING_QUOTE, Set.of(PENDING_PAYMENT, PENDING_DISPATCH, CANCELLED)),
            Map.entry(PENDING_PAYMENT, Set.of(PENDING_DISPATCH, CANCELLED)),
            Map.entry(PENDING_DISPATCH, Set.of(DISPATCHED, CANCELLED)),
            Map.entry(DISPATCHED, Set.of(PENDING_SERVICE, PENDING_DISPATCH, IN_SERVICE, CANCELLED)),
            Map.entry(PENDING_SERVICE, Set.of(IN_SERVICE, PENDING_DISPATCH, CANCELLED)),
            Map.entry(IN_SERVICE, Set.of(PENDING_ACCEPTANCE)),
            Map.entry(PENDING_ACCEPTANCE, Set.of(COMPLETED, IN_SERVICE)),
            Map.entry(COMPLETED, Set.of(SETTLED, REFUNDED)),
            Map.entry(SETTLED, Set.of(REFUNDED)),
            Map.entry(CANCELLED, Set.of(REFUNDED)),
            Map.entry(REFUNDED, Set.of())
    );

    public boolean canTransitionTo(OrderStatus target) {
        return TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }
}
