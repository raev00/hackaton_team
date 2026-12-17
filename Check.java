package kg.tickets.service;

import kg.tickets.exception.ApiException;

/** Проверка входных данных. */
final class Check {
    static String text(String value, String field, int max) {
        if (value == null || value.isBlank()) throw new ApiException(400, "Заполните поле " + field);
        String s = value.trim();
        if (s.length() > max) throw new ApiException(400, "Поле " + field + " длиннее " + max + " символов");
        return s;
    }

    static int number(Integer value, String field) {
        if (value == null) throw new ApiException(400, "Заполните поле " + field);
        return value;
    }
}
