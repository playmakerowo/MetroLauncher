package com.example.launchermetro.data

internal const val HOME_SECTION_ID = "home"
internal const val VIDEO_SECTION_ID = "video"
internal const val GAMES_SECTION_ID = "games"
internal const val SOCIAL_SECTION_ID = "social"

/** Same values as ApplicationInfo.CATEGORY_*. The constants themselves are API 26+, minSdk is 24. */
private const val CATEGORY_GAME = 0
private const val CATEGORY_VIDEO = 2
private const val CATEGORY_SOCIAL = 4

/**
 * The app's own sections have a blank name: the UI shows the string resource for the id
 * (home, video, games, social, other) until the user renames the section. See [isDefaultName].
 */
internal val DEFAULT_SECTIONS = listOf(
    SectionInfo(HOME_SECTION_ID, ""),
    SectionInfo(VIDEO_SECTION_ID, ""),
    SectionInfo(GAMES_SECTION_ID, ""),
    SectionInfo(SOCIAL_SECTION_ID, ""),
    SectionInfo(FALLBACK_SECTION_ID, ""),
)

/** Names saved by earlier versions. A saved name equal to the one of its id counts as not renamed. */
private val LEGACY_SECTION_NAMES = mapOf(
    HOME_SECTION_ID to "Inicio",
    VIDEO_SECTION_ID to "Video",
    GAMES_SECTION_ID to "Juegos",
    SOCIAL_SECTION_ID to "Redes sociales",
    FALLBACK_SECTION_ID to "Otras",
)

/** The name to save for [id]: blank when [name] is the old default of that id. */
internal fun migratedSectionName(id: String, name: String): String =
    if (LEGACY_SECTION_NAMES[id] == name) "" else name

/** Many apps declare no category, so well-known ones are listed by package name. */
private val VIDEO_PACKAGES = setOf(
    "ar.tvplayer.tv",
    "com.amazon.amazonvideo.livingroom",
    "com.amazon.avod.thirdpartyclient",
    "com.apple.atve.androidtv.appletv",
    "com.crunchyroll.crunchyroid",
    "com.disney.disneyplus",
    "com.google.android.apps.youtube.kids",
    "com.google.android.videos",
    "com.google.android.youtube",
    "com.google.android.youtube.tv",
    "com.google.android.youtube.tvkids",
    "com.hulu.livingroomplus",
    "com.hulu.plus",
    "com.mxtech.videoplayer.ad",
    "com.netflix.mediaclient",
    "com.netflix.ninja",
    "com.plexapp.android",
    "com.stremio.one",
    "com.tubitv",
    "com.vimeo.android.videoapp",
    "com.wbd.stream",
    "org.jellyfin.androidtv",
    "org.jellyfin.mobile",
    "org.videolan.vlc",
    "org.xbmc.kodi",
    "tv.pluto.android",
    "tv.twitch.android.app",
)

private val SOCIAL_PACKAGES = setOf(
    "com.discord",
    "com.facebook.katana",
    "com.facebook.lite",
    "com.facebook.orca",
    "com.instagram.android",
    "com.instagram.barcelona",
    "com.linkedin.android",
    "com.pinterest",
    "com.reddit.frontpage",
    "com.snapchat.android",
    "com.ss.android.ugc.trill",
    "com.tencent.mm",
    "com.tumblr",
    "com.twitter.android",
    "com.viber.voip",
    "com.whatsapp",
    "com.whatsapp.w4b",
    "com.zhiliaoapp.musically",
    "jp.naver.line.android",
    "org.joinmastodon.android",
    "org.telegram.messenger",
    "org.thoughtcrime.securesms",
    "xyz.blueskyweb.app",
)

/** Browsers declare the social category, but they are not social networks. */
private val BROWSER_PACKAGES = setOf(
    "com.UCMobile.intl",
    "com.android.browser",
    "com.android.chrome",
    "com.brave.browser",
    "com.chrome.beta",
    "com.duckduckgo.mobile.android",
    "com.kiwibrowser.browser",
    "com.mi.globalbrowser",
    "com.microsoft.emmx",
    "com.opera.browser",
    "com.opera.mini.native",
    "com.phlox.tvwebbrowser",
    "com.sec.android.app.sbrowser",
    "com.vivaldi.browser",
    "com.yandex.browser",
    "org.mozilla.firefox",
    "org.mozilla.focus",
    "org.torproject.torbrowser",
)

/** Section for an app seen for the first time. Known packages win over what the app declares. */
internal fun defaultSectionId(packageName: String, category: Int, flaggedAsGame: Boolean): String =
    when {
        packageName in VIDEO_PACKAGES -> VIDEO_SECTION_ID
        packageName in SOCIAL_PACKAGES -> SOCIAL_SECTION_ID
        packageName in BROWSER_PACKAGES -> FALLBACK_SECTION_ID
        category == CATEGORY_GAME || flaggedAsGame -> GAMES_SECTION_ID
        category == CATEGORY_VIDEO -> VIDEO_SECTION_ID
        category == CATEGORY_SOCIAL -> SOCIAL_SECTION_ID
        else -> FALLBACK_SECTION_ID
    }
