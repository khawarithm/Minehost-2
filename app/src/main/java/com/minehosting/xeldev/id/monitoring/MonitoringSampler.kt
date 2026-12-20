package com.minehosting.xeldev.id.monitoring

import android.app.ActivityManager
import android.content.Context
import android.net.TrafficStats
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class MonitorSample(
    val timeMs: Long,
    val ramUsedPercent: Float,
    val appMemMb: Float,
    val appCpuPercent: Float?,      // % dari satu core, proses aplikasi
    val rxBps: Long?, val txBps: Long?,
    val serverRssMb: Float?,        // pohon proses server (PRoot + Java)
    val serverCpuPercent: Float?    // % dari satu core
)

object MonitoringSampler {
    private const val TICK_HZ = 100.0 // CLK_TCK umum di Linux/Android

    /** Sampling 3 dtk. Dipakai dengan WhileSubscribed sehingga berhenti saat layar tidak terlihat (hemat daya). */
    fun samples(context: Context, serverPid: () -> Int?): Flow<MonitorSample> = flow {
        val am = context.getSystemService(ActivityManager::class.java)
        var lastWall = SystemClock.elapsedRealtime()
        var lastAppCpu = Process.getElapsedCpuTime()
        var lastRx = TrafficStats.getTotalRxBytes(); var lastTx = TrafficStats.getTotalTxBytes()
        var lastTree: ProcessStats.Tree? = null
        while (true) {
            delay(3000)
            val now = SystemClock.elapsedRealtime(); val dt = (now - lastWall).coerceAtLeast(1)
            val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val ram = if (mi.totalMem > 0) (mi.totalMem - mi.availMem) * 100f / mi.totalMem else 0f
            val appPss = am.getProcessMemoryInfo(intArrayOf(Process.myPid())).firstOrNull()?.totalPss?.div(1024f) ?: 0f
            val appCpuNow = Process.getElapsedCpuTime()
            val appCpu = (appCpuNow - lastAppCpu) * 100f / dt
            val rx = TrafficStats.getTotalRxBytes(); val tx = TrafficStats.getTotalTxBytes()
            val unsupported = TrafficStats.UNSUPPORTED.toLong()
            val rxBps = if (rx != unsupported && lastRx != unsupported) (rx - lastRx) * 1000 / dt else null
            val txBps = if (tx != unsupported && lastTx != unsupported) (tx - lastTx) * 1000 / dt else null
            var srvRss: Float? = null; var srvCpu: Float? = null
            val pid = serverPid()
            if (pid != null) {
                val t = ProcessStats.tree(pid)
                if (t != null) {
                    srvRss = t.rssKb / 1024f
                    val prev = lastTree
                    if (prev != null) srvCpu = ((t.cpuTicks - prev.cpuTicks) / TICK_HZ * 1000.0 / dt * 100.0).toFloat().coerceAtLeast(0f)
                }
                lastTree = t
            } else lastTree = null
            lastWall = now; lastAppCpu = appCpuNow; lastRx = rx; lastTx = tx
            emit(MonitorSample(System.currentTimeMillis(), ram, appPss, appCpu, rxBps, txBps, srvRss, srvCpu))
        }
    }
}
