FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml mvnw ./
COPY .mvn .mvn
COPY src src
RUN ./mvnw -q -DskipTests package

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 emulator
WORKDIR /app
COPY --from=build /src/target/quarkus-app/ /app/
RUN mkdir -p /keys /data && chown -R emulator:emulator /app /keys /data
USER emulator
ENV AGT_SOFTWARE_KEYS=/keys/software
ENV AGT_TAXPAYER_KEYS=/keys/taxpayer
ENV AGT_AUDIT_LOG=/data/audit.log
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --retries=5 CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080' || exit 1
ENTRYPOINT ["java", "-jar", "/app/quarkus-run.jar"]
