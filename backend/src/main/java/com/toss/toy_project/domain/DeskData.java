package com.toss.toy_project.domain;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class DeskData {
    private DeskData() {}

    public record Order(String id, String customer, String status, long version, LocalDate deliveredOn) {}
    public record Product(String id, String name, long priceWon) {}
    public record Item(int lineNumber, String productId, String productName, long unitPriceWon, int quantity) {}
    public record Payment(String id, long amountWon, String status, OffsetDateTime paidAt, OffsetDateTime cancelledAt) {}
    public record ReturnRequest(int policyVersion, OffsetDateTime requestedAt) {}
    public record Detail(Order order, List<Item> items, Payment payment, ReturnRequest returnRequest) {}
    public record Event(String orderId, String description, OffsetDateTime time) {}

    public record Guide(String id, String title, String policy, List<String> steps, String reply, int version, Integer returnDays) {}
    public record Inquiry(String text, String orderId) {}
    public record GenerateInquiry(String orderId) {}
    public record Ticket(String id, Inquiry inquiry, Recommendation review) {}
    public record Recommendation(String message, Guide guide, String draft, String plan, String source, String model,
                          ReturnPolicy.Decision decision, List<PolicyExcerpts.Passage> excerpts,
                          String excerptSource, List<Evidence> evidence) {}
    public record Evidence(Guide guide, List<PolicyExcerpts.Passage> excerpts, String source) {}
    public record ModelAdvice(String draft, String plan, List<String> excerptIds) {}
    public record PolicyEdit(String policy, int version, Integer returnDays) {}
    public record PolicyVersion(String id, String policy, int version, Integer returnDays) {}
    public record ReturnCase(String label, Order order, LocalDate assessedOn) {}
    public record ImpactRow(String label, LocalDate deliveredOn, LocalDate assessedOn, ReturnPolicy.Decision before,
                     ReturnPolicy.Decision after, boolean changed) {}
    public record Impact(int beforeVersion, int afterVersion, int beforeDays, int afterDays, List<ImpactRow> cases) {}
    public record Approval(long version, int policyVersion) {}

    public record Generated(String text, String source, String model) {}
}
