# Monivaiheinen kontin rakennus (multi-stage build):
# 1) Maven-kontissa käännetään jar-paketti
# 2) ajokonttiin kopioidaan vain jar ja JRE (pienempi image)
FROM docker.io/library/maven:3-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
# Ladataan riippuvuudet omassa kerroksessaan (layer cache): kun vain
# lähdekoodi muuttuu, riippuvuuksia ei ladata uudelleen.
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

FROM docker.io/library/eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/target/names-and-addresses-1.0.0.jar app.jar
ENV DB_PATH=/app/data/names.db
RUN mkdir -p /app/data
EXPOSE 8081
# --enable-native-access: sqlite-jdbc lataa natiivikirjaston (JNI), Java 25 varoittaa muuten
ENTRYPOINT ["java", "--enable-native-access=ALL-UNNAMED", "-jar", "/app/app.jar"]
