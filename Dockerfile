# Сборка и запуск tickety на Render (или любом сервере с Docker).
# Шаг 1: собираем jar с помощью Maven
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline || true
COPY src ./src
RUN mvn -B -q -DskipTests package

# Шаг 2: запускаем только готовый jar (образ меньше и быстрее)
FROM eclipse-temurin:17-jre
WORKDIR /app
# Время сервера = время Бишкека: даты мероприятий вводятся по местному времени
ENV TZ=Asia/Bishkek
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
CMD ["java", "-XX:MaxRAMPercentage=75", "-Duser.timezone=Asia/Bishkek", "-jar", "app.jar"]
