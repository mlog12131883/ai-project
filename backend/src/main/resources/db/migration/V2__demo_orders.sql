INSERT INTO customers (id, name) VALUES
    ('CUS-1', '김하늘'), ('CUS-2', '이서준'), ('CUS-3', '박지우'),
    ('CUS-4', '정유진'), ('CUS-5', '최서윤');

INSERT INTO products (id, name, price_won) VALUES
    ('SKU-101', '보온 텀블러', 24000),
    ('SKU-102', '무선 키보드', 59000),
    ('SKU-103', '노트북 파우치', 18000);

INSERT INTO orders (id, customer_id, status, delivered_on) VALUES
    ('ORD-1024', 'CUS-1', '결제 완료', NULL),
    ('ORD-1025', 'CUS-2', '배송 완료', CURRENT_DATE - 5),
    ('ORD-1026', 'CUS-3', '배송 중', NULL),
    ('ORD-1027', 'CUS-4', '배송 완료', CURRENT_DATE - 10),
    ('ORD-1028', 'CUS-5', '배송 완료', NULL);

INSERT INTO order_items (order_id, line_number, product_id, product_name, unit_price_won, quantity) VALUES
    ('ORD-1024', 1, 'SKU-101', '보온 텀블러', 24000, 1),
    ('ORD-1024', 2, 'SKU-103', '노트북 파우치', 18000, 2),
    ('ORD-1025', 1, 'SKU-102', '무선 키보드', 59000, 1),
    ('ORD-1026', 1, 'SKU-101', '보온 텀블러', 24000, 1),
    ('ORD-1027', 1, 'SKU-103', '노트북 파우치', 18000, 1),
    ('ORD-1028', 1, 'SKU-102', '무선 키보드', 59000, 1);

INSERT INTO payments (id, order_id, amount_won, status) VALUES
    ('PAY-1024', 'ORD-1024', 60000, 'PAID'),
    ('PAY-1025', 'ORD-1025', 59000, 'PAID'),
    ('PAY-1026', 'ORD-1026', 24000, 'PAID'),
    ('PAY-1027', 'ORD-1027', 18000, 'PAID'),
    ('PAY-1028', 'ORD-1028', 59000, 'PAID');
