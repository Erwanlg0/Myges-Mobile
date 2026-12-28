const prefix = 'studly:' + self.registration.scope + ':'
const version = prefix + '1'
const files = [
    './index.html', './icon.png', './icon-192.webp', './styles.css', './app.webmanifest',
    './app.mjs', './api.mjs', './auth.mjs', './model.mjs',
    './Studly-shared.mjs', './kotlin-kotlin-stdlib.mjs'
]
const assets = new Set(files.map(path => new URL(path, self.registration.scope).href))

self.addEventListener('install', event => {
    event.waitUntil(caches.open(version).then(cache => cache.addAll(files)))
})

self.addEventListener('activate', event => {
    event.waitUntil(caches.keys().then(keys => Promise.all(
        keys.filter(key => key.startsWith(prefix) && key !== version).map(key => caches.delete(key))
    )))
})

self.addEventListener('fetch', event => {
    const request = event.request
    if (request.method !== 'GET' || request.headers.has('Authorization')) return
    const url = request.url === self.registration.scope
        ? new URL('./index.html', self.registration.scope).href
        : request.url
    if (!assets.has(url)) return
    event.respondWith(caches.open(version).then(async cache => (await cache.match(url)) ?? fetch(request)))
})
