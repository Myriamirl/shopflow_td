FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY . .
WORKDIR /app/services/catalog-service
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /app/services/catalog-service/build/libs/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]