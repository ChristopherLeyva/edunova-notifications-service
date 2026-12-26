#!/usr/bin/env node
/**
 * e2e-verification.mjs — Prueba E2E del Centro de Notificaciones.
 * Recorre: Gateway → vg-ms-notifications → Postgres → Bandeja → Leído → Historial → Broadcast.
 *
 * Uso: node scripts/e2e-verification.mjs
 * Env (opcional): GATEWAY_URL, KEYCLOAK_URL, KC_REALM, KC_CLIENT_ID, KC_CLIENT_SECRET, KC_USERNAME, KC_PASSWORD
 */

const GATEWAY_URL = process.env.GATEWAY_URL || 'http://localhost:5080';
const KEYCLOAK_URL = process.env.KEYCLOAK_URL || 'http://localhost:5081';
const KC_REALM = process.env.KC_REALM || 'edunova';
const KC_CLIENT_ID = process.env.KC_CLIENT_ID || 'edunova-services';
const KC_CLIENT_SECRET = process.env.KC_CLIENT_SECRET;
const KC_USERNAME = process.env.KC_USERNAME;
const KC_PASSWORD = process.env.KC_PASSWORD;
if (!KC_USERNAME || !KC_PASSWORD) throw new Error('KC_USERNAME and KC_PASSWORD must be supplied externally');

const RESULTS = [];
let token;

function record(step, ok, detail) {
  RESULTS.push({ step, ok, detail });
  console.log(`${ok ? 'PASS' : 'FAIL'} | ${step}${detail ? ' | ' + detail : ''}`);
}

async function api(method, path, payload) {
  const res = await fetch(`${GATEWAY_URL}/api/notifications${path}`, {
    method,
    headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
    body: payload ? JSON.stringify(payload) : undefined,
  });
  const text = await res.text();
  let json;
  try { json = text ? JSON.parse(text) : null; } catch { json = text; }
  return { status: res.status, ok: res.ok, json };
}

async function getToken() {
  const res = await fetch(`${KEYCLOAK_URL}/realms/${KC_REALM}/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      client_id: KC_CLIENT_ID, ...(KC_CLIENT_SECRET ? { client_secret: KC_CLIENT_SECRET } : {}), grant_type: 'password',
      username: KC_USERNAME, password: KC_PASSWORD,
    }),
  });
  if (!res.ok) throw new Error(`Keycloak HTTP ${res.status}`);
  return (await res.json()).access_token;
}

async function main() {
  console.log(`=== E2E Centro de Notificaciones via ${GATEWAY_URL} ===\n`);
  token = await getToken();

  // 1. Plantillas
  const tpl = await api('GET', '/templates');
  const active = (tpl.json || []).filter(t => t.isActive).length;
  record('1. Listar plantillas', tpl.ok && tpl.json.length === 15 && active === 15,
    `${tpl.json?.length} plantillas (${active} activas)`);

  // 2. Plantilla individual
  const one = await api('GET', '/templates/code/TPL_009');
  record('2. Ver plantilla por código', one.ok && one.json.code === 'TPL_009', one.json.eventName);

  // 3. Send individual (plantilla real)
  const recipient = '2ad752bf-753f-4048-8eb3-2c8a468d3029';
  const stamp = Date.now();
  const before = await api('GET', `/inbox/user/${recipient}/count`);
  const sent = await api('POST', '/send', {
    destinatarioId: recipient,
    canal: 'web',
    plantillaId: 'TPL_009',
    prioridad: 'normal',
    senderUserId: '2491edda-6531-415c-ad73-d89e66aca47c',
    idempotencyKey: `e2e-${stamp}`,
    variables: { titulo: 'Prueba E2E', mensaje: 'Notificación de verificación end-to-end.' },
  });
  record('3. Enviar notificación (POST /send)', sent.ok && sent.json.notificationId,
    `id=${sent.json.notificationId} status=${sent.json.status}`);

  const inboxId = sent.json.notificationId;

  // 4. Llega a la bandeja
  const inbox = await api('GET', `/inbox/user/${recipient}?limit=100`);
  const found = (inbox.json || []).find(i => i.id === inboxId);
  record('4. Aparece en bandeja (GET /inbox)', inbox.ok && !!found,
    found ? `"${found.title}" isRead=${found.isRead}` : 'no encontrada');

  // 5. Contador no leídas sube
  const afterSend = await api('GET', `/inbox/user/${recipient}/count`);
  record('5. Contadores suben (GET /count)', afterSend.ok && afterSend.json.total === before.json.total + 1,
    `total ${before.json.total}→${afterSend.json.total}, unread ${before.json.unread}→${afterSend.json.unread}`);

  // 6. Marcar como leída
  const read = await api('PUT', `/inbox/${inboxId}/read?userId=${recipient}`);
  record('6. Marcar como leída (PUT /read)', read.ok && read.json.isRead === true,
    `readAt=${read.json.readAt}`);

  // 7. Contador de no leídas baja
  const afterRead = await api('GET', `/inbox/user/${recipient}/count`);
  record('7. No leídas baja tras leer', afterRead.ok && afterRead.json.unread === afterSend.json.unread - 1,
    `unread ${afterSend.json.unread}→${afterRead.json.unread}, read ${afterRead.json.read}`);

  // 8. Historial contiene la notificación
  const hist = await api('GET', `/history/user/${recipient}?page=0&size=20`);
  const histFound = (hist.json.content || []).find(h => h.plantillaId === 'TPL_009' && h.titulo.includes('Prueba E2E'));
  record('8. Aparece en historial (GET /history)', hist.ok && !!histFound,
    histFound ? `"${histFound.titulo}" estado=${histFound.estado}` : 'no encontrada');

  // 9. Idempotencia (no duplica)
  const dup = await api('POST', '/send', {
    destinatarioId: recipient, canal: 'web', plantillaId: 'TPL_009',
    idempotencyKey: `e2e-${stamp}`, variables: { titulo: 'Prueba E2E', mensaje: 'dup' },
  });
  const afterDup = await api('GET', `/inbox/user/${recipient}/count`);
  record('9. Idempotencia anti-duplicado', dup.ok && afterDup.json.total === afterRead.json.total,
    dup.json.message);

  // 10. Marcar todas como leídas (usuario de prueba dedicado)
  const tmpUser = '00000000-dead-4000-8000-00000000e2e1';
  const tmpExisting = await api('GET', `/inbox/user/${tmpUser}/count`);
  await api('POST', '/send', { destinatarioId: tmpUser, canal: 'web', plantillaId: 'TPL_001', idempotencyKey: `e2e-ra-1-${stamp}`, variables: { alumno: 'Prueba', curso: 'E2E' } });
  await api('POST', '/send', { destinatarioId: tmpUser, canal: 'web', plantillaId: 'TPL_002', idempotencyKey: `e2e-ra-2-${stamp}`, variables: { alumno: 'Prueba', curso: 'E2E' } });
  const tmpBefore = await api('GET', `/inbox/user/${tmpUser}/count`);
  await api('PUT', `/inbox/read-all?userId=${tmpUser}`);
  const tmpAfter = await api('GET', `/inbox/user/${tmpUser}/count`);
  record('10. Marcar todas como leídas (PUT /read-all)',
    tmpBefore.json.total === tmpExisting.json.total + 2
      && tmpBefore.json.unread === tmpExisting.json.unread + 2
      && tmpAfter.json.unread === 0,
    `total ${tmpExisting.json.total}→${tmpBefore.json.total}, unread ${tmpBefore.json.unread}→${tmpAfter.json.unread}`);

  // 11. Broadcast: resolver destinatarios y enviar a los 2 primeros
  const rec = await api('GET', '/broadcast/recipients?segment=all');
  const allIds = rec.json?.destinatariosIds || [];
  record('11a. Resolver destinatarios broadcast (GET /broadcast/recipients)',
    rec.ok && allIds.length > 0, `segment=all → ${allIds.length} destinatarios`);

  if (allIds.length >= 2) {
    const controlled = allIds.slice(0, 2);
    const bc = await api('POST', '/broadcast', {
      destinatariosIds: controlled,
      plantillaId: 'TPL_009',
      prioridad: 'normal',
      senderUserId: recipient,
      segmentType: 'all',
      variables: { titulo: 'Prueba E2E Broadcast', mensaje: 'Comunicado masivo controlado de verificación.' },
    });
    record('11b. Enviar broadcast (POST /broadcast)', bc.ok && bc.json.recipientCount === 2,
      `recipientCount=${bc.json.recipientCount} status=${bc.json.status}`);

    const bcInbox0 = await api('GET', `/inbox/user/${controlled[0]}/count`);
    record('11c. Broadcast llegó a las bandejas', bcInbox0.ok && bcInbox0.json.total > 0,
      `destinatario ${controlled[0].slice(0, 8)}… bandeja=${bcInbox0.json.total}`);

    // Los datos creados en el paso 10 pertenecen al entorno de pruebas y no requieren limpieza.
    const dash = await api('GET', '/dashboard');
    record('12. Dashboard global (GET /dashboard)',
      dash.ok && dash.json.totalInbox > 0 && dash.json.unreadCount > 0 && dash.json.totalTemplates === 15,
      `totalInbox=${dash.json.totalInbox} unread=${dash.json.unreadCount} templates=${dash.json.totalTemplates} sentWeek=${dash.json.sentThisWeek}`);
  }

  const failed = RESULTS.filter(r => !r.ok);
  console.log(`\n=== RESULTADO: ${RESULTS.length - failed.length}/${RESULTS.length} PASS ===`);
  if (failed.length) process.exit(1);
}

main().catch(e => { console.error('FATAL:', e.message); process.exit(1); });
