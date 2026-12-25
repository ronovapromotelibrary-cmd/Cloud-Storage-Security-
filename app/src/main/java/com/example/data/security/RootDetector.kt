package com.example.data.security

import android.os.Build
import com.example.data.model.RootCheckResult
import java.io.File

object RootDetector {

  private val SU_BINARY_PATHS = listOf(
    "/system/app/Superuser.apk",
    "/sbin/su",
    "/system/bin/su",
    "/system/xbin/su",
    "/data/local/xbin/su",
    "/data/local/bin/su",
    "/system/sd/xbin/su",
    "/system/bin/failsafe/su",
    "/data/local/su",
    "/su/bin/su",
    "/magisk/.core/bin/su",
  )

  fun evaluate(nowEpochMs: Long = System.currentTimeMillis()): RootCheckResult {
    val indicators = mutableListOf<String>()

    val tags = Build.TAGS
    if (tags != null && tags.contains("test-keys", ignoreCase = true)) {
      indicators.add("ROM signed with test-keys")
    }

    for (path in SU_BINARY_PATHS) {
      if (runCatching { File(path).exists() }.getOrDefault(false)) {
        indicators.add("Elevated binary detected at $path")
        break
      }
    }

    val rwSystem = runCatching {
      val mounts = File("/proc/mounts").readText()
      mounts.lineSequence().any { line ->
        line.contains(" /system ") && line.contains(" rw,")
      }
    }.getOrDefault(false)
    if (rwSystem) {
      indicators.add("System partition mounted read-write")
    }

    return RootCheckResult(
      isRooted = indicators.isNotEmpty(),
      indicators = indicators,
      checkedAtEpochMs = nowEpochMs,
    )
  }
}
