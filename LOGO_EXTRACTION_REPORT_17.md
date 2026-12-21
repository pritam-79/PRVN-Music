# PRVN Music 17.0 — Logo Extraction & Asset Integrity Report

**Authoritative Manifest:** [LOGO_ASSET_MANIFEST.json](file:///D:/workspaces/PRVN-Music/LOGO_ASSET_MANIFEST.json)  
**Asset Root:** `assets/branding/logos/prvn_logo_01` through `prvn_logo_17`  
**Unique Designs:** `17` (zero duplicate `Liquid Glass (Special)` entries; obsolete `prvn_logo_18` directories deleted)

---

## 1. Authoritative Logo Collection & IDs

Per the two supplied original reference sheets and deduplication of `Liquid Glass (Special)`:

| Internal ID | Display Name | Reference Origin | Role / Flag | Launcher Alias |
| :--- | :--- | :--- | :--- | :--- |
| `prvn_logo_01` | **V1 — Minimal Neon** | Sheet 2 (#1) / Manifest Sheet 1 slot 1 | **Primary Default** | `.MainActivityAliasLogo01` |
| `prvn_logo_02` | V2 — Audio Wave | Sheet 2 (#2) | Selectable | `.MainActivityAliasLogo02` |
| `prvn_logo_03` | V3 — Vinyl Classic | Sheet 2 (#3) | Selectable | `.MainActivityAliasLogo03` |
| `prvn_logo_04` | V4 — Play & Wave | Sheet 2 (#4) | Selectable | `.MainActivityAliasLogo04` |
| `prvn_logo_05` | V5 — Premium Crown | Sheet 2 (#5) | Selectable | `.MainActivityAliasLogo05` |
| `prvn_logo_06` | V6 — Liquid Glass (Special) | Sheet 2 (#6) / Sheet 1 (#10) | **Special** (deduplicated) | `.MainActivityAliasLogo06` |
| `prvn_logo_07` | V1 — Aurora Play | Sheet 1 (#1) | Selectable | `.MainActivityAliasLogo07` |
| `prvn_logo_08` | V2 — Headphone Pulse | Sheet 1 (#2) | Selectable | `.MainActivityAliasLogo08` |
| `prvn_logo_09` | V3 — Waveform Circle | Sheet 1 (#3) | Selectable | `.MainActivityAliasLogo09` |
| `prvn_logo_10` | V4 — Vinyl Player | Sheet 1 (#4) | Selectable | `.MainActivityAliasLogo10` |
| `prvn_logo_11` | V5 — Minimal P | Sheet 1 (#5) | Selectable | `.MainActivityAliasLogo11` |
| `prvn_logo_12` | V6 — Equalizer | Sheet 1 (#6) | Selectable | `.MainActivityAliasLogo12` |
| `prvn_logo_13` | V7 — Infinity Sound | Sheet 1 (#7) | Selectable | `.MainActivityAliasLogo13` |
| `prvn_logo_14` | V8 — Neon Ring | Sheet 1 (#8) | Selectable | `.MainActivityAliasLogo14` |
| `prvn_logo_15` | V9 — Glassmorphism | Sheet 1 (#9) | Selectable | `.MainActivityAliasLogo15` |
| `prvn_logo_16` | V11 — Cosmic | Sheet 1 (#11) | Selectable | `.MainActivityAliasLogo16` |
| `prvn_logo_17` | V12 — Premium Metal | Sheet 1 (#12) | Selectable | `.MainActivityAliasLogo17` |

---

## 2. Asset Pipeline Coverage per Logo

Each `prvn_logo_01`..`prvn_logo_17` entry includes:
- `assets/branding/logos/<id>/master.png`
- `assets/branding/logos/<id>/logo_1024.png`
- `assets/branding/logos/<id>/logo_512.png`
- `assets/branding/logos/<id>/thumb_96.png`
- `composeApp/src/commonMain/composeResources/drawable/<id>.png`
- `androidApp/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_<id>.png` (+ `_foreground.png` & `ic_launcher_round_<id>.png`)
- `androidApp/src/main/res/mipmap-anydpi-v26/ic_launcher_<id>.xml` & `ic_launcher_round_<id>.xml`

Windows desktop icon configured in `desktopApp/build.gradle.kts` (`composeApp/icon/circle_app_icon.ico`); About page, splash screen, and default Android launcher all use `V1 — Minimal Neon` (`prvn_logo_01`).
