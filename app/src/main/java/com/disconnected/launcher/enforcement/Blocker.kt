package com.disconnected.launcher.enforcement

import android.content.Context
import android.content.Intent
import android.os.SystemClock

/** Brings up the block screen over a restricted app. Debounced against event bursts. */
object Blocker {
    private var lastPackage: String? = null
    private var lastAt = 0L

    @Synchronized
    fun show(context: Context, packageName: String) {
        val now = SystemClock.elapsedRealtime()
        if (packageName == lastPackage && now - lastAt < DEBOUNCE_MS) return
        lastPackage = packageName
        lastAt = now
        context.startActivity(
            Intent(context, BlockActivity::class.java)
                .putExtra(BlockActivity.EXTRA_PACKAGE, packageName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
    }

    fun goHome(context: Context) {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    private const val DEBOUNCE_MS = 800L
}
