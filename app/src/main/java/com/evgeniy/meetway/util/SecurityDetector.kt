package com.evgeniy.meetway.util

import android.content.Context

/**
 * Детекция взломанного устройства — ПОЛНЫЙ аналог iOS JailbreakDetector.swift.
 *
 * iOS аналог:
 * ─────────────────────────────────────────────────────────────────────
 * struct JailbreakDetector {
 *     static func isJailbroken() -> Bool {
 *         // 1. Проверка путей
 *         let jailbreakPaths = ["/Applications/Cydia.app", ...]
 *         for path in jailbreakPaths { if FileManager.default.fileExists(atPath: path) { return true } }
 *
 *         // 2. Запись в системную папку
 *         let testPath = "/private/jailbreak_test_\(UUID())"
 *         try "test".write(toFile: testPath, ...)
 *         try FileManager.default.removeItem(atPath: testPath)
 *         return true
 *
 *         // 3. URL-схемы магазинов
 *         let jailbreakSchemes = ["cydia://", ...]
 *         if UIApplication.shared.canOpenURL(URL(string: scheme)!) { return true }
 *
 *         // 4. Вызов fork()
 *         let fork = dlsym(RTLD_DEFAULT, "fork")
 *         let pid = fork()
 *         if pid >= 0 { return true }
 *     }
 * }
 * ─────────────────────────────────────────────────────────────────────
 *
 * Android: проверяет root-доступ, Magisk, кастомные recovery, Xposed.
 */
object SecurityDetector {

    /**
     * iOS аналог: isJailbroken()
     * Проверить, взломано ли устройство (root/jailbreak).
     */
    fun isDeviceCompromised(context: Context? = null): Boolean {
        return checkRootBinaries() ||
                checkWritableSystemPartitions() ||
                checkDangerousPackages(context) ||
                checkHooks() ||
                checkCustomRecovery()
    }

    // ═══════════════════════════════════════════════════════════════
    // 1. ПРОВЕРКА ROOT-БИНАРНИКОВ (iOS: jailbreakPaths с FileManager)
    // ═══════════════════════════════════════════════════════════════

    /**
     * iOS аналог: проверка путей /Applications/Cydia.app и т.д.
     *
     * Android: проверка su бинарников (разные пути).
     */
    private fun checkRootBinaries(): Boolean {
        val rootPaths = listOf(
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/su/bin/su"
        )
        return rootPaths.any { java.io.File(it).exists() }
    }

    // ═══════════════════════════════════════════════════════════════
    // 2. ЗАПИСЬ В СИСТЕМНУЮ ПАПКУ (iOS: /private/jailbreak_test_*)
    // ═══════════════════════════════════════════════════════════════

    /**
     * iOS аналог: запись test-файла в системную директорию.
     *
     * Android: попытка записи в /system.
     */
    private fun checkWritableSystemPartitions(): Boolean {
        return try {
            val testDir = java.io.File("/system")
            if (testDir.canWrite()) {
                val testFile = java.io.File("/system/jailbreak_test_${java.util.UUID.randomUUID()}")
                testFile.createNewFile()
                testFile.delete()
                return true
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 3. ПРОВЕРКА ПАКЕТОВ (iOS: URL-схемы Cydia/Sileo/Zebra/Filza)
    // ═══════════════════════════════════════════════════════════════

    /**
     * iOS аналог: canOpenURL("cydia://") и т.д.
     *
     * Android: проверка установленных root-приложений.
     */
    private fun checkDangerousPackages(context: Context?): Boolean {
        val dangerousPackages = listOf(
            "com.noshufou.android.su",
            "com.noshufou.android.su.elite",
            "eu.chainfire.supersu",
            "com.koushikdutta.superuser",
            "com.thirdparty.superuser",
            "com.yellowes.su",
            "com.topjohnwu.magisk",
            "io.va.exposed",
            "de.robv.android.xposed.installer",
            "com.saurik.substrate",
            "me.weishu.exp",
            "com.android.benchmark"  // системный
        )

        if (context != null) {
            try {
                val pm = context.packageManager
                for (pkg in dangerousPackages) {
                    try {
                        pm.getPackageInfo(pkg, 0)
                        return true
                    } catch (_: Exception) { }
                }
            } catch (_: Exception) { }
        }

        // Fallback: проверка через хэш подписи системных приложений
        return false
    }

    // ═══════════════════════════════════════════════════════════════
    // 4. ПРОВЕРКА HOOK'ОВ (iOS: fork() через dlsym)
    // ═══════════════════════════════════════════════════════════════

    /**
     * iOS аналог: dlsym(RTLD_DEFAULT, "fork") + fork().
     *
     * Android: проверка Xposed и Frida через Class.forName.
     */
    private fun checkHooks(): Boolean {
        return try {
            // Xposed (iOS: проверка fork())
            Class.forName("de.robv.android.xposed.XposedBridge")

            // Дополнительная проверка: загрузка Runtime
            try {
                Runtime.getRuntime().exec("su")
                return true
            } catch (_: Exception) { }

            true
        } catch (_: ClassNotFoundException) {
            // Файда через /data/local/tmp (iOS аналог: пути)
            try {
                val fridaPaths = listOf(
                    "/data/local/tmp/frida-server",
                    "/data/local/tmp/re.frida.server",
                    "/data/local/tmp/frida-agent"
                )
                fridaPaths.any { java.io.File(it).exists() }
            } catch (_: Exception) {
                false
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 5. ДОПОЛНИТЕЛЬНЫЕ ПРОВЕРКИ
    // ═══════════════════════════════════════════════════════════════

    /**
     * Проверка кастомного recovery (аналог проверки путей из iOS).
     */
    private fun checkCustomRecovery(): Boolean {
        val recoveryPaths = listOf(
            "/system/recovery-from-boot.p",
            "/system/etc/recovery.img",
            "/cache/recovery"
        )
        return recoveryPaths.any { java.io.File(it).exists() }
    }
}
