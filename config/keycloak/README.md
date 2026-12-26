# Clientes de publicación de eventos

`event-publisher-client.template.json` es una plantilla de cliente de Keycloak.
No es una exportación del servidor de despliegue ni acredita que el cliente esté registrado.
Se entrega deshabilitada y sin secreto.

El administrador del realm debe revisar una copia por productor autorizado
(Attendance, Grading o Evaluation), asignar un client ID propio y reemplazar
`REPLACE_WITH_VERIFIED_INSTITUTION_UUID` por la institución que atenderá ese cliente.
Es una definición de cliente: no debe importarse como reemplazo del realm completo.

La cuenta usa `client_credentials`, audiencia `edunova-services` y un tenant fijo.
No permite login web, password grant, flujo implícito ni scopes administrativos.
La cuenta de servicio no debe recibir roles administrativos ni roles de negocio.
Antes de habilitarla hay que revisar también sus roles efectivos y los scopes
heredados en Keycloak; la plantilla no demuestra el estado de un cliente existente.

El secreto se genera en Keycloak y se guarda únicamente en el entorno protegido
del productor o en su CI. No se copia a esta plantilla, a exportaciones públicas,
a logs ni a Notifications. Notifications solo necesita el client ID en la variable
`EVENT_PUBLISHER_ATTENDANCE`, `EVENT_PUBLISHER_GRADING` o `EVENT_PUBLISHER_EVALUATION`.
Una variable vacía no autoriza ningún productor para esa fuente.

Para acreditar el despliegue se requiere la representación real del cliente y sus
roles/scopes efectivos, retirando secretos, tokens y credenciales del resultado.
Después se prueba que el cliente publique solo para su institución y no pueda
consultar historial, administrar accesos ni usar rutas administrativas.

La cuenta web disponible devolvió 403 al Admin API el 28/11/2026. El 29/11/2026 se pudo consultar el realm mediante `kcadm.sh` dentro del contenedor de Keycloak con su configuración administrativa existente. No se cambiaron credenciales ni clientes durante esa inspección. La activación de los clientes dedicados sigue pendiente.

Referencia: [cuentas de servicio y scopes de Keycloak](https://www.keycloak.org/docs/latest/server_admin/index.html#_service_accounts).


## Consultas salientes de Notifications

`notifications-service-clients.template.json` contiene cuatro clientes deshabilitados y sus scopes. Es una plantilla, no una exportación del realm desplegado. Se deben registrar los scopes y los clientes individualmente; no reemplazar el realm existente ni reutilizar una cuenta administrativa.

| Cliente de ejemplo | Scope | Destino autorizado |
| --- | --- | --- |
| `example-notifications-user` | `notifications.user.read` | Contexto mínimo de usuarios de una institución |
| `example-notifications-enrollment` | `notifications.enrollment.read` | Matrículas de una institución |
| `example-notifications-institution` | `notifications.institution.read` | Datos de la propia institución |
| `example-notifications-parent-bootstrap` | `notifications.parent.bootstrap` | DNI/celular y perfil mínimo de un apoderado activo antes de resolver su institución |

Los tres primeros llevan `tenant_id` fijo al UUID autorizado por el administrador y audiencia del receptor. Para cada institución adicional se registran clientes distintos; el bootstrap no lleva tenant porque precisamente lo descubre. No asignar roles de negocio ni administración, ni permitir login interactivo o password grant. Revisar también roles efectivos y scopes heredados del usuario de servicio antes de habilitarlo.

Los secretos van únicamente en `NOTIFICATIONS_*_CLIENT_SECRET` de Notifications. La URL de token va en `NOTIFICATIONS_SERVICE_TOKEN_URI`. Cada receptor configura `NOTIFICATIONS_SERVICE_CLIENT_IDS` con sus propios client IDs autorizados; User configura además `NOTIFICATIONS_BOOTSTRAP_CLIENT_IDS`. El receptor comprueba issuer y audiencia con su decoder existente, luego client ID, cuenta de servicio, scope y tenant. Los tokens de esos clientes se rechazan fuera de `/api/internal/notifications/**` y no otorgan roles de usuario.

En múltiples instituciones, configurar `security.service-clients.<destino>.tenants.<UUID>.client-id`, `.client-secret` y `.scope` mediante la configuración externa de Spring. Notifications selecciona esa entrada usando el tenant verificado de Reactor. Si no hay entrada específica utiliza la configuración base, pero rechaza un token cuyo tenant no coincida con el solicitado. Los tokens se cachean por configuración hasta un máximo de cinco minutos y antes de su vencimiento; los errores del proveedor no se cachean.

Publicar primero los endpoints receptores con sus client IDs permitidos, registrar y comprobar los clientes en Keycloak, y finalmente configurar/desplegar Notifications. Las rutas nuevas permanecen denegadas si no hay client IDs configurados. No retirar ni rotar variables compartidas de otros servicios como parte de este cambio. Probar acceso móvil, aprobación, renovación, perfil, familia y contexto de chat antes de dar SEC-011 por cerrado en el servidor de despliegue.

### Inspección del cliente compartido (29/11/2026)

El cliente existente `edunova-services` tiene cuentas de servicio habilitadas, `fullScopeAllowed=true`, ningún scope por defecto y scopes opcionales de los módulos de bienestar. Eso confirma el uso de `client_credentials` por el equipo, pero no acredita los permisos mínimos de Notifications. No se modificó ese cliente ni se reutilizó su secreto. Los clientes dedicados ya se registraron deshabilitados; todavía no se activan ni se utilizan desde Notifications.

### Registro de Notifications (29/11/2026)

Se crearon en el realm `edunova` estos clientes y sus scopes:

| Client ID | Scope opcional exclusivo | Estado |
| --- | --- | --- |
| `notifications-user` | `notifications.user.read` | Deshabilitado |
| `notifications-enrollment` | `notifications.enrollment.read` | Deshabilitado |
| `notifications-institution` | `notifications.institution.read` | Deshabilitado |
| `notifications-parent-bootstrap` | `notifications.parent.bootstrap` | Deshabilitado |

La creación desactiva los flujos web, password grant, flujo implícito, scope completo y refresh tokens de client credentials. Los clientes no tienen scopes por defecto. No se sustituyó el realm, no se modificó `edunova-services` y no se consultaron ni copiaron los valores de los nuevos secretos.

Se revisaron las asignaciones de roles de las cuatro cuentas de servicio. Keycloak había agregado `default-roles-edunova` automáticamente; se retiró solamente de esas cuatro cuentas y se volvió a consultar `role-mappings`, que devolvió `{}` en cada una. No se modificaron roles del realm ni de otros usuarios.

Antes de activarlos faltan los mappers de audiencia e institución verificados, las variables protegidas y el despliegue coordinado de los receptores y Notifications. Registrar clientes deshabilitados no acredita que SEC-011 esté operativo en el servidor de despliegue.
