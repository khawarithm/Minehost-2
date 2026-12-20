package com.minehosting.xeldev.id.runtime

/**
 * Sumber rootfs Debian ARM64: artefak resmi debuerreotype (docker-debian-artifacts), branch dist-arm64v8.
 * CATATAN: path dan keberadaan berkas .sha256 pendamping BELUM diverifikasi dari lingkungan pembuatan
 * (tanpa internet). Jika unduhan gagal, perbarui konstanta ini atau isi [PINNED_SHA256].
 */
object RuntimeManifest {
    const val ROOTFS_URL =
        "https://github.com/debuerreotype/docker-debian-artifacts/raw/dist-arm64v8/trixie/slim/rootfs.tar.xz"
    const val ROOTFS_SHA256_URL = "$ROOTFS_URL.sha256"
    /** Jika diisi, dipakai sebagai satu-satunya acuan checksum (lebih aman daripada sidecar). */
    val PINNED_SHA256: String? = null
    const val DEBIAN_LABEL = "Debian 13 (trixie) arm64"
    const val ROOTFS_MARKER = ".minehost_extracted"
}
