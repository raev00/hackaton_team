package kg.tickets;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.init.DataSourceInitializer;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.sql.DataSource;

/** Точка входа. Запускайте этот класс. */
@SpringBootApplication
public class TicketApplication {

    public static void main(String[] args) {
        // В облаке (Render) база задаётся переменной DATABASE_URL, локально используется SQL Server
        CloudDatabase.configure();
        SpringApplication.run(TicketApplication.class, args);
    }

    /** В облаке сами создаём таблицы PostgreSQL при запуске (если их ещё нет). */
    @Bean
    DataSourceInitializer schema(DataSource dataSource, @Value("${tickets.init-schema:false}") boolean enabled) {
        DataSourceInitializer init = new DataSourceInitializer();
        init.setDataSource(dataSource);
        init.setDatabasePopulator(new ResourceDatabasePopulator(new ClassPathResource("schema-postgresql.sql")));
        init.setEnabled(enabled);
        return init;
    }

    /** Проверяем базу сразу при запуске, чтобы ошибка была видна тут же. */
    @Bean
    ApplicationRunner checkDatabase(JdbcClient jdbc) {
        return args -> {
            jdbc.sql("SELECT COUNT(*) FROM users").query(Integer.class).single();
            System.out.println("Подключение к базе данных: OK");
        };
    }

    /** CORS: разрешаем фронтенду с другого адреса обращаться к серверу. */
    @Bean
    WebMvcConfigurer cors() {
        return new WebMvcConfigurer() {
            @Override
            public void addCorsMappings(CorsRegistry registry) {
                registry.addMapping("/api/**").allowedOrigins("*")
                        .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                        .exposedHeaders("Content-Disposition");
            }
        };
    }
}
