# Build từ thư mục gốc của repo: docker build -f backend/Dockerfile .
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
# Tải thư viện ở bước riêng: sửa code thì Docker dùng lại bước này. Không dùng "--mount=type=cache" vì Railway từ chối
COPY pom.xml .
COPY desktop/pom.xml desktop/
COPY shared/pom.xml shared/
COPY backend/pom.xml backend/
RUN mvn -q -B -pl backend -am package -DskipTests -Dspring-boot.repackage.skip
COPY shared shared
COPY backend backend
RUN mvn -q -B -pl backend -am package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home app && mkdir /logs && chown app /logs
USER app
COPY --from=build /src/backend/target/backend-*.jar /app.jar
EXPOSE 8080
# Kiểm tra mật khẩu Argon2id dùng RAM ngoài heap, nên không để Java chiếm hết RAM của container
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=50", "-jar", "/app.jar"]
