package kg.tickets.model;

import java.time.LocalDateTime;

/** Покупка вместе с названием и датой мероприятия. */
public record Order(long id, long listingId, String title, LocalDateTime eventDate,
                    int price, int commission, int total, LocalDateTime createdAt) {}
