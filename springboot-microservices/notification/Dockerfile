FROM maven:3.9-eclipse-temurin-17

WORKDIR /app

COPY pom.xml .
COPY src src

RUN mvn clean package -DskipTests

EXPOSE 8040

ENTRYPOINT ["java", "-jar", "target/notification-0.0.1-SNAPSHOT.jar"]