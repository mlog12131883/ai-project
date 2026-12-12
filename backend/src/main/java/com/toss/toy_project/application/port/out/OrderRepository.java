package com.toss.toy_project.application.port.out;

import com.toss.toy_project.domain.DeskData.*;
import java.util.List;
import java.util.function.UnaryOperator;

public interface OrderRepository {
    List<Order> orders();
    Order find(String id);
    Detail detail(String id);
    List<Product> products();
    List<Event> events();

    // Acquire the order lock before applying the rule and atomically persist all effects.
    Order apply(String id, String action, int policyVersion, UnaryOperator<Order> transition);
}
