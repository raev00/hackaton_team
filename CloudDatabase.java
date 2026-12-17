package kg.tickets;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Подключение к облачной базе PostgreSQL (Neon, Render Postgres, Supabase).
 * Если задана переменная окружения DATABASE_URL вида
 * postgresql://user:password@host/dbname?sslmode=require,
 * она переводится в настройки Spring. Без неё работают настройки из application.properties (SQL Server).
 */
final class CloudDatabase {
    private CloudDatabase() {}

    static void configure() {
        String raw = System.getenv("DATABASE_URL");
        if (raw == null || raw.isBlank()) return;

        URI uri = URI.create(raw.trim());
        String scheme = uri.getScheme();
        if (!"postgres".equals(scheme) && !"postgresql".equals(scheme))
            throw new IllegalStateException("DATABASE_URL должна начинаться с postgresql://");

        // Параметры из адреса: оставляем все, кроме channel_binding (драйвер Java его не знает)
        List<String> params = new ArrayList<>();
        if (uri.getRawQuery() != null)
            for (String p : uri.getRawQuery().split("&"))
                if (!p.isBlank() && !p.startsWith("channel_binding=")) params.add(p);
        if (params.stream().noneMatch(p -> p.startsWith("sslmode="))) params.add("sslmode=require");

        String port = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        String jdbcUrl = "jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + "?" + String.join("&", params);

        System.setProperty("spring.datasource.url", jdbcUrl);
        System.setProperty("spring.datasource.driver-class-name", "org.postgresql.Driver");
        String userInfo = uri.getRawUserInfo();
        if (userInfo != null) {
            int colon = userInfo.indexOf(':');
            System.setProperty("spring.datasource.username", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
            System.setProperty("spring.datasource.password", colon < 0 ? "" : decode(userInfo.substring(colon + 1)));
        }
        System.setProperty("tickets.init-schema", "true");
        System.out.println("База данных: облачный PostgreSQL (" + uri.getHost() + ")");
    }

    private static String decode(String s) {
        // URLDecoder превращает "+" в пробел, а в пароле "+" это просто плюс
        return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
