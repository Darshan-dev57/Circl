# build stage: dependencies are their own layer, so code changes do not download them again
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -B -ntp -q dependency:go-offline
COPY src src
RUN mvn -B -ntp -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home circl
COPY --from=build /src/target/circl-*.jar app.jar
USER circl
EXPOSE 8080
# A container host that probes the port with a short budget needs this JVM up quickly, so it
# runs C1 only, with a serial GC and lazy beans, rather than tuned to stay hot for hours.
ENTRYPOINT ["java", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "-Xss512k", "-XX:MaxRAMPercentage=75", "-Dspring.jmx.enabled=false", "-Dspring.main.lazy-initialization=true", "-jar", "/app/app.jar"]
