# ---- Smart Krishi backend: build with Maven, run on a small Java 21 runtime ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
# Tests run on your laptop (mvnw test); the image build skips them to stay fast.
RUN mvn -q -B -DskipTests package && cp target/smart-krishi-backend-*.jar /app.jar

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 app
COPY --from=build /app.jar /app/app.jar
USER app
EXPOSE 8080
# Small heap: friendly to an 8 GB laptop running everything at once.
ENTRYPOINT ["java", "-Xms128m", "-Xmx512m", "-jar", "/app/app.jar"]
