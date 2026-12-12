package com.toss.toy_project.application.port.out;

import com.toss.toy_project.domain.DeskData.*;
import java.util.List;

public interface PolicyRepository {
    List<Guide> catalog();
    List<PolicyVersion> revisions();
    void save(List<PolicyVersion> revisions);
}
