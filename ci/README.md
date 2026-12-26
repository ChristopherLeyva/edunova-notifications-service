# GitLab CI/CD de `vg-ms-notifications`

El pipeline se ejecuta en GitLab. No depende de Jenkins ni de GitHub Actions.

## Jobs

1. **`unit-tests`** — ejecuta `./mvnw clean verify`, publica los resultados JUnit y JaCoCo, y conserva el JAR para la prueba de carga. Proporciona PostgreSQL efímero mediante `IT_R2DBC_URL`, `IT_R2DBC_USERNAME` e `IT_R2DBC_PASSWORD` e inicializa el esquema oficial `database/schema.sql` para ejecutar también la integración R2DBC. Las pruebas y producción utilizan el mismo archivo, sin una copia simplificada. La suite incluye, entre otras, estas pruebas unitarias de `NotificationService`: envío correcto, clave idempotente duplicada y rechazo de mensaje vacío.
2. **`jmeter-load`** — inicia una instancia efímera de PostgreSQL y Notifications, y ejecuta escenarios VERDE (1 usuario), AMARILLO (3 concurrentes) y ROJO (5 concurrentes) contra `POST /api/notifications/send`. Compara errores y p95 con umbrales, genera resumen y reportes HTML/JTL. ROJO es informativo; solo VERDE falla por superar el límite.
3. **`sonarcloud`** — si está configurado el token, compila producción y pruebas, importa el reporte JaCoCo del job `unit-tests`, sube el análisis y espera el Quality Gate. Usa la cobertura de la ejecución con integración, sin sustituirla por otra ejecución que omita persistencia. El job conserva el enlace al proyecto para interpretar bugs, vulnerabilidades, code smells y cobertura. Organización `edunova-notifications-christopher-leyva`, proyecto privado `edunova-notifications-christopher-leyva_vg-ms-notifications`, rama principal `develop`.
4. **`slack-success` / `slack-failure`** — envían el resultado del pipeline mediante un Incoming Webhook.
5. **PR241**: `ArchitectureTest` corre siempre con las pruebas. El checker externo se ejecuta si se define `STANDARDS_CHECKER_REPO` con una URL accesible por el runner. No se usa un include privado inaccesible, porque GitLab impediría crear todo el pipeline.

Antes de Maven, `unit-tests` ejecuta `EnglishIdentifierCheck` con el parser de
JDK 21 para detectar identificadores históricos en declaraciones Java. El chequeo
incluye parámetros y variables locales y permite los literales del contrato
JSON/SQL. `ArchitectureTest` protege la separación de comandos/resultados y
`ContractCompatibilityTest` mantiene las 62 referencias de compatibilidad de
la versión anterior a la traducción.

## Variables de GitLab

Configurar en **Settings → CI/CD → Variables**; usar `Masked` y `Protected` cuando aplique:

| Variable | Requerida para | Valor |
|---|---|---|
| `SONAR_TOKEN` | Ejecutar SonarCloud | Token de análisis del proyecto |
| `SONAR_PROJECT_KEY` | Opcional | Por defecto `edunova-notifications-christopher-leyva_vg-ms-notifications` |
| `SONAR_ORGANIZATION` | Opcional | Por defecto `edunova-notifications-christopher-leyva` |
| `SLACK_WEBHOOK_URL` | Notificaciones Slack | Incoming Webhook del canal acordado |
| `STANDARDS_CHECKER_REPO` | Checker externo opcional | URL del checker común accesible por el runner |

Los jobs de SonarCloud y Slack quedan omitidos si faltan sus variables; las pruebas unitarias siguen siendo obligatorias. SonarCloud muestra el estado del Quality Gate y el enlace al reporte. El job JMeter descarga Apache JMeter 5.6.3 desde el archivo oficial, por lo que el runner necesita acceso saliente a Internet.

La organización se creó con la prueba gratuita Team de 14 días el 21/10/2026,
sin tarjeta. Revisar su vigencia antes de la evaluación; no es una suscripción
permanente. El repositorio GitLab y el proyecto SonarCloud permanecen privados.
