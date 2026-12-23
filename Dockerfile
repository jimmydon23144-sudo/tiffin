FROM node:22-bookworm-slim AS web
WORKDIR /web
COPY frontend/package*.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY backend/ ./
COPY --from=web /web/dist/ ./src/main/resources/static/
RUN mvn -B -DskipTests package

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /build/target/tiffin-hub-backend-1.0.0.jar app.jar
USER 10001:10001
ENV SPRING_PROFILES_ACTIVE=clientdemo
EXPOSE 10000
ENTRYPOINT ["java","-Xmx256m","-XX:ActiveProcessorCount=2","-Xss512k","-jar","app.jar"]
