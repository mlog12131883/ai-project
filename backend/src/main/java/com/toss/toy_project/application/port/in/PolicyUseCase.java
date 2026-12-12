package com.toss.toy_project.application.port.in;

import com.toss.toy_project.domain.DeskData.*;
import java.util.List;

public interface PolicyUseCase {
    List<Guide> guides();
    List<Guide> guideVersions(String id);
    Guide publish(String id, PolicyEdit edit);
    Impact previewReturn(PolicyEdit edit);
}
