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
    val reason: String,
)

/**
 * Bounded, null-safe AccessibilityNodeInfo inspection heuristics for Instagram & Facebook.
 */
object NodeTreeHeuristics {

    private const val MAX_TRAVERSAL_NODES = 340

    private val igFullscreenViewIds = listOf(
        "clips_viewer_view_pager",
        "reels_viewer_container",
        "clips_video_container",
        "clips_viewer_fragment",
    )

    private val fbFullscreenViewIds = listOf(
        "fb_shorts",
        "reels_viewer",
        "reels_viewer_container",
        "fb_shorts_viewer",
    )

    private val igDmViewIds = listOf(
        "direct_inbox",
        "thread_fragment",
        "message_list",
        "row_thread_composer",
        "direct_thread",
        "inbox_recycler_view",
    )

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
        var found = false
        traverseVisible(root) { node ->
            val id = node.shortId()
            if (igDmViewIds.any { id.contains(it) }) {
                found = true
                return@traverseVisible true
            }
            val label = node.labelLower()
            if (label == "message…" || label == "message..." || label == "send message" ||
                label == "chats" || label == "direct"
            ) {
                found = true
                return@traverseVisible true
            }
            false
        }
        return found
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

    fun findReelsNavTabRect(
        root: AccessibilityNodeInfo?,
        platform: SocialPlatform,
        screenHeight: Int,
        screenWidth: Int,
    ): Rect? {
        val topBarMaxY = (screenHeight * 0.24f).toInt()
        val bottomBarMinY = (screenHeight * 0.80f).toInt()
        var bestRect: Rect? = null

        traverseVisible(root) { node ->
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val inNavBand = rect.top >= bottomBarMinY || rect.bottom <= topBarMaxY
            val validSize = rect.width() in 48..(screenWidth / 2) && rect.height() in 40..240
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
                        desc.startsWith("reels, tab")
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
        val topBarMaxY = (screenHeight * 0.24f).toInt()
        val bottomBarMinY = (screenHeight * 0.80f).toInt()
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
                SocialPlatform.FACEBOOK -> id.contains("feed_tab") || desc == "home" || desc.startsWith("home, tab") || txt == "home"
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
        val topBarMaxY = (screenHeight * 0.24f).toInt()
        val bottomBarMinY = (screenHeight * 0.80f).toInt()
        var reason: String? = null

        traverseVisible(root) { node ->
            val id = node.shortId()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()

            when (platform) {
                SocialPlatform.INSTAGRAM -> {
                    if (settings.igBlockFullscreenReels &&
                        igFullscreenViewIds.any { id.contains(it) }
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
                        val isExploreTab = id.contains("search_tab") || desc == "search and explore" || desc == "explore"
                        if (settings.igBlockExploreTab && isExploreTab && node.isSelected) {
                            reason = "Instagram Explore tab selected"
                            return@traverseVisible true
                        }
                    }
                }

                SocialPlatform.FACEBOOK -> {
                    if (settings.fbBlockFullscreenReels &&
                        fbFullscreenViewIds.any { id.contains(it) }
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

    fun findFollowingDropdownOption(root: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        var found: AccessibilityNodeInfo? = null
        traverseVisible(root) { node ->
            val txt = node.text?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            val desc = node.contentDescription?.toString()?.trim()?.lowercase(Locale.US).orEmpty()
            if (txt == "following" || desc == "following") {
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
        val minCardTop = (screenHeight * 0.08f).toInt()
        val maxCardBottom = (screenHeight * 0.90f).toInt()
        var match: BlockedCardMatch? = null

        traverseVisible(root) { node ->
            val id = node.shortId()
            val label = node.labelLower()
            if (id.isEmpty() && label.isEmpty()) return@traverseVisible false

            val isShelf = label.contains("reels and short videos") ||
                label.contains("suggested reels") ||
                id.contains("reels_tray") ||
                id.contains("clips_netego")

            val isInlineReel = id.contains("clips_media") ||
                id.contains("reel_feed") ||
                id.contains("fb_shorts_inline") ||
                label.contains("reel by") ||
                label.contains("watch reel")

            val matchedKeyword = keywords.firstOrNull { kw -> label.contains(kw) }

            if (!isShelf && !isInlineReel && matchedKeyword == null) {
                return@traverseVisible false
            }

            val container = climbToFeedCard(node, screenHeight, screenWidth) ?: return@traverseVisible false
            val bounds = Rect()
            container.getBoundsInScreen(bounds)
            if (bounds.height() < 140 || bounds.bottom <= minCardTop || bounds.top >= maxCardBottom) {
                return@traverseVisible false
            }

            val cardSignals = inspectCardSignals(container)

            when (platform) {
                SocialPlatform.INSTAGRAM -> {
                    if (settings.igHideAllHomeReels && (isInlineReel || isShelf)) {
                        match = BlockedCardMatch(bounds, "Strict: Homepage Reel")
                        return@traverseVisible true
                    }
                    if (settings.igBlockNonFriendHomeReels &&
                        (isInlineReel || isShelf || matchedKeyword != null) &&
                        (cardSignals.hasFollowOrJoin || cardSignals.hasSuggestedBanner || matchedKeyword != null)
                    ) {
                        val reason = matchedKeyword?.let { "Keyword: $it" } ?: "Non-friend IG Reel"
                        match = BlockedCardMatch(bounds, reason)
                        return@traverseVisible true
                    }
                }

                SocialPlatform.FACEBOOK -> {
                    if (settings.fbRemoveHomeReelsShelves && isShelf) {
                        match = BlockedCardMatch(bounds, "Facebook Reels shelf")
                        return@traverseVisible true
                    }
                    if (settings.fbFilterNonFriendSuggestedReels &&
                        (cardSignals.hasFollowOrJoin || cardSignals.hasSuggestedBanner || matchedKeyword != null)
                    ) {
                        if (settings.fbAllowJoinedCommunityVideos &&
                            cardSignals.looksLikeJoinedGroup &&
                            !cardSignals.hasFollowOrJoin &&
                            matchedKeyword == null
                        ) {
                            return@traverseVisible false
                        }
                        val reason = matchedKeyword?.let { "Keyword: $it" } ?: "Suggested FB card"
                        match = BlockedCardMatch(bounds, reason)
                        return@traverseVisible true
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
        while (current != null && steps < 8) {
            val r = Rect()
            current.getBoundsInScreen(r)
            if (r.width() >= (screenWidth * 0.72f) &&
                r.height() in 160..(screenHeight * 0.85f).toInt()
            ) {
                best = current
            }
            current = current.parent
            steps++
        }
        return best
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
            if (lineCount >= 28) return@traverseVisible true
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
