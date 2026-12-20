# Minehost
*Your Minecraft Server. Your Phone. Your World.*

Package `com.minehosting.xeldev.id` · Kotlin · Jetpack Compose (Material 3) · Room · DataStore · PRoot + Debian ARM64 · arm64-v8a

## Status (v0.1.0) — SEMUA KODE BELUM PERNAH DIKOMPILASI ATAU DIJALANKAN
Kode ditulis tanpa compiler/internet. Ekspektasikan beberapa error kompilasi pada build pertama; kirim log GitHub Actions untuk diperbaiki.

| Area | Kode ada | Terverifikasi |
|---|---|---|
| Gradle, Compose, navigasi (bottom bar/rail), tema Sistem/Terang/Gelap | ya | tidak |
| Room (5 entity) + repository server (buat, ubah, ganti nama, duplikat, hapus) | ya | tidak |
| Setup wizard runtime: cek perangkat/storage, unduh (resume + SHA-256), ekstrak tar.xz aman, Java (Temurin via API Adoptium), verifikasi | ya | tidak |
| Native PRoot (`native/build-proot.sh`, dibangun di CI) | ya, **paling rapuh** | tidak |
| Java Manager (17/21/25; pasang, default, hapus dengan konfirmasi, per-server) | ya | tidak |
| Installer: Paper, Purpur, Vanilla, Fabric, Forge, NeoForge (API resmi masing-masing) | ya | tidak |
| Proses server: stdout/stderr/stdin, graceful stop → force, rekonsiliasi status, cegah start ganda | ya | tidak |
| Console: live log, severity, cari, auto-scroll, riwayat, salin, log per-server dengan rotasi | ya | tidak |
| File manager (SAF impor/ekspor, editor teks, ZIP aman, pencarian) | ya | tidak |
| Network: IP lokal, cek TCP, IP publik, tunnel bore (status nyata), panduan DNS A/AAAA/SRV, verifikasi A | ya | tidak |
| Monitoring: RAM/storage/baterai/jaringan, memori+CPU pohon proses server, grafik; metrik tak tersedia = N/A | ya | tidak |
| Backup konsisten (save-off/save-all flush), restore dengan rollback, ekspor | ya | tidak |
| Foreground service (`specialUse`) + notifikasi + "Hentikan semua" | ya | tidak |
| Unit test (≈45 kasus) | ya | belum dijalankan |

## Batasan yang diketahui
- URL rootfs Debian (`runtime/RuntimeManifest.kt`) dan keberadaan file `.sha256` pendampingnya belum diverifikasi. Isi `PINNED_SHA256` bila perlu.
- Build PRoot (talloc + fork Termux) belum pernah dijalankan; jika gagal, runtime tidak bisa dipasang. Alternatif: commit `libproot.so`/`libproot-loader.so` yang sudah Anda uji ke `app/src/main/jniLibs/arm64-v8a/`.
- Aturan Java untuk Minecraft ≥ 26 (Java 25) adalah heuristik.
- CPU perangkat = N/A (Android memblokir `/proc/stat`). MSPT = N/A. Pemain/TPS diambil dari parsing console.
- Tunnel memakai relay publik bore.pub (pihak ketiga). SRV tidak bisa diverifikasi dari aplikasi.
- Uptime 24/7 tidak dijamin; OEM dapat menghentikan aplikasi. Server yang berjalan ikut berhenti jika proses aplikasi dimatikan.
- Lint tidak menggagalkan build (`abortOnError=false`); R8/minify dimatikan.
- Wrapper: `gradle-wrapper.jar` dibuat otomatis oleh workflow bila tidak ada.

## Build
Push ZIP ini ke repo GitHub → workflow `Android CI` → artifact `Minehost-debug.apk`. Release hanya bila secrets `MINEHOST_KEYSTORE_BASE64`, `MINEHOST_KEYSTORE_PASSWORD`, `MINEHOST_KEY_ALIAS`, `MINEHOST_KEY_PASSWORD` ada.
Lokal: `gradle wrapper --gradle-version 8.9 && ./gradlew testDebugUnitTest assembleDebug` (butuh JDK 17, Android SDK, NDK untuk PRoot).

## Checklist uji manual (belum dijalankan)
1. Setup runtime: unduh → ekstrak → Java → verifikasi (coba putus jaringan di tengah lalu lanjutkan).
2. Debian boot: `java -version` lewat PRoot sukses.
3. Paper: buat server 1.21.x → Install (setuju EULA) → Start → muncul "Done" → status RUNNING.
4. Console: kirim `list`, `say Halo`, `stop`; coba `tps`.
5. Dua server dengan port berbeda berjalan bersamaan; coba port bentrok.
6. Impor plugin `.jar` ke `plugins/`, edit `server.properties`, ekstrak ZIP.
7. Layar mati/aplikasi di background beberapa menit: server tetap hidup? notifikasi tampil?
8. Backup saat berjalan → restore saat berhenti → world utuh.
9. Tunnel: hubungkan, sambung dari klien Minecraft ke `bore.pub:PORT`.
10. Force stop, crash simulasi (kill), rekonsiliasi status setelah app dibuka ulang.

Lisensi pihak ketiga: lihat `NOTICE.md`.
