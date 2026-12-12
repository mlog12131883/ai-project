package com.toss.toy_project.adapter.out.file;

import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;


import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.core.io.ClassPathResource;

final class PolicyCatalog {
    private PolicyCatalog() {}

    static List<Guide> load() throws IOException {
        return List.of(
            guide("order", "주문 접수·변경·품절", "주문 상품과 약정한 공급 일정을 확인해 안내해 드리겠습니다."),
            guide("payment", "결제 수단·중복 결제·부분 취소", "결제 승인 내역과 주문 연결 상태를 확인해 드리겠습니다."),
            guide("cancel", "출고 전 결제 취소", "주문 상태와 취소 가능 여부를 확인해 안내해 드리겠습니다."),
            guide("delivery", "배송 일정·주소 변경·지연", "출고 상태와 약정한 배송 일정을 확인해 안내해 드리겠습니다."),
            guide("incident", "미수령·분실·누락·배송 파손", "배송 기록과 상품 상태를 확인해 처리 방법을 안내해 드리겠습니다."),
            guide("return", "배송 완료 주문 변심 반품", "반품 사유와 요청일을 확인해 회수 절차를 안내해 드리겠습니다."),
            guide("defect", "하자·오배송·계약 불일치", "상품 상태와 수령일, 문제를 확인하신 날짜를 확인해 처리 방법을 안내해 드리겠습니다."),
            guide("exchange", "교환·재배송·재고 부족", "교환 사유와 재고를 확인한 뒤 가능한 방법과 비용을 안내해 드리겠습니다."),
            guide("collection", "반품 회수·검수·비용 분쟁", "회수 진행 상황과 반환받은 날짜를 확인해 다음 절차를 안내해 드리겠습니다."),
            guide("refund", "환불 진행·지연·결제 수단별 확인", "취소 요청과 환급 처리 단계를 확인해 안내해 드리겠습니다."),
            guide("benefit", "쿠폰·포인트·사은품·배송비", "주문 당시 혜택 조건과 취소 범위를 확인해 금액을 안내해 드리겠습니다."),
            guide("special", "신선식품·주문 제작·설치·디지털 상품", "상품 유형과 사전 안내 내용을 확인해 적용 가능한 절차를 안내해 드리겠습니다.")
        );
    }

    private static Guide guide(String id, String title, String reply) throws IOException {
        String policy = new ClassPathResource("policies/" + id + ".md")
            .getContentAsString(StandardCharsets.UTF_8);
        List<String> steps = switch (id) {
            case "cancel" -> List.of("주문 목록에서 대상 주문을 선택하고 상품·결제 상태를 확인하세요.",
                "고객이 전액 취소를 요청했고 결제 완료 상태인지 확인하세요.",
                "결제 취소 버튼을 누르고 확인 창에서 승인하세요. 실제 PG 연동이 아닌 모의 처리입니다.",
                "처리 이력과 결제 상태를 확인하세요. 실제 카드 환급 완료로 안내하지 마세요.");
            case "return" -> List.of("대상 주문의 배송 완료일과 고객의 반품 사유·요청일을 확인하세요.",
                "일반 변심에만 기한 판정을 참고하세요. 하자·오배송·예외 조건은 해당 장을 확인하세요.",
                "일반 변심 접수 가능 판정과 고객 요청을 확인한 뒤 변심 반품 접수 버튼으로 승인하세요.",
                "처리 이력에서 접수 기록을 확인하세요. 회수 예약과 환급은 별도 확인이 필요합니다.");
            default -> List.of("주문 목록에서 대상 주문을 선택하고 상품·결제·처리 이력을 확인하세요.",
                "정책서에서 해당 장과 적용 버전을 열고 누락된 자료를 고객 또는 담당자에게 확인하세요.",
                "답변 초안을 검토·수정한 뒤 복사하세요. 외부 고객에게 자동 발송되지는 않습니다.",
                "이 장의 교환·주소 수정·회수·부분 환불 등은 현재 화면에서 실행할 수 없으므로 담당자 확인이 필요합니다.");
        };
        return new Guide(id, title, policy, steps, reply, 1,
            "return".equals(id) ? ReturnPolicy.DEFAULT_DAYS : null);
    }
}
