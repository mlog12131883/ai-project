package com.toss.toy_project.application.port.in;

import com.toss.toy_project.domain.DeskData.*;
import java.util.List;

public interface InquiryUseCase {
    List<Ticket> inbox();
    Ticket receive(Inquiry inquiry);
    Generated generateInquiry(GenerateInquiry request);
    Recommendation recommend(Inquiry inquiry);
}
