# ADR-0029: Puertos fijos en el contenedor y direcciones por entorno

* **Estado**: Aceptado
* **Fecha**: 2026-12-01
* **Ticket**: KOAL-15

## Contexto

El primer servicio, Catálogo, ya escucha en el puerto 8080 y publica actuator en el 8081 (`security.md` 7). Vienen tres más, el gateway, Keycloak y la infraestructura, y el proyecto se despliega en Docker Compose y en Kubernetes con kind (`docs/README.md` 5). Más adelante habrá certificación y producción (ADR-0003).

Hay que decidir qué puerto usa cada componente en cada entorno, y cómo se encuentran los servicios entre sí y con Keycloak. Tres hechos condicionan la decisión:

* **Lo único expuesto hacia afuera es el gateway** (ADR-0015, `security.md` 6.3). Actuator no se enruta (`security.md` 7), y Kafka y Kafka Connect no se publican (ADR-0026).
* **La imagen de cada servicio debe ser la misma en todos los entornos.** Solo cambian las variables de entorno (`conventions.md` 8).
* **El emisor debe ser el mismo por dentro y por fuera** (`security.md` 4.2): Keycloak fija un nombre público con `KC_HOSTNAME`, y cada servicio configura por separado el emisor esperado y la dirección interna de las claves. Falta decir qué valores toman en cada entorno.

## Decisión

### 1. El puerto dentro del contenedor es fijo y es el mismo en todos los entornos

* Cada microservicio y el gateway escuchan la API en el **8080** y actuator en el **8081** (`server.port` y `management.server.port`).
* Cada componente es un contenedor aparte, así que los puertos no chocan.
* Los servicios se encuentran **por nombre, no por puerto**: `http://catalog:8080`. En Docker Compose, por la red interna. En Kubernetes, con un `Service` por microservicio, que mantiene el 8080.

### 2. Hacia afuera solo se exponen el gateway y Keycloak

| Entorno | Gateway | Keycloak | Todo lo demás |
|---|---|---|---|
| Docker Compose y kind | `http://localhost:8080` | `http://localhost:8180` | Solo lo que se usa desde las herramientas de desarrollo (tabla de 3) |
| Certificación y producción | `https://api.<dominio>`, en el 443 | `https://auth.<dominio>`, en el 443 | Sin puerto externo |

* En kind, el gateway y Keycloak se publican al host con los mismos puertos que en Compose, para que el flujo sea igual en los dos despliegues (ADR-0015).
* En certificación y producción, el 443 lo pone el balanceador o el ingress, y TLS termina ahí (`security.md` 9). Los contenedores siguen en el 8080 y el 8081.

### 3. Puertos del host en desarrollo

Se usan cuando un servicio corre fuera de Compose (`./mvnw spring-boot:run`, o desde el IDE) mientras el resto vive en Compose. Todos comparten `localhost`, así que cada servicio necesita su propio par de puertos.

| Componente | API | Actuator |
|---|---|---|
| Gateway | 8080 | 8081 |
| Catálogo | 8110 | 8111 |
| Inventario | 8120 | 8121 |
| Órdenes | 8130 | 8131 |
| Notificaciones | 8140 | 8141 |
| Keycloak | 8180 | — |
| PostgreSQL (instancia compartida en desarrollo, ADR-0003) | 5432 | — |
| MongoDB | 27017 | — |
| Grafana | 3000 | — |
| Kafka y Kafka Connect | no se publican (ADR-0026) | — |

* **Regla de la numeración**: cada servicio tiene un bloque de 10 a partir del 8110 (`81N0` para la API y `81N1` para actuator). Un servicio nuevo toma el siguiente bloque libre. El 8180 queda reservado para Keycloak.
* **No cambia el código**: el 8080 y el 8081 de `application.yml` se reemplazan con las variables `SERVER_PORT` y `MANAGEMENT_SERVER_PORT`.
* **Dentro de Compose, los servicios no publican su puerto al host**: se llega a ellos por el gateway, y Prometheus los consulta por la red interna. La tabla aplica cuando el servicio corre fuera de Compose.

### 4. El issuer es la URL pública de Keycloak y las claves se piden por la red interna

Concreta `security.md` 4.2 con los valores de cada entorno:

* **`KEYCLOAK_ISSUER_URI` es siempre la URL pública del realm**, la misma con la que el usuario pide el token: `http://localhost:8180/realms/koala` en desarrollo y `https://auth.<dominio>/realms/koala` en certificación y producción. El servicio solo la compara como texto con el `iss` del token; no la llama.
* **`KC_HOSTNAME` de Keycloak es esa misma URL pública**, así el `iss` es igual sin importar por qué dirección llegó la petición.
* **`KEYCLOAK_JWK_SET_URI` es la dirección por la que el servicio llega a Keycloak.**
  * Dentro de Compose o de Kubernetes, es la dirección interna: `http://keycloak:8080/realms/koala/protocol/openid-connect/certs`.
  * Fuera de Compose, es la pública: `http://localhost:8180/...`.
* **Las dos variables son obligatorias**: con `jwk-set-uri` definido, el servicio no necesita llamar al issuer al arrancar.

## Alternativas consideradas

| Alternativa | Por qué no |
|---|---|
| **Un puerto distinto dentro de cada contenedor** (Catálogo en 8110, Inventario en 8120…) | Ata la imagen a un número que solo importa en desarrollo, y obliga a recordar un puerto por servicio también en Kubernetes, donde el `Service` ya lo resuelve. |
| **Publicar todos los servicios al host en Compose** | Permite saltarse el gateway en desarrollo. Así un error de enrutamiento o de seguridad no se ve hasta otro entorno, y se pierde el flujo único de ADR-0015. |
| **Puertos aleatorios en desarrollo** (`server.port=0`) | No hay una dirección fija que poner en el gateway, en Prometheus ni en las colecciones de prueba. |
| **Una sola URL de Keycloak para el issuer y para las claves** | Dentro de la red de contenedores, `localhost` es el propio contenedor, y la URL interna no coincide con el `iss` del token. Una de las dos validaciones falla. |
| **Agregar `keycloak` al archivo `hosts` de la máquina** | Lo resuelve en una máquina, pero es un paso manual por cada desarrollador y no existe en la CI. |

## Consecuencias

**Positivas**
* La imagen y `application.yml` son los mismos en todos los entornos. Lo que cambia por entorno son las variables, que ya están parametrizadas.
* La superficie expuesta es la misma en todos los entornos: el gateway y Keycloak.
* Un servicio se puede correr desde el IDE, con el resto en Compose, sin tocar la configuración del proyecto.

**Negativas / costos aceptados**
* En desarrollo hay que mantener la tabla de puertos del host. Un servicio nuevo debe tomar su bloque aquí.
* Un servicio que corre fuera de Compose usa direcciones distintas (`localhost:<puerto>` en lugar del nombre del servicio). Las variables lo absorben, pero hay que definirlas bien.
* Si `KC_HOSTNAME` no coincide con `KEYCLOAK_ISSUER_URI`, todo token se rechaza con 401. Es el primer punto que hay que revisar si falla la autenticación.

**Cómo se verifica**: revisión de `docker-compose.yml` y de los manifiestos de kind (solo el gateway, Keycloak y las herramientas de desarrollo tienen puertos publicados; todos los contenedores usan el 8080 y el 8081); un test de humo que pide un token a Keycloak por su URL pública y llama a un endpoint protegido a través del gateway.

## Referencias

* `docs/strategies/security.md` 4.2, 6.3, 7 y 9
* `docs/README.md` 5
* ADR-0003, ADR-0013, ADR-0015, ADR-0026
