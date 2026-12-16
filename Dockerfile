FROM eclipse-temurin:17.0.21.1_2-jdk-alpine-3.23 AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN ./mvnw -q -B dependency:go-offline
COPY src src
# Testler Docker gerektirdiği için imaj derlenirken değil, CI'da çalışır.
RUN ./mvnw -q -B -DskipTests package

FROM eclipse-temurin:17.0.21.1_2-jre-alpine-3.23
RUN addgroup -S app && adduser -S -G app app
WORKDIR /app
COPY --from=build /app/target/hotel-*.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
