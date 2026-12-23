FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY . .
RUN sh gradlew --no-daemon bootJar :sample-receiver:jar

FROM eclipse-temurin:17-jre-alpine AS demo
COPY --from=build /src/sample-receiver/build/libs/sample-receiver.jar /demo.jar
USER nobody
ENTRYPOINT ["java", "-jar", "/demo.jar"]

FROM eclipse-temurin:17-jre-alpine AS raven
COPY --from=build /src/build/libs/raven-1.0.0.jar /app.jar
ENV SERVER_ADDRESS=0.0.0.0
EXPOSE 8080
USER nobody
ENTRYPOINT ["java", "-jar", "/app.jar"]
