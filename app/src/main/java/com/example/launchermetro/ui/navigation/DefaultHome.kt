package com.example.launchermetro.ui.navigation

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** A launcher that currently owns the real HOME intent instead of us. */
data class CompetingHome(val packageName: String, val label: String)

/** Default-home status. [roleHeld] is the RoleManager HOME role (API 29+; on older devices "step 1" is the resolve). */
data class DefaultHomeStatus(
    val roleHeld: Boolean,
    val competing: CompetingHome?,
    /**
     * Null when the HOME-button service does not apply (Google's launcher is absent, disabled or not ahead of us, or
     * the service is not in this build). Otherwise whether the user has turned it on: [HomeKeyServiceStatus.Disabled]
     * is a pending step, [HomeKeyServiceStatus.Enabled] counts as HOME reaching us. In that case [competing] never
     * holds Google's launcher: this step replaces its instruction.
     */
    val homeKey: HomeKeyServiceStatus? = null,
) {
    /** Step 1 is done (role held, or we resolve as HOME on <29). */
    val stepOneDone: Boolean = roleHeld || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
    /** Both steps done: role held and the HOME button really opens us. */
    val configured: Boolean = stepOneDone && competing == null && homeKey != HomeKeyServiceStatus.Disabled
}

private const val GOOGLE_LAUNCHER_PACKAGE_FOR_STATUS = "com.google.android.apps.tv.launcherx"

/**
 * The service status when Google's launcher has a HOME activity with a higher priority than ours (so HOME cannot
 * reach us otherwise) and the service is in this build; null otherwise. A disabled package has no HOME activity in
 * the query, so it counts as absent.
 */
private fun homeKeyStepStatus(context: Context): HomeKeyServiceStatus? {
    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val handlers = runCatching { context.packageManager.queryIntentActivities(homeIntent, 0) }.getOrNull()
        ?: return null
    val google = handlers.filter { it.activityInfo?.packageName == GOOGLE_LAUNCHER_PACKAGE_FOR_STATUS }
    if (google.isEmpty()) return null
    val ours = handlers.filter { it.activityInfo?.packageName == context.packageName }
        .maxOfOrNull { it.priority } ?: Int.MIN_VALUE
    if (google.maxOf { it.priority } <= ours) return null
    val status = readHomeKeyServiceStatus(context)
    return if (status == HomeKeyServiceStatus.NotInBuild) null else status
}

/**
 * Computes the default-home status. Call off the main composition hot path (start, resume, role result). Ignores the
 * system resolver/chooser (`android`) when looking for who really handles HOME.
 */
fun readDefaultHomeStatus(context: Context): DefaultHomeStatus {
    val pm = context.packageManager
    val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val resolved = runCatching {
        pm.resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrNull()?.activityInfo
    val resolvedPkg = resolved?.packageName
    val homeKey = homeKeyStepStatus(context)
    val competing = if (resolvedPkg == null || resolvedPkg == context.packageName || resolvedPkg == "android" ||
        (homeKey != null && resolvedPkg == GOOGLE_LAUNCHER_PACKAGE_FOR_STATUS)
    ) {
        null
    } else {
        val label = runCatching { resolved.loadLabel(pm).toString() }.getOrDefault(resolvedPkg)
        CompetingHome(resolvedPkg, label)
    }
    val roleHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        roleManager != null && runCatching { roleManager.isRoleHeld(RoleManager.ROLE_HOME) }.getOrDefault(false)
    } else {
        // Below 29 there is no HOME role; step 1 is "HOME resolves to us".
        competing == null
    }
    return DefaultHomeStatus(roleHeld = roleHeld, competing = competing, homeKey = homeKey)
}
