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

    // API KV : /api/basket/<name>
    if (url.pathname.startsWith('/api/basket/')) {
      const name = url.pathname.slice('/api/basket/'.length).replace(/\/+$/, '');
      if (!ALLOWED_BASKETS.has(name)) {
        return jsonResponse({ error: 'Panier inconnu' }, 400);
      }

      if (request.method === 'GET') {
        const value = await env.CYCLOWEATHER_KV.get(name);
        if (!value) return jsonResponse(null, 200);
        return new Response(value, {
          status: 200,
          headers: { 'Content-Type': 'application/json; charset=utf-8' },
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
