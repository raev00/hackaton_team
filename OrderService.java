package kg.tickets.service;

import kg.tickets.dto.BuyResponse;
import kg.tickets.exception.ApiException;
import kg.tickets.model.Listing;
import kg.tickets.model.ListingStatus;
import kg.tickets.model.Order;
import kg.tickets.repository.ListingRepository;
import kg.tickets.repository.OrderRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** Покупка. Настоящей оплаты здесь нет: заказ просто записывается в базу. */
@Service
public class OrderService {

    /** Комиссия сервиса в сомах, платит покупатель. */
    static final int COMMISSION = 20;

    private final ListingRepository listings;
    private final OrderRepository orders;

    public OrderService(ListingRepository listings, OrderRepository orders) {
        this.listings = listings;
        this.orders = orders;
    }

    @Transactional   // транзакция: либо всё, либо ничего
    public BuyResponse buy(long buyerId, long listingId) {
        // Из двух одновременных покупателей это получится только у одного
        if (listings.markSold(listingId, buyerId) == 0) throw whyNot(listingId, buyerId);

        int price = listings.findById(listingId).orElseThrow().price();
        int total = price + COMMISSION;
        long orderId = orders.create(listingId, buyerId, price, COMMISSION, total);
        return new BuyResponse(orderId, listingId, price, COMMISSION, total);
    }

    public List<Order> mine(long userId) {
        return orders.findByBuyer(userId);
    }

    private ApiException whyNot(long listingId, long buyerId) {
        Listing l = listings.findById(listingId).orElse(null);
        if (l == null) return new ApiException(404, "Билет не найден");
        if (l.sellerId() == buyerId) return new ApiException(400, "Нельзя купить свой билет");
        if (l.status() == ListingStatus.SOLD) return new ApiException(409, "Билет уже продан");
        if (l.status() == ListingStatus.CANCELLED) return new ApiException(404, "Билет снят с продажи");
        if (l.status() == ListingStatus.DRAFT || l.fileName() == null)
            return new ApiException(409, "Продавец ещё не загрузил файл билета, купить его пока нельзя");
        if (!l.eventDate().isAfter(LocalDateTime.now())) return new ApiException(409, "Мероприятие уже прошло");
        return new ApiException(409, "Билет недоступен для покупки");
    }
}
