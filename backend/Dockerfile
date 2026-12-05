# Backend image: Spring Boot on Java 21 with Tesseract OCR (rus, kaz, eng). Build: docker build -t unidocs-backend backend
# Runs as a non-root user; uploads and the semantic-search model live in volumes (deploy/docker-compose.yml).

# ---- build ----
FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

# Dependencies first, so a code change does not download them again.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/ src/
# application.yml is not in git: the image uses the template (every value is ${ENV:default}) plus application-prod.yml.
RUN cp src/main/resources/application.example.yml src/main/resources/application.yml \
    && ./mvnw -B -q -DskipTests package \
    && cp target/doc-assistant-*.jar /build/app.jar

# ---- run ----
FROM eclipse-temurin:21-jre

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        tesseract-ocr tesseract-ocr-rus tesseract-ocr-kaz tesseract-ocr-eng curl ca-certificates \
    && rm -rf /var/lib/apt/lists/*

RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /app --shell /usr/sbin/nologin app \
    && mkdir -p /app/uploads /app/models \
    && chown -R app:app /app

WORKDIR /app
COPY --from=build /build/app.jar /app/app.jar
COPY --chmod=755 docker/entrypoint.sh /app/entrypoint.sh

USER app

# 4 GB server: PostgreSQL and Caddy run next to it; ONNX Runtime and Tesseract use memory outside the heap.
ENV SPRING_PROFILES_ACTIVE=prod \
    JAVA_OPTS="-Xmx1536m -XX:+UseG1GC -XX:+ExitOnOutOfMemoryError -Dfile.encoding=UTF-8" \
    UPLOAD_DIR=/app/uploads \
    EMBEDDING_MODEL_DIR=/app/models/multilingual-e5-small

VOLUME ["/app/uploads", "/app/models"]
EXPOSE 8080
ENTRYPOINT ["/app/entrypoint.sh"]
