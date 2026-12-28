# 🚴 CycloWeather Live

**Live GPX route tracking, weather forecasting, and resupply finder for long-distance cycling.**  
*Suivi de trace GPX, prévisions météo et points de ravitaillement en direct pour la randonnée à vélo.*

[![License: MIT](https://img.shields.io/badge/License-MIT-10b981.svg)](LICENSE)
![Cloudflare Workers](https://img.shields.io/badge/Cloudflare-Workers%20%2B%20KV-F38020)
![Maps](https://img.shields.io/badge/Maps-CyclOSM%20%2F%20Google%20Maps-38bdf8)

> 🌐 **7 languages built-in** (auto-detected from browser): Français · English · Español · Deutsch · Italiano · Nederlands · Português

---

## 📸 Screenshots / Captures d'écran

> Add screenshots to `docs/` (`desktop-spectator.png`, `desktop-admin.png`, `mobile-spectator.png`, `mobile-admin.png`) or capture them from your deployed URL.

| Desktop (Spectator / Admin) | Mobile (Spectator / Admin) |
|---|---|
| ![Desktop Spectator](docs/desktop-spectator.png) | ![Mobile Spectator](docs/mobile-spectator.png) |
| ![Desktop Admin](docs/desktop-admin.png) | ![Mobile Admin](docs/mobile-admin.png) |

---

## ✨ Features / Fonctionnalités

### 🇬🇧 English
- **Dual-purpose design:**
  - **For the cyclist (`?admin=1`):** upload a `.gpx` route, adjust average speed & departure time, inspect hourly weather forecasts along the route (temperature, wind direction/speed, headwind/crosswind, rain), find nearby water & food via OpenStreetMap, and share live GPS position (manually or automatically every 30 min with Wake Lock).
  - **For friends & family (public URL):** follow the cyclist's live position, progress bar (`km` & `%`), estimated arrival time (ETA), timestamped breadcrumb pins, and interactive elevation profile.
- **No API key required:** works out of the box with **CyclOSM** (OpenStreetMap cycling map via Leaflet). Optionally supports **Google Maps** if you configure a `GOOGLE_MAPS_API_KEY` secret (with a 1-click toggle between both maps).
- **Clear route visualization:**
  - Daytime vs. nighttime segments with 5 km alternating color bands and perpendicular tick markers.
  - Hourly markers + click anywhere on the route (or elevation profile) to see exact ETA and remaining distance.
- **Water & resupply points (OSM Overpass):** drinking water, public toilets, cemeteries, bakeries, supermarkets, convenience stores, and gas stations within 1, 2, or 5 km of the route (saved in Cloudflare KV for instant public loading, with a quick *Water only* filter).
- **Auto-saved settings & optional admin protection:** speed, weather interval, departure time, language, units (`km`/`mi`), time format (`24h`/`12h`), auto-track frequency (`10–60 min`), and POI radius are auto-saved in Cloudflare KV. Optional `ADMIN_TOKEN` secret protects write endpoints.
- **PWA-ready:** installable on iOS/Android home screens (`manifest.json`).

### 🇫🇷 Français
- **Double usage :**
  - **Pour le cycliste (`?admin=1`) :** import de trace `.gpx`, réglage de la vitesse moyenne et de l'heure de départ, météo le long du parcours (température, vent, face/travers, pluie), recherche d'eau et commerces via OpenStreetMap, et partage GPS en direct (manuel ou automatique toutes les 30 min avec maintien d'écran Wake Lock).
  - **Pour les proches (URL publique) :** suivi de la position en direct, barre d'avancement (`km` et `%`), heure d'arrivée estimée (ETA), historique des épingles de passage et profil altimétrique interactif.
- **Fonctionne sans clé API :** utilise **CyclOSM** (carte vélo OpenStreetMap via Leaflet) par défaut. Supporte aussi **Google Maps** si vous ajoutez un secret `GOOGLE_MAPS_API_KEY` (avec bouton de bascule instantanée).
- **Lecture claire du trajet :**
  - Alternance Jour / Nuit avec tranches de 5 km bicolores et traits de séparation noirs.
  - Repères toutes les heures pleines + clic n'importe où sur la trace (ou sur le profil altimétrique) pour afficher l'heure de passage prévue et la distance restante.
- **Eau & commerces (OSM Overpass) :** points d'eau, toilettes, cimetières, boulangeries, supermarchés, épiceries et stations-service dans un rayon configurable (1, 2 ou 5 km) autour du parcours (sauvegardés dans Cloudflare KV, avec filtre rapide *Eau seule*).
- **Sauvegarde automatique & sécurité :** vitesse, intervalle météo, heure de départ, langue, unités (`km`/`mi`), format d'heure (`24h`/`12h`), fréquence du suivi auto (`10–60 min`) et rayon OSM enregistrés automatiquement dans KV. Secret optionnel `ADMIN_TOKEN` pour protéger les écritures.
- **PWA :** installable sur écran d'accueil mobile (`manifest.json`).

---

## 🚀 Installation & Deployment / Installation & Déploiement

### Prerequisites / Prérequis
- A free [Cloudflare](https://dash.cloudflare.com/) account
- [Node.js](https://nodejs.org/) (v18+)

### 1. Clone & configure / Cloner et configurer
```bash
git clone https://github.com/frederic-jurie/cycloweather-live.git
cd cycloweather-live
cp wrangler.toml.example wrangler.toml
```

### 2. Create a Cloudflare KV namespace / Créer le namespace KV
```bash
npx wrangler login
npx wrangler kv namespace create CYCLOWEATHER_KV
```
Copy the returned `id` into `wrangler.toml` (replacing `YOUR_KV_NAMESPACE_ID`).

### 3. Optional secrets / Secrets optionnels
- **Google Maps (optional — CyclOSM works with zero keys):**
  ```bash
  npx wrangler secret put GOOGLE_MAPS_API_KEY
  ```
  *(In Google Cloud Console, restrict the key by HTTP referrer to your `*.workers.dev/*` URL and to `Maps JavaScript API` only.)*
- **Admin write protection (recommended for public deployments):**
  ```bash
  npx wrangler secret put ADMIN_TOKEN
  ```

### 4. Deploy / Déployer
```bash
npx wrangler deploy
```

- **Spectator URL / URL spectateurs :** `https://<your-worker>.workers.dev`
- **Organizer URL / URL organisateur :** `https://<your-worker>.workers.dev/?admin=1`

---

## 🏗️ Architecture

- `public/index.html` — Single-file vanilla HTML/CSS/JS front-end (Leaflet/CyclOSM, optional Google Maps, GPX parser, Open-Meteo, Overpass API, i18n).
- `public/manifest.json` & `public/icon.svg` — PWA manifest & icon.
- `worker.js` — Cloudflare Worker serving static assets, KV storage (`/api/basket/:name`), public config (`/api/config`), and IP/global rate-limiting.
- `wrangler.toml.example` — Cloudflare Workers configuration template.

---

## 💬 Feedback & Ideas / Suggestions & Contact

### 🇬🇧 English
Have an idea to improve **CycloWeather Live**, a feature request, or a bug to report? Feel free to reach out to the author or open an issue on [GitHub Issues](https://github.com/frederic-jurie/cycloweather-live/issues) — contributions and feedback are always welcome!

### 🇫🇷 Français
Une idée pour améliorer **CycloWeather Live**, une suggestion de fonctionnalité ou un bug à signaler ? N'hésitez pas à contacter l'auteur ou à ouvrir une issue sur [GitHub Issues](https://github.com/frederic-jurie/cycloweather-live/issues) — vos retours et propositions sont les bienvenus !

---

## 📄 License

MIT License — Copyright (c) 2026 F. Jurie. See [LICENSE](LICENSE).
