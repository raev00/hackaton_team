package kg.tickets.repository;

import kg.tickets.model.Category;
import kg.tickets.model.Listing;
import kg.tickets.model.ListingStatus;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.*;

/** SQL для объявлений. */
@Repository
public class ListingRepository {
    private static final String SELECT = """
            SELECT id, seller_id, title, category, city, venue, event_date, description,
                   original_price, price, status, file_name
            FROM listings
            """;

    private static final RowMapper<Listing> MAPPER = (rs, n) -> new Listing(
            rs.getLong("id"), rs.getLong("seller_id"), rs.getString("title"),
            Category.valueOf(rs.getString("category")), rs.getString("city"), rs.getString("venue"),
            rs.getObject("event_date", LocalDateTime.class), rs.getString("description"),
            rs.getInt("original_price"), rs.getInt("price"),
            ListingStatus.valueOf(rs.getString("status")), rs.getString("file_name"));

    private final JdbcClient jdbc;

    public ListingRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Поиск только среди продающихся билетов. null означает "фильтр не задан". */
    public List<Listing> search(String q, String category, String city, Integer minPrice, Integer maxPrice,
                                LocalDateTime from, LocalDateTime before) {
        StringBuilder sql = new StringBuilder(SELECT + " WHERE status = 'ACTIVE' AND event_date > ?");
        List<Object> args = new ArrayList<>();
        args.add(LocalDateTime.now());

        if (q != null) {
            sql.append(" AND (LOWER(title) LIKE ? ESCAPE '!' OR LOWER(venue) LIKE ? ESCAPE '!')");
            String like = "%" + q.toLowerCase(Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![") + "%";
            args.add(like);
            args.add(like);
        }
        if (category != null) {
            sql.append(" AND category = ?");
            args.add(category.toUpperCase(Locale.ROOT));
        }
        if (city != null) {
            sql.append(" AND LOWER(city) = ?");
            args.add(city.toLowerCase(Locale.ROOT));
        }
        if (minPrice != null) {
            sql.append(" AND price >= ?");
            args.add(minPrice);
        }
        if (maxPrice != null) {
            sql.append(" AND price <= ?");
            args.add(maxPrice);
        }
        if (from != null) {
            sql.append(" AND event_date >= ?");
            args.add(from);
        }
        if (before != null) {
            sql.append(" AND event_date < ?");
            args.add(before);
        }
        sql.append(" ORDER BY event_date, id");
        return jdbc.sql(sql.toString()).params(args).query(MAPPER).list();
    }

    public Optional<Listing> findById(long id) {
        return jdbc.sql(SELECT + " WHERE id = ?").params(id).query(MAPPER).optional();
    }

    public List<Listing> findBySeller(long sellerId) {
        return jdbc.sql(SELECT + " WHERE seller_id = ? ORDER BY created_at DESC, id DESC")
                .params(sellerId).query(MAPPER).list();
    }

    public long create(long sellerId, Listing l) {
        GeneratedKeyHolder keys = new GeneratedKeyHolder();
        jdbc.sql("""
                        INSERT INTO listings(seller_id, title, category, city, venue, event_date, description,
                                             original_price, price, status, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?)
                        """)
                .params(sellerId, l.title(), l.category().name(), l.city(), l.venue(), l.eventDate(),
                        l.description(), l.originalPrice(), l.price(), LocalDateTime.now())
                .update(keys, "id");
        return keys.getKey().longValue();
    }

    /** Меняет только своё и не проданное. Возвращает число изменённых строк. */
    public int update(long id, long sellerId, Listing l) {
        return jdbc.sql("""
                        UPDATE listings SET title = ?, category = ?, city = ?, venue = ?, event_date = ?,
                               description = ?, original_price = ?, price = ?
                        WHERE id = ? AND seller_id = ? AND status IN ('DRAFT','ACTIVE')
                        """)
                .params(l.title(), l.category().name(), l.city(), l.venue(), l.eventDate(), l.description(),
                        l.originalPrice(), l.price(), id, sellerId)
                .update();
    }

    public int cancel(long id, long sellerId) {
        return jdbc.sql("""
                        UPDATE listings SET status = 'CANCELLED'
                        WHERE id = ? AND seller_id = ? AND status IN ('DRAFT','ACTIVE')
                        """)
                .params(id, sellerId).update();
    }

    /**
     * Защита от повторной покупки: SOLD ставится, только если билет ещё ACTIVE.
     * И только если продавец уже загрузил файл билета (file_name IS NOT NULL).
     */
    public int markSold(long id, long buyerId) {
        return jdbc.sql("""
                        UPDATE listings SET status = 'SOLD'
                        WHERE id = ? AND status = 'ACTIVE' AND file_name IS NOT NULL
                          AND seller_id <> ? AND event_date > ?
                        """)
                .params(id, buyerId, LocalDateTime.now()).update();
    }

    public boolean fileUsedElsewhere(String hash, long listingId) {
        return jdbc.sql("SELECT COUNT(*) FROM listings WHERE file_hash = ? AND id <> ? AND status <> 'CANCELLED'")
                .params(hash, listingId).query(Integer.class).single() > 0;
    }

    /** Файл хранится прямо в базе (file_data): диск облачного сервера стирается при перезапуске. */
    public int attachFile(long id, long sellerId, String fileName, String hash, byte[] data) {
        return jdbc.sql("""
                        UPDATE listings SET file_name = ?, file_hash = ?, file_data = ?, status = 'ACTIVE'
                        WHERE id = ? AND seller_id = ? AND status IN ('DRAFT','ACTIVE')
                        """)
                .params(fileName, hash, data, id, sellerId).update();
    }

    /** Содержимое файла билета или null, если в базе его нет. */
    public byte[] fileData(long id) {
        List<byte[]> rows = jdbc.sql("SELECT file_data FROM listings WHERE id = ?")
                .params(id).query((rs, n) -> rs.getBytes("file_data")).list();
        return rows.isEmpty() ? null : rows.get(0);
    }
}
