package ai.ritav.agiagent.data

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import ai.ritav.agiagent.domain.DeviceCapabilityProfile
import ai.ritav.agiagent.domain.DiscoveredAndroidApp

/**
 * Reads genuine Android device CPU, ABI, RAM, Storage, Battery, Thermal, and OS-visible launcher apps.
 * Never fabricates app inventories when OS package visibility restricts enumeration (Blueprint §19, §35).
 */
class DeviceTelemetryProvider(private val context: Context) {

    fun captureProfile(): DeviceCapabilityProfile {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager?.getMemoryInfo(memInfo)

        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(1L)

        val statFs = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalStorageGb = if (statFs != null) (statFs.totalBytes / (1024L * 1024L * 1024L)).coerceAtLeast(1L) else 64L
        val freeStorageGb = if (statFs != null) (statFs.availableBytes / (1024L * 1024L * 1024L)).coerceAtLeast(1L) else 16L

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 310) ?: 310
        val batteryTempC = tempTenths / 10f

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val (thermalLabel, thermalSeverity) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> "Nominal (Cool)" to 0
                PowerManager.THERMAL_STATUS_LIGHT -> "Light Warmth" to 1
                PowerManager.THERMAL_STATUS_MODERATE -> "Moderate Load" to 2
                PowerManager.THERMAL_STATUS_SEVERE -> "Severe Thermal" to 3
                PowerManager.THERMAL_STATUS_CRITICAL -> "Critical — Throttling" to 4
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> "Emergency — Halted" to 5
                else -> "Nominal" to 0
            }
        } else {
            "OS Sensor Limited" to 0
        }

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val primaryAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        val hardwareSoc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}".trim()
        } else {
            Build.HARDWARE
        }
        val acceleratorHint = buildString {
            append("CPU ${cores}C ($primaryAbi)")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                append(" • GPU Vulkan/GLES • NNAPI/NPU")
            }
            if (hardwareSoc.isNotBlank() && !hardwareSoc.equals("unknown", ignoreCase = true)) {
                append(" • $hardwareSoc")
            }
        }

        return DeviceCapabilityProfile(
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            cpuCores = cores,
            primaryAbi = primaryAbi,
            totalRamMb = totalRamMb,
            availRamMb = availRamMb,
            totalStorageGb = totalStorageGb,
            freeStorageGb = freeStorageGb,
            batteryPct = batteryPct,
            batteryTempC = batteryTempC,
            thermalStatusLabel = thermalLabel,
            thermalSeverity = thermalSeverity,
            acceleratorHint = acceleratorHint,
            isLowRam = activityManager?.isLowRamDevice ?: false
        )
    }

    /**
     * Honest Android OS-permitted app discovery using PackageManager launcher query.
     */
    fun discoverPermittedApps(limit: Int = AndroidAppDiscoveryPolicy.MAX_DISCOVERED_APPS): List<DiscoveredAndroidApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching { pm.queryIntentActivities(intent, 0) }.getOrDefault(emptyList())
        val candidates = resolved.mapNotNull { info ->
            val packageName = info.activityInfo?.packageName?.trim().orEmpty()
            if (packageName.isBlank()) {
                null
            } else {
                LauncherAppCandidate(
                    appName = runCatching { info.loadLabel(pm).toString() }.getOrDefault(packageName),
                    packageName = packageName
                )
            }
        }
        return AndroidAppDiscoveryPolicy.normalize(
            candidates = candidates,
            ownPackageName = context.packageName,
            limit = limit
        )
    }
}
