#!/usr/bin/env node
/**
 * seed-notifications.mjs — Datos de prueba para el Centro de Notificaciones.
 *
 * Crea notificaciones REALES a través del flujo completo
 * (Keycloak → Gateway :5080 → vg-ms-notifications → Postgres), sin tocar la BD
 * directamente y sin destruir datos existentes. Es idempotente: si el
 * idempotencyKey ya existe el backend devuelve el duplicado sin crear filas.
 *
 * Uso:
 *   node scripts/seed-notifications.mjs [totalPorDestinatario] [destinatario1 destinatario2 ...]
 *
 * Defaults:
 *   totalPorDestinatario = 5
 *   destinatarios = 2ad752bf-753f-4048-8eb3-2c8a468d3029 (director.test)
 *                   2491edda-6531-415c-ad73-d89e66aca47c (cuenta dev ADMIN)
 *
 * Env (opcional): GATEWAY_URL, KEYCLOAK_URL, KC_REALM, KC_CLIENT_ID,
 *                 KC_CLIENT_SECRET, KC_USERNAME, KC_PASSWORD, SENDER_ID
 */

const GATEWAY_URL = process.env.GATEWAY_URL || 'http://localhost:5080';
const KEYCLOAK_URL = process.env.KEYCLOAK_URL || 'http://localhost:5081';
const KC_REALM = process.env.KC_REALM || 'edunova';
const KC_CLIENT_ID = process.env.KC_CLIENT_ID || 'edunova-services';
const KC_CLIENT_SECRET = process.env.KC_CLIENT_SECRET;
const KC_USERNAME = process.env.KC_USERNAME;
const KC_PASSWORD = process.env.KC_PASSWORD;
if (!KC_USERNAME || !KC_PASSWORD) throw new Error('KC_USERNAME and KC_PASSWORD must be supplied externally');
const SENDER_ID = process.env.SENDER_ID || '2491edda-6531-415c-ad73-d89e66aca47c';

const DEFAULT_RECIPIENTS = [
  '2ad752bf-753f-4048-8eb3-2c8a468d3029', // director.test (sub de Keycloak que usa el frontend)
  '2491edda-6531-415c-ad73-d89e66aca47c', // cuenta de desarrollo (demo)
];

// Plantillas a usar y valores de sus variables de mensaje
const PLANTILLAS = [
  {
    code: 'TPL_009',
    vars: { titulo: 'Prueba E2E - Comunicado', mensaje: 'Este es un comunicado de prueba generado por el seed del Centro de Notificaciones.' },
    readFraction: 0.4,
  },
  {
    code: 'TPL_010',
    vars: { titulo: 'Prueba E2E - Tutor', mensaje: 'Mensaje de prueba del tutor generado por el seed.' },
    readFraction: 0.4,
  },
  {
    code: 'TPL_011',
    vars: { curso: 'Matemática', alumno: 'Estudiante Prueba', mensaje: 'Mensaje de prueba del profesor generado por el seed.' },
    readFraction: 0.4,
  },
  {
    code: 'TPL_001',
    vars: { alumno: 'Estudiante Prueba', fecha: new Date().toLocaleDateString('es-PE'), curso: 'Comunicación' },
    readFraction: 0.4,
  },
  {
    code: 'TPL_013',
    vars: { fecha: new Date().toLocaleDateString('es-PE'), hora: new Date().toLocaleTimeString('es-PE', { hour: '2-digit', minute: '2-digit' }) },
    readFraction: 0.4,
  },
];

const today = new Date();
const dayStamp = `${today.getFullYear()}${String(today.getMonth() + 1).padStart(2, '0')}${String(today.getDate()).padStart(2, '0')}`;

async function getToken() {
  const body = new URLSearchParams({
    client_id: KC_CLIENT_ID,
    ...(KC_CLIENT_SECRET ? { client_secret: KC_CLIENT_SECRET } : {}),
    grant_type: 'password',
    username: KC_USERNAME,
    password: KC_PASSWORD,
  });
  const res = await fetch(`${KEYCLOAK_URL}/realms/${KC_REALM}/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body,
  });
  if (!res.ok) throw new Error(`Keycloak token error: HTTP ${res.status} ${await res.text()}`);
  const json = await res.json();
  return json.access_token;
}

async function api(token, method, path, payload) {
  const res = await fetch(`${GATEWAY_URL}/api/notifications${path}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      'Content-Type': 'application/json',
    },
    body: payload ? JSON.stringify(payload) : undefined,
  });
  const text = await res.text();
  let json = null;
  try { json = text ? JSON.parse(text) : null; } catch { json = text; }
  if (!res.ok) throw new Error(`${method} ${path} → HTTP ${res.status}: ${typeof json === 'string' ? json : JSON.stringify(json)}`);
  return json;
}

async function main() {
  const total = parseInt(process.argv[2], 10) || 5;
  const recipients = process.argv.slice(3).length ? process.argv.slice(3) : DEFAULT_RECIPIENTS;

  console.log(`Gateway: ${GATEWAY_URL}`);
  console.log(`Destinatarios: ${recipients.join(', ')}`);
  console.log(`Notificaciones por destinatario: ${total}\n`);

  const token = await getToken();
  const templates = await api(token, 'GET', '/templates');
  const byCode = new Map(templates.map((t) => [t.code, t]));
  console.log(`Plantillas disponibles: ${templates.length} (${[...byCode.keys()].join(', ')})\n`);

  let created = 0;
  let duplicates = 0;
  let markedRead = 0;
  const errors = [];

  for (const recipient of recipients) {
    for (let i = 0; i < total; i++) {
      const tpl = PLANTILLAS[i % PLANTILLAS.length];
      const template = byCode.get(tpl.code);
      if (!template || !template.isActive) {
        errors.push(`Plantilla ${tpl.code} no disponible`);
        continue;
      }
      const idempotencyKey = `seed-${dayStamp}-${recipient.slice(0, 8)}-${tpl.code}-${i}`;
      try {
        const send = await api(token, 'POST', '/send', {
          destinatarioId: recipient,
          canal: 'web',
          plantillaId: tpl.code,
          prioridad: 'normal',
          senderUserId: SENDER_ID,
          idempotencyKey,
          variables: tpl.vars,
        });
        if (send.message && send.message.includes('duplicado')) {
          duplicates++;
        } else {
          created++;
        }
        // Marcar como leídas solo las primeras (readFraction) para que
        // existan estados mixtos leído / no leído.
        const markRead = i < Math.floor(total * tpl.readFraction);
        if (markRead && send.notificationId) {
          await api(token, 'PUT', `/inbox/${send.notificationId}/read?userId=${recipient}`);
          markedRead++;
        }
      } catch (e) {
        errors.push(e.message);
      }
    }
    // Resumen por destinatario
    try {
      const counts = await api(token, 'GET', `/inbox/user/${recipient}/count`);
      const hist = await api(token, 'GET', `/history/user/${recipient}?page=0&size=1`);
      console.log(`→ ${recipient}`);
      console.log(`   bandeja=${counts.total}  no leídas=${counts.unread}  leídas=${counts.read}  historial=${hist.totalElements}`);
    } catch (e) {
      errors.push(e.message);
    }
  }

  console.log(`\nResultado: ${created} creadas, ${duplicates} duplicadas (idempotentes), ${markedRead} marcadas como leídas`);
  if (errors.length) {
    console.log(`Errores (${errors.length}):`);
    errors.forEach((e) => console.log(`  - ${e}`));
    process.exit(1);
  }
}

main().catch((e) => {
  console.error('FATAL:', e.message);
  process.exit(1);
});
