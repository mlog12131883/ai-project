package com.toss.toy_project.application.port.in;

import com.toss.toy_project.domain.DeskData.*;
import java.util.List;

public interface OrderUseCase {
    List<Order> orders();
    Detail orderDetail(String id);
    List<Product> products();
    List<Event> events();
    Order perform(String id, String action, Approval approval);
}
