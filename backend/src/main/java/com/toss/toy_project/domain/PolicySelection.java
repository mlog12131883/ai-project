package com.toss.toy_project.domain;

import com.toss.toy_project.domain.DeskData.Guide;
import com.toss.toy_project.domain.DeskData.Order;
import java.util.*;

public final class PolicySelection {
    private PolicySelection() {}

    public static List<Guide> select(String text, Order order, List<String> predicted, Map<String, Guide> snapshot) {
        var topics = new LinkedHashSet<String>();
        var keywords = keywordTopics(text);
        // Explicit exceptions take priority even if the model suggests a standard return.
        var exceptions = List.of("special", "incident", "defect");
        keywords.stream().filter(exceptions::contains).forEach(topics::add);
        predicted.stream().filter(exceptions::contains).forEach(topics::add);
        if (keywords.contains("payment") && containsAny(text, "부분", "일부", "하나만", "중복", "이중", "실패")) {
            topics.add("payment");
        }
        topics.addAll(predicted);
        topics.addAll(keywords);
        boolean exceptional = topics.stream().anyMatch(exceptions::contains);
        return topics.stream().map(topic -> switch (topic) {
            case "return", "cancel" -> switch (order.status()) {
                case "결제 완료" -> "cancel";
                case "배송 중", "배송 완료" -> "return";
                default -> "refund";
            };
            default -> topic;
        }).filter(id -> !exceptional || !List.of("return", "cancel").contains(id))
            .filter(snapshot::containsKey).distinct().limit(3).map(snapshot::get).toList();
    }

    private static List<String> keywordTopics(String text) {
        var topics = new ArrayList<String>();
        if (containsAny(text, "신선", "냉장", "냉동", "주문 제작", "주문제작", "맞춤", "디지털", "설치")) topics.add("special");
        if (containsAny(text, "미수령", "못 받", "못받", "분실", "누락", "파손")) topics.add("incident");
        if (containsAny(text, "하자", "불량", "오배송", "고장", "다른 상품", "계약과 다", "설명과 다")) topics.add("defect");
        if (containsAny(text, "부분 취소", "부분취소", "일부 취소", "하나만 취소", "중복 결제", "이중 결제", "결제 실패")) topics.add("payment");
        if (containsAny(text, "쿠폰", "포인트", "사은품", "배송비", "무료배송")) topics.add("benefit");
        if ((text.contains("환불") || text.contains("취소")) && containsAny(text, "언제", "상태", "진행", "안 들어", "안들어")) topics.add("refund");
        if (text.contains("교환")) topics.add("exchange");
        if (containsAny(text, "회수", "검수", "수거")) topics.add("collection");
        if (text.contains("반품") && (!topics.contains("collection") || text.contains("변심"))) topics.add("return");
        if (text.contains("환불") && !topics.contains("refund") && !topics.isEmpty()) topics.add("refund");
        if (text.contains("취소") && !topics.contains("payment") && !topics.contains("refund")) topics.add("cancel");
        if (topics.isEmpty() && text.contains("환불")) topics.add("cancel");
        if (containsAny(text, "배송 지연", "배송지", "출고", "주소", "송장", "도착")
                || text.replace("오배송", "").replace("배송비", "").replace("무료배송", "").contains("배송")) {
            topics.add("delivery");
        }
        if (containsAny(text, "가상계좌", "입금", "승인") || (topics.isEmpty() && text.contains("결제"))) topics.add("payment");
        if (containsAny(text, "품절", "재고", "옵션") || (topics.isEmpty() && text.contains("주문"))) topics.add("order");
        return topics;
    }

    private static boolean containsAny(String text, String... terms) {
        return java.util.Arrays.stream(terms).anyMatch(text::contains);
    }
}
