# ---------- Stage 1: build frontend ----------
FROM node:24-alpine AS frontend-build
WORKDIR /app
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
RUN npm run build

# ---------- Stage 2: build backend (frontend dist baked into static/) ----------
FROM gradle:8.14-jdk21 AS backend-build
WORKDIR /app
COPY backend/build.gradle backend/settings.gradle ./
# Warm the dependency cache so source changes don't re-download everything
RUN gradle dependencies --no-daemon -q || true
COPY backend/src ./src
COPY --from=frontend-build /app/dist ./src/main/resources/static
RUN gradle bootJar --no-daemon

# ---------- Stage 3: runtime ----------
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=backend-build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
