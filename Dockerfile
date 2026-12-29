FROM node:22-bookworm-slim AS ui
WORKDIR /ui
COPY web/package*.json ./
RUN npm ci
COPY web/ ./
RUN npm run build

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /suite
COPY pom.xml ./
COPY backend/ backend/
COPY --from=ui /ui/dist web/dist/
RUN mvn -B -ntp package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /suite/backend/leen-app/target/leen-suite-*.jar suite.jar
USER 10001:10001
ENV LEEN_BIND=0.0.0.0
EXPOSE 8080
ENTRYPOINT ["java","-jar","suite.jar"]
