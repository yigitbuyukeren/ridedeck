package com.ridedeck.app.data

import com.ridedeck.app.util.MusicApp

/** The label "last used" is reserved for a real session, never an installed fallback. */
data class MusicSources(
    val installed: List<MusicApp> = emptyList(),
    val selected: MusicApp? = null,
    val lastUsed: Boolean = false,
)

/** Chooses a launchable music target without trusting a stale saved package name. */
object MusicResumePolicy {
    internal fun sources(installed: List<MusicApp>, pending: String?, last: String?): MusicSources {
        val candidates = installed.map { it.packageName }
        val choice = pending?.takeIf { it in candidates } ?: select(last, candidates, candidates::contains)
        return MusicSources(installed, installed.firstOrNull { it.packageName == choice }, choice != null && choice == last)
    }

    /** A global media key can target a different app. Never send one to an unrelated session. */
    internal fun canWake(target: String, systemTarget: String?, last: String?, targetApiAvailable: Boolean) =
        if (targetApiAvailable) target == systemTarget else target == last

    fun select(lastPackage: String?, candidates: List<String>, isInstalled: (String) -> Boolean): String? =
        lastPackage?.takeIf(isInstalled) ?: candidates.firstOrNull(isInstalled)
}

/** Checks the action bitmask advertised by a media session before promising a voice action. */
object MediaSessionActionPolicy {
    fun supports(availableActions: Long, requiredAction: Long): Boolean =
        requiredAction != 0L && (availableActions and requiredAction) == requiredAction
}
