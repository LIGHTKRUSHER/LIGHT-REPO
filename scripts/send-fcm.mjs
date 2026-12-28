#!/usr/bin/env node
// Kirim notifikasi FCM (data-only, topic light_repo_updates) saat rilis versi baru.
// Aplikasi melokalkan judul/isi notifikasi sesuai bahasa sistem perangkat.
import crypto from 'node:crypto';

const rawEnv = process.env.FIREBASE_SERVICE_ACCOUNT || '';
const version = (process.env.VERSION || '').replace(/^v/i, '');
const topic = process.env.FCM_TOPIC || 'light_repo_updates';
const customTitle = (process.env.FCM_TITLE || '').trim();
const customBody = (process.env.FCM_BODY || '').trim();
const isCustom = Boolean(customTitle || customBody);

if (!rawEnv) {
  console.error('FIREBASE_SERVICE_ACCOUNT belum diset');
  process.exit(1);
}
if (!isCustom && !version) {
  console.error('VERSION belum diset');
  process.exit(1);
}

function loadServiceAccount(value) {
  const trimmed = value.trim();
  if (trimmed.startsWith('{')) return JSON.parse(trimmed);
  return JSON.parse(Buffer.from(trimmed, 'base64').toString('utf8'));
}

const sa = loadServiceAccount(rawEnv);
const b64url = (input) => Buffer.from(input).toString('base64url');
const now = Math.floor(Date.now() / 1000);
const unsigned = `${b64url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }))}.${b64url(JSON.stringify({
  iss: sa.client_email,
  scope: 'https://www.googleapis.com/auth/firebase.messaging',
  aud: 'https://oauth2.googleapis.com/token',
  iat: now,
  exp: now + 3600,
}))}`;

const signer = crypto.createSign('RSA-SHA256');
signer.update(unsigned);
const assertion = `${unsigned}.${signer.sign(sa.private_key, 'base64url')}`;

const tokenRes = await fetch('https://oauth2.googleapis.com/token', {
  method: 'POST',
  headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
  body: new URLSearchParams({
    grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer',
    assertion,
  }),
});
const tokenText = await tokenRes.text();
if (!tokenRes.ok) {
  console.error('Gagal ambil token OAuth:', tokenRes.status, tokenText);
  process.exit(1);
}
const { access_token: accessToken } = JSON.parse(tokenText);

const data = isCustom
  ? {
      type: 'broadcast',
      title: customTitle || 'LIGHT Repo',
      body: customBody,
      module: 'light-repo',
    }
  : { type: 'update', version, module: 'light-repo' };

const payload = {
  message: {
    topic,
    data,
    android: { priority: 'HIGH', ttl: '86400s' },
  },
};

const fcmRes = await fetch(`https://fcm.googleapis.com/v1/projects/${sa.project_id}/messages:send`, {
  method: 'POST',
  headers: {
    Authorization: `Bearer ${accessToken}`,
    'Content-Type': 'application/json',
  },
  body: JSON.stringify(payload),
});
const fcmText = await fcmRes.text();
if (!fcmRes.ok) {
  console.error('Gagal kirim FCM:', fcmRes.status, fcmText);
  process.exit(1);
}
console.log(
  isCustom
    ? `FCM custom terkirim ke topic "${topic}": ${fcmText}`
    : `FCM terkirim ke topic "${topic}" untuk v${version}: ${fcmText}`,
);
