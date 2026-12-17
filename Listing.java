package kg.tickets.model;

import java.time.LocalDateTime;

/** Строка таблицы listings. */
public record Listing(long id, long sellerId, String title, Category category, String city, String venue,
                      LocalDateTime eventDate, String description, int originalPrice, int price,
                      ListingStatus status, String fileName) {}
