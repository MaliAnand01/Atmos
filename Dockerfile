FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY Atmos_Backend/pom.xml .
COPY Atmos_Backend/src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
# Sized for a free 512 MB host
CMD ["java", "-Duser.timezone=Asia/Kolkata", "-Xmx200m", "-XX:MaxMetaspaceSize=150m", "-XX:+UseSerialGC", "-XX:TieredStopAtLevel=1", "-jar", "app.jar"]
