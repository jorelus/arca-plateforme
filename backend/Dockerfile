# Image du backend pour l'environnement de démonstration (Render).
# Construction : docker build -t arca-backend backend/
# Les tests ne tournent pas ici : ils demandent une base PostgreSQL et passent dans l'intégration continue.

FROM eclipse-temurin:21-jdk AS construction
WORKDIR /src
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY src/ src/
RUN ./mvnw -B -q package -DskipTests && cp target/*.jar application.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --uid 10001 arca
COPY --from=construction /src/application.jar application.jar
USER arca
ENV ARCA_PORT=8080 \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/application.jar"]
