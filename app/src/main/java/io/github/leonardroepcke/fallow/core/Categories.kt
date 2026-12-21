package io.github.leonardroepcke.fallow.core

private val knownPackages: Map<AppCategory, Set<String>> = mapOf(
    AppCategory.SOCIAL to setOf(
        "com.whatsapp",
        "org.telegram.messenger",
        "org.thoughtcrime.securesms",
        "com.instagram.android",
        "com.instagram.barcelona",
        "com.facebook.katana",
        "com.facebook.orca",
        "com.twitter.android",
        "com.reddit.frontpage",
        "com.snapchat.android",
        "com.discord",
        "com.linkedin.android",
        "com.pinterest",
        "com.bereal.ft",
        "org.joinmastodon.android",
        "xyz.blueskyweb.app",
    ),
    AppCategory.VIDEO to setOf(
        "com.google.android.youtube",
        "app.morphe.android.youtube",
        "app.revanced.android.youtube",
        "org.schabi.newpipe",
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.netflix.mediaclient",
        "com.amazon.avod.thirdpartyclient",
        "com.disney.disneyplus",
        "tv.twitch.android.app",
        "org.videolan.vlc",
        "de.zdf.android.app",
        "de.swr.avp.ard",
    ),
    AppCategory.MUSIC to setOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "app.morphe.android.apps.youtube.music",
        "app.revanced.android.apps.youtube.music",
        "com.soundcloud.android",
        "de.danoeh.antennapod",
        "com.audible.application",
    ),
    AppCategory.NEWS to setOf(
        "de.tagesschau",
        "de.spiegel.android.app.spon",
        "com.google.android.apps.magazines",
        "com.google.android.googlequicksearchbox",
    ),
    AppCategory.PRODUCTIVITY to setOf(
        "com.google.android.gm",
        "com.google.android.calendar",
        "com.google.android.apps.docs",
        "com.google.android.keep",
        "com.microsoft.teams",
        "com.microsoft.office.outlook",
        "com.Slack",
        "com.ichi2.anki",
        "md.obsidian",
        "notion.id",
        "com.termux",
        "com.anthropic.claude",
        "com.openai.chatgpt",
    ),
)

private val categoryByPackage: Map<String, AppCategory> =
    knownPackages.flatMap { (category, packages) -> packages.map { it to category } }.toMap()

fun categoryOf(packageName: String, declared: AppCategory): AppCategory = categoryByPackage[packageName] ?: declared
