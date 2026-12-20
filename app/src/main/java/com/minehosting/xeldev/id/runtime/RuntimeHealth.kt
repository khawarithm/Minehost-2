package com.minehosting.xeldev.id.runtime

import com.minehosting.xeldev.id.core.common.UiError

sealed interface RuntimeState {
    data object NotInstalled : RuntimeState
    data object Installed : RuntimeState
}

data class DeviceCompatibility(
    val supportsArm64: Boolean,
    val abis: List<String>,
    val freeBytes: Long,
    val enoughStorage: Boolean
) {
    val compatible: Boolean get() = supportsArm64 && enoughStorage
}

enum class SetupStep(val label: String) {
    WELCOME("Selamat datang"), COMPAT("Cek perangkat"), STORAGE("Cek storage"),
    DOWNLOAD("Unduh runtime"), EXTRACT("Ekstrak Debian"), JAVA("Siapkan Java"),
    VERIFY("Verifikasi"), DONE("Selesai")
}

data class SetupUiState(
    val step: SetupStep = SetupStep.WELCOME,
    val percent: Int = 0,
    val speedBps: Long? = null,
    val message: String = "",
    val running: Boolean = false,
    val error: UiError? = null
)

data class RuntimeHealth(
    val rootfsOk: Boolean,
    val prootOk: Boolean,
    val javaVersions: List<Int>,
    val problems: List<String>
) { val healthy: Boolean get() = problems.isEmpty() }
