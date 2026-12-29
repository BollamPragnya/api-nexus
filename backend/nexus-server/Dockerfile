FROM eclipse-temurin:21-jdk AS builder
WORKDIR /build
COPY . .
RUN sh mvnw -B -ntp -pl nexus-server -am -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=builder /build/nexus-server/target/nexus-server-*.jar /app/server.jar
USER 10001
ENTRYPOINT ["java","-jar","/app/server.jar"]
