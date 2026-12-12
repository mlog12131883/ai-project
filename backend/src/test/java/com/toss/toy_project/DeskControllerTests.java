package com.toss.toy_project;

import static org.junit.jupiter.api.Assertions.*;
import com.toss.toy_project.adapter.in.web.*;
import com.toss.toy_project.adapter.out.ai.OllamaAdapter;
import com.toss.toy_project.adapter.out.file.FilePolicyRepository;
import com.toss.toy_project.adapter.out.jdbc.JdbcOrderRepository;
import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;
import com.toss.toy_project.application.service.*;
import java.time.Clock;
import java.time.ZoneId;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

class DeskControllerTests {
    @TempDir Path temporary;
    private EmbeddedDatabase database;
    private JdbcOrderRepository orderStore;

    private DeskController controller(OllamaAdapter model, JdbcOrderRepository orders, String path) {
        var clock = Clock.system(ZoneId.of("Asia/Seoul"));
        var policies = new PolicyService(new FilePolicyRepository(Path.of(path)), clock);
        return new DeskController(policies, new OrderService(orders, policies, clock),
            new InquiryService(model, orders, policies, clock));
    }

    @BeforeEach
    void initializeDatabase() {
        database = new EmbeddedDatabaseBuilder().setType(EmbeddedDatabaseType.H2).generateUniqueName(true).build();
        Flyway.configure().dataSource(database).load().migrate();
        orderStore = new JdbcOrderRepository(JdbcClient.create(database), new JdbcTransactionManager(database));
    }

    @AfterEach
    void closeDatabase() {
        if (database != null) {
            database.shutdown();
        }
    }

    @Test
    void combinesPolicySourcesWithoutApplyingChangeOfMindDeadlineToDefects() throws Exception {
        var desk = controller(new OllamaAdapter("", "http://127.0.0.1:11434"), orderStore,
            temporary.resolve("multiple.json").toString());
        var inquiry = new Inquiry("하자가 있어 반품하려는데 교환이나 환불도 가능한가요?", "ORD-1027");
        var review = desk.receive(inquiry).review();
        assertEquals(List.of("defect", "exchange", "refund"),
            review.evidence().stream().map(e -> e.guide().id()).toList());
        assertEquals(ReturnPolicy.Outcome.REVIEW, review.decision().outcome());
        for (var item : review.evidence()) {
            assertFalse(item.excerpts().isEmpty());
            assertTrue(item.excerpts().stream().allMatch(e -> item.guide().policy().contains(e.text())));
        }
        desk.publish("exchange", new PolicyEdit("교환 가능 여부를 확인합니다.", 1, null));
        assertEquals(1, review.evidence().get(1).guide().version());
        assertEquals(2, desk.recommend(inquiry).evidence().get(1).guide().version());
        assertTrue(desk.recommend(new Inquiry("안녕하세요", "ORD-1027")).evidence().isEmpty());
    }

    @Test
    void validatesModelEvidenceAcrossChapters() throws Exception {
        var model = new OllamaAdapter("fixture", "http://127.0.0.1:11434") {
            @Override public String generate(String instruction, String input) { return "delivery,unknown,delivery,order"; }
            @Override public String generate(String instruction, String input, boolean json) {
                assertTrue(input.contains("order-p1"));
                return """
                    {"excerptIds":["p1","order-p1","order-p1","bad-id"]}
                    """;
            }
        };
        var desk = controller(model, orderStore, temporary.resolve("ai.json").toString());
        var result = desk.recommend(new Inquiry("예약한 물건은 어떻게 되나요?", "ORD-1024"));
        assertEquals(List.of("p1", "order-p1"), result.evidence().stream()
            .flatMap(e -> e.excerpts().stream()).map(PolicyExcerpts.Passage::id).toList());
    }

    @Test
    void policyRevisionSurvivesReloadAndRejectsOldApproval() throws Exception {
        var model = new OllamaAdapter("", "http://127.0.0.1:11434");
        var path = temporary.resolve("policies.json").toString();
        var desk = controller(model, orderStore, path);
        var inquiry = new Inquiry("결제를 취소하고 싶어요.", "ORD-1024");
        assertEquals(1, desk.receive(inquiry).review().guide().version());
        desk.publish("cancel", new PolicyEdit("상담원이 주문 번호를 먼저 확인합니다.", 1, null));
        assertEquals(2, desk.recommend(inquiry).guide().version());
        assertEquals(2, controller(model, orderStore, path).recommend(inquiry).guide().version());

        var old = new Approval(0, 1);
        assertEquals(DeskException.Kind.CONFLICT, assertThrows(DeskException.class,
            () -> desk.perform("ORD-1024", "cancel", old)).kind());
        desk.perform("ORD-1024", "ship", new Approval(0, 0));
        assertEquals(DeskException.Kind.CONFLICT, assertThrows(DeskException.class,
            () -> desk.perform("ORD-1024", "cancel", new Approval(0, 2))).kind());

        var approved = new Approval(0, 1);
        assertEquals("반품 접수 완료", desk.perform("ORD-1025", "return", approved).status());
        desk.perform("ORD-1025", "return", approved);
        assertEquals(1, desk.events().stream().filter(event -> event.orderId().equals("ORD-1025")).count());
    }

    @Test
    void incomingInquiryUsesModelClassificationAndPublishedPolicyForDraft() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var prompts = new ArrayList<String>();
        var mapper = JsonMapper.builder().build();
        server.createContext("/api/generate", exchange -> {
            var request = mapper.readTree(exchange.getRequestBody().readAllBytes());
            prompts.add(request.get("prompt").asText());
            String reply = !request.has("format") ? "return" : mapper.writeValueAsString(new ModelAdvice(
                "반품 기간이 지났습니다.", "방문 회수 가능 여부를 확인하세요.", List.of("없는-번호", "p2", "p2")));
            var response = mapper.writeValueAsString(new OllamaAdapter.Result(reply)).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            var model = new OllamaAdapter("fixture", "http://127.0.0.1:" + server.getAddress().getPort());
            var desk = controller(model, orderStore, temporary.resolve("model-policies.json").toString());
            desk.publish("return", new PolicyEdit("""
                ## 교환
                교환은 새 상품을 확인한 후 처리합니다.

                ## 반품 회수
                방문 회수 가능 여부를 먼저 확인합니다. 회수 후 상품을 검수합니다.
                """, 1, null));
            var ticket = desk.receive(new Inquiry("받은 물건을 돌려보내고 싶어요.", "ORD-1025"));
            assertEquals("AI 대응 방안", ticket.review().source());
            assertEquals("return", ticket.review().guide().id());
            assertEquals(2, ticket.review().guide().version());
            assertEquals("배송 완료 후 7일 이내로, 변심 반품을 접수할 수 있습니다.", ticket.review().draft());
            assertEquals("방문 회수 가능 여부를 확인하세요.", ticket.review().plan());
            assertEquals("fixture", ticket.review().model());
            assertTrue(prompts.get(1).contains("방문 회수 가능 여부"));
            assertEquals("AI 선택", ticket.review().excerptSource());
            assertEquals(List.of("return-days", "p2"), ticket.review().excerpts().stream()
                .map(PolicyExcerpts.Passage::id).toList());
            assertEquals("반품 회수", ticket.review().excerpts().getLast().heading());
            assertEquals("방문 회수 가능 여부를 먼저 확인합니다.", ticket.review().excerpts().getLast().text());
            var blocked = desk.recommend(new Inquiry("반품하고 싶어요.", "ORD-1027"));
            assertEquals(ReturnPolicy.Outcome.EXPIRED, blocked.decision().outcome());
            assertNull(blocked.plan());
            assertEquals("AI 선택", blocked.excerptSource());
            assertTrue(blocked.excerpts().stream().anyMatch(passage -> passage.id().equals("return-days")));
            assertEquals(List.of(ticket), desk.inbox());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void findsRelevantPolicySentenceWithoutModelAndExcludesUnrelatedReturnRules() throws Exception {
        var model = new OllamaAdapter("", "http://127.0.0.1:11434");
        var desk = controller(model, orderStore, temporary.resolve("excerpt-policy.json").toString());
        desk.publish("refund", new PolicyEdit(
            "배송 주소는 주문에서 확인합니다. 환불 완료 여부는 결제 이력에서 확인합니다.", 1, null));
        var refund = desk.recommend(new Inquiry("환불 진행 상태를 알려주세요.", "ORD-1026"));
        assertEquals("기본 검색", refund.excerptSource());
        assertEquals(List.of("환불 완료 여부는 결제 이력에서 확인합니다."),
            refund.excerpts().stream().map(PolicyExcerpts.Passage::text).toList());
        var defect = desk.recommend(new Inquiry("하자가 있어서 반품하고 싶어요.", "ORD-1025"));
        assertEquals("별도 정책 확인", defect.decision().label());
        assertEquals("defect", defect.guide().id());
        assertFalse(defect.excerpts().isEmpty());
        assertTrue(defect.excerpts().stream().noneMatch(passage -> passage.id().equals("return-days")));
    }

    @Test
    void expandedChaptersAreRetrievedAndEditedPoliciesSurviveRestart() throws Exception {
        var model = new OllamaAdapter("", "http://127.0.0.1:11434");
        var path = temporary.resolve("expanded-policies.json").toString();
        var desk = controller(model, orderStore, path);
        assertEquals(12, desk.guides().size());
        var scenarios = java.util.Map.of(
            "주문이 품절인가요", "order", "중복 결제 확인해주세요", "payment",
            "배송 주소를 바꾸고 싶어요", "delivery", "배송 완료인데 못 받았어요", "incident",
            "하자가 있어 반품합니다", "defect", "사이즈 교환하고 싶어요", "exchange",
            "반품 회수가 안 와요", "collection", "쿠폰이 복원되나요", "benefit",
            "주문 제작 상품을 반품할 수 있나요", "special");
        scenarios.forEach((message, chapter) -> {
            var review = desk.recommend(new Inquiry(message, "ORD-1025"));
            assertEquals(chapter, review.guide().id(), message);
            assertFalse(review.excerpts().isEmpty(), message);
            assertTrue(review.excerpts().stream().allMatch(passage -> review.guide().policy().contains(passage.text())));
            assertTrue(review.excerpts().stream().noneMatch(passage -> passage.text().startsWith("https://")));
        });
        desk.publish("delivery", new PolicyEdit("## 배송 일정\n배송 일정은 담당자 확인 후 안내합니다.", 1, null));
        var restarted = controller(model, orderStore, path);
        assertEquals(12, restarted.guides().size());
        assertEquals(List.of(2, 1), restarted.guideVersions("delivery").stream().map(Guide::version).toList());
        assertEquals("## 배송 일정\n배송 일정은 담당자 확인 후 안내합니다.",
            restarted.recommend(new Inquiry("배송 일정 알려주세요", "ORD-1025")).guide().policy());
        assertTrue(restarted.guideVersions("return").getFirst().policy().contains("법정 기준"));
    }

    @Test
    void impactReplaysBoundariesWithoutPublishingAndApprovalUsesThePublishedRule() throws Exception {
        var model = new OllamaAdapter("", "http://127.0.0.1:11434");
        var path = temporary.resolve("impact-policy.json").toString();
        var desk = controller(model, orderStore, path);
        var tenDays = new Inquiry("변심으로 반품하고 싶어요.", "ORD-1027");
        var missing = new Inquiry("반품하고 싶어요.", "ORD-1028");
        assertEquals(ReturnPolicy.Outcome.EXPIRED, desk.receive(tenDays).review().decision().outcome());
        assertEquals(ReturnPolicy.Outcome.REVIEW, desk.recommend(missing).decision().outcome());
        var edit = new PolicyEdit("변심 반품 정책", 1, 14);
        var impact = desk.previewReturn(edit);
        assertEquals(List.of(false, false, true, true, false, true),
            impact.cases().stream().map(ImpactRow::changed).toList());
        assertEquals(ReturnPolicy.Outcome.ELIGIBLE, impact.cases().get(1).before().outcome());
        assertEquals(ReturnPolicy.Outcome.EXPIRED, impact.cases().get(2).before().outcome());
        assertEquals(ReturnPolicy.Outcome.REVIEW, impact.cases().get(4).after().outcome());
        assertEquals(ReturnPolicy.Outcome.EXPIRED, desk.recommend(tenDays).decision().outcome());
        assertThrows(DeskException.class,
            () -> desk.perform("ORD-1027", "return", new Approval(0, 1)));

        desk.publish("return", edit);
        assertThrows(DeskException.class, () -> desk.previewReturn(edit));
        assertThrows(DeskException.class,
            () -> desk.perform("ORD-1027", "return", new Approval(0, 1)));
        assertEquals(ReturnPolicy.Outcome.ELIGIBLE, desk.recommend(tenDays).decision().outcome());
        assertThrows(DeskException.class,
            () -> desk.perform("ORD-1028", "return", new Approval(0, 2)));
        assertEquals("반품 접수 완료", desk.perform("ORD-1027", "return", new Approval(0, 2)).status());
        var restarted = controller(model, orderStore, path);
        assertEquals(14, restarted.guides().stream().filter(guide -> "return".equals(guide.id()))
            .findFirst().orElseThrow().returnDays());
        var editions = restarted.guideVersions("return");
        assertEquals(List.of(2, 1), editions.stream().map(Guide::version).toList());
        assertEquals(List.of(14, 7), editions.stream().map(Guide::returnDays).toList());
        assertEquals("변심 반품 정책", editions.getFirst().policy());
        assertEquals("반품 접수 완료", restarted.orderDetail("ORD-1027").order().status());
    }

    @Test
    void concurrentCancellationRetriesRecordOneEventAcrossTwoServiceInstances() throws Exception {
        var model = new OllamaAdapter("", "http://127.0.0.1:11434");
        var secondStore = new JdbcOrderRepository(JdbcClient.create(database), new JdbcTransactionManager(database));
        var desks = List.of(controller(model, orderStore, temporary.resolve("first.json").toString()),
            controller(model, secondStore, temporary.resolve("second.json").toString()));
        var start = new CyclicBarrier(100);
        var results = new ArrayList<Future<Order>>();
        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < start.getParties(); i++) {
                var desk = desks.get(i % desks.size());
                results.add(executor.submit(() -> {
                    start.await(15, TimeUnit.SECONDS);
                    return desk.perform("ORD-1024", "cancel", new Approval(0, 1));
                }));
            }
            for (var result : results) {
                var order = result.get(30, TimeUnit.SECONDS);
                assertEquals("결제 취소 완료", order.status());
                assertEquals(1, order.version());
            }
        }
        assertEquals("CANCELLED", orderStore.detail("ORD-1024").payment().status());
        assertEquals(1, orderStore.events().stream().filter(e -> e.orderId().equals("ORD-1024")).count());
    }

    @Test
    void cancellationUpdatesOrderAndPaymentOnceWhileReturnKeepsPaymentPaid() throws Exception {
        var model = new OllamaAdapter("", "http://127.0.0.1:11434");
        var desk = controller(model, orderStore, temporary.resolve("order-policy.json").toString());
        var details = desk.orderDetail("ORD-1024");
        assertEquals(2, details.items().size());
        assertEquals(60_000, details.payment().amountWon());
        var approval = new Approval(0, 1);
        assertEquals("결제 취소 완료", desk.perform("ORD-1024", "cancel", approval).status());
        desk.perform("ORD-1024", "cancel", approval);
        assertEquals("CANCELLED", desk.orderDetail("ORD-1024").payment().status());
        assertNotNull(desk.orderDetail("ORD-1024").payment().cancelledAt());
        assertEquals(1, desk.events().size());
        desk.perform("ORD-1025", "return", approval);
        assertEquals("PAID", desk.orderDetail("ORD-1025").payment().status());
        assertEquals(1, desk.orderDetail("ORD-1025").returnRequest().policyVersion());
    }

    @Test
    void generatesCustomerMessageWithoutReceivingOrChangingOrder() throws Exception {
        var prompts = new ArrayList<String>();
        var model = new OllamaAdapter("fixture", "http://127.0.0.1:11434") {
            @Override public String generate(String instruction, String input, boolean json) {
                assertTrue(json);
                prompts.add(input);
                return "{\"text\":\"주문한 상품의 배송 일정을 확인하고 싶어요.\"}";
            }
        };
        var desk = controller(model, orderStore, temporary.resolve("generation.json").toString());
        var before = desk.orderDetail("ORD-1024");
        var generated = desk.generateInquiry(new GenerateInquiry("ORD-1024"));
        assertEquals("주문한 상품의 배송 일정을 확인하고 싶어요.", generated.text());
        assertEquals("로컬 AI 생성", generated.source());
        assertEquals("fixture", generated.model());
        assertTrue(prompts.getFirst().contains(before.order().status()));
        assertFalse(prompts.getFirst().contains(before.order().customer()));
        assertFalse(prompts.getFirst().contains(before.order().id()));
        assertEquals(before, desk.orderDetail("ORD-1024"));
        assertTrue(desk.inbox().isEmpty());
        assertTrue(desk.events().isEmpty());
        assertEquals(DeskException.Kind.BAD_REQUEST, assertThrows(DeskException.class,
            () -> desk.generateInquiry(new GenerateInquiry(" "))).kind());
        assertEquals(DeskException.Kind.NOT_FOUND, assertThrows(DeskException.class,
            () -> desk.generateInquiry(new GenerateInquiry("missing"))).kind());
    }

    @Test
    void generationFallsBackWhenModelIsUnavailableOrOutputIsInvalid() {
        for (String response : new String[] { null, "not-json", "null", "{}", "{\"text\":\" \"}",
                "{\"text\":\"" + "가".repeat(501) + "\"}" }) {
            var model = new OllamaAdapter("fixture", "http://127.0.0.1:11434") {
                @Override public String generate(String instruction, String input, boolean json) { return response; }
            };
            var generated = controller(model, orderStore, temporary.resolve("fallback.json").toString()).generateInquiry(new GenerateInquiry("ORD-1026"));
            assertEquals("기본 예시 · AI 미사용", generated.source());
            assertNull(generated.model());
            assertFalse(generated.text().isBlank());
            assertTrue(generated.text().length() <= 500);
        }
    }

    @Test
    void rejectsExternalEndpointsAndCloudModels() {
        assertThrows(IllegalArgumentException.class,
            () -> new OllamaAdapter("qwen3.5:27b", "https://api.ollama.com"));
        assertThrows(IllegalArgumentException.class,
            () -> new OllamaAdapter("qwen3.5:27b-cloud", "http://127.0.0.1:11434"));
    }

    @Test
    void restrictsBrowserConnectionsAndDisablesApiCaching() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/inquiries");
        request.setServletPath("/api/inquiries");
        var response = new MockHttpServletResponse();
        new DeskResponseFilter().doFilter(request, response, new MockFilterChain());
        assertTrue(response.getHeader("Content-Security-Policy").contains("connect-src 'self'"));
        assertEquals("no-store", response.getHeader("Cache-Control"));
    }

    @Test
    void refusesToForwardInquiryOnRedirect() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var forwarded = new AtomicBoolean();
        server.createContext("/api/generate", exchange -> {
            exchange.getResponseHeaders().set("Location", "/redirected");
            exchange.sendResponseHeaders(307, -1);
            exchange.close();
        });
        server.createContext("/redirected", exchange -> {
            forwarded.set(true);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            var model = new OllamaAdapter("fixture", "http://127.0.0.1:" + server.getAddress().getPort());
            assertNull(model.generate("문의 분류", "고객 메시지"));
            assertFalse(forwarded.get());
        } finally {
            server.stop(0);
        }
    }
}
