package com.minehosting.xeldev.id.core.common

import java.io.IOException

open class AppException(val userMessage: String, val details: String? = null, cause: Throwable? = null) :
    Exception(userMessage, cause)

data class UiError(val message: String, val details: String?)

fun Throwable.toUiError(): UiError {
    val msg = when (this) {
        is AppException -> userMessage
        is IOException -> "Kesalahan jaringan/berkas: ${message ?: javaClass.simpleName}"
        else -> message ?: javaClass.simpleName
    }
    return UiError(msg, stackTraceToString().take(4000))
}
