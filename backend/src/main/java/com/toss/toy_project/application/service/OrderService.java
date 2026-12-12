package com.toss.toy_project.application.service;

import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;
import com.toss.toy_project.application.port.in.*;
import com.toss.toy_project.application.port.out.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;

public final class OrderService implements OrderUseCase {
    private final OrderRepository orderStore;
    private final PolicyService policies;
    private final Clock clock;

    public OrderService(OrderRepository orderStore, PolicyService policies, Clock clock) {
        this.orderStore = orderStore;
        this.policies = policies;
        this.clock = clock;
    }

    public List<Order> orders() {
        return orderStore.orders();
    }

    public Detail orderDetail(String id) {
        return orderStore.detail(id);
    }

    public List<Product> products() {
        return orderStore.products();
    }

    public List<Event> events() {
        return orderStore.events();
    }

    public Order perform(String id, String action, Approval approval) {
        return policies.withPolicy(action, policy ->
            orderStore.apply(id, action, policy == null ? 0 : approval.policyVersion(),
                order -> OrderTransition.transition(order, action, approval, policy, LocalDate.now(clock))));
    }
}
