package com.monstaring.service;

import com.monstaring.dao.ProductImageDao;
import com.monstaring.db.InitialData;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

/** Bộ dữ liệu mẫu đầy đủ: chỉ nạp khi chưa bán thật, và các con số phải khớp nhau như khi bán qua hệ thống. */
class DemoDataTest extends DatabaseTest {

    @Autowired ProductImageDao imageDao;

    @Test
    void loadsOnceIntoAnUntouchedShopAndNumbersAddUp() throws Exception {
        // reset() đã xóa hóa đơn mẫu: cửa hàng không còn là bộ mẫu thì không đụng vào
        load();
        assertEquals(8, count("products"));

        execute("INSERT INTO orders (code, employee_id, total_amount, final_amount) VALUES ('HD-SAMPLE-0001', " + EMPLOYEE + ", 1000, 1000), ('HD-THAT', " + EMPLOYEE + ", 1000, 1000)");
        load();
        assertEquals(8, count("products"), "đã bán thật một đơn thì không chèn đơn giả");

        execute("UPDATE orders SET status = 'PENDING' WHERE code = 'HD-THAT'");
        load();
        assertEquals(28, count("products"));
        assertEquals(1, count("orders WHERE code = 'HD-THAT' AND status = 'PENDING'"), "đơn đang có giữ nguyên");
        int orders = count("orders");
        assertTrue(orders > 200, "có " + orders + " đơn");

        none("món thiếu ảnh hoặc mô tả", "SELECT 1 FROM products p WHERE description IS NULL OR NOT EXISTS (SELECT 1 FROM product_images i WHERE i.product_id = p.id)");
        none("tổng tiền khác các dòng", """
                SELECT 1 FROM orders o WHERE code LIKE 'HD-MAU-%' AND total_amount <>
                    (SELECT COALESCE(sum(subtotal), 0) FROM order_details WHERE order_id = o.id) + (SELECT COALESCE(sum(subtotal), 0) FROM order_services WHERE order_id = o.id)""");
        none("phí giao hàng sai", """
                SELECT 1 FROM orders o JOIN online_orders oo ON oo.order_id = o.id WHERE final_amount <> total_amount + CASE WHEN total_amount < 500000 THEN 25000 ELSE 0 END""");
        none("món đã bán không ghi đủ lô", """
                SELECT 1 FROM order_details d JOIN orders o ON o.id = d.order_id WHERE o.code LIKE 'HD-MAU-%' AND o.status <> 'CANCELLED'
                    AND d.quantity <> (SELECT COALESCE(sum(quantity), 0) FROM order_batches b WHERE b.order_id = d.order_id AND b.product_id = d.product_id)""");
        none("lô bán ra khác số còn lại", "SELECT 1 FROM stock_batches b WHERE code LIKE 'LO-%' AND quantity - remaining <> (SELECT COALESCE(sum(quantity), 0) FROM order_batches x WHERE x.batch_id = b.id)");
        none("điểm khác lịch sử điểm", "SELECT 1 FROM customers c WHERE loyalty_points <> COALESCE((SELECT balance FROM point_entries e WHERE e.customer_id = c.id ORDER BY id DESC LIMIT 1), 0)");
        none("trạng thái đơn online khác lịch sử", "SELECT 1 FROM orders o JOIN online_orders oo ON oo.order_id = o.id WHERE code LIKE 'HD-MAU-%' AND NOT EXISTS (SELECT 1 FROM online_order_history h WHERE h.order_id = o.id AND h.status = o.status)");
        none("đơn ở tương lai", "SELECT 1 FROM orders WHERE created_at > now() OR updated_at > now()");
        none("email của người thật", "SELECT 1 FROM customers WHERE email NOT LIKE '%@example.com'");

        load();
        assertEquals(orders, count("orders"), "chạy lại không nạp lần hai");
    }

    private void load() throws Exception { new InitialData(db, imageDao, true, true).run(null); }

    private void none(String problem, String sql) throws SQLException { assertEquals(0, count("(" + sql + ") x"), problem); }
}
