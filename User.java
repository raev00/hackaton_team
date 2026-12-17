package kg.tickets.model;

/** Строка таблицы users. */
public record User(long id, String email, String name, String passwordHash) {}
