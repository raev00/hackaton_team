package kg.tickets.dto;

public record TicketFile(byte[] data, String contentType, String downloadName) {}
