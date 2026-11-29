const CACHE_NAME = 'ponto-balcao-agricola-v12.20';
const PRECACHE_ASSETS = [
  './',
  './index.html',
  './responder.html',
  './logo.png',
  './manifest.json',
  './icon.svg'
];

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_NAME)
      .then((cache) => cache.addAll(PRECACHE_ASSETS))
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
  if (
    urlStr.includes('script.google.com') ||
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
            return caches.match('./index.html') || caches.match('./');
          }
          return new Response('', { status: 503, statusText: 'Offline' });
        })
      )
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
  if (data && data.type === 'SHOW_NOTIFICATION' && self.registration && self.registration.showNotification) {
    event.waitUntil(
      self.registration.showNotification(data.title || 'Balcão Agrícola · Ponto', {
        body: data.body || '',
        icon: './logo.png',
        badge: './logo.png',
        vibrate: [180, 80, 180],
        tag: data.tag || ('ponto-ba-' + Date.now()),
        renotify: true,
        data: { url: './' }
      }).catch(() => {})
    );
  }
});
