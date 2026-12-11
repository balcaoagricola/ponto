/**
 * ============================================================================
 * SERVICE WORKER — SISTEMA DIGITAL DE REGISTO DE PONTO
 * Entidade : Balcão Agrícola de Gaspar & Novo, Lda
 * Autor    : Luís Montez (conceção, arquitetura e desenvolvimento integral)
 * Objetivo : Cache offline resiliente (Network-First), notificações de gestão
 *            e compatibilidade total com PC, Tablet, Smartphone e APK.
 * ============================================================================
 */
const CACHE_NAME = 'ponto-balcao-agricola-v12.57';
const PRECACHE_ASSETS = [
  './',
  './index.html',
  './responder.html',
  './logo.png',
  './notif-icon.png',
  './manifest.json',
  './icon.svg'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) =>
        Promise.all(
          PRECACHE_ASSETS.map((url) =>
            cache.add(url).catch(() => {})
          )
        )
      )
      .catch(() => {})
  );
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys().then((keys) =>
      Promise.all(
        keys
          .filter((key) => key !== CACHE_NAME)
          .map((key) => caches.delete(key))
      )
    ).then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET') return;

  const urlStr = event.request.url || '';
  if (!urlStr.startsWith('http')) return;
  if (
    urlStr.includes('script.google.com') ||
    urlStr.includes('script.googleusercontent.com') ||
    urlStr.includes('api.ipify.org') ||
    urlStr.includes('ipwho.is') ||
    urlStr.includes('callback=') ||
    urlStr.includes('_nocache=')
  ) {
    return;
  }

  event.respondWith(
    fetch(event.request)
      .then((resp) => {
        if (resp && resp.status === 200 && resp.type !== 'opaque') {
          const clone = resp.clone();
          caches.open(CACHE_NAME)
            .then((cache) => cache.put(event.request, clone))
            .catch(() => {});
        }
        return resp;
      })
      .catch(() =>
        caches.match(event.request).then((cached) => {
          if (cached) return cached;
          if (event.request.mode === 'navigate') {
            return caches.match('./index.html').then((idx) => {
              if (idx) return idx;
              return caches.match('./').then((root) =>
                root || new Response('Sem ligação à internet.', {
                  status: 503,
                  statusText: 'Offline',
                  headers: { 'Content-Type': 'text/plain; charset=utf-8' }
                })
              );
            });
          }
          return new Response('', { status: 503, statusText: 'Offline' });
        })
      )
  );
});

self.addEventListener('push', (event) => {
  let payload = {};
  try {
    payload = event && event.data ? event.data.json() : {};
  } catch (e) {
    try { payload = { notification: { title: event && event.data ? event.data.text() : '' } }; } catch (e2) {}
  }
  const notif = (payload && payload.notification) || {};
  const data = (payload && payload.data) || {};
  /* Ignora silenciosamente notificações antigas (> 5 min) que tenham ficado retidas enquanto o PC/telemóvel esteve offline ou suspenso */
  const tsPush = Number(data.ts || 0);
  if (tsPush > 0 && (Date.now() - tsPush) > 300000) {
    return;
  }
  const titulo = String(notif.title || data.title || 'Ponto Digital').trim();
  const corpo = String(notif.body || data.body || '').trim();
  const tagEstavel = String(data.tag || ('ponto-push-' + titulo)).substring(0, 80);
  const opts = {
    icon: './notif-icon.png',
    badge: './notif-icon.png',
    vibrate: [180, 80, 180],
    tag: tagEstavel,
    renotify: false,
    data: { url: './' }
  };
  if (corpo) opts.body = corpo;
  event.waitUntil(
    self.registration.showNotification(titulo, opts).catch(() => {})
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((clientsList) => {
      for (let i = 0; i < clientsList.length; i++) {
        const client = clientsList[i];
        if ('focus' in client) return client.focus();
      }
      if (self.clients.openWindow) return self.clients.openWindow('./');
    })
  );
});

self.addEventListener('message', (event) => {
  const data = event && event.data;
  if (!data) return;
  if (data.type === 'SKIP_WAITING') {
    self.skipWaiting();
    return;
  }
  if (data.type === 'SHOW_NOTIFICATION' && self.registration && self.registration.showNotification) {
    const corpoMsg = String(data.body || '').trim();
    const optsMsg = {
      icon: './notif-icon.png',
      badge: './notif-icon.png',
      vibrate: [180, 80, 180],
      tag: data.tag || ('ponto-ba-' + Date.now()),
      renotify: true,
      data: { url: './' }
    };
    if (corpoMsg) optsMsg.body = corpoMsg;
    event.waitUntil(
      self.registration.showNotification(data.title || 'Ponto Digital', optsMsg).catch(() => {})
    );
  }
});
