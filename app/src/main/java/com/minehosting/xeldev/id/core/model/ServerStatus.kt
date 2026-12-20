package com.minehosting.xeldev.id.core.model

enum class ServerStatus {
    STOPPED, STARTING, RUNNING, STOPPING, CRASHED;

    /** Transisi lifecycle yang diizinkan. Dipakai ServerManager agar state tidak lompat sembarangan. */
    fun canTransitionTo(next: ServerStatus): Boolean = when (this) {
        STOPPED -> next == STARTING
        STARTING -> next == RUNNING || next == STOPPING || next == CRASHED || next == STOPPED
        RUNNING -> next == STOPPING || next == CRASHED || next == STOPPED
        STOPPING -> next == STOPPED || next == CRASHED
        CRASHED -> next == STARTING || next == STOPPED
    }

    val isActive: Boolean get() = this == STARTING || this == RUNNING || this == STOPPING
}
