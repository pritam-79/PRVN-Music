# PRVN Music 17.0 — Dependency & Open-Source License Compliance Report

**Project License:** GNU General Public License v3.0 (`GPL-3.0`) — [LICENSE](file:///D:/workspaces/PRVN-Music/LICENSE), [LICENSES_AND_ATTRIBUTION.md](file:///D:/workspaces/PRVN-Music/LICENSES_AND_ATTRIBUTION.md)

---

## Core Upstream & Third-Party License Obligations

| Component / Project | Upstream Author / Source | License | PRVN Music 17.0 Compliance Posture |
| :--- | :--- | :--- | :--- |
| **SimpMusic** | Tuan Minh Nguyen Duc (`maxrave-dev`) | **GPL-3.0** | Upstream architecture, changelog attribution, and license preserved; About/Settings maintain required attribution while promotional popups are disabled |
| **Listen Together Protocol & Server Engine** | `MetrolistGroup/metroserver` / Metrolist (`0.0.x` / v2 proto) | **GPL-3.0** | Retains GPL-3.0 header attribution in [ListenTogetherClient.kt](file:///D:/workspaces/PRVN-Music/core/service/listenTogether/src/commonMain/kotlin/org/simpmusic/listentogether/ListenTogetherClient.kt) & [MessageCodec.kt](file:///D:/workspaces/PRVN-Music/core/service/listenTogether/src/commonMain/kotlin/org/simpmusic/listentogether/MessageCodec.kt) |
| **YMusic V4** | `ymusic-io` (prior PRVN v0.01–v0.13 base) | **GPL-3.0** | Retained in `LICENSES_AND_ATTRIBUTION.md`; user-facing UI/README branding cleanly migrated to PRVN Music |
| **NewPipeExtractor / BravePipe / PipePipe** | TeamNewPipe / `maxrave-dev` forks | **GPL-3.0** | Source repository links & GPL-3.0 obligations respected |
| **libmpv / mpv** | mpv project | **GPL-2.0+ / LGPL-2.1+** | Compatible with GPL-3.0 distribution |
| **AutoEq** | Jaakko Pasanen | **MIT** | Permissive attribution retained |
| **AndroidX Media3, Room, Jetpack Compose, Work, Glance, CameraX** | Google LLC | **Apache-2.0** | Compatible with GPL-3.0 |
| **Kotlin, Coroutines, Serialization, Ktor** | JetBrains | **Apache-2.0** | Compatible with GPL-3.0 |
| **Haze (`dev.chrisbanes.haze`), Liquid Glass (`kyant0`)** | Chris Banes / Kyant0 | **Apache-2.0 / MIT** | Compatible with GPL-3.0 |
| **Kuromoji (`com.atilika.kuromoji`)** | Atilika Inc. | **Apache-2.0** | `META-INF/*.md` de-duplication documented in `androidApp/build.gradle.kts` |
| **Pinyin4j (`com.belerweb:pinyin4j`)** | Beler / Pinyin4j | **GPL-2.0+ / LGPL** | Compatible with GPL-3.0 |
| **LRCLIB & BetterLyrics** | Community / Open Lyrics | **MIT** | Client integrations retained |
| **AboutLibraries UI & Runtime** | Mike Penz | **Apache-2.0** | In-app Open-Source License viewer retained (`15.3.0`) |

*Compliance Verification:* No GPL-3.0 source notices or copyright headers were stripped to hide upstream authorship, and all user-facing PRVN Music screens accurately distinguish **PRVN Music — Developed by Pritam** from underlying open-source libraries.
