# ProyectoKoala: inventario y kardex

Sistema de gestión de inventario y reportes de kardex, formado por cuatro microservicios (**Catálogo**, **Inventario**, **Órdenes** y **Notificaciones**) detrás de un API Gateway. Está hecho en Java 21 con Spring Boot y WebFlux, con arquitectura hexagonal, CQRS en Inventario y una saga coreografiada por eventos en Kafka.

## Estado

* **Hecho**: la documentación, la CI y la protección de `main`, el POM padre (`pom.xml`) y el esqueleto del servicio de Catálogo (`catalog/`). El esqueleto incluye la seguridad con Keycloak, los logs estructurados, los health checks y las migraciones de su base.
* **Pendiente**: el dominio y los endpoints de Catálogo, los demás servicios y el entorno local con Docker Compose. Cada uno llega con su propio ticket.

## Cómo construir

Requisitos:

* **JDK 21**. Maven no hace falta: el repositorio trae el Maven Wrapper (`./mvnw`, o `mvnw.cmd` en Windows), que descarga la versión fijada.
* **Docker** en ejecución, solo para los tests de integración (Testcontainers levanta `postgres:18-alpine`).

| Comando | Qué hace |
|---|---|
| `./mvnw verify` | Compila, revisa el formato y corre los tests unitarios y de integración, con la cobertura de JaCoCo. Es lo mismo que corre la CI. |
| `./mvnw test` | Solo los tests unitarios; no necesita Docker. |
| `./mvnw spotless:apply` | Formatea el código (Google Java Format, estilo AOSP). `verify` falla si el formato no está aplicado. |
| `./mvnw -pl catalog verify` | Lo mismo que `verify`, solo para un módulo. |

### Correr `catalog` en local

El servicio necesita un PostgreSQL y un realm de Keycloak, y toma su configuración solo de variables de entorno (no hay valores por defecto). Fuera de Docker Compose usa su propio par de puertos del host, para no chocar con el gateway ni con los demás servicios (ADR-0029):

| Variable | Ejemplo |
|---|---|
| `SERVER_PORT` | `8110` |
| `MANAGEMENT_SERVER_PORT` | `8111` |
| `CATALOG_DB_HOST` | `localhost` |
| `CATALOG_DB_PORT` | `5432` |
| `CATALOG_DB_NAME` | `catalog` |
| `CATALOG_DB_USER` | `catalog` |
| `CATALOG_DB_PASSWORD` | (la del usuario de la base) |
| `KEYCLOAK_ISSUER_URI` | `http://localhost:8180/realms/koala` |
| `KEYCLOAK_JWK_SET_URI` | `http://localhost:8180/realms/koala/protocol/openid-connect/certs` |

Con las variables definidas, `./mvnw -pl catalog spring-boot:run`. La API queda en `http://localhost:8110`, y salud y métricas en `http://localhost:8111/actuator/health` y `/actuator/prometheus`. Flyway aplica las migraciones al arrancar, en el esquema `catalog`.

`KEYCLOAK_ISSUER_URI` debe ser la misma URL pública con la que se pidió el token (`KC_HOSTNAME` de Keycloak); si no coincide, todo token se rechaza con 401. La tabla de puertos de todos los servicios y las direcciones de cada entorno están en [ADR-0029](docs/adr/0029-puertos-y-direcciones-por-entorno.md).

### Actualizar Maven

La versión de Maven está fijada en `.mvn/wrapper/maven-wrapper.properties`. Al subirla, se cambian juntos `distributionUrl` y `distributionSha256Sum` (el SHA-256 publicado junto al zip en Maven Central); si no coinciden, el wrapper se niega a descargar.

## Documentación

| Documento | Contenido |
|---|---|
| [`docs/README.md`](docs/README.md) | Requisitos, máquina de estados del pedido, arquitectura y stack |
| [`docs/vision.md`](docs/vision.md) | Problema, alcance y usuarios |
| [`docs/glosario.md`](docs/glosario.md) | Lenguaje ubicuo: español en los documentos, inglés en el código |
| [`docs/domain-model.md`](docs/domain-model.md) | Modelo de dominio |
| [`docs/architecture/`](docs/architecture/) | Context map, atributos de calidad, modelo C4 y modelo de datos |
| [`docs/api/`](docs/api/) | Contratos OpenAPI y AsyncAPI |
| [`docs/adr/`](docs/adr/README.md) | Decisiones de arquitectura |
| [`docs/strategies/`](docs/strategies/) | Seguridad, observabilidad y testing |
| [`docs/conventions.md`](docs/conventions.md) | Convenciones del repositorio: ramas, commits, PR, formato y secretos |

## Cómo contribuir

Todo cambio sigue [`docs/conventions.md`](docs/conventions.md): una rama `feature/KOAL-N` desde `main`, un commit con formato `tipo(alcance): KOAL-N descripción` y un PR a `main`.
