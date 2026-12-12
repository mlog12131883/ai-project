package com.toss.toy_project.application.port.out;

import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;
import java.util.List;
import java.util.Map;

public interface InquiryAI {
    String name();
    List<String> classify(String text);
    ModelAdvice advise(String text, String status, Guide guide, ReturnPolicy.Decision decision,
                       boolean allowAdvice, String availableAction,
                       Map<Guide, List<PolicyExcerpts.Passage>> candidates);
    String compose(String status, String scenario, String tone);
}
