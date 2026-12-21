package io.github.leonardroepcke.fallow.core

data class ScreenNode(
    val description: String? = null,
    val className: String? = null,
    val width: Float = 0f,
    val height: Float = 0f,
    val visible: Boolean = true,
    val selected: Boolean = false,
    val scrollable: Boolean = false,
    val longClickable: Boolean = false,
    val children: List<ScreenNode> = emptyList(),
)

data class SectionLookup(
    val section: Section,
    val viewIds: List<String> = emptyList(),
    val labels: List<String> = emptyList(),
    val needsTree: Boolean = false,
)

private val youTubePackages = setOf(
    "com.google.android.youtube",
    "app.revanced.android.youtube",
    "app.rvx.android.youtube",
    "app.morphe.android.youtube",
    "com.google.android.apps.youtube.kids",
)

private const val INSTAGRAM = "com.instagram.android"
private const val FACEBOOK = "com.facebook.katana"
private const val SNAPCHAT = "com.snapchat.android"

private val shortsIds = listOf("reel_recycler", "reel_player_page_container", "reel_watch_fragment_root")
private val reelsIds = listOf("clips_viewer_view_pager", "clips_viewer_container", "clips_video_container")
private val spotlightIds = listOf("spotlight_container")
private val facebookLabels = listOf("FbShortsComposerAttachmentComponentSpec_STICKER", "Reels tab details")

val sectionPackages: Set<String> = youTubePackages + setOf(INSTAGRAM, FACEBOOK, SNAPCHAT)

private fun qualified(packageNames: Set<String>, ids: List<String>): List<String> =
    ids.flatMap { id -> packageNames.map { "$it:id/$id" } }

fun sectionLookup(packageName: String): SectionLookup? = when (packageName) {
    in youTubePackages -> SectionLookup(
        Section.YOUTUBE_SHORTS,
        viewIds = qualified(setOf(packageName, "com.google.android.youtube"), shortsIds),
    )
    INSTAGRAM -> SectionLookup(Section.INSTAGRAM_REELS, viewIds = qualified(setOf(INSTAGRAM), reelsIds))
    SNAPCHAT -> SectionLookup(Section.SNAPCHAT_SPOTLIGHT, viewIds = qualified(setOf(SNAPCHAT), spotlightIds))
    FACEBOOK -> SectionLookup(Section.FACEBOOK_REELS, labels = facebookLabels, needsTree = true)
    else -> null
}

fun fillsScreen(node: ScreenNode): Boolean = node.visible && node.width >= 0.6f && node.height >= 0.45f

private fun covers(node: ScreenNode): Boolean = node.visible && node.width >= 0.9f && node.height >= 0.75f

private fun descendants(node: ScreenNode): Sequence<ScreenNode> =
    node.children.asSequence().flatMap { child -> sequenceOf(child) + descendants(child) }

private fun isReelPage(node: ScreenNode): Boolean =
    covers(node) && node.longClickable && descendants(node).any {
        covers(it) && it.className.orEmpty().endsWith("SurfaceView")
    }

private fun isReelPager(node: ScreenNode): Boolean =
    covers(node) && node.scrollable && descendants(node).any(::isReelPage)

private fun isReelsTab(node: ScreenNode): Boolean =
    node.visible && node.selected && node.description.orEmpty().startsWith("Reels,")

fun showsReelTree(root: ScreenNode): Boolean =
    (sequenceOf(root) + descendants(root)).any { isReelPager(it) || isReelsTab(it) }
