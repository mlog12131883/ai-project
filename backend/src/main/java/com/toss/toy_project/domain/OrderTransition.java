package com.toss.toy_project.domain;

import com.toss.toy_project.domain.DeskData.*;
import java.time.LocalDate;

public final class OrderTransition {
    private OrderTransition() {}

    public static Order transition(Order order, String action, Approval approval, Guide policy, LocalDate today) {
        String before;
        String after;
        switch (action) {
            case "cancel" -> { before = "결제 완료"; after = "결제 취소 완료"; }
            case "return" -> { before = "배송 완료"; after = "반품 접수 완료"; }
            case "ship" -> { before = "결제 완료"; after = "배송 중"; }
            default -> throw new DeskException(DeskException.Kind.NOT_FOUND, "지원하지 않는 조치입니다.");
        }
        if (order.status().equals(after)) {
            return order;
        }
        if (policy != null && approval.policyVersion() != policy.version()) {
            throw new DeskException(DeskException.Kind.CONFLICT, "정책이 갱신됐습니다.");
        }
        if (!order.status().equals(before) || approval.version() != order.version()) {
            throw new DeskException(DeskException.Kind.CONFLICT, "주문 상태가 바뀌었습니다. 새 상태를 확인해 주세요.");
        }
        if ("return".equals(action)) {
            var result = ReturnPolicy.evaluate(order.status(), order.deliveredOn(), today, policy.returnDays());
            if (result.outcome() != ReturnPolicy.Outcome.ELIGIBLE) {
                throw new DeskException(DeskException.Kind.CONFLICT, result.reason());
            }
        }
        return new Order(order.id(), order.customer(), after, order.version() + 1, order.deliveredOn());
    }
}
