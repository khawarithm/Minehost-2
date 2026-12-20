package com.minehosting.xeldev.id.core.model

enum class SoftwareKind { PLUGIN, MOD, OFFICIAL }

enum class ServerSoftware(val label: String, val kind: SoftwareKind) {
    PAPER("Paper", SoftwareKind.PLUGIN),
    PURPUR("Purpur", SoftwareKind.PLUGIN),
    FABRIC("Fabric", SoftwareKind.MOD),
    FORGE("Forge", SoftwareKind.MOD),
    NEOFORGE("NeoForge", SoftwareKind.MOD),
    VANILLA("Vanilla", SoftwareKind.OFFICIAL)
}
