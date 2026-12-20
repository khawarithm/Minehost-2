package com.minehosting.xeldev.id.monitoring

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.StatFs

data class RamInfo(val totalBytes: Long, val availableBytes: Long)
data class StorageInfo(val totalBytes: Long, val availableBytes: Long)
data class BatteryInfo(val percent: Int?, val charging: Boolean?, val temperatureC: Float?)

object DeviceStats {
    fun ram(context: Context): RamInfo {
        val mi = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java).getMemoryInfo(mi)
        return RamInfo(mi.totalMem, mi.availMem)
    }

    fun storage(context: Context): StorageInfo {
        val s = StatFs(context.filesDir.absolutePath)
        return StorageInfo(s.totalBytes, s.availableBytes)
    }

    fun battery(context: Context): BatteryInfo {
        val i: Intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatteryInfo(null, null, null)
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        return BatteryInfo(
            percent = if (level >= 0 && scale > 0) level * 100 / scale else null,
            charging = if (status == -1) null else status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            temperatureC = if (temp == Int.MIN_VALUE) null else temp / 10f
        )
    }

    fun formatBytes(b: Long): String {
        val gb = b / 1024.0 / 1024.0 / 1024.0
        return if (gb >= 1) "%.1f GB".format(gb) else "%.0f MB".format(b / 1024.0 / 1024.0)
    }
}
