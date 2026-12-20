package com.minehosting.xeldev.id.monitoring

import java.io.File

/** Statistik pohon proses (proot + java anak-anaknya) dari /proc. Mengembalikan null jika tidak terbaca. */
object ProcessStats {
    data class Tree(val rssKb: Long, val cpuTicks: Long)

    private fun parseStat(pid: Int): Triple<Int, Long, Long>? = try {
        val s = File("/proc/$pid/stat").readText()
        val after = s.substring(s.lastIndexOf(')') + 2).split(' ')
        // after[0]=state, [1]=ppid, [11]=utime, [12]=stime
        Triple(after[1].toInt(), after[11].toLong(), after[12].toLong())
    } catch (_: Exception) { null }

    private fun rssKb(pid: Int): Long = try {
        File("/proc/$pid/status").readLines().firstOrNull { it.startsWith("VmRSS:") }
            ?.split(Regex("\\s+"))?.getOrNull(1)?.toLong() ?: 0L
    } catch (_: Exception) { 0L }

    fun tree(rootPid: Int): Tree? {
        val dirs = File("/proc").listFiles { f -> f.name.all { it.isDigit() } } ?: return null
        val parent = HashMap<Int, Int>(); val cpu = HashMap<Int, Long>()
        for (d in dirs) {
            val pid = d.name.toIntOrNull() ?: continue
            val st = parseStat(pid) ?: continue
            parent[pid] = st.first; cpu[pid] = st.second + st.third
        }
        if (rootPid !in parent) return null
        val members = mutableSetOf(rootPid)
        var changed = true
        while (changed) {
            changed = false
            for ((pid, pp) in parent) if (pp in members && members.add(pid)) changed = true
        }
        return Tree(members.sumOf { rssKb(it) }, members.sumOf { cpu[it] ?: 0L })
    }
}
