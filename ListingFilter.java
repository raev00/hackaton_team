package kg.tickets.dto;

public record ListingFilter(String q, String category, String city, Integer minPrice, Integer maxPrice,
                            String dateFrom, String dateTo) {}
