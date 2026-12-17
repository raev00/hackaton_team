package kg.tickets.service;

import kg.tickets.dto.*;
import kg.tickets.exception.ApiException;
import kg.tickets.model.Category;
import kg.tickets.model.Listing;
import kg.tickets.model.ListingStatus;
import kg.tickets.repository.ListingRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** Правила для объявлений. */
@Service
public class ListingService {

    /** Максимальная цена в процентах от номинала. Если меняете, поменяйте и ck_price_80 в SQL. */
    static final int MAX_PERCENT = 80;

    private final ListingRepository listings;

    public ListingService(ListingRepository listings) {
        this.listings = listings;
    }

    public List<ListingResponse> search(ListingFilter f) {
        LocalDate from = day(f.dateFrom(), "dateFrom");
        LocalDate to = day(f.dateTo(), "dateTo");
        return toResponses(listings.search(blankToNull(f.q()), blankToNull(f.category()), blankToNull(f.city()),
                f.minPrice(), f.maxPrice(),
                from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay()));
    }

    /** Черновики и удалённые не показываем. */
    public ListingResponse one(long id) {
        return listings.findById(id)
                .filter(l -> l.status() == ListingStatus.ACTIVE || l.status() == ListingStatus.SOLD)
                .map(ListingResponse::from)
                .orElseThrow(() -> new ApiException(404, "Билет не найден"));
    }

    public List<ListingResponse> mine(long userId) {
        return toResponses(listings.findBySeller(userId));
    }

    public CreatedListingResponse create(long userId, ListingRequest request) {
        long id = listings.create(userId, validate(request));
        return new CreatedListingResponse(id, "DRAFT",
                "Загрузите файл билета, чтобы объявление стало видно покупателям");
    }

    public void update(long userId, long id, ListingRequest request) {
        if (listings.update(id, userId, validate(request)) == 0) throw notEditable(id, userId);
    }

    /** Удаление "мягкое": строка остаётся в базе со статусом CANCELLED. */
    public void delete(long userId, long id) {
        if (listings.cancel(id, userId) == 0) throw notEditable(id, userId);
    }

    /** Почему объявление нельзя менять. */
    ApiException notEditable(long id, long userId) {
        Listing l = listings.findById(id).orElse(null);
        if (l == null) return new ApiException(404, "Объявление не найдено");
        if (l.sellerId() != userId) return new ApiException(403, "Это чужое объявление");
        return new ApiException(409, "Проданное или удалённое объявление менять нельзя");
    }

    /** Все проверки полей объявления в одном месте. */
    private Listing validate(ListingRequest r) {
        Category category;
        try {
            category = Category.valueOf(Check.text(r.category(), "category", 20).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ApiException(400, "category: CONCERT, EVENT или CINEMA");
        }

        LocalDateTime date;
        try {
            date = LocalDateTime.parse(Check.text(r.eventDate(), "eventDate", 30));
        } catch (DateTimeParseException e) {
            throw new ApiException(400, "eventDate в формате 2027-01-31T19:00");
        }
        if (!date.isAfter(LocalDateTime.now())) throw new ApiException(400, "Мероприятие уже прошло");

        int original = Check.number(r.originalPrice(), "originalPrice");
        int price = Check.number(r.price(), "price");
        if (original < 1 || original > 1_000_000) throw new ApiException(400, "originalPrice от 1 до 1000000");
        if (price < 1) throw new ApiException(400, "price должна быть больше 0");
        // Проверка 80% в целых числах, без ошибок округления
        if (price * 100L > (long) original * MAX_PERCENT)
            throw new ApiException(400, "Цена не может быть выше " + MAX_PERCENT + "% от номинала (максимум "
                    + (original * MAX_PERCENT / 100) + " сом)");

        return new Listing(0, 0, Check.text(r.title(), "title", 200), category, Check.text(r.city(), "city", 100),
                Check.text(r.venue(), "venue", 200), date, Check.text(r.description(), "description", 1000),
                original, price, ListingStatus.DRAFT, null);
    }

    private static List<ListingResponse> toResponses(List<Listing> list) {
        return list.stream().map(ListingResponse::from).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static LocalDate day(String value, String name) {
        if (blankToNull(value) == null) return null;
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new ApiException(400, name + " в формате 2027-01-31");
        }
    }
}
