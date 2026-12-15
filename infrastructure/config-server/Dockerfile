FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY . .
WORKDIR /app/infrastructure/config-server
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
COPY --from=build /app/infrastructure/config-server/build/libs/*.jar app.jar
EXPOSE 8888
ENTRYPOINT ["java", "-jar", "app.jar"]