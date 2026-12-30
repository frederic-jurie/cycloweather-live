# 🚴 CycloWeather Live

**Live GPX route tracking, weather forecasting, and resupply finder for long-distance cycling.**  
*Suivi de trace GPX, prévisions météo et points de ravitaillement en direct pour la randonnée à vélo.*

[![License: MIT](https://img.shields.io/badge/License-MIT-10b981.svg)](LICENSE)
![Cloudflare Workers](https://img.shields.io/badge/Cloudflare-Workers%20%2B%20KV-F38020)
![Maps](https://img.shields.io/badge/Maps-CyclOSM%20%2F%20Google%20Maps-38bdf8)

> 🌐 **7 languages built-in** (auto-detected from browser): Français · English · Español · Deutsch · Italiano · Nederlands · Português

---

## 📸 Screenshots / Captures d'écran

### Desktop — Organizer View / Vue Organisateur
![Desktop Organizer View](docs/desktop-admin.png)

### Mobile — Spectator, Weather Detail & Organizer Menu
| Spectator / Spectateur | Weather Detail / Détail Météo | Organizer / Organisateur |
|---|---|---|
| ![Mobile Spectator](docs/mobile-spectator.png) | ![Mobile Weather Detail](docs/mobile-weather.png) | ![Mobile Organizer](docs/mobile-admin.png) |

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

> 💡 **No Google Maps key required:** By default, CycloWeather Live uses **CyclOSM** (OpenStreetMap), which is 100% free and needs no API key.  
> 💡 **Aucune clé Google Maps requise :** Par défaut, l'application utilise **CyclOSM** (OpenStreetMap), 100 % gratuit et sans clé API.

### Prerequisites / Prérequis
1. A free **[Cloudflare](https://dash.cloudflare.com/sign-up)** account / Un compte **Cloudflare** gratuit.
2. **[Node.js](https://nodejs.org/)** (LTS version) installed on your computer / installé sur votre ordinateur.

### Step-by-step / Étape par étape

#### 1. Download the project / Télécharger le projet
- Either with Git / Soit avec Git :
  ```bash
  git clone https://github.com/frederic-jurie/cycloweather-live.git
  cd cycloweather-live
  ```
- Or click **Code → Download ZIP** on GitHub, unzip it, and open a terminal inside the folder (`cycloweather-live`).  
  *(Ou cliquez sur **Code → Download ZIP** sur GitHub, décompressez l'archive et ouvrez un terminal dans le dossier.)*

#### 2. Create your configuration file / Créer le fichier de configuration
```bash
cp wrangler.toml.example wrangler.toml
```
*(On Windows PowerShell: `copy wrangler.toml.example wrangler.toml`)*

#### 3. Connect to Cloudflare & create storage / Connexion à Cloudflare et création du stockage
Run the two commands below (the first one opens your browser to log in to Cloudflare):  
*(Exécutez les deux commandes ci-dessous — la première ouvre votre navigateur pour vous connecter à Cloudflare :)*
```bash
npx wrangler login
npx wrangler kv namespace create CYCLOWEATHER_KV
```
The second command prints a block like this / La seconde commande affiche un bloc de ce type :
```toml
[[kv_namespaces]]
binding = "CYCLOWEATHER_KV"
id = "0123456789abcdef0123456789abcdef"
```
Open `wrangler.toml` in a text editor and replace `YOUR_KV_NAMESPACE_ID` with the `id` shown in your terminal.  
*(Ouvrez `wrangler.toml` dans un éditeur de texte et remplacez `YOUR_KV_NAMESPACE_ID` par l'`id` affiché dans votre terminal.)*

#### 4. Optional security & Google Maps / Sécurité et Google Maps (optionnel)
- **Protect admin actions (recommended) / Protéger l'accès admin (recommandé) :**  
  Set a secret password so only you can upload GPX tracks or update your position:
  ```bash
  npx wrangler secret put ADMIN_TOKEN
  ```
  *(Enter a secret code of your choice when prompted; you will enter this same code once in `⚙️ Settings` on your site.)*
- **Add Google Maps (optional) / Ajouter Google Maps (optionnel) :**
  ```bash
  npx wrangler secret put GOOGLE_MAPS_API_KEY
  ```
  *(In Google Cloud Console, restrict the key by HTTP referrer to `https://<your-worker>.workers.dev/*` and to `Maps JavaScript API` only.)*

#### 5. Deploy / Déployer
```bash
npx wrangler deploy
```
At the end, Wrangler displays your live URL (e.g. `https://cycloweather.<your-subdomain>.workers.dev`).  
*(À la fin, Wrangler affiche votre URL en ligne.)*

---

## 🧭 First Use / Premiers pas

1. Open **`https://<your-url>.workers.dev/?admin=1`** (organizer mode).
2. Load a **`.gpx`** file — the departure time is automatically set to the current date/time.
3. Adjust **average speed**, **weather interval**, and **departure time** (auto-saved).
4. Click **🌤️ Refresh weather** and **💧🥐 Water & Shops (OSM)** to populate forecasts and resupply points.
5. Click **🔗 Public link** to copy the spectator URL (without `?admin=1`) and share it with friends & family.
6. On ride day, tap **📍 Share my location** (or **▶️ Start** for automatic updates).

---

## 🏗️ Architecture

- `public/index.html` — Single-file vanilla HTML/CSS/JS front-end (Leaflet/CyclOSM, optional Google Maps, GPX parser, Open-Meteo, Overpass API, i18n).
- `public/manifest.json` & `public/icon.svg` — PWA manifest & icon.
- `worker.js` — Cloudflare Worker serving static assets, KV storage (`/api/basket/:name`), public config (`/api/config`), background tracking (`/api/track`), and IP/global rate-limiting.
- `android-tracker/` — Lightweight Android companion app (Kotlin) for low-power background GPS updates every 10–60 min, built automatically into an `.apk` via GitHub Actions (`.github/workflows/build-apk.yml`).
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
