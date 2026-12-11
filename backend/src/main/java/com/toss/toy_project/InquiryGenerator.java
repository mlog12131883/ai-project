package com.toss.toy_project;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import tools.jackson.databind.json.JsonMapper;

final class InquiryGenerator {
    record Generated(String text, String source, String model) {}
    record Message(String text) {}

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    static Generated generate(InquiryModel model, OrderStore.Order order) {
        List<String> scenarios = switch (order.status()) {
            case "결제 완료" -> List.of("주문한 상품 전체를 취소하고 싶어요. 아직 출고 전이면 취소 부탁드립니다.",
                "주문한 상품은 언제 출고되나요? 배송 일정을 알고 싶어요.",
                "배송 주소를 변경하고 싶은데 출고 전에 변경할 수 있을까요?");
            case "배송 중" -> List.of("배송 중으로 나오는데 언제 받을 수 있나요? 배송 상황을 확인해 주세요.",
                "상품이 배송 중인데 취소하고 싶어요. 어떤 절차로 진행하면 되나요?",
                "상품이 배송 중인데 수령 주소를 바꿀 수 있을까요?");
            case "배송 완료" -> List.of("받은 상품을 변심으로 반품하고 싶어요. 반품 절차를 알려 주세요.",
                "받은 상품에 하자가 있어요. 어떤 자료를 보내면 확인해 주실 수 있나요?",
                "받은 상품을 교환하고 싶어요. 교환 가능한지와 비용을 알려 주세요.",
                "받은 상품을 반품하면 사용한 쿠폰도 복원되나요?");
            case "반품 접수 완료" -> List.of("반품 접수는 했는데 회수 일정은 어떻게 확인하나요?",
                "반품을 접수했어요. 환불은 어떤 순서로 진행되나요?",
                "반품할 때 함께 받은 구성품도 모두 보내야 하나요?");
            case "결제 취소 완료" -> List.of("결제 취소된 주문의 환불 진행 상태를 확인하고 싶어요.",
                "주문 취소 후 사용했던 쿠폰을 다시 사용할 수 있나요?",
                "결제가 취소됐다고 나오는데 실제 환불 여부는 어디서 확인하나요?");
            default -> List.of("주문이 현재 어떤 상태인지 확인하고 싶어요. 다음 절차를 안내해 주세요.");
        };
        String scenario = scenarios.get(ThreadLocalRandom.current().nextInt(scenarios.size()));
        String tone = List.of("정중하게", "짧고 자연스러운 채팅 말투로", "급하지만 예의를 갖춰")
            .get(ThreadLocalRandom.current().nextInt(3));
        String response = model.generate("""
            상담 데모용 가상의 고객 문의를 한국어로 만드세요. JSON 객체의 text 문자열만 반환하세요.
            주어진 문의 소재를 고객 입장에서 1~3문장, 500자 이내로 자연스럽게 바꾸세요.
            상담원의 답변, 정책 설명, 인사말 제목, 마크다운은 쓰지 마세요.
            주문 상태와 모순되는 사건을 추가하지 마세요. 날짜, 가격, 상품명, 개인정보는 만들지 마세요.
            환급·회수·교환이 완료되었다고 새로 주장하거나 처리 결과를 확정하지 마세요.
            """, "주문 상태: " + order.status() + "\n문의 소재: " + scenario + "\n말투: " + tone, true);
        if (response != null) {
            try {
                Message message = MAPPER.readValue(response, Message.class);
                if (message != null && message.text() != null && !message.text().isBlank()
                        && message.text().strip().length() <= 500) {
                    return new Generated(message.text().strip(), "로컬 AI 생성", model.name());
                }
            } catch (tools.jackson.core.JacksonException ignored) {
                // Unavailable or malformed model output uses an explicitly labelled demo example.
            }
        }
        return new Generated(scenario, "기본 예시 · AI 미사용", null);
    }
}
