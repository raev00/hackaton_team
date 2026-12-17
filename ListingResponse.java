package kg.tickets.dto;

import kg.tickets.model.Listing;

import java.time.LocalDateTime;

/** То, что видит клиент. Имени файла билета здесь специально нет. */
public record ListingResponse(long id, long sellerId, String title, String category, String city, String venue,
                              LocalDateTime eventDate, String description, int originalPrice, int price,
                              String status, boolean hasFile) {

    public static ListingResponse from(Listing l) {
        return new ListingResponse(l.id(), l.sellerId(), l.title(), l.category().name(), l.city(), l.venue(),
                l.eventDate(), l.description(), l.originalPrice(), l.price(), l.status().name(),
                l.fileName() != null);
    }
}
