package com.toss.toy_project.application.service;

import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;
import com.toss.toy_project.application.port.in.*;
import com.toss.toy_project.application.port.out.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

public final class PolicyService implements PolicyUseCase {
    private final PolicyRepository repository;
    private final Clock clock;
    private final List<Guide> catalog;
    private final List<ReturnCase> receivedReturnCases = new ArrayList<>();
    private final Map<String, Guide> active = new HashMap<>();
    private List<PolicyVersion> versions;

    public PolicyService(PolicyRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
        catalog = repository.catalog();
        catalog.forEach(guide -> active.put(guide.id(), guide));
        versions = repository.revisions();
        versions.forEach(this::activate);
    }

    synchronized void recordCase(ReturnCase item) {
        receivedReturnCases.add(item);
    }

    // Keep publication and approval mutually exclusive through the order commit.
    synchronized Order withPolicy(String action, java.util.function.Function<Guide, Order> operation) {
        return operation.apply(active.get(action));
    }

    public synchronized List<Guide> guides() {
        return catalog.stream().map(guide -> active.get(guide.id())).toList();
    }

    public synchronized List<Guide> guideVersions(String id) {
        Guide edition = catalog.stream().filter(guide -> guide.id().equals(id)).findFirst()
            .orElseThrow(() -> new DeskException(DeskException.Kind.NOT_FOUND, "정책서를 찾을 수 없습니다."));
        List<Guide> editions = new ArrayList<>(List.of(edition));
        for (PolicyVersion revision : versions) {
            if (revision.id().equals(id)) {
                edition = revisedGuide(edition, revision);
                editions.add(edition);
            }
        }
        return List.copyOf(editions.reversed());
    }

    public synchronized Guide publish(String id, PolicyEdit edit) {
        Guide current = validateEdit(id, edit);
        Integer returnDays = edit.returnDays() == null ? current.returnDays() : edit.returnDays();
        PolicyVersion revision = new PolicyVersion(id, edit.policy().strip(), current.version() + 1, returnDays);
        List<PolicyVersion> updated = new ArrayList<>(versions);
        updated.add(revision);
        repository.save(updated);
        versions = updated;
        activate(revision);
        return active.get(id);
    }

    private Guide validateEdit(String id, PolicyEdit edit) {
        Guide current = active.get(id);
        if (current == null) {
            throw new DeskException(DeskException.Kind.NOT_FOUND, "정책서를 찾을 수 없습니다.");
        }
        if (edit.version() != current.version()) {
            throw new DeskException(DeskException.Kind.CONFLICT, "정책이 갱신됐습니다.");
        }
        if (edit.policy() == null || edit.policy().isBlank() || edit.policy().length() > 20000) {
            throw new DeskException(DeskException.Kind.BAD_REQUEST, "정책 내용을 입력해 주세요.");
        }
        if (edit.returnDays() != null && (current.returnDays() == null || edit.returnDays() < 1 || edit.returnDays() > 90)) {
            throw new DeskException(DeskException.Kind.BAD_REQUEST, "반품 기한은 1~90일로 입력해 주세요.");
        }
        return current;
    }

    public synchronized Impact previewReturn(PolicyEdit edit) {
        Guide current = validateEdit("return", edit);
        int proposed = edit.returnDays() == null ? current.returnDays() : edit.returnDays();
        LocalDate day = LocalDate.now(clock);
        List<ReturnCase> cases = new ArrayList<>(List.of(
            example("모의 문의 · 배송 후 5일", day, 5),
            example("모의 문의 · 배송 후 7일", day, 7),
            example("모의 문의 · 배송 후 8일", day, 8),
            example("모의 문의 · 배송 후 10일", day, 10),
            example("모의 문의 · 배송 완료일 누락", day, null)));
        cases.addAll(receivedReturnCases);
        List<ImpactRow> rows = cases.stream().map(item -> {
            var before = decision(item.order(), item.assessedOn(), current.returnDays());
            var after = decision(item.order(), item.assessedOn(), proposed);
            return new ImpactRow(item.label(), item.order().deliveredOn(), item.assessedOn(), before, after,
                before.outcome() != after.outcome());
        }).toList();
        return new Impact(current.version(), current.version() + 1, current.returnDays(), proposed, rows);
    }

    private ReturnCase example(String label, LocalDate day, Integer elapsed) {
        return new ReturnCase(label, new Order(null, null, "배송 완료", 0,
            elapsed == null ? null : day.minusDays(elapsed)), day);
    }

    private ReturnPolicy.Decision decision(Order order, LocalDate date, int days) {
        return ReturnPolicy.evaluate(order.status(), order.deliveredOn(), date, days);
    }

    private void activate(PolicyVersion revision) {
        Guide guide = active.get(revision.id());
        active.put(guide.id(), revisedGuide(guide, revision));
    }

    private Guide revisedGuide(Guide guide, PolicyVersion revision) {
        return new Guide(guide.id(), guide.title(), revision.policy(), guide.steps(), guide.reply(),
            revision.version(), revision.returnDays() == null ? guide.returnDays() : revision.returnDays());
    }
}
