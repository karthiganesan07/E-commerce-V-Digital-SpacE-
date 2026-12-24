FROM maven:3.9-eclipse-temurin-17

WORKDIR /app

COPY pom.xml .
COPY src src

RUN mvn clean package -DskipTests

EXPOSE 8090

ENTRYPOINT ["java", "-jar", "target/customer-0.0.1-SNAPSHOT.jar"]