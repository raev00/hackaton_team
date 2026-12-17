package kg.tickets.dto;

public record BuyResponse(long orderId, long listingId, int price, int commission, int total) {}
