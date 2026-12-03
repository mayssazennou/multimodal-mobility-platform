# ---------- Étape 1 : build (génération JAXB + jar) ----------
FROM maven:3-eclipse-temurin-25 AS build
WORKDIR /build

# Cache des dépendances : on copie d'abord le pom seul
COPY pom.xml .
RUN mvn -B dependency:go-offline

# Puis les sources (dont src/main/resources/wsdl/air.wsdl)
COPY src ./src
RUN mvn -B package -DskipTests

# ---------- Étape 2 : exécution ----------
FROM eclipse-temurin:25-jre
WORKDIR /app

COPY --from=build /build/target/air-bridge-0.0.1-SNAPSHOT.jar app.jar
ADD https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases/download/v2.34.0/opentelemetry-javaagent.jar /app/otel-agent.jar

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
