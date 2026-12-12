package com.toss.toy_project.adapter.in.web;

import com.toss.toy_project.domain.*;
import com.toss.toy_project.domain.DeskData.*;
import com.toss.toy_project.application.port.in.*;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class DeskController {
    private final PolicyUseCase policies;
    private final OrderUseCase orders;
    private final InquiryUseCase inquiries;

    public DeskController(PolicyUseCase policies, OrderUseCase orders, InquiryUseCase inquiries) {
        this.policies = policies;
        this.orders = orders;
        this.inquiries = inquiries;
    }

    @ExceptionHandler(DeskException.class)
    ProblemDetail handle(DeskException error) {
        var status = switch (error.kind()) {
            case BAD_REQUEST -> HttpStatus.BAD_REQUEST;
            case CONFLICT -> HttpStatus.CONFLICT;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
        };
        return ProblemDetail.forStatusAndDetail(status, error.getMessage());
    }

    @GetMapping("/guides")
    public List<Guide> guides() {
        return policies.guides();
    }

    @GetMapping("/guides/{id}/versions")
    public List<Guide> guideVersions(@PathVariable String id) {
        return policies.guideVersions(id);
    }

    @PutMapping("/guides/{id}")
    public Guide publish(@PathVariable String id, @RequestBody PolicyEdit edit) {
        return policies.publish(id, edit);
    }

    @PostMapping("/guides/return/impact")
    public Impact previewReturn(@RequestBody PolicyEdit edit) {
        return policies.previewReturn(edit);
    }

    @GetMapping("/orders")
    public List<Order> orders() {
        return orders.orders();
    }

    @GetMapping("/orders/{id}")
    public Detail orderDetail(@PathVariable String id) {
        return orders.orderDetail(id);
    }

    @GetMapping("/products")
    public List<Product> products() {
        return orders.products();
    }

    @GetMapping("/events")
    public List<Event> events() {
        return orders.events();
    }

    @GetMapping("/inquiries")
    public List<Ticket> inbox() {
        return inquiries.inbox();
    }

    @PostMapping("/inquiries")
    @ResponseStatus(HttpStatus.CREATED)
    public Ticket receive(@RequestBody Inquiry inquiry) {
        return inquiries.receive(inquiry);
    }

    @PostMapping("/inquiries/generate")
    public Generated generateInquiry(@RequestBody GenerateInquiry request) {
        return inquiries.generateInquiry(request);
    }

    @PostMapping("/recommend")
    public Recommendation recommend(@RequestBody Inquiry inquiry) {
        return inquiries.recommend(inquiry);
    }

    @PostMapping("/orders/{id}/{action}")
    public Order perform(@PathVariable String id, @PathVariable String action, @RequestBody Approval approval) {
        return orders.perform(id, action, approval);
    }
}
