package com.toss.toy_project.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public final class ReturnPolicy {
    public static final int DEFAULT_DAYS = 7;

    public enum Outcome { ELIGIBLE, EXPIRED, REVIEW, NOT_DELIVERED }

    public record Decision(Outcome outcome, String label, String reason, String draft) {}

    public static Decision evaluate(String status, LocalDate deliveredOn, LocalDate assessedOn, int days) {
        if (!"배송 완료".equals(status)) {
            return new Decision(Outcome.NOT_DELIVERED, "배송 상태 확인",
                "배송 완료 상태에서 변심 반품을 접수할 수 있습니다.", "배송 상태를 확인한 뒤 반품 절차를 안내해 드리겠습니다.");
        }
        if (deliveredOn == null || deliveredOn.isAfter(assessedOn)) {
            return new Decision(Outcome.REVIEW, "확인 필요", "배송 완료일을 확인해 주세요.",
                "배송 완료일을 확인한 뒤 반품 가능 여부를 안내해 드리겠습니다.");
        }
        long elapsed = ChronoUnit.DAYS.between(deliveredOn, assessedOn);
        String reason = "배송 완료 후 " + elapsed + "일 경과 · 접수 기한 " + days + "일";
        if (elapsed <= days) {
            return new Decision(Outcome.ELIGIBLE, "접수 가능", reason,
                "배송 완료 후 " + days + "일 이내로, 변심 반품을 접수할 수 있습니다.");
        }
        return new Decision(Outcome.EXPIRED, "기간 초과", reason,
            "배송 완료 후 " + days + "일이 지나 변심 반품 접수 기간이 종료되었습니다. 다른 반품 사유가 있다면 확인해 드리겠습니다.");
    }
}
