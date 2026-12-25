package com.example.data.security

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class ClipboardSecurityManager(private val context: Context) {

  private var clearJob: Job? = null

  fun copySensitiveValue(
    label: String,
    value: String,
    autoClearEnabled: Boolean,
    clearDelayMs: Long,
    scope: CoroutineScope,
    onCleared: () -> Unit = {},
  ) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText(label, value).apply {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        description.extras = PersistableBundle().apply {
          putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        description.extras = PersistableBundle().apply {
          putBoolean("android.content.extra.IS_SENSITIVE", true)
        }
      }
    }
    clipboard.setPrimaryClip(clip)

    clearJob?.cancel()
    if (autoClearEnabled) {
      clearJob = scope.launch {
        delay(clearDelayMs)
        clearIfMatches(value)
        onCleared()
      }
    }
  }

  private fun clearIfMatches(original: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
    if (current == original) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        clipboard.clearPrimaryClip()
      } else {
        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
      }
    }
  }
}
