/* MinuBank service worker — the PAGE is always fetched fresh
   (no-store) so updates arrive immediately and stale UI never shows;
   static assets (icon/manifest) are cache-first for a fast start, and
   the cached page is only a fallback when offline. Savings data
   itself always comes from your account and is never cached here. */
const CACHE = "minubank-v4";
const CORE = ["./", "./index.html", "./manifest.webmanifest", "./icon.svg"];

self.addEventListener("install", (event) => {
  event.waitUntil(caches.open(CACHE).then((c) => c.addAll(CORE)).then(() => self.skipWaiting()));
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const url = new URL(event.request.url);
  if (event.request.method !== "GET" || url.origin !== self.location.origin) return;
  const isPage = event.request.mode === "navigate" ||
    url.pathname.endsWith("/") || url.pathname.endsWith(".html");
  if (isPage) {
    // Fresh-page guarantee: network, bypassing HTTP cache, every time.
    event.respondWith(
      fetch(event.request, { cache: "no-store" })
        .then((res) => {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put("./index.html", copy));
          return res;
        })
        .catch(() => caches.match("./index.html"))
    );
    return;
  }
  // Static assets: cache-first, refreshed in the background.
  event.respondWith(
    caches.match(event.request).then((hit) => {
      const network = fetch(event.request)
        .then((res) => {
          const copy = res.clone();
          caches.open(CACHE).then((c) => c.put(event.request, copy));
          return res;
        })
        .catch(() => hit);
      return hit || network;
    })
  );
});
