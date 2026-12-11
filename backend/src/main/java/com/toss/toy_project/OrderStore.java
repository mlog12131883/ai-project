package com.toss.toy_project;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.UnaryOperator;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Repository
class OrderStore {
    record Order(String id, String customer, String status, long version, LocalDate deliveredOn) {}
    record Product(String id, String name, long priceWon) {}
    record Item(int lineNumber, String productId, String productName, long unitPriceWon, int quantity) {}
    record Payment(String id, long amountWon, String status, OffsetDateTime paidAt, OffsetDateTime cancelledAt) {}
    record ReturnRequest(int policyVersion, OffsetDateTime requestedAt) {}
    record Detail(Order order, List<Item> items, Payment payment, ReturnRequest returnRequest) {}
    record Event(String orderId, String description, OffsetDateTime time) {}

    private static final String ORDER_QUERY = """
        SELECT o.id, c.name, o.status, o.version, o.delivered_on
        FROM orders o JOIN customers c ON c.id = o.customer_id
        """;
    private static final RowMapper<Order> ORDER = (row, index) -> new Order(
        row.getString("id"), row.getString("name"), row.getString("status"),
        row.getLong("version"), row.getObject("delivered_on", LocalDate.class));

    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;

    OrderStore(JdbcClient jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        transactions = new TransactionTemplate(transactionManager);
    }

    List<Order> orders() {
        return jdbc.sql(ORDER_QUERY + " ORDER BY o.id").query(ORDER).list();
    }

    Order find(String id) {
        return find(id, false);
    }

    private Order find(String id, boolean lock) {
        String where = lock ? " WHERE o.id = ? FOR UPDATE" : " WHERE o.id = ?";
        return jdbc.sql(ORDER_QUERY + where).param(id).query(ORDER).optional()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "주문을 찾을 수 없습니다."));
    }

    List<Product> products() {
        return jdbc.sql("SELECT id, name, price_won FROM products ORDER BY id").query(Product.class).list();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail detail(String id) {
        Order order = find(id);
        List<Item> items = jdbc.sql("""
            SELECT line_number, product_id, product_name, unit_price_won, quantity
            FROM order_items WHERE order_id = ? ORDER BY line_number
            """).param(id).query(Item.class).list();
        Payment payment = jdbc.sql("""
            SELECT id, amount_won, status, paid_at, cancelled_at FROM payments WHERE order_id = ?
            """).param(id).query(Payment.class).optional().orElse(null);
        ReturnRequest request = jdbc.sql("""
            SELECT policy_version, requested_at FROM return_requests WHERE order_id = ?
            """).param(id).query(ReturnRequest.class).optional().orElse(null);
        return new Detail(order, items, payment, request);
    }

    List<Event> events() {
        return jdbc.sql("""
            SELECT order_id, description, occurred_at AS time FROM order_events ORDER BY id DESC
            """).query(Event.class).list();
    }

    Order apply(String id, String action, int policyVersion, UnaryOperator<Order> transition) {
        return transactions.execute(transaction -> {
            Order before = find(id, true);
            Order after = transition.apply(before);
            if (before.equals(after)) {
                return before;
            }
            if ("cancel".equals(action)) {
                int updated = jdbc.sql("""
                    UPDATE payments SET status = 'CANCELLED', cancelled_at = CURRENT_TIMESTAMP
                    WHERE order_id = ? AND status = 'PAID'
                    """).param(id).update();
                if (updated != 1) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "취소할 결제 건을 확인해 주세요.");
                }
            }
            if ("return".equals(action)) {
                jdbc.sql("INSERT INTO return_requests (order_id, policy_version) VALUES (?, ?)")
                    .params(id, policyVersion).update();
            }
            jdbc.sql("UPDATE orders SET status = ?, version = ? WHERE id = ?")
                .params(after.status(), after.version(), id).update();
            jdbc.sql("""
                INSERT INTO order_events (order_id, action, description, policy_version)
                VALUES (:orderId, :action, :description, :policyVersion)
                """).param("orderId", id).param("action", action).param("description", after.status())
                .param("policyVersion", policyVersion > 0 ? policyVersion : null, java.sql.Types.INTEGER).update();
            return after;
        });
    }
}
