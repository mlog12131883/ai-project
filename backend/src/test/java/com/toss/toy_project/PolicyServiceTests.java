package com.toss.toy_project;

import com.toss.toy_project.application.port.out.PolicyRepository;
import com.toss.toy_project.application.service.PolicyService;
import com.toss.toy_project.domain.DeskData.*;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PolicyServiceTests {
    @Test
    void failedSaveLeavesPublishedPolicyAndHistoryIntact() {
        var original = new Guide("return", "반품", "기존 정책", List.of(), "", 1, 7);
        var repository = new PolicyRepository() {
            public List<Guide> catalog() { return List.of(original); }
            public List<PolicyVersion> revisions() { return List.of(); }
            public void save(List<PolicyVersion> versions) { throw new IllegalStateException("storage unavailable"); }
        };
        var clock = Clock.fixed(Instant.parse("2026-12-11T15:00:00Z"), ZoneId.of("Asia/Seoul"));
        var service = new PolicyService(repository, clock);
        var edit = new PolicyEdit("변경 정책", 1, 14);
        assertThrows(IllegalStateException.class, () -> service.publish("return", edit));
        assertEquals(List.of(original), service.guides());
        assertEquals(List.of(original), service.guideVersions("return"));
        assertEquals(LocalDate.of(2026, 12, 12), service.previewReturn(edit).cases().getFirst().assessedOn());
    }
}
