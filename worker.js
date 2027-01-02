const ALLOWED_BASKETS = new Set(['trace', 'weather', 'position', 'settings', 'history', 'pois']);
const RATE_WINDOW_MS = 60_000;
const MAX_REQ_PER_IP = 15;
const MAX_REQ_GLOBAL = 120;
const ipHits = new Map();
let globalHits = { count: 0, resetAt: 0 };

function isRateLimited(ip) {
  const now = Date.now();
  if (now > globalHits.resetAt) {
    globalHits = { count: 1, resetAt: now + RATE_WINDOW_MS };
  } else {
    globalHits.count += 1;
    if (globalHits.count > MAX_REQ_GLOBAL) return true;
  }

  if (ipHits.size > 500) {
    for (const [k, v] of ipHits) {
      if (now > v.resetAt) ipHits.delete(k);
    }
  }

  const entry = ipHits.get(ip);
  if (!entry || now > entry.resetAt) {
    ipHits.set(ip, { count: 1, resetAt: now + RATE_WINDOW_MS });
    return false;
  }
  entry.count += 1;
  return entry.count > MAX_REQ_PER_IP;
}

function jsonResponse(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8' },
  });
}

function haversineKm(lat1, lon1, lat2, lon2) {
  const R = 6371;
  const dLat = (lat2 - lat1) * Math.PI / 180;
  const dLon = (lon2 - lon1) * Math.PI / 180;
  const a = Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1 * Math.PI / 180) * Math.cos(lat2 * Math.PI / 180) *
    Math.sin(dLon / 2) ** 2;
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    // Config publique (clé Google Maps stockée en secret Cloudflare)
    if (url.pathname === '/api/config' && request.method === 'GET') {
      return jsonResponse({
        googleMapsApiKey: env.GOOGLE_MAPS_API_KEY || '',
        requiresAdminToken: Boolean(env.ADMIN_TOKEN),
      });
    }

    // Endpoint léger pour l'app Android : POST /api/track { lat, lon, accuracy? }
    if (url.pathname === '/api/track' && request.method === 'POST') {
      if (env.ADMIN_TOKEN) {
        const token = request.headers.get('X-Admin-Token') || '';
        if (token !== env.ADMIN_TOKEN) {
          return jsonResponse({ error: 'Non autorisé (ADMIN_TOKEN requis)' }, 401);
        }
      }
      let payload;
      try {
        payload = await request.json();
      } catch {
        return jsonResponse({ error: 'JSON invalide' }, 400);
      }
      const lat = Number(payload?.lat);
      const lon = Number(payload?.lon);
      const accuracy = Number.isFinite(Number(payload?.accuracy)) ? Math.round(Number(payload.accuracy)) : 0;
      if (!Number.isFinite(lat) || !Number.isFinite(lon)) {
        return jsonResponse({ error: 'lat/lon invalides' }, 400);
      }

      const nowIso = new Date().toISOString();
      const positionData = { lat, lon, accuracy, timestamp: nowIso };
      await env.CYCLOWEATHER_KV.put('position', JSON.stringify(positionData));

      let km = null;
      try {
        const [traceRaw, historyRaw] = await Promise.all([
          env.CYCLOWEATHER_KV.get('trace'),
          env.CYCLOWEATHER_KV.get('history'),
        ]);
        const history = historyRaw ? JSON.parse(historyRaw) : { points: [] };
        const pts = Array.isArray(history?.points) ? history.points : [];
        let prevKm = null;
        for (let i = pts.length - 1; i >= 0; i--) {
          if (typeof pts[i]?.km === 'number' && Number.isFinite(pts[i].km)) {
            prevKm = pts[i].km;
            break;
          }
        }
        if (traceRaw) {
          const trace = JSON.parse(traceRaw);
          if (Array.isArray(trace?.points) && trace.points.length > 0) {
            let bestGlobalDist = Infinity;
            let bestGlobalCum = 0;
            let bestForwardDist = Infinity;
            let bestForwardCum = null;
            for (const pt of trace.points) {
              const d = haversineKm(lat, lon, pt.lat, pt.lon);
              if (d < bestGlobalDist) {
                bestGlobalDist = d;
                bestGlobalCum = pt.cum;
              }
              if (prevKm !== null && pt.cum >= prevKm - 3 && d < bestForwardDist) {
                bestForwardDist = d;
                bestForwardCum = pt.cum;
              }
            }
            const chosenCum = (bestForwardCum !== null && bestForwardDist <= bestGlobalDist + 2.0)
              ? bestForwardCum
              : bestGlobalCum;
            km = Math.round(chosenCum);
          }
        }
        pts.push({ lat, lon, timestamp: nowIso, km });
        await env.CYCLOWEATHER_KV.put('history', JSON.stringify({ points: pts }));
      } catch (e) {
        console.warn('Mise à jour history/km échouée:', e);
      }

      return jsonResponse({ ok: true, km, timestamp: nowIso });
    }

    // API KV : /api/basket/<name>
    if (url.pathname.startsWith('/api/basket/')) {
      const name = url.pathname.slice('/api/basket/'.length).replace(/\/+$/, '');
      if (!ALLOWED_BASKETS.has(name)) {
        return jsonResponse({ error: 'Panier inconnu' }, 400);
      }

      if (request.method === 'GET') {
        const value = await env.CYCLOWEATHER_KV.get(name);
        if (!value) {
          return new Response('null', {
            status: 200,
            headers: {
              'Content-Type': 'application/json; charset=utf-8',
              'Cache-Control': 'no-store, no-cache, must-revalidate',
            },
          });
        }
        return new Response(value, {
          status: 200,
          headers: {
            'Content-Type': 'application/json; charset=utf-8',
            'Cache-Control': 'no-store, no-cache, must-revalidate',
          },
        });
      }

      if (request.method === 'POST') {
        if (env.ADMIN_TOKEN) {
          const token = request.headers.get('X-Admin-Token') || '';
          if (token !== env.ADMIN_TOKEN) {
            return jsonResponse({ error: 'Non autorisé (ADMIN_TOKEN requis)' }, 401);
          }
        }
        const body = await request.text();
        try {
          JSON.parse(body);
        } catch {
          return jsonResponse({ error: 'JSON invalide' }, 400);
        }
        await env.CYCLOWEATHER_KV.put(name, body);
        return jsonResponse({ ok: true });
      }

      return jsonResponse({ error: 'Méthode non autorisée' }, 405);
    }

    // Rate-limiting sur le chargement de la page (protège la clé Google Maps)
    const ip = request.headers.get('CF-Connecting-IP') || 'unknown';
    if (isRateLimited(ip)) {
      return new Response('Trop de requêtes, veuillez patienter une minute.', {
        status: 429,
        headers: {
          'Content-Type': 'text/plain; charset=utf-8',
          'Retry-After': '60',
        },
      });
    }

    // Fichiers statiques (public/index.html)
    const assetRes = await env.ASSETS.fetch(request);
    if (url.searchParams.has('admin') && (url.pathname === '/' || url.pathname === '/index.html')) {
      const contentType = assetRes.headers.get('Content-Type') || '';
      if (contentType.includes('text/html')) {
        const html = (await assetRes.text()).replace('href="/manifest.json"', 'href="/manifest-admin.json"');
        return new Response(html, { status: assetRes.status, headers: assetRes.headers });
      }
    }
    return assetRes;
  },
};
