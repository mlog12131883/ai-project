package com.toss.toy_project;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:app-context;MODE=PostgreSQL",
    "desk.ai.model=", "desk.policy-file=build/test-http/policies.json"})
class ToyProjectApplicationTests {
    @Test
    void httpContract(@Autowired WebApplicationContext context) throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        mvc.perform(get("/api/orders/ORD-1024")).andExpect(status().isOk())
            .andExpect(jsonPath("$.order.id").value("ORD-1024"));
        mvc.perform(post("/api/inquiries").contentType("application/json")
            .content("""
                {"orderId":"ORD-1025","text":"하자 상품 교환 및 환불 문의"}
                """)).andExpect(status().isCreated())
            .andExpect(jsonPath("$.review.evidence.length()").value(3));
        mvc.perform(post("/api/inquiries/generate").contentType("application/json").content("{}"))
            .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").isNotEmpty());
        mvc.perform(get("/api/orders/missing")).andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/ORD-1024/cancel").contentType("application/json")
            .content("{\"version\":0,\"policyVersion\":0}")).andExpect(status().isConflict());
    }
}
