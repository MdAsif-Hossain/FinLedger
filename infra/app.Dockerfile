FROM node:24.15.0-bookworm-slim AS web
WORKDIR /build/web
COPY web/package*.json ./
RUN npm ci --ignore-scripts --no-audit --no-fund
COPY web/ ./
RUN npm run build

FROM maven:3.9.11-eclipse-temurin-21 AS java
WORKDIR /build
COPY backend/ backend/
COPY --from=web /build/web/dist web/dist
RUN mvn -f backend/pom.xml -B package -DskipTests

FROM eclipse-temurin:21-jre-jammy
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
RUN groupadd --gid 10001 finledger && useradd --uid 10001 --gid finledger --no-create-home finledger
WORKDIR /app
COPY --from=java /build/backend/target/finledger-0.1.0-SNAPSHOT.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
