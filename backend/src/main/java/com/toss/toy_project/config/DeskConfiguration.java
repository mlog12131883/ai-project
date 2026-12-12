package com.toss.toy_project.config;

import com.toss.toy_project.application.port.in.*;
import com.toss.toy_project.application.port.out.*;
import com.toss.toy_project.adapter.out.file.FilePolicyRepository;
import com.toss.toy_project.application.service.*;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class DeskConfiguration {
    @Bean
    Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }

    @Bean
    PolicyRepository policyRepository(@Value("${desk.policy-file:data/policies.json}") String path) {
        return new FilePolicyRepository(Path.of(path));
    }

    @Bean
    PolicyService policies(PolicyRepository repository, Clock clock) {
        return new PolicyService(repository, clock);
    }

    @Bean
    OrderUseCase orders(OrderRepository orders, PolicyService policies, Clock clock) {
        return new OrderService(orders, policies, clock);
    }

    @Bean
    InquiryUseCase inquiries(InquiryAI model, OrderRepository orders, PolicyService policies, Clock clock) {
        return new InquiryService(model, orders, policies, clock);
    }
}
