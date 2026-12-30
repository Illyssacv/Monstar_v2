# Build từ thư mục gốc của repo: docker build -f backend/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY desktop/pom.xml desktop/
COPY shared shared
COPY backend backend
RUN --mount=type=cache,target=/root/.m2 mvn -q -B -pl backend -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home app && mkdir /logs && chown app /logs
USER app
COPY --from=build /src/backend/target/backend-*.jar /app.jar
EXPOSE 8080
# Kiểm tra mật khẩu Argon2id dùng RAM ngoài heap, nên không để Java chiếm hết RAM của container
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app.jar"]
