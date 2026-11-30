FROM eclipse-temurin:21-jdk AS build
WORKDIR /build

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/ src/
RUN ./mvnw -B -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app

COPY --from=build /build/target/config.server-0.0.1-SNAPSHOT.jar app.jar
RUN mkdir -p /home/config-server && chown 10001:10001 /home/config-server
ENV HOME=/home/config-server
USER 10001:10001
EXPOSE 8888
ENTRYPOINT ["java", "-Duser.home=/home/config-server", "-jar", "/app/app.jar"]
