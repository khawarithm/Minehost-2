# native/

`build-proot.sh` membangun `libproot.so` + `libproot-loader.so` untuk arm64-v8a dan menaruhnya di
`app/src/main/jniLibs/arm64-v8a/`. Dijalankan otomatis di GitHub Actions (continue-on-error).

**Status: belum diverifikasi.** Menyilang-kompilasi talloc (waf) dan PRoot Termux adalah bagian paling rapuh.
Jika langkah ini gagal di CI, APK tetap terbentuk tetapi runtime tidak bisa disiapkan (aplikasi akan menjelaskan hal itu).
Alternatif: taruh sendiri `libproot.so` dan `libproot-loader.so` hasil build yang sudah Anda uji ke folder jniLibs di atas
(skrip dilewati bila berkas sudah ada).

Binary dijalankan dari `nativeLibraryDir` (bukan direktori data) agar lolos pembatasan exec Android 10+.
Lisensi: PRoot GPL-2.0-or-later, talloc LGPL-3.0-or-later — lihat `NOTICE.md`.

## Jalur build
1. `build-proot.sh` (utama): mengunduh paket `proot` dan `libtalloc` aarch64 dari repositori resmi Termux (SHA-256 diverifikasi dari indeks `Packages`), mengganti nama menjadi `libproot.so`, `libproot-loader.so`, `libtalloc.so`, dan menambal NEEDED dengan patchelf.
2. `build-proot-source.sh` (cadangan): cross-compile talloc + fork Termux dari source. Belum diverifikasi.
Keduanya belum pernah dijalankan oleh saya; kirim log CI bila gagal.
