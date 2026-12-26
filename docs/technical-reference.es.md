# vg-ms-notifications · Microservicio de Notificaciones

Bandeja de notificaciones, conversaciones, historial, acuses de recibo, difusión de
comunicados, control de acceso de dispositivos móviles y el flujo completo de
justificación de faltas.

Este servicio **no es quien avisa**: los demás le escriben. Recibe el evento,
lo persiste y expone la bandeja, el historial y las conversaciones para Educom
y el panel web.

```text
Puerto          5088 (SERVER_PORT)
Maven groupId   pe.edu.vallegrande
Paquete raíz    pe.edu.vallegrande.vgmsnotifications
Perfil          dev | prod  (SPRING_PROFILES_ACTIVE)
Base de datos   PostgreSQL por R2DBC
```

![Ecosistema de notificaciones](ecosistema.svg)

> Los diagramas de este documento son SVG animados: las rutas muestran el recorrido
> de la petición y los pasos se resaltan en el orden en que ocurren.

---

## Contenido

1. [Qué resuelve](#qué-resuelve)
2. [Arquitectura](#arquitectura)
3. [Estructura de paquetes](#estructura-de-paquetes)
4. [Flujo de envío](#flujo-de-envío)
5. [Cola de procesamiento](#cola-de-procesamiento)
6. [Acceso desde el celular](#acceso-desde-el-celular)
7. [Justificación de faltas](#justificación-de-faltas)
8. [Ecosistema](#ecosistema)
9. [Contrato de envío](#contrato-de-envío)
10. [API](#api)
11. [Modelo de datos](#modelo-de-datos)
12. [Seguridad y multi-tenancy](#seguridad-y-multi-tenancy)
13. [Configuración](#configuración)
14. [Resiliencia y observabilidad](#resiliencia-y-observabilidad)
15. [Pruebas](#pruebas)
16. [Ejecución y despliegue](#ejecución-y-despliegue)
17. [Replicar el estándar](#replicar-el-estándar)

---

## Qué resuelve

Hay cinco problemas distintos conviviendo en el mismo dominio de negocio, y cada
uno había resuelto su propio envío por su cuenta. Este servicio los centraliza:

| Necesidad | Antes | Ahora |
|---|---|---|
| Avisar a un apoderado | Cada módulo armaba su propio mensaje | Un contrato: `POST /api/v1/notifications/deliveries` |
| No duplicar avisos | Dependía de cada emisor | `idempotency_key` en la bandeja |
| Consultar avisos en el celular | Dependía del emisor | Bandeja al abrir o actualizar Educom |
| Saber si el mensaje se leyó | No había registro | `notification_history`, acuses y respuestas |
| Que un padre entre al celular sin contraseña | Lógica duplicada en el front | Solicitud de acceso, aprobación y tokens propios |
| Justificar una falta | Flujo suelto | Solicitud, plazos, estados y aviso al personal |

Lo que este servicio **no** hace: no decide a quién avisar, no redacta el
mensaje y no guarda asistencia ni calificaciones. Solo entrega, conserva y
registra.

---

## Arquitectura

Arquitectura hexagonal en tres capas, con dependencias hacia el núcleo.
`ArchitectureTest` comprueba las reglas de dependencia y de nombres durante las pruebas.


![Arquitectura hexagonal: infrastructure, application y domain, con las dependencias apuntando hacia adentro](arquitectura.svg)


**Las reglas, y por qué existen**

| Regla | Motivo |
|---|---|
| `domain` no importa Spring | El negocio se prueba y se lee sin framework |
| `domain` no depende de `application` ni de `infrastructure` | La capa más estable es la que menos cambia |
| `application` no depende de `infrastructure` | Los casos de uso no saben si el destino es R2DBC, HTTP o un mock |
| Solo `infrastructure` lleva anotaciones de persistencia | `@Table`, `@Id` y `@Column` viven en las entidades, no en el negocio |
| Las entidades y los `*SpringRepository` viven en `postgres` | La tecnología de la base de datos queda confinada |
| Los adaptadores con sufijo `Adapter` viven en `infrastructure` | El nombre delata el papel y la ubicación |
| Los casos de uso `*Service` viven en `application.usecase` | Cada acción depende de los puertos del dominio |
| Nada bajo `com.vg` | La raíz canónica es única en todo el proyecto |
| Sin ciclos entre capas | Un ciclo indica que el diseño volvió sobre sí mismo |

Los errores de negocio viven en `domain.exception` y no contienen códigos HTTP.
`BusinessErrors` crea las excepciones tipadas sin frameworks ni un adaptador
artificial. El `GlobalExceptionHandler` de `infrastructure` decide el estado
HTTP por tipo y construye respuestas públicas controladas.

---

## Estructura de paquetes

Identidad institucional según STD-005 y GLOBAL-PACKAGE-001: `pe.edu.vallegrande` como
`groupId`, `vg-ms-notifications` como nombre técnico y
`pe.edu.vallegrande.vgmsnotifications` como paquete base. Las fuentes y pruebas
se ubican bajo `src/{main,test}/java/pe/edu/vallegrande/vgmsnotifications/`.

```
pe.edu.vallegrande.vgmsnotifications
├── NotificationsApplication                      clase principal
├── domain
│   ├── model                             entidades y agregados de negocio
│   │   ├── command                       instrucciones de casos de uso (*Command)
│   │   └── result                        resultados y proyecciones del núcleo
│   ├── vo                                value objects y enums
│   ├── exception                         excepciones tipadas de negocio
│   └── port
│       ├── in                            contratos de casos de uso
│       └── out                           puertos de repositorio, cliente y seguridad
├── application
│   ├── usecase                           una clase por acción de negocio
│   ├── dto/{request,response}            entrada y resultado de broadcast
│   └── mapper                            proyección del resultado de broadcast
└── infrastructure
    ├── adapter
    │   ├── in/rest
    │   │   ├── controller                 XRest, uno por entidad
    │   │   ├── dto/{request,response}     contratos HTTP
    │   │   └── mapper                    HTTP <-> dominio
    │   └── out
    │       ├── persistence/postgres
    │       │   ├── entity                 modelo SQL, con anotaciones Spring Data
    │       │   ├── repository             XRepository de Spring Data
    │       │   ├── mapper                 dominio <-> entity y payload de evento <-> JSON
    │       │   └── XPersistenceAdapter    implementa el puerto de salida
    │       └── client/{academic,attendance,enrollment,institution,metrics,security,user}
    │           ├── dto                    contratos HTTP externos
    │           ├── mapper                 dominio <-> DTO externo
    │           └── XClientAdapter         implementa el puerto de cliente
    └── config · exception · security
```

El flujo de dependencias va siempre hacia el núcleo: `rest -> port/in ->
usecase -> port/out <- persistencia/cliente`. El dominio no importa Spring, HTTP
ni base de datos, y los casos de uso no conocen Spring Data ni clientes
concretos.

La colección Postman vigente está en `src/main/resources/doc/notifications.postman_collection.json`.
El job `standards-check` usa las variables de CI `STANDARDS_CHECKER_REPO` y
`STANDARDS_WEBHOOK_URL`, configuradas fuera del repositorio.

---

## Flujo de envío

El servicio resuelve la institución, comprueba la idempotencia y registra el
aviso en la bandeja y el historial.




Detalles que importan:

- **Idempotencia.** Si llega la misma `idempotency_key`, el servicio devuelve el
  identificador del aviso original en lugar de duplicarlo. Un reintento del
  emisor no genera dos notificaciones.
- **Canales.** `web`, `externo` y `ambos` se conservan por compatibilidad del
  contrato. La entrega disponible se consulta desde la bandeja; no hay un
  proveedor de notificaciones push configurado.
- **Títulos.** Si el emisor no manda `titulo`, el servicio cae al `tipo`, para
  que la bandeja nunca muestre una cadena vacía.
- **Conversación implícita.** Cada aviso queda asociado a una conversación entre
  emisor y destinatario, de modo que la bandeja y el chat comparten hilo.

---

## Cola de procesamiento

La cola conserva el estado de procesamiento, los reintentos y el último error.
El servicio registra el resultado en el historial. Educom consulta los avisos
al abrir o actualizar la bandeja; no se envían notificaciones mediante Firebase.

---

## Acceso desde el celular

Un apoderado no tiene contraseña en el sistema: se verifica su identidad contra
el servicio de usuarios y un administrador aprueba el acceso al dispositivo.


![Acceso del celular: verificar, solicitar, aprobar, entrar y recibir tokens](acceso.svg)


Reglas que sostienen el flujo:

- La solicitud expira a los **5 minutos**: si nadie la aprueba a tiempo, se
  expira sola y hay que empezar de nuevo.
- Cada dispositivo tiene **una** solicitud viva: pedir acceso otra vez desde el
  mismo celular invalida la anterior.
- Cerrar sesión revoca la sesión en servidor; el refresh token no revive.

---

## Justificación de faltas

El padre ve las faltas que puede justificar, envía su solicitud y el personal la
resuelve. El plazo es corto y está en el código, no en el front.

![Estados y validaciones de la justificación](justificacion.svg)

Los estados posibles son `PENDIENTE`, `APROBADA` y `RECHAZADA`, y las
validaciones se aplican en este orden:

| Regla | Motivo |
|---|---|
| La asistencia debe estar en estado `F` | No se justifican tardanzas ni horas presentes |
| La falta no puede ser futura | Nadie justifica lo que aún no ocurrió |
| Máximo **2 días naturales** desde la falta | El plazo vive en `DIAS_LIMITE`, no en el cliente |
| El padre debe estar registrado contra la falta | Evita solicitudes huérfanas |

Al resolverse, el servicio notifica al personal involved por el mismo
contrato de envío que el resto del ecosistema. Si ese aviso falla, la
solicitud queda guardada igual y el fallo queda registrado.

---

## Ecosistema

Los emisores escriben siempre en el mismo contrato. Los títulos legíveis los
envía cada emisor, y el servicio solo cae al `tipo` si no llegan.

| Emisor | Endpoint | Tipos que envía |
|---|---|---|
| vg-ms-attendance | `POST /api/v1/notifications/deliveries` | `falta`, `tardanza`, `falta_justificada`, `falta_acumulada` |
| vg-ms-events | `POST /api/v1/notifications/deliveries` | `evento` |
| vg-ms-advice | `POST /api/v1/notifications/deliveries` | `incidencia`, `seguimiento_incidencia`, `citacion` |
| vg-ms-tutorias | `POST /api/v1/notifications/deliveries` | `tutoria`, `tutoria_sesion` |
| vg-ms-eval-grading | `POST /api/v1/notifications/deliveries` | `boletin`, `calificacion` |
| vg-ms-eval-catalog | `POST /api/v1/notifications/deliveries` | `boletin` (cierre de periodo) |
| App móvil y panel web | `/api/v1/mobile/**`, `/api/v1/notifications/**` | consumen lectura, acuses y justificaciones |

Y en sentido contrario, este servicio llama a:

| Servicio | Puerto | Para qué |
|---|---|---|
| vg-ms-user | 5082 | Datos del remitente, del apoderado y del tenant |
| vg-ms-enrollment | 5087 | Datos del alumno y de su matricula |
| vg-ms-attendance | 5085 | Fallas del alumno en el flujo de justificación |

---

## Contrato de envío

```http
POST /api/v1/notifications/deliveries
Content-Type: application/json
X-Internal-Secret: <INTERNAL_SECRET>
X-User-Id: <uuid del emisor>
```

```json
{
  "destinatarioId": "9f2c...-uuid-del-apoderado",
  "studentId": "1a44...-uuid-del-alumno",
  "tipo": "falta",
  "titulo": "Falta registrada el lunes 12",
  "mensaje": "Se registró una inasistencia. Puede justificarla desde la app.",
  "canal": "ambos",
  "prioridad": "normal",
  "senderUserId": "7c31...-uuid-del-emisor",
  "idempotencyKey": "attendance:falta:2026-05-12:1a44..."
}
```

| Campo | Obligatorio | Notas |
|---|---|---|
| `destinatarioId` | sí | Usuario que recibe el aviso |
| `studentId` | no | UUID del estudiante asociado al aviso. Se puede omitir o enviar como `null` en avisos generales. Si se envía un valor, debe ser un UUID distinto de cero. |
| `tipo` | sí | Se usa como título y para clasificar |
| `titulo` | no | Si falta, se usa `tipo` |
| `mensaje` | sí | Cuerpo visible |
| `canal` | no | `externo`, `ambos`; por defecto solo bandeja |
| `prioridad` | no | `normal` o `alta` |
| `senderUserId` | no | Si falta, se resuelve por el gateway |
| `idempotencyKey` | no | Máximo 100 caracteres; evita duplicados |

---

## API

Todas las rutas cuelgan de `/api/v1/notifications` o `/api/v1/mobile`. Las que
requieren padre autenticado viajan con `Authorization: Bearer <token>`.

### Notificaciones

| Método | Ruta | Qué hace |
|---|---|---|
| `POST` | `/api/v1/notifications/deliveries` | Envía un aviso |
| `GET` | `/api/v1/notifications/history` | Historial paginado |
| `GET` | `/api/v1/notifications/history/users/{userId}` | Historial de un usuario |
| `GET` | `/api/v1/notifications/inbox/users/{userId}` | Bandeja del usuario |
| `GET` | `/api/v1/notifications/inbox/users/{userId}/count` | Contador de no leídas |
| `PUT` | `/api/v1/notifications/inbox/{id}/read` | Marca una como leída |
| `PUT` | `/api/v1/notifications/inbox/read-all` | Marca todas como leídas |
| `POST` | `/api/v1/notifications/broadcasts` | Difusión a un conjunto de destinatarios |
| `GET` | `/api/v1/notifications/broadcasts/recipients` | Destinatarios de una difusión |

El envío y la consulta de destinatarios tienen permisos independientes:

| Operación | Roles autorizados |
|---|---|
| Enviar una difusión | `ADMIN`, `DIRECTOR`, `COORDINATOR`, `SECRETARY`, `DEVELOPER`, `TEACHER` |
| Consultar `/broadcast/recipients` | `ADMIN`, `DIRECTOR`, `COORDINATOR`, `SECRETARY`, `DEVELOPER` |

El docente puede enviar avisos sin acceder al listado de destinatarios de esta
consulta. Los roles distintos de `ADMIN` necesitan una sede resuelta; los
filtros de institución, grado y sección se mantienen en el caso de uso.

Para reintentar `POST /api/v1/notifications/broadcasts`, reutiliza el encabezado
`Idempotency-Key` (hasta 100 caracteres alfanuméricos o `._:-`). La clave
identifica un envío por sede y remitente. Cada destinatario se valida antes de
guardar el aviso y un UUID repetido en la lista recibe una sola copia.
El segmento `CUSTOM` permite destinatarios activos de la sede. Para `ALL`,
`GRADE` y `SECTION`, se comprueba la pertenencia al grupo seleccionado.
En el POST, `GRADE` requiere `gradeId` y `SECTION` requiere `gradeId` y
`sectionId` como parámetros de consulta.

### Acuses y respuestas

| Método | Ruta | Qué hace |
|---|---|---|
| `POST` | `/api/v1/notifications/acknowledgments/{notificationId}/confirm` | Confirma recepción |
| `POST` | `/api/v1/notifications/acknowledgments/{notificationId}/respond` | Responde con una nota |
| `GET` | `/api/v1/notifications/acknowledgments/{notificationId}/check` | Estado del acuse |
| `GET` | `/api/v1/notifications/acknowledgments/{notificationId}/responses` | Respuestas recibidas |
| `GET` | `/api/v1/notifications/acknowledgments/{notificationId}/stats` | Conteos de acuses |

### Conversaciones

| Método | Ruta | Qué hace |
|---|---|---|
| `POST` | `/api/v1/notifications/conversations` | Abre una conversación |
| `GET` | `/api/v1/notifications/conversations` | Lista del usuario |
| `GET` | `/api/v1/notifications/conversations/{id}` | Detalle |
| `POST` | `/api/v1/notifications/conversations/{id}/messages` | Envía un mensaje |
| `GET` | `/api/v1/notifications/conversations/{id}/messages` | Historial del hilo |
| `PUT` | `/api/v1/notifications/conversations/{id}/read` | Marca leído |
| `PUT` | `/api/v1/notifications/conversations/{id}/pin` | Fija o desfija con el campo JSON obligatorio `pinned` |
| `PUT` | `/api/v1/notifications/conversations/{id}` | Edita el título |
| `DELETE` | `/api/v1/notifications/conversations/{id}/trash` | Mueve a eliminadas, sin borrar filas |
| `PUT` | `/api/v1/notifications/conversations/{id}/restore` | Restaura el hilo |
| `GET` | `/api/v1/notifications/conversations?userId={id}&deleted=true` | Eliminadas que el usuario puede gestionar |
| `PUT` | `/api/v1/notifications/conversations/{id}/messages/{messageId}` | Edita texto propio |
| `DELETE` | `/api/v1/notifications/conversations/{id}/messages/{messageId}/trash` | Borrado lógico del mensaje |
| `PUT` | `/api/v1/notifications/conversations/{id}/messages/{messageId}/restore` | Restaura mensaje |

El DELETE histórico del hilo también es lógico. Los clientes nuevos usan `/trash`
para distinguir esta operación de versiones anteriores. El filtro `deleted=true`
también está disponible en el GET de mensajes. No se ofrece borrado definitivo.
La etapa 5 está implementada
localmente y pendiente de pruebas; no se ha desplegado.

La etapa 6 añade contexto institucional y
familiar mediante `GET /institution`, `GET /participants` y `GET /{id}/context`
sobre la misma base de conversaciones. Incluye selección institucional autorizada,
logos, vínculos aprobados y grado/sección reales desde Enrollment y Academic en
web y móvil. El catálogo académico usa una consulta interna firmada con
`ACADEMIC_NOTIFICATIONS_CONTEXT_SECRET`, compartido únicamente con Academic.
Configúralo en el entorno de ejecución antes de arrancar Notifications: debe
coincidir con el de Academic y tener al menos 32 caracteres. Se rechaza una
configuración vacía o demasiado corta al iniciar el servicio.
El alcance de implementación de esta etapa está cerrado y sus compilaciones y
pruebas locales se completaron durante la etapa 7.

La etapa 7 incorpora PDF institucional y
CSV completo de conversaciones, con validación de institución y cantidad de
mensajes, encabezado multipágina y colores limitados al módulo. La entrega local
incluye verificación de Notifications con PostgreSQL aislado, Academic, Angular y
Flutter, además de JARs, build web y APK de depuración. El pipeline remoto y el
despliegue corresponden a la subida posterior de los cambios a GitLab.

### Panel

| Método | Ruta | Qué hace |
|---|---|---|
| `GET` | `/api/v1/notifications/dashboard` | Indicadores generales |
| `GET` | `/api/v1/notifications/dashboard/engagement` | Tasas de interacción |
| `GET` | `/api/v1/notifications/dashboard/trends` | Tendencias por periodo |
| `GET` | `/api/v1/notifications/events` | Eventos registrados |
| `POST` | `/api/v1/notifications/events` | Registra un evento |

### Acceso a dispositivos

| Método | Ruta | Qué hace |
|---|---|---|
| `GET` | `/api/v1/notifications/access-requests` | Lista solicitudes, por estado |
| `POST` | `/api/v1/notifications/access-requests/{requestId}/approve` | Aprueba |
| `POST` | `/api/v1/notifications/access-requests/{requestId}/reject` | Rechaza |

### Móvil

| Método | Ruta | Qué hace |
|---|---|---|
| `POST` | `/api/v1/mobile/auth/access-requests` | Solicita acceso |
| `GET` | `/api/v1/mobile/auth/access-requests/{requestId}/status` | Estado de la solicitud |
| `POST` | `/api/v1/mobile/auth/access-requests/{requestId}/enter` | Entra y recibe tokens |
| `POST` | `/api/v1/mobile/auth/refresh` | Renueva el access token |
| `POST` | `/api/v1/mobile/auth/logout` | Cierra la sesión |
| `GET` | `/api/v1/mobile/sessions` | Sesiones activas |
| `DELETE` | `/api/v1/mobile/sessions/{sessionId}` | Revoca una sesión |
| `GET` | `/api/v1/mobile/devices` | Dispositivos del usuario |
| `PUT` | `/api/v1/mobile/devices/{deviceId}` | Renombra o marca de confianza |
| `DELETE` | `/api/v1/mobile/devices/{deviceId}` | Elimina un dispositivo |
| `GET` | `/api/v1/mobile/justifications/absences` | Faltas justificables |
| `POST` | `/api/v1/mobile/justifications` | Crea la solicitud |
| `GET` | `/api/v1/mobile/justifications/my` | Solicitudes del padre |
| `GET` | `/api/v1/mobile/justifications/pending` | Solicitudes por resolver |
| `POST` | `/api/v1/mobile/justifications/{id}/approve` | Aprueba |
| `POST` | `/api/v1/mobile/justifications/{id}/reject` | Rechaza con motivo |
| `POST` | `/api/v1/mobile/justifications/evidence` | Adjunta evidencia |

---

## Modelo de datos

Doce tablas funcionales, definidas en `src/main/resources/database/schema.sql`.
Las que sostienen el flujo de entrega son las tres primeras.

| Tabla | Para qué |
|---|---|
| `notification_inbox` | Bandeja del destinatario, con idempotencia y estado de lectura |
| `notification_queue` | Estado de procesamiento, reintentos y último error |
| `notification_history` | Traza de cada envío y su resultado |
| `notification_events` | Eventos sueltos registrados para análisis |
| `notification_responses` | Respuestas de los apoderados a un aviso |
| `broadcast_messages` | Comunicados de difusión |
| `conversations` | Hilos de conversación |
| `conversation_messages` | Mensajes dentro de un hilo |
| `mobile_access_requests` | Solicitudes de acceso al celular |
| `mobile_devices` | Dispositivos vinculados al acceso móvil |
| `mobile_sessions` | Sesiones activas y refresh tokens |
| `justification_requests` | Solicitudes de justificación de faltas |

El esquema se crea al arrancar (`spring.sql.init.mode: always`), porque el alta
de solicitudes de acceso depende de que su tabla exista.

Las etiquetas se almacenan en `notification_inbox.tags`; las métricas se calculan
desde bandeja e historial. No requieren tablas de catálogo o agregados adicionales.
El esquema incluye el almacenamiento para editar, eliminar lógicamente y restaurar
chats/mensajes; las acciones de API y UI de ese ciclo de vida se implementarán en
la etapa correspondiente..

---

## Seguridad y multi-tenancy

Las peticiones llegan por el gateway, que autentica al usuario y reenvía su
identidad en cabeceras. El servicio confía en esa identidad solo si el secreto
compartido viene bien.


![Cadena de seguridad: validación del secreto, identidad, tenant y rechazo](seguridad.svg)


| Cabecera | Quién la pone | Para qué |
|---|---|---|
| `X-Internal-Request` | Gateway | Marca la petición como interna |
| `X-Internal-Secret` | Gateway | Secreto compartido con los demás servicios |
| `X-User-Id` | Gateway | Usuario autenticado |
| `X-User-Role` | Gateway | Rol para las reglas de seguridad |
| `X-Tenant-Id` | Gateway | Sede verificada; se conserva solo en infraestructura |
| `Authorization` | Cliente | Token JWT del acceso móvil |

Las operaciones públicas de Educom permiten solicitar acceso, consultar el
estado, canjear una aprobación y renovar la sesión. Todas las rutas
`/actuator/**`, incluido health, y Swagger requieren `ADMIN`. Cerrar sesión y
administrar dispositivos requieren una identidad autenticada de apoderado.

El tenant se toma de la identidad verificada por el gateway o del claim de un
JWT validado, y se conserva en el contexto reactivo de infraestructura. Una cabecera `X-Tenant-Id`
enviada directamente por el cliente no define la sede. Si no hay tenant
verificado, las operaciones sobre datos de una sede se rechazan. La ausencia de
sede nunca habilita una consulta global: las consultas globales admitidas requieren `ADMIN`.

### Seguridad y autenticación móvil — SEC-002

**Proyecto:** EduNova. **Aplicación:** Educom. **Microservicio:**
`vg-ms-notifications`. **Fecha del registro:** 20 de noviembre de 2026.

Educom conserva un flujo propio de acceso para apoderados mediante DNI,
celular, vinculación institucional y aprobación del colegio. Este mecanismo
es distinto del inicio de sesión institucional mediante Keycloak y no compara
contraseñas de los usuarios localmente.

El proceso comprende las siguientes etapas:

1. El apoderado solicita acceso proporcionando su DNI y celular.
2. El servicio contrasta los datos con los registros institucionales.
3. El personal autorizado del colegio revisa la solicitud y aprueba o rechaza
   el acceso.
4. Una solicitud aprobada permite establecer una sesión móvil vinculada al
   apoderado y su dispositivo.
5. El PIN local desbloquea una sesión previamente habilitada; no sustituye la
   validación de sesión ni los permisos del servidor.

El alcance comprende la solicitud, consulta de estado, ingreso, renovación y
cierre de sesión bajo `/api/v1/mobile/auth/**`, así como la administración de
sesiones y dispositivos bajo `/api/v1/mobile/sessions/**` y
`/api/v1/mobile/devices/**`. No modifica la autenticación del frontend
institucional ni la de los demás microservicios.

**Naturaleza de la autenticación.** Notifications emite y verifica tokens
propios para este flujo móvil. Se documenta como un mecanismo alternativo, no
como una implementación de OIDC. Conocer el DNI y el celular no debe conceder
por sí solo acceso a recursos protegidos.

**Condiciones de seguridad.** El flujo debe mantener vencimiento y revocación
de sesiones, validación de tokens, protección de claves, controles contra
intentos repetidos y comprobaciones de identidad, institución y pertenencia
al recurso. La aprobación no concede privilegios administrativos ni acceso a
otras instituciones.

**Evaluación.** Este registro documenta el mecanismo y su alcance. No supone
el cumplimiento automático de SEC-002 ni de los demás controles. Su aceptación
corresponde a la revisión del estándar vigente y de las evidencias técnicas.

### Por qué este servicio sí aísla por sede

El aislamiento es un requisito del servicio. La aplicación obtiene la sede
mediante `TenantScopeClientPort` y la identidad mediante `CallerClientPort`;
no conoce filtros HTTP, Spring Security ni las claves del contexto reactivo.

- **Es un requisito del dominio.** Bandeja, notificaciones, conversaciones,
  acuses, dispositivos y sesiones de móvil se guardan en tablas con `tenant_id`.
  Son datos de una sede concreta: sin aislamiento, una sede podría leer las
  notificaciones de otra. El contexto no es una comodidad técnica, es la
   frontera que separa los datos de colegios distintos.
- **La sede viene de la identidad autenticada.** `TenantClaimWebFilter` usa
  `tenantId` o `tenant_id` de un JWT validado. El gateway puede completar la sede
  si presenta la credencial interna y el usuario delegado coincide con el
  sujeto del JWT. Las operaciones institucionales exigen una sede válida.
- **Se aplica a las consultas.** Bandeja, lectura, acuses, respuestas, historial
   personal, conversaciones y dashboard requieren sede, también para `ADMIN`.
   Solo `ADMIN` puede consultar eventos e historial de todas las sedes mediante
   los listados de gestión. Los otros roles gestores consultan su sede.
   Marcar un aviso o toda la bandeja como leída se limita a la cuenta
   autenticada, también para `ADMIN`. Las justificaciones comprueban identidad,
   rol y sede antes de aprobar o rechazar una solicitud.
- **Auditoría de notificaciones.** Los envíos y el procesamiento de eventos y
   cola registran el actor, la sede, el identificador disponible y el resultado
   de la operación. Las tareas programadas se identifican por su nombre.
- **Emisores internos anteriores.** Si falta la sede en un envío, se resuelve
   desde el destinatario. Si no se puede resolver, el envío falla: no se guarda
   una notificación sin aislamiento para ocultar la caída de un servicio.
- **Se aplica a la autorización.** El alcance de lo que se ve depende de la
   combinación de rol y sede. El dashboard siempre queda limitado a la sede
   verificada; el acceso global de `ADMIN` corresponde a las operaciones que lo
   admiten explícitamente.

En resumen: la sede se obtiene de la identidad, nunca de la petición, y se usa
tanto para filtrar datos como para acotar lo que un rol puede ver.

---

## Configuración

### Avisos en Educom

La bandeja carga los avisos al abrir, volver a la app o actualizar la lista.

### Variables obligatorias en producción

| Variable | Para qué |
|---|---|
| `SPRING_R2DBC_URL` | URL de la base de datos |
| `SPRING_R2DBC_USERNAME` | Usuario de la base |
| `SPRING_R2DBC_PASSWORD` | Contraseña de la base |
| `JWT_MOBILE_SECRET` | Firma de los tokens del celular |
| `INTERNAL_SECRET` | Secreto compartido con gateway y los demás servicios |

`JWT_MOBILE_SECRET` debe ser idéntico en Notifications y gateway (mínimo 32 bytes).
`INTERNAL_SECRET` debe coincidir en gateway, Notifications y emisores internos;
cambiarlo exige un despliegue coordinado. `KEYCLOAK_JWK_SET_URI` debe apuntar al
realm accesible desde el contenedor.
Ver la plantilla completa en [`.env.example`](.env.example); el archivo `.env`
real contiene secretos y no se versiona.

Opcionales con valor por defecto razonable: `SERVER_PORT` (5088),
`SERVICES_USER_URL` (5082), `SERVICES_ENROLLMENT_URL` (5087),
`SERVICES_ATTENDANCE_URL` (5085), `MOBILE_ACCESS_EXP_MINUTES` (5),
`MOBILE_ACCESS_TOKEN_EXP_MS` (1 h), `MOBILE_REFRESH_TOKEN_EXP_HOURS` (720).

### Activar el perfil

```bash
SPRING_PROFILES_ACTIVE=prod     # configurar en la plataforma de despliegue
SPRING_PROFILES_ACTIVE=dev      # desarrollo local
```

Si no se define ninguno, el servicio arranca solo con `application.yml`.
Compose no fuerza un perfil, pero carga `vg-ms-notifications/.env`: si ese archivo
define `prod`, el contenedor local también usará `prod`. Para desarrollar,
configurar `SPRING_PROFILES_ACTIVE=dev` en el entorno de desarrollo.

---

## Resiliencia y observabilidad

Las llamadas a los demás servicios están protegidas con Resilience4j:

| Servicio | Circuit breaker | Reintentos | Timeout |
|---|---|---|---|
| user | 50 % de fallos en 10 llamadas | 3 con backoff | 5 s |
| enrollment | 50 % de fallos en 10 llamadas | 3 con backoff | 5 s |

El circuito abre tras cinco llamadas y espera treinta segundos en estado abierto
antes de dejar pasar de nuevo.

Métricas y salud:

| Ruta | Qué expone |
|---|---|
| `/actuator/health` | Estado del servicio |
| `/actuator/metrics` | Métricas de Spring |
| `/actuator/prometheus` | Métricas para Prometheus |
| `/v3/api-docs` | Documentación OpenAPI |
| `/swagger-ui.html` | Navegación de la API |

---

### Identidad de envío, contexto y reintentos

`POST /api/v1/notifications/deliveries` exige un llamante autenticado y autorizado. Si el
cuerpo incluye `senderUserId`, debe coincidir con ese llamante; si se omite, el
caso de uso lo deriva de la identidad autenticada. No se utiliza el destinatario
como remitente alternativo. El comando valida identificadores, longitudes, canal,
prioridad y clave incluso cuando se invoca fuera del adaptador REST. Un gestor
sin institución autenticada no puede deducir otra institución del destinatario;
la resolución de contexto queda limitada a un administrador global o un llamante
interno verificado. Las respuestas de validación utilizan un catálogo público de
mensajes y nombres del contrato JSON, sin copiar plantillas de restricciones.

La creación de conversaciones admite la cabecera opcional `Idempotency-Key`
(1–100 caracteres: letras, números, punto, guion, guion bajo o dos puntos). La
misma clave por institución y creador devuelve la misma conversación; reutilizarla
con otro contenido o para una conversación eliminada produce conflicto. Para
clientes anteriores, la ausencia de clave deduplica por título normalizado, tipo
y conjunto de participantes. Una creación intencional distinta con el mismo
contenido debe usar otra clave. El agregado tiene una identidad estable basada
en SHA-256 y su inserción y participantes se serializan mediante un bloqueo
transaccional PostgreSQL. No se requieren columnas nuevas ni una migración SQL.

El contexto de una conversación se consulta por ID e institución desde el puerto
de persistencia antes de enriquecer participantes. Para segmentos por sección, el
servicio confirma en el catálogo académico de la institución que el grado y la
sección estén activos y que la sección pertenezca al grado antes de consultar
matrículas. Los eventos registran resultados `SUCCESS`, `FAILED` o `CANCELLED`.
El procesamiento de cada elemento de cola actualiza cola e historial dentro de
una transacción: un fallo deja el registro pendiente para reintentar. Las pruebas
de persistencia verifican concurrencia, reejecución y conteos finales, no solo
el número de invocaciones de mocks.

## Pruebas

```bash
./mvnw test                                   # suite completa
./mvnw test -Dtest=ArchitectureTest           # reglas del estándar
./mvnw test -Dtest=JustificationServiceTest   # flujo de justificaciones
```

Las pruebas de integración R2DBC se ejecutan al configurar `IT_R2DBC_URL` y
`IT_R2DBC_USERNAME` / `IT_R2DBC_PASSWORD`; sin base de integración se omiten. Las
pruebas de arquitectura y de casos de uso corren sin infraestructura externa.

Usar **JDK 21** para ejecutar también JaCoCo. El job `unit-tests` de GitLab
proporciona PostgreSQL efímero e inicializa el esquema oficial `database/schema.sql`, por lo que ejecuta
las pruebas de persistencia en lugar de omitirlas. Para reproducirlo sobre una
base **exclusivamente de pruebas**:

```bash
export IT_R2DBC_URL=r2dbc:postgresql://localhost:5432/notifications_test
export IT_R2DBC_USERNAME=test
export IT_R2DBC_PASSWORD=test
export SPRING_SQL_INIT_MODE=always
export SPRING_SQL_INIT_SCHEMA_LOCATIONS=classpath:database/schema.sql
export SPRING_SQL_INIT_SEPARATOR='^^^ END OF SCRIPT ^^^'
./mvnw clean verify
```

El chequeo de identificadores usa el parser de JDK 21, incluidos parámetros y
variables locales. Las cadenas del contrato JSON/SQL y los mensajes en español
son literales conservados deliberadamente:

```bash
java src/test/java/pe/edu/vallegrande/vgmsnotifications/infrastructure/naming/EnglishIdentifierCheck.java
```

`ContractCompatibilityTest` compara 55 contratos JSON y 7 mapeos SQL contra
huellas capturadas de `d1722cd` antes de traducir los identificadores. La prueba
verifica ida/vuelta JSON y columnas/valores SQL; la referencia no se regenera
para aceptar un cambio de nombres. La integración prueba también las consultas
derivadas de Spring Data sobre `recipient_id`, `channel` y `notification_type`.
La comparación SQL normaliza únicamente las columnas renombradas explícitamente.

---

## Ejecución y despliegue

### Local

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

El servicio escucha en `http://localhost:5088`. Con `dev` se requiere una base
accesible y un `JWT_MOBILE_SECRET` externo de al menos 32 bytes, además de las
variables de base de datos.

### Producción

En bases existentes, el esquema renombra las columnas dentro de una transacción
y conserva datos e índices. Coordinar el cambio de versión del contenedor con
la migración, ya que la versión anterior usa los nombres anteriores.

El perfil lo activa la plataforma de despliegue; el `Dockerfile` no se modifica para forzarlo.
La URL publicada no incluye contraseña y el `.env` real no se versiona.

```text
1. La plataforma de despliegue define las variables: SPRING_R2DBC_*, JWT_MOBILE_SECRET, INTERNAL_SECRET
2. La plataforma de despliegue define SPRING_PROFILES_ACTIVE=prod
3. El servicio arranca, ejecuta el esquema y queda en 5088
4. El gateway enruta /api/** hacia vg-ms-notifications
```

El orden importa: si falta un secreto, el servicio falla al arrancar y no
recibe tráfico a medias.

---

## Replicar el estándar

Este servicio es el piloto. La estructura que se ve aquí es la que deben
adoptar los demás microservicios del proyecto, y las reglas se comprueban
automáticamente con `ArchitectureTest`.

| Decisión | Motivo |
|---|---|
| Raíz `pe.edu.vallegrande.vgmsnotifications` | Un solo origen de verdad para el código |
| Interfaces de casos de uso como `<Verbo><Agregado>UseCase` | El nombre dice qué hace, no dónde vive |
| Sin prefijo `I` en interfaces | `NotificationInboxSpringRepository` se entiende sin convención |
| DTOs de entrada y salida separados | Un DTO de entrada no debería poder salir a la API por accidente |
| Dominio sin Spring | El negocio se lee y se prueba sin framework |
| Entidades con anotaciones solo en infraestructura | La base de datos es un detalle reemplazable |
| Errores de negocio en el dominio | La capa que lanza la excepción es la que la define |
| Excepciones tipadas sin código HTTP | El estado HTTP se decide en el handler de infraestructura |

Al migrar otro servicio, el orden que funcionó aquí es: mover el árbol y reescribir
paquetes, reorganizar capas, renombrar clases, purificar el dominio, y solo al
final añadir `ArchitectureTest` para que el estándar no vuelva a aflojarse.

### Identificadores y unicidad por institución

Attendance genera `attendance_records.id` como `BIGSERIAL PRIMARY KEY`. El
identificador es único en la base de una instancia de Attendance, y distintas
instancias pueden generar el mismo número. Notifications consulta la asistencia
con la sede del actor y limita a una solicitud pendiente por
`(tenant_id, attendance_id)`.

`mobile_devices.device_id` identifica una instalación y `mobile_sessions.refresh_token`
identifica una credencial de renovación. Ambos se resuelven antes de determinar
la sede de la sesión, por lo que mantienen unicidad global. La sede y el usuario
se comprueban al usar la sesión para acceder a recursos protegidos.


### SEC-011: identidad verificable en las llamadas a Attendance

Notifications exige un `JwtAuthenticationToken` autenticado en el contexto de
seguridad y transmite exactamente su Bearer. `X-Internal-Secret` y las cabeceras
de actor, por sí solos, no permiten emitir una llamada a Attendance; el rechazo
ocurre antes del intercambio HTTP (`DependencyClientConfig.requireAttendanceCredential`).

- **Keycloak:** se reenvía el token validado y se retiran las cabeceras internas
  de identidad, rol y tenant. Attendance valida el JWT y obtiene el contexto
  desde sus claims.
- **Flujo móvil autorizado:** se reenvía el token móvil autenticado, junto con
  la credencial interna y `X-Mobile-Delegation: notifications`. Attendance debe
  tener habilitada su integración de introspección. Su
  `AttendanceAuthenticationManagerResolver` limita esta delegación a lecturas
  GET de asistencia y su `MobileSessionClientAdapter` consulta
  `/api/v1/internal/mobile/session-introspection` (alias temporal: `session-introspections`): comprueba sesión, usuario, institución y
  vencimiento sin recibir la clave de firma móvil. `JwtTenantWebFilter` rechaza
  las cabeceras que no coincidan con la identidad verificada.

La implementación receptora pertenece al repositorio `vg-ms-attendance`.
Estas referencias describen el protocolo y no certifican que la imagen y la
configuración desplegadas de Attendance ya lo activen. Una integración no
habilitada debe rechazar la petición; no se permite volver al secreto compartido
como autenticación de usuario.

Las pruebas `AttendanceClientAdapterTest` cubren el rechazo de solicitudes con
solo secreto/cabeceras, autenticación no validada y delegación móvil sin secreto,
y la propagación de Bearer tanto Keycloak como móvil.

La conversión del payload de eventos a JSON pertenece a
`infrastructure/adapter/out/persistence/postgres/mapper/EventPayloadJsonMapper`: su
resultado se almacena en el registro de eventos. Implementa el puerto existente,
sin introducir envoltorios DTO ni modificar el documento JSON persistido. Los
grupos de clientes mantienen contratos y mappers utilizados por sus integraciones.

### Fronteras y validación de conversaciones

Los puertos `TenantScopeClientPort` y `MobileTokenPolicyClientPort` devuelven
`Optional<UUID>` y valores `long`, respectivamente; no exponen DTO de infraestructura.
`ConversationContextRest` utiliza `ConversationContextRestMapper` para transformar
el resultado de dominio y sus participantes, hijos y contexto académico en DTO REST.
`ConversationContextRestTest` verifica esa proyección y su contrato JSON anidado.

El controlador valida el formato de `deleted`; `ConversationService` interpreta
su selección y exige identidad y ámbito antes de consultar. `tipo` admite un
identificador de hasta 50 caracteres: comienza con una letra ASCII y continúa con
letras, números, guiones o guiones bajos. Se conservan las claves JSON existentes.
Los errores omiten la ruta solicitada y los mensajes de excepciones o restricciones;
los detalles usan propiedades JSON públicas y nombres de query explícitos. Un
parámetro sin nombre público explícito se identifica como `request`.

### Protección del acceso inicial móvil

La respuesta de creación de una solicitud incluye `requestProof`, una prueba HMAC
vinculada al UUID de la solicitud, al usuario verificado y a la instalación. Educom
la mantiene únicamente en memoria durante la solicitud y la envía en el header
`X-Mobile-Access-Proof` al consultar estado o ingresar. No se envía en URLs, no se
registra en logs ni se guarda en la base de datos. La clave permanece en el servidor;
se utiliza `jwt.mobile-secret` con un prefijo de propósito diferente al de un JWT.
La expiración y el canje atómico de la solicitud continúan controlados en PostgreSQL.
Conocer un UUID, un DNI o un celular no sustituye la prueba ni la aprobación.

Los dispositivos conservan un propietario global: una solicitud aprobada no puede
reutilizar una instalación de otro usuario. El cierre de sesión y la eliminación
de dispositivos verifican la pertenencia antes de modificar sesiones. Los errores
de prueba ausente, incorrecta o solicitud desconocida comparten un mensaje público.
No se requieren nuevas tablas, columnas ni variables de entorno para este cambio.
Las solicitudes iniciadas con clientes antiguos deben reiniciarse desde Educom
actualizado; no existe un acceso alternativo sin prueba.

`JustificationRest` y los endpoints protegidos de dispositivos y sesiones usan la
identidad institucional confiada por el gateway, con la resolución del principal
como alternativa. El caso de uso de eventos exige `requirePublisher` antes de
persistir, incluso si se invoca fuera del controller; la prueba de regresión rechaza
emisores no autorizados. Las mutaciones de dispositivos, sesiones, confirmaciones y
respuestas auditan actor, recurso, instante y resultado, incluidos fallo y cancelación,
sin registrar el contenido de mensajes ni credenciales. La validación semántica de
archivos devuelve 422; errores de sintaxis o protocolo mantienen 400.

### Integridad entre historial y cola

La migración `20261125_validate_history_queue_tenant.sql` valida `fk_history_queue_tenant`. Antes de validarla, desvincula únicamente las referencias a colas inexistentes o de otra institución, conservando el historial, su contenido y su tenant. No cambia registros de institución ni elimina evidencias. El esquema inicial también crea esta relación validada y valida las instalaciones anteriores.

### Tenant obligatorio y contador de conversaciones

La migración `20261126_enforce_tenant_and_message_integrity.sql` exige tenant en las nueve tablas principales que guardan información institucional. Así, las claves únicas de bandeja, eventos y justificaciones no pueden eludirse dejando el tenant vacío. Las claves idempotentes opcionales pueden seguir siendo NULL cuando no identifican una operación. Si una instalación anterior contiene filas sin institución, la migración se detiene y revierte; no inventa instituciones ni elimina registros.

El contador `conversations.message_count` cuenta mensajes no eliminados y se mantiene mediante triggers transaccionales al insertar, editar, restaurar, mover o eliminar mensajes. Un guardado antiguo de la conversación no puede reemplazarlo por un contador desactualizado. La migración recalcula los contadores existentes. Los adaptadores rechazan títulos renderizados mayores de 500 caracteres y roles vacíos o mayores de 20 antes de ejecutar SQL.

## Verificación de autenticación y clientes de eventos

`SecurityConfigTest.sendNotificationWithoutTokenReturns401` comprueba el POST sin
credenciales. `SignedJwtSecurityTest.protectedConversationReadWithoutBearerTokenReturns401`
comprueba una lectura protegida sin token. En esa misma suite,
`wrongIssuerIsRejectedWith401` y `expiredSignedTokenIsRejectedWith401` firman JWT
RSA con una clave de pruebas, invocan el decoder real y esperan rechazo y HTTP 401.
Un token válido sirve como control positivo.

La [configuración de clientes de eventos](config/keycloak/README.md) incluye una
plantilla de permisos mínimos sin secretos y distingue esa propuesta del estado
real de Keycloak, cuya consulta requiere acceso administrativo.


### Contrato de ingestión de eventos

`POST /api/v1/notifications/events` acepta `Idempotency-Key` opcional (1–100 caracteres: letras, números, punto, guion, guion bajo y dos puntos). El productor debe reutilizarla al reintentar la misma operación. La clave se separa por institución y origen: mismo contenido y clave devuelve la operación anterior; cambiar el contenido con esa clave produce 409. Sin clave se registra una operación nueva, aunque el contenido sea igual. La huella del payload ya no determina la identidad del evento.

Todos los payloads requieren `studentId` como UUID canónico distinto de cero. Orígenes y eventos admitidos:

- `attendance`: `ABSENCE`, `TARDINESS`, `ATTENDANCE_RECORDED`.
- `grading`: `GRADE_PUBLISHED`, `GRADES_PUBLISHED`.
- `evaluation`: `EVALUATION_PUBLISHED`.

Los campos opcionales son `eventId` e identificadores de institución (UUID), `attendanceId`, `courseId`, `evaluationId`, `academicYearId` (enteros positivos), `date` (fecha ISO), `status` de asistencia (`P`, `F`, `T`, `J`) y `grade` de calificación (número de 0 a 20). Se rechazan campos desconocidos, objetos anidados y tipos incorrectos; el límite total sigue siendo 64 KB. Esta lista define el contrato aceptado por Notifications; un productor nuevo debe acordar su esquema antes de publicar. `NotificationEventPayloadTest` comprueba estas restricciones.

Para difusiones por grado o sección, Notifications obtiene el identificador del período desde el catálogo académico de la institución y comprueba estado activo y fechas de vigencia. No calcula el identificador de la matrícula a partir del año calendario.


### Estado de SEC-011

Las consultas web propagan el JWT validado del usuario. Las consultas sin sesión web obtienen un Bearer mediante `client_credentials` y utilizan endpoints internos de User, Enrollment e Institution. El filtro ya no admite el secreto compartido como alternativa. Attendance conserva su delegación con Bearer y Academic su protocolo HMAC; no se modificaron sus repositorios.

User separa el bootstrap previo a conocer la institución de las lecturas por tenant. Bootstrap solo verifica DNI/celular y devuelve el perfil mínimo de un apoderado activo; no puede listar familias ni actuar sobre usuarios. Los scopes de consulta no permiten escrituras y las cuentas de servicio no pueden usar rutas de negocio. Cada receptor obtiene la institución del JWT validado, no de cabeceras ni parámetros del cliente.

La configuración de proveedor y el orden de activación están en [config/keycloak/README.md](config/keycloak/README.md). La plantilla está deshabilitada y no contiene secretos. Los cuatro clientes se registraron deshabilitados en Keycloak el 29/11/2026 y se retiraron sus roles generales asignados automáticamente. La configuración y activación deben completarse antes del despliegue conjunto y de la prueba real en Educom.

### API versionada y compatibilidad

Las rutas canónicas de Notifications empiezan en `/api/v1/notifications` y las
móviles en `/api/v1/mobile`. Las difusiones usan `/broadcasts`, los resúmenes de
asistencia `/attendances/summary`, los acuses `/acknowledgments` y las solicitudes
de acceso `/auth/access-requests`. Los envíos individuales usan `/notifications/deliveries`.

En v1, las respuestas con contenido tienen `success`, `data` y, en caso de error,
`error`. Las listas se incluyen en `data`; los códigos HTTP y los encabezados de
caché se conservan. Un 204 sigue sin cuerpo. Los errores públicos no incluyen
mensajes técnicos. La documentación OpenAPI refleja este formato.

Las rutas anteriores `/api/v1/notifications` y `/api/v1/mobile` conservan sus cuerpos
originales para los clientes instalados y figuran como obsoletas en OpenAPI.
La adaptación de v1 se ejecuta antes de los filtros de autenticación, permisos,
rate limit y tenant, de modo que ambas versiones comparten las mismas políticas.
El gateway debe enrutar `/api/v1/notifications/**` y `/api/v1/mobile/**` al servicio
antes de migrar consumidores; esta corrección no modifica su despliegue ni el APK.

### Cambio coordinado de rutas

La API pública utiliza `/api/v1/notifications` y `/api/v1/mobile`. Los clientes
leen el resultado dentro de `data`; las respuestas 204 permanecen sin cuerpo.
La consulta privada de sesiones se publica en
`POST /api/v1/internal/mobile/session-introspection` (o el alias `session-introspections`) y mantiene el contrato
interno de identidad consumido por Gateway.

Los cambios de Notifications, Gateway, frontend y Educom deben publicarse juntos.
Antes de retirar las rutas anteriores en el servidor de despliegue, deben desplegarse las versiones
actualizadas de Attendance, Curriculum, Evaluaciones, Eventos, Tutorías e Incidencias.
Una aplicación móvil instalada con las URLs anteriores necesitará la nueva versión.
