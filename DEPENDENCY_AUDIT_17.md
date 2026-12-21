# PRVN Music 17.0 — Dependency Audit Report

**Authoritative Version Catalog:** [libs.versions.toml](file:///D:/workspaces/PRVN-Music/gradle/libs.versions.toml)

---

## Core Toolchain & Key Libraries Verified in Catalog / Build

| Category | Dependency / Plugin | Version in Catalog | Notes |
| :--- | :--- | :--- | :--- |
| **Toolchain** | JDK / Kotlin Multiplatform / Compose Multiplatform | JDK `21` / Compose `1.13.0` | Verified in `androidApp` & `desktopApp` builds |
| **Networking** | `ktor` (`client-core`, `cio`, `okhttp`, `darwin`, `websockets`, `content-negotiation`, `protobuf`) | `3.6.2` | Multiplatform HTTP + WebSockets for Listen Together & APIs |
| **OkHttp DNS** | `okhttp3-dnsoverhttps` | (coupled to `okhttp3`) | Secure DoH support across network paths |
| **Serialization & Config** | `kotlinx-serialization` (`json`, `protobuf`), `kotaml`, `kotlinx-datetime`, `okio`, `atomicfu` | JSON `1.13.0`, Kotaml `0.114.0`, DateTime `0.8.0`, Okio `3.18.2`, Atomicfu `0.33.0` | ProtoBuf wire compatibility for Listen Together |
| **UI & Visual Effects** | `haze`, `liquid-glass` (`backdrop`), `liquid-glass-shapes`, `adaptive`, `cmptoast`, `md` | Haze `2.2.0`, Backdrop `2.0.2`, Shapes `1.2.1`, Adaptive `1.4.0-alpha01`, Markdown `0.46.0` | Liquid Glass & Material 3 Expressive player modes |
| **DI & Navigation** | `koin-bom`, `navigation-compose` | Koin `4.2.2` | Shared KMP DI graph |
| **Database & Persistence** | `androidx.sqlite-bundled`, `room`, `datastore` | SQLite `2.7.1` | KMP Room storage + DataStore preferences |
| **Stream Extraction & JS** | `newpipe-extractor`, `brave-extractor`, `pipepipe-extractor`, `quickjs-kt` | NewPipe `v0.26.1`, Brave `405cae1209`, PipePipe `78e6f0d162`, QuickJS `1.1.3` | Desktop requires ProGuard `7.8.1` for PipePipe Java 25 bytecode |
| **Audio & Lyrics NLP** | `ffmpeg-kit-audio`, `kuromoji-ipadic`, `pinyin4j` | FFmpegKit `6.0.1`, Kuromoji `0.9.0`, Pinyin4j `2.5.1` | Android drops bundled kuromoji `.bin` (~13 MB saving) and fetches on demand |
| **Scanner & QR Sync** | `zxing-core`, `camerax` (`camera2`, `lifecycle`, `view`) | ZXing `3.5.4`, CameraX `1.7.0` | Desktop Login Sync QR scan & generation |
| **Desktop Integration** | `conveyor`, `native-tray`, `nucleus`, `jna`, `nowplayingcenter`, `jmtc` | Conveyor `2.0`, Tray `2.1.7`, Nucleus `3.0.6`, JNA `5.19.1`, `0.0.3` | Windows/macOS/Linux desktop bindings |
| **Monitoring & Diagnostics** | `sentry-android`, `sentry-jvm`, `sentry-kmp`, `kermit`, `aboutlibraries` | Sentry `8.68.0` / KMP `0.30.0`, Kermit `2.2.1`, AboutLibraries `15.3.0` | `aboutlibraries` stays pinned at `15.3.0` due to documented upstream constraint |
| **GLANCE & Widgets** | `glance`, `glance-appwidget`, `glance-material3` | Glance `1.2.0` | Turntable, Playlists & Listening Insights widgets |

*Compatibility Fixes Applied:* Updated `androidApp` `compileSdk` to `37` (`minorApiLevel = 2`) for `android-37.2` dependencies and suppressed desktop-only `java.lang.management.*` warnings in Android R8 (`proguard-rules.pro`).
