FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
COPY src src
COPY fixtures fixtures
RUN mvn -B package
FROM eclipse-temurin:21-jre
COPY --from=build /build/target/workshop-catalogue.jar /app.jar
ENTRYPOINT ["java","-jar","/app.jar"]
CMD ["serve"]
