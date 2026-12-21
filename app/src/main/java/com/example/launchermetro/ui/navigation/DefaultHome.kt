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
     * Null when the HOME-button service does not apply: not Android TV, the service is not in this build, or HOME
     * reaches us by itself (no other HOME activity outranks ours, and we do not hold the role while HOME resolves
     * elsewhere). Otherwise whether the user has turned it on: [HomeKeyServiceStatus.Disabled] is a pending step,
     * [HomeKeyServiceStatus.Enabled] counts as HOME reaching us. While it applies [competing] is null for every
     * package: this step replaces the "disable that launcher" instruction, which stays only as the fallback when the
     * service is not available.
     */
    val homeKey: HomeKeyServiceStatus? = null,
) {
    /** Step 1 is done (role held, or we resolve as HOME on <29). */
    val stepOneDone: Boolean = roleHeld || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
    /** Both steps done: role held and the HOME button really opens us. */
    val configured: Boolean = stepOneDone && competing == null && homeKey != HomeKeyServiceStatus.Disabled
}

/**
 * The service status when this is Android TV, the service is in this build and HOME does not reach us by itself:
 * another package's HOME activity has a higher priority than ours (any package, system ones included, as the HOME key
 * handling covers them), or we hold the HOME role (API 29+) and HOME still resolves to another package. A launcher
 * that is only the current default with equal priority is solved by step 1, so it does not count until the role is
 * held. Null otherwise. A disabled package has no HOME activity in the query, so it counts as absent.
 */
private fun homeKeyStepStatus(context: Context, roleHeld: Boolean, resolvedPkg: String?): HomeKeyServiceStatus? {
    if (!context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) return null
    val outranked = outrankingHomes(context, skipExcluded = false).isNotEmpty()
    val bypassed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roleHeld && resolvedPkg != null &&
        resolvedPkg != "android" && resolvedPkg != context.packageName
    if (!outranked && !bypassed) return null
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
    val resolvesElsewhere = !(resolvedPkg == null || resolvedPkg == context.packageName || resolvedPkg == "android")
    val roleHeld = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        roleManager != null && runCatching { roleManager.isRoleHeld(RoleManager.ROLE_HOME) }.getOrDefault(false)
    } else {
        // Below 29 there is no HOME role; step 1 is "HOME resolves to us".
        !resolvesElsewhere
    }
    val homeKey = homeKeyStepStatus(context, roleHeld, resolvedPkg)
    // While the service step applies nobody is named as competing: no one is told to disable a system component.
    val competing = if (!resolvesElsewhere || homeKey != null) {
        null
    } else {
        val label = runCatching { resolved.loadLabel(pm).toString() }.getOrDefault(resolvedPkg)
        CompetingHome(resolvedPkg!!, label)
    }
    return DefaultHomeStatus(roleHeld = roleHeld, competing = competing, homeKey = homeKey)
}
