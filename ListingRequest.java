package kg.tickets.dto;

public record ListingRequest(String title, String category, String city, String venue, String eventDate,
                             String description, Integer originalPrice, Integer price) {}
