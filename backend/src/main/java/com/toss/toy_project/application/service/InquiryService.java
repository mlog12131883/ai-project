package com.toss.toy_project.application.service;

import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;
import com.toss.toy_project.application.port.in.*;
import com.toss.toy_project.application.port.out.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

public final class InquiryService implements InquiryUseCase {
    private final InquiryAI model;
    private final OrderRepository orderStore;
    private final PolicyService policies;
    private final Clock clock;
    private final List<Ticket> inbox = new ArrayList<>();

    public InquiryService(InquiryAI model, OrderRepository orderStore, PolicyService policies, Clock clock) {
        this.model = model;
        this.orderStore = orderStore;
        this.policies = policies;
        this.clock = clock;
    }

    public synchronized List<Ticket> inbox() {
        return List.copyOf(inbox.reversed());
    }

    public Ticket receive(Inquiry inquiry) {
        Order order = orderStore.find(inquiry.orderId());
        LocalDate assessedOn = LocalDate.now(clock);
        Ticket ticket = new Ticket(java.util.UUID.randomUUID().toString(), inquiry, recommend(inquiry.text(), order, assessedOn));
        synchronized (this) {
            inbox.add(ticket);
            if (ticket.review().guide() != null && "return".equals(ticket.review().guide().id())) {
                policies.recordCase(new ReturnCase("접수 문의 · " + order.id(), order, assessedOn));
            }
        }
        return ticket;
    }

    public Generated generateInquiry(GenerateInquiry request) {
        if (request.orderId() == null || request.orderId().isBlank()) {
            throw new DeskException(DeskException.Kind.BAD_REQUEST, "문의 생성에 사용할 주문을 선택해 주세요.");
        }
        return InquiryGenerator.generate(model, orderStore.find(request.orderId()));
    }

    public Recommendation recommend(Inquiry inquiry) {
        return recommend(inquiry.text(), orderStore.find(inquiry.orderId()), LocalDate.now(clock));
    }

    private Recommendation recommend(String text, Order order, LocalDate assessedOn) {
        if (text == null || text.isBlank() || text.length() > 2000) {
            throw new DeskException(DeskException.Kind.BAD_REQUEST, "문의 내용을 입력해 주세요.");
        }
        var predictions = model.classify(text);
        var snapshot = policies.guides().stream().collect(java.util.stream.Collectors.toMap(Guide::id, g -> g));
        var predicted = predictions.stream()
            .filter(snapshot::containsKey).distinct().limit(3).toList();
        boolean classified = !predicted.isEmpty();
        var documents = PolicySelection.select(text, order, predicted, snapshot);
        Guide guide = documents.isEmpty() ? null : documents.getFirst();
        String source = classified ? "모델 분류" : "키워드 검색";
        if (guide == null) {
            return new Recommendation("일치하는 상담 문서를 찾지 못했습니다.", null, "", null, source,
                classified ? model.name() : null, null, List.of(), null, List.of());
        }
        ReturnPolicy.Decision result = guide.returnDays() == null ? null : ReturnPolicy.evaluate(order.status(), order.deliveredOn(), assessedOn, guide.returnDays());
        if (List.of("defect", "incident", "special").contains(guide.id())) {
            result = new ReturnPolicy.Decision(ReturnPolicy.Outcome.REVIEW, "별도 정책 확인",
                "상품 유형·사유·요청일과 확인 자료를 검토해 주세요. 일반 변심 기한을 적용하지 않습니다.",
                guide.reply());
        }
        var candidates = new java.util.LinkedHashMap<Guide, List<PolicyExcerpts.Passage>>();
        for (Guide document : documents) {
            var passages = PolicyExcerpts.passages(document.policy());
            if (document != guide) {
                passages = passages.stream().map(p -> new PolicyExcerpts.Passage(
                    document.id() + "-" + p.id(), p.heading(), p.text())).toList();
            }
            candidates.put(document, passages);
        }
        boolean allowAdvice = result == null || result.outcome() == ReturnPolicy.Outcome.ELIGIBLE;
        ModelAdvice output = classified ? model.advise(text, order.status(), guide, result,
            allowAdvice, availableAction(guide, order), candidates) : null;
        List<Evidence> evidence = new ArrayList<>();
        for (Guide document : documents) {
            var passages = candidates.get(document);
            var excerpts = PolicyExcerpts.selected(passages, output == null ? null : output.excerptIds());
            String selection = "AI 선택";
            if (excerpts.isEmpty()) {
                excerpts = PolicyExcerpts.matching(passages, text);
                selection = excerpts.isEmpty() ? null : "기본 검색";
            }
            if (document == guide && guide.returnDays() != null && result.outcome() != ReturnPolicy.Outcome.NOT_DELIVERED) {
                var deadline = new PolicyExcerpts.Passage("return-days", "반품 접수 기한",
                    "배송 완료일부터 " + guide.returnDays() + "일 이내 · 마지막 날 포함");
                excerpts = java.util.stream.Stream.concat(java.util.stream.Stream.of(deadline), excerpts.stream())
                    .limit(2).toList();
                if (selection == null) selection = "정책 기준";
            }
            evidence.add(new Evidence(document, excerpts, selection));
        }
        var primary = evidence.getFirst();
        ModelAdvice advice = allowAdvice && output != null && output.draft() != null && !output.draft().isBlank()
            && output.plan() != null && !output.plan().isBlank() ? output : null;
        return new Recommendation("조회한 주문 상태는 " + order.status() + "입니다.", guide,
            result != null ? result.draft() : advice == null ? guide.reply() : advice.draft(),
            advice == null ? null : advice.plan(),
            advice == null ? source : result == null ? "AI 초안" : "AI 대응 방안",
            classified ? model.name() : null, result, primary.excerpts(), primary.source(), List.copyOf(evidence));
    }

    private String availableAction(Guide guide, Order order) {
        return "cancel".equals(guide.id()) && "결제 완료".equals(order.status())
            ? "고객이 전액 취소를 요청한 경우에만 모의 결제 취소"
            : "return".equals(guide.id()) && "배송 완료".equals(order.status())
                ? "일반 변심 조건을 확인한 뒤 모의 반품 접수"
                : "처리 이력과 정책 확인, 담당자 확인 요청 (상태 변경 기능 없음)";
    }
}
