package com.lightkrusher.repo

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import kotlin.math.roundToInt

data class DeviceProfile(
    val sdkInt: Int = android.os.Build.VERSION.SDK_INT,
    val ramGb: Int = 0,
    val shizukuInstalled: Boolean = false,
    val rootAvailable: Boolean = false,
)

data class ModuleInstallState(
    val installed: Boolean = false,
    val installedVersion: String = "",
    val hasUpdate: Boolean = false,
)

enum class CompatLevel { OK, WARN }

data class CompatibilityInfo(
    val level: CompatLevel,
    val labelRes: Int,
)

object DeviceInspector {
    private val SHIZUKU_PACKAGES = listOf("moe.shizuku.privileged.api", "moe.shizuku.manager")
    private val ROOT_PATHS = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/su/bin/su",
        "/data/adb/ksu/bin/su",
        "/data/adb/magisk/su",
    )
    private val FALLBACK_PACKAGES = mapOf(
        "light-repo" to "com.lightkrusher.repo",
        "light-flow" to "com.lightkrusher.flow",
        "light-zenith" to "com.lightkrusher.zenith",
        "light-apex" to "com.lightapex.omni",
        "light-vanguard" to "com.lightkrusher.vanguard",
    )

    fun packageFor(module: ModuleItem): String =
        module.packageName.ifBlank { FALLBACK_PACKAGES[module.id] ?: "" }

    fun inspectDevice(context: Context): DeviceProfile {
        val pm = context.packageManager
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val mem = ActivityManager.MemoryInfo()
        try {
            am?.getMemoryInfo(mem)
        } catch (_: Exception) {
            // Biarkan ramGb 0 bila info memori tidak tersedia.
        }
        val ramGb = if (mem.totalMem > 0L) {
            (mem.totalMem / (1024.0 * 1024.0 * 1024.0)).roundToInt().coerceAtLeast(1)
        } else {
            0
        }
        val shizuku = SHIZUKU_PACKAGES.any { pkg -> isInstalled(pm, pkg) }
        val root = ROOT_PATHS.any { path ->
            try {
                File(path).exists()
            } catch (_: Exception) {
                false
            }
        }
        return DeviceProfile(
            sdkInt = android.os.Build.VERSION.SDK_INT,
            ramGb = ramGb,
            shizukuInstalled = shizuku,
            rootAvailable = root,
        )
    }

    fun installedStates(context: Context, modules: List<ModuleItem>): Map<String, ModuleInstallState> {
        val pm = context.packageManager
        val out = HashMap<String, ModuleInstallState>()
        for (module in modules) {
            val pkg = packageFor(module)
            if (pkg.isBlank()) continue
            val info = try {
                pm.getPackageInfo(pkg, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: Exception) {
                null
            }
            if (info == null) {
                out[module.id] = ModuleInstallState(installed = false)
                continue
            }
            val installedVersion = info.versionName.orEmpty()
            val catalogVersion = module.version.trim().trimStart('v', 'V')
            val current = installedVersion.trim().trimStart('v', 'V')
            out[module.id] = ModuleInstallState(
                installed = true,
                installedVersion = installedVersion,
                hasUpdate = isNewerVersion(catalogVersion, current),
            )
        }
        return out
    }

    fun compatibility(module: ModuleItem, device: DeviceProfile): CompatibilityInfo {
        val req = module.requires.lowercase()
        val noShizuku = req.contains("tanpa shizuku") ||
            req.contains("without shizuku") ||
            req.contains("no shizuku")
        val needsShizuku = !noShizuku &&
            (module.categories.any { it == "shizuku" } || req.contains("shizuku"))
        val heavy = module.categories.any { it == "performance" || it == "axmanager" }
        return when {
            needsShizuku && !device.shizukuInstalled -> CompatibilityInfo(
                level = CompatLevel.WARN,
                labelRes = R.string.compat_needs_shizuku,
            )
            heavy && device.ramGb in 1..3 -> CompatibilityInfo(
                level = CompatLevel.WARN,
                labelRes = R.string.compat_low_ram,
            )
            else -> CompatibilityInfo(
                level = CompatLevel.OK,
                labelRes = R.string.compat_ok,
            )
        }
    }

    fun isNewerVersion(candidate: String, current: String): Boolean {
        val a = parseVersion(candidate)
        val b = parseVersion(current)
        if (a.isEmpty() || b.isEmpty()) return false
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun parseVersion(raw: String): List<Int> =
        Regex("\\d+").findAll(raw).mapNotNull { it.value.toIntOrNull() }.toList()

    private fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }
}
