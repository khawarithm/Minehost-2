package com.minehosting.xeldev.id

import com.minehosting.xeldev.id.console.*
import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.server.LiveInfoParser
import com.minehosting.xeldev.id.server.ServerLiveInfo
import com.minehosting.xeldev.id.server.installer.NeoForgeProvider
import com.minehosting.xeldev.id.tunnel.BoreOutput
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ServerLogicTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun liveParserReady() {
        val i = LiveInfoParser.apply(ServerLiveInfo(), "[12:00:00] [Server thread/INFO]: Done (3.2s)! For help, type \"help\"")
        assertTrue(i.ready)
    }
    @Test fun liveParserPlayers() {
        var i = ServerLiveInfo(ready = true)
        i = LiveInfoParser.apply(i, "[12:00:01] [Server thread/INFO]: Steve joined the game")
        i = LiveInfoParser.apply(i, "[12:00:02] [Server thread/INFO]: Alex joined the game")
        assertEquals(2, i.playerCount)
        i = LiveInfoParser.apply(i, "[12:00:03] [Server thread/INFO]: Steve left the game")
        assertEquals(1, i.playerCount)
    }
    @Test fun liveParserList() {
        val i = LiveInfoParser.apply(ServerLiveInfo(ready = true), "[x/INFO]: There are 3 of a max of 20 players online: a, b, c")
        assertEquals(3, i.playerCount); assertEquals(20, i.maxPlayers)
    }
    @Test fun liveParserTps() {
        val i = LiveInfoParser.apply(ServerLiveInfo(), "[x/INFO]: TPS from last 1m, 5m, 15m: 19.98, 20.0, 20.0")
        assertEquals(19.98, i.tps!!, 0.001)
    }
    @Test fun playerCountNullWhenNotReady() = assertNull(ServerLiveInfo().playerCount)

    @Test fun versionCompare() {
        assertTrue(VersionUtil.compare("1.21.4", "1.21") > 0)
        assertTrue(VersionUtil.compare("1.9", "1.21") < 0)
        assertEquals(listOf("1.21.4", "1.20.6", "1.8"), listOf("1.8", "1.21.4", "1.20.6").sortedWith(VersionUtil.descending))
    }
    @Test fun neoForgeMapping() {
        assertEquals("1.21.4", NeoForgeProvider.mcVersionOf("21.4.136"))
        assertEquals("1.21", NeoForgeProvider.mcVersionOf("21.0.5"))
        assertNull(NeoForgeProvider.mcVersionOf("21.4.1-beta"))
    }
    @Test fun boreParse() {
        val s = BoreOutput.parseEndpoint("2026-01-01T00:00:00Z  INFO bore_cli::client: listening at bore.pub:34567")
        assertEquals("bore.pub", s!!.publicHost); assertEquals(34567, s.publicPort)
        assertNull(BoreOutput.parseEndpoint("connecting to server"))
    }
    @Test fun severity() {
        assertEquals(Severity.WARN, SeverityDetector.detect("[12:00:00] [Server thread/WARN]: x"))
        assertEquals(Severity.ERROR, SeverityDetector.detect("java.lang.NullPointerException"))
        assertEquals("abc", SeverityDetector.strip("\u001B[31mabc\u001B[0m"))
    }
    @Test fun consoleBufferRing() {
        val b = ConsoleBuffer(tmp.newFolder("logs"))
        repeat(6000) { b.append("line $it") }
        assertEquals(5000, b.snapshot().size)
        assertEquals("line 5999", b.snapshot().last().text)
        b.clearDisplay(); assertTrue(b.snapshot().isEmpty())
    }
    @Test fun propertiesFile() {
        val f = tmp.newFile("server.properties"); f.writeText("# c\nmax-players=20\n")
        PropertiesFile.set(f, "server-port", "25570"); PropertiesFile.set(f, "max-players", "10")
        assertEquals("25570", PropertiesFile.get(f, "server-port")); assertEquals("10", PropertiesFile.get(f, "max-players"))
        assertTrue(f.readText().startsWith("# c"))
    }
    @Test fun safeRelative() {
        assertNull(ArchiveSafety.safeRelative("../x")); assertNull(ArchiveSafety.safeRelative("a/../../x"))
        assertEquals("b/c", ArchiveSafety.safeRelative("a/b/c", 1)); assertEquals("a/b", ArchiveSafety.safeRelative("./a//b"))
    }
    @Test fun zipSlipRejected() {
        val z = tmp.newFile("evil.zip")
        ZipOutputStream(z.outputStream()).use { it.putNextEntry(ZipEntry("../evil.txt")); it.write(1); it.closeEntry() }
        try { ZipExtractor.extract(z, tmp.newFolder("out")); fail("harus ditolak") } catch (_: IOException) { }
        assertFalse(File(tmp.root, "evil.txt").exists())
    }
    @Test fun zipOkPreservesStructure() {
        val z = tmp.newFile("ok.zip")
        ZipOutputStream(z.outputStream()).use { it.putNextEntry(ZipEntry("world/level.dat")); it.write(7); it.closeEntry() }
        val out = tmp.newFolder("out2")
        assertEquals(1, ZipExtractor.extract(z, out)); assertTrue(File(out, "world/level.dat").exists())
    }
    @Test fun hashing() {
        val f = tmp.newFile("h.txt"); f.writeText("abc")
        assertTrue(Hashing.matches(f, Checksum.sha256("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")))
        assertFalse(Hashing.matches(f, Checksum.sha1("0000000000000000000000000000000000000000")))
    }
}
