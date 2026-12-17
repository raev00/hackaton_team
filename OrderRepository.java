package kg.tickets.repository;

import kg.tickets.model.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

/** SQL для покупок. */
@Repository
public class OrderRepository {
    private final JdbcClient jdbc;

    public OrderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public long create(long listingId, long buyerId, int price, int commission, int total) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO orders(listing_id, buyer_id, price, commission, total, created_at) VALUES (?, ?, ?, ?, ?, ?)")
                .params(listingId, buyerId, price, commission, total, LocalDateTime.now())
                .update(keys, "id");
        return keys.getKey().longValue();
    }

    public List<Order> findByBuyer(long buyerId) {
        return jdbc.sql("""
                        SELECT o.id, o.listing_id, l.title, l.event_date, o.price, o.commission, o.total, o.created_at
                        FROM orders o JOIN listings l ON l.id = o.listing_id
                        WHERE o.buyer_id = ?
                        ORDER BY o.created_at DESC, o.id DESC
                        """)
                .params(buyerId)
                .query((rs, n) -> new Order(rs.getLong("id"), rs.getLong("listing_id"), rs.getString("title"),
                        rs.getObject("event_date", LocalDateTime.class), rs.getInt("price"),
                        rs.getInt("commission"), rs.getInt("total"),
                        rs.getObject("created_at", LocalDateTime.class)))
                .list();
    }

    public boolean isBuyer(long listingId, long userId) {
        return jdbc.sql("SELECT COUNT(*) FROM orders WHERE listing_id = ? AND buyer_id = ?")
                .params(listingId, userId).query(Integer.class).single() > 0;
    }
}
