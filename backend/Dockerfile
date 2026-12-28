FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B clean package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S taskorbit && adduser -S taskorbit -G taskorbit \
    && mkdir -p /app/uploads && chown -R taskorbit:taskorbit /app
COPY --from=builder /app/target/taskorbit-backend-*.jar app.jar
USER taskorbit
EXPOSE 8080
ENV JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -Duser.timezone=Asia/Kolkata"
ENTRYPOINT ["sh", "-c", "if [ -z \"$DB_URL\" ] && [ -n \"$DATABASE_URL\" ]; then export DB_URL=\"jdbc:postgresql://$(echo \"$DATABASE_URL\" | sed -E 's#^postgres(ql)?://([^@]+@)?##; s#\\?.*$##')\"; fi; exec java $JAVA_OPTS -jar app.jar"]
