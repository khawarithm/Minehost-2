package com.minehosting.xeldev.id.core.common

sealed interface PortCheck {
    data object Ok : PortCheck
    data class Invalid(val reason: String) : PortCheck
}

object PortValidator {
    const val MIN_PORT = 1024 // port < 1024 butuh root di Android
    const val MAX_PORT = 65535

    fun validate(port: Int?, usedPorts: Set<Int>): PortCheck = when {
        port == null -> PortCheck.Invalid("Port harus berupa angka.")
        port < MIN_PORT || port > MAX_PORT ->
            PortCheck.Invalid("Port harus antara $MIN_PORT dan $MAX_PORT.")
        port in usedPorts -> PortCheck.Invalid("Port $port sudah dipakai server lain.")
        else -> PortCheck.Ok
    }
}
