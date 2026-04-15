/*! coi-serviceworker v0.1.7 - (c) Guido Zuidhof - MIT Licensed */
if (typeof window === 'undefined') {
    self.addEventListener("install", () => self.skipWaiting());
    self.addEventListener("activate", (event) => event.waitUntil(self.clients.claim()));

    self.addEventListener("fetch", (event) => {
        if (event.request.cache === "only-if-cached" && event.request.mode !== "same-origin") {
            return;
        }

        event.respondWith(
            fetch(event.request).then((response) => {
                if (response.status === 0) {
                    return response;
                }

                const newHeaders = new Headers(response.headers);
                newHeaders.set("Cross-Origin-Embedder-Policy", "require-corp");
                newHeaders.set("Cross-Origin-Opener-Policy", "same-origin");

                return new Response(response.body, {
                    status: response.status,
                    statusText: response.statusText,
                    headers: newHeaders,
                });
            })
        );
    });
} else {
    (function () {
        if (window.crossOriginIsolated !== false) return;

        if (!window.isSecureContext) {
            console.warn("COI Service Worker only works in secure contexts (HTTPS or localhost).");
        }

        if ("serviceWorker" in navigator) {
            navigator.serviceWorker.register(window.document.currentScript.src).then(
                (registration) => {
                    console.log("COI Service Worker registered with scope:", registration.scope);

                    registration.addEventListener("updatefound", () => {
                        window.location.reload();
                    });

                    if (registration.active && !navigator.serviceWorker.controller) {
                        window.location.reload();
                    }
                },
                (err) => {
                    console.error("COI Service Worker registration failed:", err);
                }
            );
        }
    })();
}
