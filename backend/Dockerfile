# 1. aşama: Maven + Java 25 ile jar derlenir (testler Jenkins'te ayrı aşamada koşar).
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -B -q dependency:go-offline
COPY src ./src
RUN mvn -B -q -DskipTests package

# 2. aşama: yalnızca Java 25 çalışma ortamı ve jar.
FROM eclipse-temurin:25-jre
# curl: docker-compose.yml'deki sağlık kontrolü için.
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
