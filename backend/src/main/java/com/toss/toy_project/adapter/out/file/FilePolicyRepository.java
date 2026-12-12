package com.toss.toy_project.adapter.out.file;

import com.toss.toy_project.domain.DeskData.*;
import com.toss.toy_project.application.port.out.PolicyRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

public final class FilePolicyRepository implements PolicyRepository {
    private final Path policyFile;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public FilePolicyRepository(Path path) {
        policyFile = path.toAbsolutePath();
    }

    public List<Guide> catalog() {
        try {
            return PolicyCatalog.load();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public List<PolicyVersion> revisions() {
        try {
            return Files.exists(policyFile)
                ? List.of(mapper.readValue(Files.readString(policyFile), PolicyVersion[].class)) : List.of();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void save(List<PolicyVersion> updated) {
        try {
            replaceFile(updated);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void replaceFile(List<PolicyVersion> updated) throws IOException {
        Files.createDirectories(policyFile.getParent());
        Path temporary = Files.createTempFile(policyFile.getParent(), "policy-", ".json");
        try {
            Files.writeString(temporary, mapper.writeValueAsString(updated));
            Files.move(temporary, policyFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
