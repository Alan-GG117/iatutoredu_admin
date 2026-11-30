# syntax=docker/dockerfile:1
#
# Imagen del microservicio administrativo iaTutorEDU (Spring Boot 4, JDK 21).
#
#   docker build -t iatutoreduadmin .
#   docker run --rm -p 8080:8080 --env-file .env -e DB_URL=jdbc:mysql://host.docker.internal:3306/iatutoredu iatutoreduadmin
#
# La configuración llega solo por variables de entorno (ver .env.example). La imagen no incluye .env ni secretos.
# Las pruebas no se ejecutan aquí: córrelas con ./mvnw test antes de construir.

# ---------- Etapa 1: compilación ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# Primero el wrapper y el pom, para que la descarga de dependencias quede en caché mientras no cambie el pom.
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline

COPY src/ src/
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -DskipTests \
    && cp target/iatutoreduadmin-*.jar app.jar

# Separa el jar en capas (dependencias / código) para que una reconstrucción solo cambie la capa de la aplicación.
RUN java -Djarmode=tools -jar app.jar extract --layers --launcher --destination extracted

# ---------- Etapa 2: ejecución ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

# Usuario sin privilegios.
RUN groupadd --system app && useradd --system --gid app --no-create-home app

COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER app

# UTC, igual que el contenedor MySQL de docker-compose.yml (las fechas de negocio usan LocalDateTime).
ENV TZ=UTC \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -Duser.timezone=UTC"

EXPOSE 8080

ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
