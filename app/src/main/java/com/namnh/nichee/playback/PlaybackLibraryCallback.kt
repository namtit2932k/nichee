package com.namnh.nichee.playback

import android.os.Bundle
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.ListenableFuture
import com.namnh.nichee.domain.AndroidAutoLibraryTree
import com.namnh.nichee.domain.AutoLibrarySnapshot
import com.namnh.nichee.domain.AutoResolvedQueue
import com.namnh.nichee.domain.AutoTreeLabels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withContext

/**
 * [MediaLibrarySession.Callback] handling caller access gating ([MediaCallerAccessPolicy]),
 * Android Auto / MediaBrowser library browsing & offline search, widget resume commands,
 * and safe queue resolution for external controllers.
 */
@OptIn(UnstableApi::class)
internal class PlaybackLibraryCallback(
    private val scope: CoroutineScope,
    private val labelsProvider: () -> AutoTreeLabels,
    private val loadAutoLibrarySnapshot: suspend () -> AutoLibrarySnapshot,
    private val onWidgetResumeLast: suspend () -> Unit,
    private val onPlaybackResumptionRequest: suspend () -> MediaSession.MediaItemsWithStartPosition,
    private val myUidProvider: () -> Int = { Process.myUid() },
) : MediaLibrarySession.Callback {

    @OptIn(UnstableApi::class)
    private fun classifyCaller(session: MediaSession, controller: MediaSession.ControllerInfo): MediaCallerTrust =
        MediaCallerAccessPolicy.classifyCaller(
            callerUid = controller.uid,
            myUid = myUidProvider(),
            isMediaNotificationController = session.isMediaNotificationController(controller),
            isAutomotiveController = session.isAutomotiveController(controller),
            isAutoCompanionController = session.isAutoCompanionController(controller),
            isPlatformTrusted = controller.isTrusted,
        )

    @OptIn(UnstableApi::class)
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val trust = classifyCaller(session, controller)
        val sessionCommands = when (trust) {
            MediaCallerTrust.SELF ->
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(PlaybackService.COMMAND_WIDGET_RESUME_LAST, Bundle.EMPTY))
                    .build()

            MediaCallerTrust.TRUSTED_SYSTEM_OR_AUTO ->
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS

            // Untrusted external callers keep basic transport controls without library browse access (S-02).
            MediaCallerTrust.UNTRUSTED ->
                MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
        }
        return MediaSession.ConnectionResult.accept(
            sessionCommands,
            MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
        )
    }

    @OptIn(UnstableApi::class)
    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        if (customCommand.customAction == PlaybackService.COMMAND_WIDGET_RESUME_LAST) {
            val trust = classifyCaller(session, controller)
            if (!MediaCallerAccessPolicy.canUseInternalWidgetCommands(trust)) {
                return scope.future { SessionResult(SessionError.ERROR_PERMISSION_DENIED) }
            }
            return scope.future {
                onWidgetResumeLast()
                SessionResult(SessionResult.RESULT_SUCCESS)
            }
        }
        return super.onCustomCommand(session, controller, customCommand, args)
    }

    @OptIn(UnstableApi::class)
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        isForPlayback: Boolean,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
        onPlaybackResumptionRequest()
    }

    @OptIn(UnstableApi::class)
    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
        if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
            return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
        }
        val labels = labelsProvider()
        val rootNode = if (params?.isRecent == true) {
            AndroidAutoLibraryTree.getChildren(
                parentId = AndroidAutoLibraryTree.ROOT_ID,
                snapshot = AutoLibrarySnapshot(emptyList(), ""),
                labels = labels,
            ).first { it.mediaId == AndroidAutoLibraryTree.RECENT_ID }
        } else {
            AndroidAutoLibraryTree.rootNode(labels)
        }
        val resultParams = LibraryParams.Builder()
            .setExtras(AndroidAutoMediaItemMapper.rootExtras())
            .build()
        LibraryResult.ofItem(AndroidAutoMediaItemMapper.toLibraryMediaItem(rootNode), resultParams)
    }

    @OptIn(UnstableApi::class)
    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
        if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
            return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
        }
        if (parentId == AndroidAutoLibraryTree.ROOT_ID) {
            val rootChildren = AndroidAutoLibraryTree.getChildren(
                parentId = parentId,
                snapshot = AutoLibrarySnapshot(emptyList(), ""),
                labels = labelsProvider(),
                page = page,
                pageSize = pageSize,
            )
            val items = ImmutableList.copyOf(rootChildren.map(AndroidAutoMediaItemMapper::toLibraryMediaItem))
            return@future LibraryResult.ofItemList(items, params)
        }
        val snapshot = loadAutoLibrarySnapshot()
        val nodes = withContext(Dispatchers.Default) {
            AndroidAutoLibraryTree.getChildren(
                parentId = parentId,
                snapshot = snapshot,
                labels = labelsProvider(),
                page = page,
                pageSize = pageSize,
            )
        }
        val items = ImmutableList.copyOf(nodes.map(AndroidAutoMediaItemMapper::toLibraryMediaItem))
        LibraryResult.ofItemList(items, params)
    }

    @OptIn(UnstableApi::class)
    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = scope.future {
        if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
            return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
        }
        val snapshot = loadAutoLibrarySnapshot()
        val node = withContext(Dispatchers.Default) {
            AndroidAutoLibraryTree.getItem(mediaId, snapshot, labelsProvider())
        }
        if (node == null) {
            LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        } else {
            LibraryResult.ofItem(AndroidAutoMediaItemMapper.toLibraryMediaItem(node), null)
        }
    }

    @OptIn(UnstableApi::class)
    private var cachedSearchQuery: String = ""
    private var cachedSearchNodes: List<com.namnh.nichee.domain.AutoBrowseNode> = emptyList()
    private var cachedSearchAtMs: Long = 0L

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<Void>> = scope.future {
        if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
            return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
        }
        val snapshot = loadAutoLibrarySnapshot()
        val matches = withContext(Dispatchers.Default) {
            AndroidAutoLibraryTree.search(query, snapshot, labelsProvider())
        }
        cachedSearchQuery = query
        cachedSearchNodes = matches
        cachedSearchAtMs = System.currentTimeMillis()
        session.notifySearchResultChanged(browser, query, matches.size, params)
        LibraryResult.ofVoid()
    }

    @OptIn(UnstableApi::class)
    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = scope.future {
        if (!MediaCallerAccessPolicy.canBrowseLibrary(classifyCaller(session, browser))) {
            return@future LibraryResult.ofError(SessionError.ERROR_PERMISSION_DENIED)
        }
        val now = System.currentTimeMillis()
        val nodes = if (query == cachedSearchQuery && now - cachedSearchAtMs <= SEARCH_CACHE_TTL_MS) {
            val from = (page.coerceAtLeast(0) * pageSize.coerceAtLeast(1)).coerceAtMost(cachedSearchNodes.size)
            val to = (from + pageSize.coerceAtLeast(1)).coerceAtMost(cachedSearchNodes.size)
            cachedSearchNodes.subList(from, to)
        } else {
            val snapshot = loadAutoLibrarySnapshot()
            withContext(Dispatchers.Default) {
                AndroidAutoLibraryTree.search(query, snapshot, labelsProvider(), page, pageSize)
            }
        }
        val items = ImmutableList.copyOf(nodes.map(AndroidAutoMediaItemMapper::toLibraryMediaItem))
        LibraryResult.ofItemList(items, params)
    }

    @OptIn(UnstableApi::class)
    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val trust = classifyCaller(mediaSession, controller)
        // Only the app's own PlaybackController may supply direct playable URIs; external
        // callers must resolve strictly through our local library tree (prevents arbitrary URI injection).
        if (MediaCallerAccessPolicy.canPassDirectMediaUris(trust) &&
            mediaItems.all { it.localConfiguration != null }
        ) {
            return super.onSetMediaItems(mediaSession, controller, mediaItems, startIndex, startPositionMs)
        }
        if (!MediaCallerAccessPolicy.canBrowseLibrary(trust)) {
            return scope.future {
                MediaSession.MediaItemsWithStartPosition(emptyList(), 0, 0L)
            }
        }
        return scope.future {
            resolveExternalMediaItems(mediaItems, startIndex, startPositionMs)
        }
    }

    @OptIn(UnstableApi::class)
    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
    ): ListenableFuture<MutableList<MediaItem>> {
        val trust = classifyCaller(mediaSession, controller)
        if (MediaCallerAccessPolicy.canPassDirectMediaUris(trust) &&
            mediaItems.all { it.localConfiguration != null }
        ) {
            return super.onAddMediaItems(mediaSession, controller, mediaItems)
        }
        if (!MediaCallerAccessPolicy.canBrowseLibrary(trust)) {
            return scope.future { mutableListOf() }
        }
        return scope.future {
            val resolved = resolveExternalMediaItems(mediaItems, 0, 0L)
            resolved.mediaItems.toMutableList()
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun resolveExternalMediaItems(
        requested: List<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): MediaSession.MediaItemsWithStartPosition {
        val snapshot = loadAutoLibrarySnapshot()
        val labels = labelsProvider()

        // Single playable item selected in Android Auto -> expand its surrounding album/playlist/folder queue.
        if (requested.size == 1 && requested[0].localConfiguration == null) {
            val single = requested[0]
            val queue = withContext(Dispatchers.Default) {
                val query = single.requestMetadata.searchQuery
                if (!query.isNullOrBlank()) {
                    val matches = AndroidAutoLibraryTree.search(query, snapshot, labels)
                    val matchedTracks = matches.mapNotNull { it.track }
                    if (matchedTracks.isNotEmpty()) {
                        AutoResolvedQueue(matchedTracks, 0)
                    } else {
                        null
                    }
                } else {
                    AndroidAutoLibraryTree.resolveQueue(single.mediaId, snapshot, labels)
                }
            }
            if (queue != null && queue.tracks.isNotEmpty()) {
                return MediaSession.MediaItemsWithStartPosition(
                    queue.tracks.map(PlaybackMediaItemMapper::toMediaItem),
                    queue.startIndex.coerceIn(0, queue.tracks.lastIndex),
                    startPositionMs.coerceAtLeast(0L),
                )
            }
        }

        // Always resolve external items strictly through our local library tree — never trust
        // caller-supplied localConfiguration URIs (prevents arbitrary URI injection).
        val resolvedItems = withContext(Dispatchers.Default) {
            resolveExternalItemsById(requested, snapshot, labels)
        }
        val safeStart = if (resolvedItems.isEmpty()) 0 else startIndex.coerceIn(0, resolvedItems.lastIndex)
        return MediaSession.MediaItemsWithStartPosition(
            resolvedItems,
            safeStart,
            startPositionMs.coerceAtLeast(0L),
        )
    }

    companion object {
        private const val SEARCH_CACHE_TTL_MS = 10_000L

        internal fun resolveExternalItemsById(
            requested: List<MediaItem>,
            snapshot: AutoLibrarySnapshot,
            labels: AutoTreeLabels,
            mediaItemMapper: (com.namnh.nichee.core.model.Track) -> MediaItem = PlaybackMediaItemMapper::toMediaItem,
        ): List<MediaItem> = requested.mapNotNull { item ->
            val queue = AndroidAutoLibraryTree.resolveQueue(item.mediaId, snapshot, labels)
            queue?.tracks?.getOrNull(queue.startIndex)?.let(mediaItemMapper)
        }
    }
}
