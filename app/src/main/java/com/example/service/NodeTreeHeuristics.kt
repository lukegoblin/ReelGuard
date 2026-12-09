package com.example.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.FilterSettingsState
import com.example.data.SocialPlatform
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BlockedCardMatch(
    val bounds: Rect,
    val visibleHeight: Int,
    val isShelf: Boolean,
    val reason: String,
    val scrollableAncestor: AccessibilityNodeInfo?,
)

/**
 * High-speed AccessibilityNodeInfo heuristics for Instagram & Facebook.
 *
 * Uses native Binder findAccessibilityNodeInfosByViewId() fast paths first (< 1 ms)
 * before falling back to bounded visible-node scanning, with strict guards against
 * false positives on Stories, photo posts with music, Comments, and Profiles.
 */
object NodeTreeHeuristics {

    private const val MAX_TRAVERSAL_NODES = 650

    private val igReelsTabExactIds = listOf(
        "com.instagram.android:id/clips_tab",
        "com.instagram.android:id/reels_tab",
    )

    private val igHomeTabExactIds = listOf(
        "com.instagram.android:id/feed_tab",
    )

    private val igExploreTabExactIds = listOf(
        "com.instagram.android:id/search_tab",
    )

    private val igFullscreenExactIds = listOf(
        "com.instagram.android:id/clips_viewer_view_pager",
        "com.instagram.android:id/clips_video_container",
        "com.instagram.android:id/reels_viewer_container",
        "com.instagram.android:id/clips_swipe_refresh_container",
        "com.instagram.android:id/clips_viewer_fragment",
    )

    private val igDmExactIds = listOf(
        "com.instagram.android:id/direct_inbox",
        "com.instagram.android:id/thread_fragment",
        "com.instagram.android:id/message_list",
        "com.instagram.android:id/row_thread_composer",
        "com.instagram.android:id/direct_thread",
        "com.instagram.android:id/inbox_recycler_view",
    )

    private val igModalOrStoryExactIds = listOf(
        "com.instagram.android:id/reel_viewer_root",
        "com.instagram.android:id/reel_viewer_image_view",
        "com.instagram.android:id/reel_viewer_texture_view",
        "com.instagram.android:id/story_viewer",
        "com.instagram.android:id/layout_comment_thread",
        "com.instagram.android:id/layout_comment_thread_edittext",
        "com.instagram.android:id/bottom_sheet_container",
        "com.instagram.android:id/direct_share_sheet",
        "com.instagram.android:id/camera_root",
        "com.instagram.android:id/gallery_grid",
    )

    private val fbFullscreenExactIds = listOf(
        "com.facebook.katana:id/fb_shorts_viewer",
        "com.facebook.katana:id/reels_viewer_container",
        "com.facebook.katana:id/fb_shorts",
        "com.facebook.lite:id/fb_shorts_viewer",
    )

    // Strict Reel/Clip IDs (excludes bare audio_icon so normal photo posts with music are safe)
    private val definiteReelIdTokens = listOf(
        "clips_media",
        "clips_video",
        "clips_author",
        "clips_cta",
        "clips_netego",
        "clips_attribution",
        "clips_icon",
        "clips_badge",
        "reel_feed",
        "reels_tray",
        "watch_more_reels",
        "suggested_reels",
        "fb_shorts_inline",
    )

    private val storyTrayIdTokens = listOf(
        "reel_avatar",
        "story_avatar",
        "tray_list",
        "stories_tray",
        "tray_container",
        "avatar_image_view",
    )

    private fun findFirstVisibleByIds(
        root: AccessibilityNodeInfo?,
        fullIds: List<String>,
    ): AccessibilityNodeInfo? {
        if (root == null) return null
        for (fullId in fullIds) {
            val matches = runCatching { root.findAccessibilityNodeInfosByViewId(fullId) }
                .getOrNull() ?: continue
            for (node in matches) {
                if (node != null && node.isVisibleToUser) {
                    return node
                }
            }
        }
        return null
    }

    fun traverseVisible(
        root: AccessibilityNodeInfo?,
        visitor: (AccessibilityNodeInfo) -> Boolean,
    ) {
        if (root == null) return
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.addLast(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < MAX_TRAVERSAL_NODES) {
            val node = stack.removeLast()
            visited++
            if (visitor(node)) return
            val count = node.childCount
            for (i in count - 1 downTo 0) {
                val child = node.getChild(i) ?: continue
                if (child.isVisibleToUser) {
                    stack.addLast(child)
                }
            }
        }
    }

    private fun AccessibilityNodeInfo.shortId(): String {
        val raw = viewIdResourceName ?: return ""
        val slash = raw.indexOf('/')
        return if (slash >= 0) raw.substring(slash + 1).lowercase(Locale.US) else raw.lowercase(Locale.US)
    }

    private fun AccessibilityNodeInfo.labelLower(): String {
        val desc = contentDescription?.toString().orEmpty()
        val txt = text?.toString().orEmpty()
        return "$desc $txt".trim().lowercase(Locale.US)
    }

    fun isOnInstagramDmScreen(root: AccessibilityNodeInfo?): Boolean {
        if (findFirstVisibleByIds(root, igDmExactIds) != null) return true
        var found = false
        traverseVisible(root) { node ->
            val id = node.shortId()
            if (id.contains("direct_inbox") || id.contains("thread_fragment") ||
                id.contains("row_thread_composer") || id.contains("direct_thread")
            ) {
                found = true
                return@traverseVisible true
            }
            val label = node.labelLower()
            if (label == "message…" || label == "message..." || label == "send message") {
                found = true
                return@traverseVisible true
            }
            false
        }
        return found
    }

    /**
     * Detects fullscreen Stories, Comments sheets, Share sheets, or Camera screens
     * so ReelGuard never interferes with Stories or active dialogs.
     */
    fun isBlockingModalOrStoryOpen(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
    ): Boolean {
        if (platform == SocialPlatform.INSTAGRAM) {
            if (findFirstVisibleByIds(root, igModalOrStoryExactIds) != null) return true
        }
        var open = false
        traverseVisible(root) { node ->
            val id = node.shortId()
            if (id.contains("reel_viewer_root") ||
                id.contains("story_viewer") ||
                id.contains("comment_composer") ||
                id.contains("layout_comment_thread") ||
                id.contains("direct_share_sheet") ||
                id.contains("camera_root")
            ) {
                open = true
                return@traverseVisible true
            }
            false
        }
        return open
    }

    fun isOnInstagramFollowingFeed(root: AccessibilityNodeInfo?, screenHeight: Int): Boolean {
        val topBandLimit = (screenHeight * 0.16f).toInt().coerceAtLeast(180)
        var found = false
        traverseVisible(root) { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.top <= topBandLimit && rect.height() in 10..220) {
                val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
                val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
                if (txt == "following" || desc == "following" || txt == "favorites") {
                    found = true
                    return@traverseVisible true
                }
            }
            false
        }
        return found
    }

    fun hasNavBarVisible(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
        screenHeight: Int,
    ): Boolean {
        if (platform == SocialPlatform.INSTAGRAM) {
            val home = findFirstVisibleByIds(root, igHomeTabExactIds)
            if (home != null) {
                val r = Rect()
                home.getBoundsInScreen(r)
                if (r.width() > 0 && r.height() > 0 && r.top >= (screenHeight * 0.78f).toInt()) {
                    return true
                }
            }
        }
        return findTabToClick(
            root = root,
            labels = listOf("home"),
            idHints = listOf("feed_tab"),
            screenHeight = screenHeight,
        ) != null
    }

    fun findReelsNavTabRect(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
        screenHeight: Int,
        screenWidth: Int,
    ): Rect? {
        val topBarMaxY = (screenHeight * 0.24f).toInt()
        val bottomBarMinY = (screenHeight * 0.78f).toInt()

        if (platform == SocialPlatform.INSTAGRAM) {
            val fastNode = findFirstVisibleByIds(root, igReelsTabExactIds)
            if (fastNode != null) {
                val rect = Rect()
                fastNode.getBoundsInScreen(rect)
                if (rect.width() in 36..(screenWidth / 2) &&
                    rect.height() in 36..260 &&
                    (rect.top >= bottomBarMinY || rect.bottom <= topBarMaxY)
                ) {
                    return rect
                }
            }
        }

        var bestRect: Rect? = null
        traverseVisible(root) { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val inNavBand = rect.top >= bottomBarMinY || rect.bottom <= topBarMaxY
            val validSize = rect.width() in 36..(screenWidth / 2) && rect.height() in 36..260
            if (!inNavBand || !validSize) return@traverseVisible false

            val id = node.shortId()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()

            val matches = when (platform) {
                SocialPlatform.INSTAGRAM -> {
                    id.contains("clips_tab") ||
                        id.contains("reels_tab") ||
                        desc == "reels" ||
                        txt == "reels" ||
                        desc.startsWith("reels, tab") ||
                        desc.startsWith("reels tab")
                }

                SocialPlatform.FACEBOOK -> {
                    id.contains("watch_tab") ||
                        id.contains("video_tab") ||
                        id.contains("reels_tab") ||
                        desc == "video" ||
                        desc == "reels" ||
                        desc.startsWith("video, tab") ||
                        desc.startsWith("reels, tab") ||
                        txt == "video" ||
                        txt == "reels"
                }
            }

            if (matches) {
                bestRect = rect
                return@traverseVisible true
            }
            false
        }
        return bestRect
    }

    fun isHomeTabSelected(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
        screenHeight: Int,
    ): Boolean {
        if (platform == SocialPlatform.INSTAGRAM) {
            val fastHome = findFirstVisibleByIds(root, igHomeTabExactIds)
            if (fastHome != null) {
                val desc = fastHome.contentDescription?.toString()?.lowercase(Locale.US).orEmpty()
                return fastHome.isSelected || desc.contains("selected")
            }
        }

        val topBarMaxY = (screenHeight * 0.24f).toInt()
        val bottomBarMinY = (screenHeight * 0.78f).toInt()
        var selected = false

        traverseVisible(root) { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.top < bottomBarMinY && rect.bottom > topBarMaxY) return@traverseVisible false
            val id = node.shortId()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()

            val isHomeNode = when (platform) {
                SocialPlatform.INSTAGRAM -> id.contains("feed_tab") || desc == "home" || txt == "home"
                SocialPlatform.FACEBOOK -> {
                    id.contains("feed_tab") || id.contains("feeds_tab") ||
                        desc == "home" || desc.startsWith("home, tab") ||
                        desc == "feeds" || desc.startsWith("feeds, tab") ||
                        txt == "home" || txt == "feeds"
                }
            }

            if (isHomeNode && (node.isSelected || desc.contains("selected"))) {
                selected = true
                return@traverseVisible true
            }
            false
        }
        return selected
    }

    fun detectSafetyNetTrigger(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
        settings: FilterSettingsState,
        screenHeight: Int,
    ): String? {
        when (platform) {
            SocialPlatform.INSTAGRAM -> {
                if (settings.igBlockFullscreenReels) {
                    val fs = findFirstVisibleByIds(root, igFullscreenExactIds)
                    if (fs != null) return "Fullscreen Instagram Reels (${fs.shortId()})"
                }
                if (settings.igSafetyNetBlockReelsTab) {
                    val reelsTab = findFirstVisibleByIds(root, igReelsTabExactIds)
                    if (reelsTab != null && reelsTab.isSelected) {
                        return "Instagram Reels tab selected"
                    }
                }
                if (settings.igBlockExploreTab) {
                    val exploreTab = findFirstVisibleByIds(root, igExploreTabExactIds)
                    if (exploreTab != null && exploreTab.isSelected) {
                        return "Instagram Explore tab selected"
                    }
                }
            }

            SocialPlatform.FACEBOOK -> {
                if (settings.fbBlockFullscreenReels) {
                    val fs = findFirstVisibleByIds(root, fbFullscreenExactIds)
                    if (fs != null) return "Fullscreen Facebook Reels (${fs.shortId()})"
                }
            }
        }

        val topBarMaxY = (screenHeight * 0.24f).toInt()
        val bottomBarMinY = (screenHeight * 0.78f).toInt()
        var reason: String? = null

        traverseVisible(root) { node ->
            val id = node.shortId()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()

            when (platform) {
                SocialPlatform.INSTAGRAM -> {
                    if (settings.igBlockFullscreenReels &&
                        (id.contains("clips_viewer") || id.contains("reels_viewer") ||
                            id.contains("clips_video_container"))
                    ) {
                        reason = "Fullscreen Instagram Reels ($id)"
                        return@traverseVisible true
                    }

                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    val inNavBand = rect.top >= bottomBarMinY || rect.bottom <= topBarMaxY
                    if (inNavBand) {
                        val isReelsTab = id.contains("clips_tab") || desc == "reels" || txt == "reels"
                        if (settings.igSafetyNetBlockReelsTab && isReelsTab && node.isSelected) {
                            reason = "Instagram Reels tab selected"
                            return@traverseVisible true
                        }
                        val isExploreTab = id.contains("search_tab") ||
                            desc == "search and explore" || desc == "explore"
                        if (settings.igBlockExploreTab && isExploreTab && node.isSelected) {
                            reason = "Instagram Explore tab selected"
                            return@traverseVisible true
                        }
                    }
                }

                SocialPlatform.FACEBOOK -> {
                    if (settings.fbBlockFullscreenReels &&
                        (id.contains("fb_shorts") || id.contains("reels_viewer"))
                    ) {
                        reason = "Fullscreen Facebook Reels ($id)"
                        return@traverseVisible true
                    }

                    val rect = Rect()
                    node.getBoundsInScreen(rect)
                    val inNavBand = rect.top >= bottomBarMinY || rect.bottom <= topBarMaxY
                    if (inNavBand) {
                        val isVideoTab = id.contains("watch_tab") || id.contains("video_tab") ||
                            id.contains("reels_tab") || desc == "video" || desc == "reels" ||
                            desc.startsWith("video, tab") || desc.startsWith("reels, tab")
                        if (settings.fbSafetyNetBlockReelsTab && isVideoTab && node.isSelected) {
                            reason = "Facebook Video/Reels tab selected"
                            return@traverseVisible true
                        }
                    }
                }
            }
            false
        }
        return reason
    }

    fun findInstagramTitleLogo(
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int,
    ): AccessibilityNodeInfo? {
        val fastLogo = findFirstVisibleByIds(
            root,
            listOf(
                "com.instagram.android:id/title_logo",
                "com.instagram.android:id/action_bar_title",
                "com.instagram.android:id/feed_title",
            ),
        )
        if (fastLogo != null) return findClickableAncestor(fastLogo) ?: fastLogo

        val maxY = (screenHeight * 0.16f).toInt().coerceAtLeast(180)
        val maxX = (screenWidth * 0.65f).toInt()
        var found: AccessibilityNodeInfo? = null

        traverseVisible(root) { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.top > maxY || rect.left > maxX) return@traverseVisible false

            val id = node.shortId()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()

            if (id.contains("title_logo") || id.contains("action_bar_title") ||
                desc == "instagram" || txt == "instagram" || desc.contains("instagram home")
            ) {
                found = findClickableAncestor(node) ?: node
                return@traverseVisible true
            }
            false
        }
        return found
    }

    /**
     * Strictly constrains the "Following" dropdown option to the top-left popup region
     * so we can never accidentally click a "Following" button on a feed card or profile.
     */
    fun findFollowingDropdownOption(
        root: AccessibilityNodeInfo?,
        screenWidth: Int,
        screenHeight: Int,
    ): AccessibilityNodeInfo? {
        val minY = (screenHeight * 0.04f).toInt()
        val maxY = (screenHeight * 0.44f).toInt()
        val maxX = (screenWidth * 0.65f).toInt()

        fun isInDropdownZone(node: AccessibilityNodeInfo): Boolean {
            val r = Rect()
            node.getBoundsInScreen(r)
            return r.top in minY..maxY && r.left <= maxX && r.height() in 24..220
        }

        val textMatches = runCatching { root?.findAccessibilityNodeInfosByText("Following") }
            .getOrNull().orEmpty()
        for (node in textMatches) {
            if (node != null && node.isVisibleToUser &&
                node.text?.toString()?.trim().equals("Following", ignoreCase = true) &&
                isInDropdownZone(node)
            ) {
                return findClickableAncestor(node) ?: node
            }
        }

        var found: AccessibilityNodeInfo? = null
        traverseVisible(root) { node ->
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            if ((txt == "following" || desc == "following") && isInDropdownZone(node)) {
                found = findClickableAncestor(node) ?: node
                return@traverseVisible true
            }
            false
        }
        return found
    }

    fun findTabToClick(
        root: AccessibilityNodeInfo?,
        labels: List<String>,
        idHints: List<String>,
        screenHeight: Int,
    ): AccessibilityNodeInfo? {
        if (idHints.contains("feed_tab")) {
            val fast = findFirstVisibleByIds(root, igHomeTabExactIds)
            if (fast != null) return findClickableAncestor(fast) ?: fast
        }

        val topBarMaxY = (screenHeight * 0.25f).toInt()
        val bottomBarMinY = (screenHeight * 0.78f).toInt()
        var found: AccessibilityNodeInfo? = null

        traverseVisible(root) { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.top < bottomBarMinY && rect.bottom > topBarMaxY) return@traverseVisible false

            val id = node.shortId()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()

            val matchId = idHints.any { id.contains(it) }
            val matchLabel = labels.any { target ->
                desc == target || txt == target || desc.startsWith("$target, tab")
            }

            if (matchId || matchLabel) {
                found = findClickableAncestor(node) ?: node
                return@traverseVisible true
            }
            false
        }
        return found
    }

    fun findBlockedInlineCard(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
        settings: FilterSettingsState,
        screenHeight: Int,
        screenWidth: Int,
    ): BlockedCardMatch? {
        val keywords = settings.parsedKeywords().map { it.lowercase(Locale.US) }
        val topFeedSafeY = (screenHeight * 0.12f).toInt()
        val bottomNavY = (screenHeight * 0.88f).toInt()
        val storiesMaxY = (screenHeight * 0.26f).toInt()

        var match: BlockedCardMatch? = null

        traverseVisible(root) { node ->
            val id = node.shortId()
            val label = node.labelLower()
            if (id.isEmpty() && label.isEmpty()) return@traverseVisible false

            if (storyTrayIdTokens.any { id.contains(it) }) return@traverseVisible false

            val nodeRect = Rect()
            node.getBoundsInScreen(nodeRect)
            if (nodeRect.bottom <= topFeedSafeY || nodeRect.top >= bottomNavY) {
                return@traverseVisible false
            }

            val isShelf = label.contains("reels and short videos") ||
                label.contains("suggested reels") ||
                label.contains("watch more reels") ||
                id.contains("reels_tray") ||
                id.contains("clips_netego") ||
                id.contains("suggested_reels")

            val isDefiniteReel = definiteReelIdTokens.any { id.contains(it) } ||
                label.contains("reel by") ||
                label.contains("reel from") ||
                label.contains("watch reel") ||
                label.contains("watch more reels") ||
                (label == "reels" && nodeRect.top > storiesMaxY)

            val matchedKeyword = keywords.firstOrNull { kw -> label.contains(kw) }

            if (!isShelf && !isDefiniteReel && matchedKeyword == null) {
                return@traverseVisible false
            }

            val container = climbToFeedCard(node, screenHeight, screenWidth) ?: return@traverseVisible false
            val bounds = Rect()
            container.getBoundsInScreen(bounds)

            if (bounds.height() < 200 || bounds.bottom <= storiesMaxY || bounds.top >= bottomNavY) {
                return@traverseVisible false
            }

            // Compute actual visible height within the active feed viewport
            val visibleTop = bounds.top.coerceAtLeast(topFeedSafeY)
            val visibleBottom = bounds.bottom.coerceAtMost(bottomNavY)
            val visibleHeight = (visibleBottom - visibleTop).coerceAtLeast(0)
            if (visibleHeight < 200) return@traverseVisible false

            val scrollable = findScrollableAncestor(container)

            when (platform) {
                SocialPlatform.INSTAGRAM -> {
                    if (settings.igHideAllHomeReels && (isDefiniteReel || isShelf || matchedKeyword != null)) {
                        val reason = when {
                            isShelf -> "Reels shelf"
                            matchedKeyword != null -> "Keyword: $matchedKeyword"
                            else -> "Homepage Reel"
                        }
                        match = BlockedCardMatch(bounds, visibleHeight, isShelf, reason, scrollable)
                        return@traverseVisible true
                    }

                    if (settings.igBlockNonFriendHomeReels &&
                        (isDefiniteReel || isShelf || matchedKeyword != null)
                    ) {
                        val signals = inspectCardSignals(container)
                        if (signals.hasFollowOrJoin || signals.hasSuggestedBanner || matchedKeyword != null) {
                            val reason = matchedKeyword?.let { "Keyword: $it" } ?: "Non-friend Reel"
                            match = BlockedCardMatch(bounds, visibleHeight, isShelf, reason, scrollable)
                            return@traverseVisible true
                        }
                    }
                }

                SocialPlatform.FACEBOOK -> {
                    if (settings.fbRemoveHomeReelsShelves && isShelf) {
                        match = BlockedCardMatch(bounds, visibleHeight, true, "Facebook Reels shelf", scrollable)
                        return@traverseVisible true
                    }
                    if (settings.fbFilterNonFriendSuggestedReels) {
                        val signals = inspectCardSignals(container)
                        if (signals.hasFollowOrJoin || signals.hasSuggestedBanner || matchedKeyword != null) {
                            if (settings.fbAllowJoinedCommunityVideos &&
                                signals.looksLikeJoinedGroup &&
                                !signals.hasFollowOrJoin &&
                                matchedKeyword == null
                            ) {
                                return@traverseVisible false
                            }
                            val reason = matchedKeyword?.let { "Keyword: $it" } ?: "Suggested card"
                            match = BlockedCardMatch(bounds, visibleHeight, isShelf, reason, scrollable)
                            return@traverseVisible true
                        }
                    }
                }
            }
            false
        }
        return match
    }

    private data class CardSignals(
        val hasFollowOrJoin: Boolean,
        val hasSuggestedBanner: Boolean,
        val looksLikeJoinedGroup: Boolean,
    )

    private fun inspectCardSignals(card: AccessibilityNodeInfo): CardSignals {
        var hasFollowOrJoin = false
        var hasSuggested = false
        var mentionsGroup = false

        traverseVisible(card) { child ->
            val txt = child.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val desc = child.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            if (txt == "follow" || txt == "join" || desc == "follow" || desc == "join") {
                hasFollowOrJoin = true
            }
            if (txt.contains("suggested for you") || txt.contains("suggested reels") ||
                txt == "sponsored" || desc.contains("suggested for you")
            ) {
                hasSuggested = true
            }
            if (txt.contains("group") || desc.contains("group")) {
                mentionsGroup = true
            }
            false
        }
        return CardSignals(
            hasFollowOrJoin = hasFollowOrJoin,
            hasSuggestedBanner = hasSuggested,
            looksLikeJoinedGroup = mentionsGroup && !hasFollowOrJoin,
        )
    }

    private fun climbToFeedCard(
        start: AccessibilityNodeInfo,
        screenHeight: Int,
        screenWidth: Int,
    ): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = start
        var best: AccessibilityNodeInfo? = null
        var steps = 0
        val minWidth = (screenWidth * 0.72f).toInt()
        val maxHeight = (screenHeight * 0.97f).toInt()

        while (current != null && steps < 10) {
            val cls = current.className?.toString().orEmpty()
            if (current.isScrollable &&
                (cls.contains("RecyclerView") || cls.contains("ListView") || cls.contains("ScrollView"))
            ) {
                break
            }
            val r = Rect()
            current.getBoundsInScreen(r)
            if (r.width() >= minWidth && r.height() in 200..maxHeight) {
                best = current
            }
            current = current.parent
            steps++
        }
        return best
    }

    private fun findScrollableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node.parent
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isScrollable) return current
            current = current.parent
            depth++
        }
        return null
    }

    private fun findClickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 5) {
            if (current.isClickable) return current
            current = current.parent
            depth++
        }
        return null
    }

    fun captureInspectorSnapshot(
        root: AccessibilityNodeInfo?,
        packageName: String,
    ): String {
        val time = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val sb = StringBuilder()
        sb.appendLine("LIVE SNAPSHOT @ $time | PKG: $packageName")
        sb.appendLine("----------------------------------------")
        var lineCount = 0
        traverseVisible(root) { node ->
            if (lineCount >= 32) return@traverseVisible true
            val id = node.shortId()
            val txt = node.text?.toString()?.replace('\n', ' ')?.trim().orEmpty().take(36)
            val desc = node.contentDescription?.toString()?.replace('\n', ' ')?.trim().orEmpty().take(36)
            if (id.isEmpty() && txt.isEmpty() && desc.isEmpty()) return@traverseVisible false

            val rect = Rect()
            node.getBoundsInScreen(rect)
            val sel = if (node.isSelected) "Y" else "N"
            sb.appendLine(
                "id=${id.ifEmpty { "-" }} sel=$sel [${rect.left},${rect.top},${rect.right},${rect.bottom}] desc=\"$desc\" txt=\"$txt\"",
            )
            lineCount++
            false
        }
        if (lineCount == 0) {
            sb.appendLine("(No labeled visible nodes captured)")
        }
        return sb.toString().trimEnd()
    }
}
