package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Album
import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.db.FavoriteTrackEntity
import com.namnh.nichee.data.db.PlayHistoryEntity
import com.namnh.nichee.data.scanner.PathNormalizer

enum class AutoNodeKind {
    ROOT_RECENT,
    ROOT_FAVORITES,
    ROOT_FOLDERS,
    ROOT_ALBUMS,
    ROOT_PLAYLISTS,
    FOLDER,
    ALBUM,
    PLAYLIST,
    TRACK,
}

data class AutoBrowseNode(
    val mediaId: String,
    val title: String,
    val subtitle: String = "",
    val kind: AutoNodeKind,
    val isBrowsable: Boolean,
    val isPlayable: Boolean,
    val track: Track? = null,
)

data class AutoLibrarySnapshot(
    val tracks: List<Track>,
    val rootFolder: String,
    val folderAliases: Map<String, String> = emptyMap(),
    val overriddenTrackIds: Set<Long> = emptySet(),
    val playlists: List<PlaylistSummary> = emptyList(),
    val playHistory: List<PlayHistoryEntity> = emptyList(),
    val favorites: List<FavoriteTrackEntity> = emptyList(),
)

data class AutoTreeLabels(
    val rootTitle: String = "nichee",
    val recent: String = "Recent",
    val favorites: String = "Favorites",
    val folders: String = "Folders",
    val albums: String = "Albums",
    val playlists: String = "Playlists",
    val looseTracks: String = FolderAlbumGrouper.DEFAULT_LOOSE_TRACKS_LABEL,
    val unknownArtist: String = "Unknown artist",
)

data class AutoResolvedQueue(val tracks: List<Track>, val startIndex: Int)

/**
 * Pure-Kotlin browse tree, pagination, search, and playback queue resolver for Android Auto
 * and external MediaBrowser clients. Keeps all hierarchy logic 100% JVM unit-testable.
 */
object AndroidAutoLibraryTree {

    const val ROOT_ID: String = "auto:root"
    const val RECENT_ID: String = "auto:recent"
    const val FAVORITES_ID: String = "auto:favorites"
    const val FOLDERS_ID: String = "auto:folders"
    const val ALBUMS_ID: String = "auto:albums"
    const val PLAYLISTS_ID: String = "auto:playlists"

    private const val PREFIX_FOLDER = "auto:folder:"
    private const val PREFIX_ALBUM = "auto:album:"
    private const val PREFIX_PLAYLIST = "auto:playlist:"
    private const val PREFIX_PLAY_RECENT = "auto:play:recent:"
    private const val PREFIX_PLAY_FAVORITE = "auto:play:favorite:"
    private const val PREFIX_PLAY_ALBUM = "auto:play:album:"
    private const val PREFIX_PLAY_PLAYLIST = "auto:play:playlist:"
    private const val PREFIX_PLAY_FOLDER = "auto:play:folder:"
    private const val PREFIX_PLAY_TRACK = "auto:play:track:"

    fun rootNode(labels: AutoTreeLabels = AutoTreeLabels()): AutoBrowseNode = AutoBrowseNode(
        mediaId = ROOT_ID,
        title = labels.rootTitle,
        kind = AutoNodeKind.ROOT_FOLDERS,
        isBrowsable = true,
        isPlayable = false,
    )

    fun getChildren(
        parentId: String,
        snapshot: AutoLibrarySnapshot,
        labels: AutoTreeLabels = AutoTreeLabels(),
        page: Int = 0,
        pageSize: Int = Int.MAX_VALUE,
    ): List<AutoBrowseNode> {
        val all = when {
            parentId == ROOT_ID -> listOf(
                AutoBrowseNode(
                    mediaId = RECENT_ID,
                    title = labels.recent,
                    kind = AutoNodeKind.ROOT_RECENT,
                    isBrowsable = true,
                    isPlayable = false,
                ),
                AutoBrowseNode(
                    mediaId = FAVORITES_ID,
                    title = labels.favorites,
                    kind = AutoNodeKind.ROOT_FAVORITES,
                    isBrowsable = true,
                    isPlayable = false,
                ),
                AutoBrowseNode(
                    mediaId = FOLDERS_ID,
                    title = labels.folders,
                    kind = AutoNodeKind.ROOT_FOLDERS,
                    isBrowsable = true,
                    isPlayable = false,
                ),
                AutoBrowseNode(
                    mediaId = ALBUMS_ID,
                    title = labels.albums,
                    kind = AutoNodeKind.ROOT_ALBUMS,
                    isBrowsable = true,
                    isPlayable = false,
                ),
                AutoBrowseNode(
                    mediaId = PLAYLISTS_ID,
                    title = labels.playlists,
                    kind = AutoNodeKind.ROOT_PLAYLISTS,
                    isBrowsable = true,
                    isPlayable = false,
                ),
            )

            parentId == RECENT_ID -> buildRecentTracks(snapshot).map { track ->
                trackNode(
                    mediaId = "$PREFIX_PLAY_RECENT${track.id}",
                    track = track,
                    unknownArtist = labels.unknownArtist,
                )
            }

            parentId == FAVORITES_ID -> buildFavoriteTracks(snapshot).map { track ->
                trackNode(
                    mediaId = "$PREFIX_PLAY_FAVORITE${track.id}",
                    track = track,
                    unknownArtist = labels.unknownArtist,
                )
            }

            parentId == FOLDERS_ID -> buildFolderChildren(snapshot.rootFolder, snapshot, labels)

            parentId.startsWith(PREFIX_FOLDER) -> {
                val path = parentId.removePrefix(PREFIX_FOLDER)
                buildFolderChildren(path, snapshot, labels)
            }

            parentId == ALBUMS_ID -> {
                val albums = LibraryCategoryBuilder.buildAllAlbums(
                    tracks = snapshot.tracks,
                    rootFolder = snapshot.rootFolder,
                    looseTracksLabel = labels.looseTracks,
                    overriddenTrackIds = snapshot.overriddenTrackIds,
                )
                albums.map { album ->
                    AutoBrowseNode(
                        mediaId = "$PREFIX_ALBUM${album.id}",
                        title = album.title,
                        subtitle = album.artistName.ifBlank { labels.unknownArtist },
                        kind = AutoNodeKind.ALBUM,
                        isBrowsable = true,
                        isPlayable = false,
                        track = album.tracks.firstOrNull(),
                    )
                }
            }

            parentId.startsWith(PREFIX_ALBUM) -> {
                val albumId = parentId.removePrefix(PREFIX_ALBUM)
                val album = findAlbumById(albumId, snapshot, labels)
                album?.tracks.orEmpty().map { track ->
                    trackNode(
                        mediaId = "$PREFIX_PLAY_ALBUM$albumId::${track.id}",
                        track = track,
                        unknownArtist = labels.unknownArtist,
                    )
                }
            }

            parentId == PLAYLISTS_ID -> snapshot.playlists.map { pl ->
                AutoBrowseNode(
                    mediaId = "$PREFIX_PLAYLIST${pl.id}",
                    title = pl.name,
                    subtitle = "${pl.availableTracks.size}",
                    kind = AutoNodeKind.PLAYLIST,
                    isBrowsable = true,
                    isPlayable = false,
                    track = pl.availableTracks.firstOrNull(),
                )
            }

            parentId.startsWith(PREFIX_PLAYLIST) -> {
                val playlistId = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull()
                val playlist = snapshot.playlists.firstOrNull { it.id == playlistId }
                if (playlist == null) {
                    emptyList()
                } else {
                    playlist.availableTracks.map { track ->
                        trackNode(
                            mediaId = "$PREFIX_PLAY_PLAYLIST${playlist.id}::${track.id}",
                            track = track,
                            unknownArtist = labels.unknownArtist,
                        )
                    }
                }
            }

            else -> emptyList()
        }
        return paginate(all, page, pageSize)
    }

    fun getItem(
        mediaId: String,
        snapshot: AutoLibrarySnapshot,
        labels: AutoTreeLabels = AutoTreeLabels(),
    ): AutoBrowseNode? {
        if (mediaId == ROOT_ID) return rootNode(labels)
        getChildren(ROOT_ID, snapshot, labels).firstOrNull { it.mediaId == mediaId }?.let { return it }

        val resolved = resolveQueue(mediaId, snapshot, labels)
        if (resolved != null && resolved.tracks.isNotEmpty()) {
            val track = resolved.tracks[resolved.startIndex.coerceIn(0, resolved.tracks.lastIndex)]
            return trackNode(mediaId = mediaId, track = track, unknownArtist = labels.unknownArtist)
        }
        if (mediaId.startsWith(PREFIX_FOLDER)) {
            val folderPath = mediaId.removePrefix(PREFIX_FOLDER)
            if (folderPath.isBlank()) return null
            val displayTitle = MetadataOverrideApplier.resolveFolderName(folderPath, snapshot.folderAliases)
            return AutoBrowseNode(
                mediaId = mediaId,
                title = displayTitle,
                kind = AutoNodeKind.FOLDER,
                isBrowsable = true,
                isPlayable = false,
            )
        }
        if (mediaId.startsWith(PREFIX_ALBUM)) {
            val albumId = mediaId.removePrefix(PREFIX_ALBUM)
            val album = findAlbumById(albumId, snapshot, labels) ?: return null
            return AutoBrowseNode(
                mediaId = mediaId,
                title = album.title,
                subtitle = album.artistName.ifBlank { labels.unknownArtist },
                kind = AutoNodeKind.ALBUM,
                isBrowsable = true,
                isPlayable = false,
                track = album.tracks.firstOrNull(),
            )
        }
        if (mediaId.startsWith(PREFIX_PLAYLIST)) {
            val id = mediaId.removePrefix(PREFIX_PLAYLIST).toLongOrNull() ?: return null
            val pl = snapshot.playlists.firstOrNull { it.id == id } ?: return null
            return AutoBrowseNode(
                mediaId = mediaId,
                title = pl.name,
                kind = AutoNodeKind.PLAYLIST,
                isBrowsable = true,
                isPlayable = false,
                track = pl.availableTracks.firstOrNull(),
            )
        }
        return null
    }

    fun search(
        query: String,
        snapshot: AutoLibrarySnapshot,
        labels: AutoTreeLabels = AutoTreeLabels(),
        page: Int = 0,
        pageSize: Int = Int.MAX_VALUE,
    ): List<AutoBrowseNode> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val result = LibrarySearchEngine.search(
            query = trimmed,
            tracks = snapshot.tracks,
            rootFolder = snapshot.rootFolder,
            looseTracksLabel = labels.looseTracks,
            overriddenTrackIds = snapshot.overriddenTrackIds,
        )
        val nodes = ArrayList<AutoBrowseNode>(result.tracks.size + result.albums.size)
        for (track in result.tracks) {
            nodes.add(
                trackNode(
                    mediaId = "$PREFIX_PLAY_TRACK${track.id}",
                    track = track,
                    unknownArtist = labels.unknownArtist,
                ),
            )
        }
        for (album in result.albums) {
            nodes.add(
                AutoBrowseNode(
                    mediaId = "$PREFIX_ALBUM${album.id}",
                    title = album.title,
                    subtitle = album.artistName.ifBlank { labels.unknownArtist },
                    kind = AutoNodeKind.ALBUM,
                    isBrowsable = true,
                    isPlayable = false,
                    track = album.tracks.firstOrNull(),
                ),
            )
        }
        return paginate(nodes, page, pageSize)
    }

    /**
     * Resolves a playable Android Auto mediaId into the surrounding playback queue and start index
     * so tapping track 3 of an album or playlist plays continuously through the rest of that list.
     */
    fun resolveQueue(
        mediaId: String,
        snapshot: AutoLibrarySnapshot,
        labels: AutoTreeLabels = AutoTreeLabels(),
    ): AutoResolvedQueue? {
        return when {
            mediaId.startsWith(PREFIX_PLAY_RECENT) -> {
                val trackId = mediaId.removePrefix(PREFIX_PLAY_RECENT).toLongOrNull() ?: return null
                val queue = buildRecentTracks(snapshot)
                queueForTrackId(queue, trackId)
            }

            mediaId.startsWith(PREFIX_PLAY_FAVORITE) -> {
                val trackId = mediaId.removePrefix(PREFIX_PLAY_FAVORITE).toLongOrNull() ?: return null
                val queue = buildFavoriteTracks(snapshot)
                queueForTrackId(queue, trackId)
            }

            mediaId.startsWith(PREFIX_PLAY_ALBUM) -> {
                val payload = mediaId.removePrefix(PREFIX_PLAY_ALBUM)
                val sep = payload.lastIndexOf("::")
                if (sep <= 0) return null
                val albumId = payload.substring(0, sep)
                val trackId = payload.substring(sep + 2).toLongOrNull() ?: return null
                val album = findAlbumById(albumId, snapshot, labels) ?: return null
                queueForTrackId(album.tracks, trackId)
            }

            mediaId.startsWith(PREFIX_PLAY_PLAYLIST) -> {
                val payload = mediaId.removePrefix(PREFIX_PLAY_PLAYLIST)
                val sep = payload.lastIndexOf("::")
                if (sep <= 0) return null
                val playlistId = payload.substring(0, sep).toLongOrNull() ?: return null
                val trackId = payload.substring(sep + 2).toLongOrNull() ?: return null
                val pl = snapshot.playlists.firstOrNull { it.id == playlistId } ?: return null
                queueForTrackId(pl.availableTracks, trackId)
            }

            mediaId.startsWith(PREFIX_PLAY_FOLDER) -> {
                val payload = mediaId.removePrefix(PREFIX_PLAY_FOLDER)
                val sep = payload.lastIndexOf("::")
                if (sep < 0) return null
                val folderPath = payload.substring(0, sep)
                val trackId = payload.substring(sep + 2).toLongOrNull() ?: return null
                val tree = FolderAlbumGrouper.buildFolderTree(folderPath, snapshot.tracks)
                queueForTrackId(tree.directTracks, trackId)
            }

            mediaId.startsWith(PREFIX_PLAY_TRACK) -> {
                val trackId = mediaId.removePrefix(PREFIX_PLAY_TRACK).toLongOrNull() ?: return null
                val track = snapshot.tracks.firstOrNull { it.id == trackId } ?: return null
                AutoResolvedQueue(tracks = listOf(track), startIndex = 0)
            }

            mediaId.toLongOrNull() != null -> {
                val trackId = mediaId.toLong()
                val track = snapshot.tracks.firstOrNull { it.id == trackId } ?: return null
                AutoResolvedQueue(tracks = listOf(track), startIndex = 0)
            }

            else -> null
        }
    }

    fun paginate(items: List<AutoBrowseNode>, page: Int, pageSize: Int): List<AutoBrowseNode> {
        if (items.isEmpty() || page < 0 || pageSize <= 0) return emptyList()
        if (pageSize == Int.MAX_VALUE) return if (page == 0) items else emptyList()
        val startLong = page.toLong() * pageSize.toLong()
        if (startLong >= items.size) return emptyList()
        val start = startLong.toInt()
        val end = minOf(startLong + pageSize.toLong(), items.size.toLong()).toInt()
        return items.subList(start, end)
    }

    private fun buildFavoriteTracks(snapshot: AutoLibrarySnapshot): List<Track> {
        if (snapshot.tracks.isEmpty() || snapshot.favorites.isEmpty()) return emptyList()
        val byKey = snapshot.tracks.associateBy { it.stableKey }
        return snapshot.favorites
            .sortedByDescending { it.addedAtMs }
            .mapNotNull { byKey[it.stableKey] }
    }

    private fun buildRecentTracks(snapshot: AutoLibrarySnapshot): List<Track> {
        val played = ListeningStatsAssembler.recentlyPlayed(
            tracks = snapshot.tracks,
            history = snapshot.playHistory,
            limit = 50,
        ).map { it.track }
        return if (played.isNotEmpty()) {
            played
        } else {
            ListeningStatsAssembler.recentlyAdded(snapshot.tracks, limit = 50)
        }
    }

    private fun buildFolderChildren(
        folderPath: String,
        snapshot: AutoLibrarySnapshot,
        labels: AutoTreeLabels,
    ): List<AutoBrowseNode> {
        val tree = FolderAlbumGrouper.buildFolderTree(folderPath, snapshot.tracks)
        val out = ArrayList<AutoBrowseNode>(tree.subfolders.size + tree.directTracks.size)
        for (folder in tree.subfolders) {
            val displayName = MetadataOverrideApplier.resolveFolderName(
                folderPath = folder.path,
                aliases = snapshot.folderAliases,
                fallback = folder.name,
            )
            out.add(
                AutoBrowseNode(
                    mediaId = "$PREFIX_FOLDER${folder.path}",
                    title = displayName,
                    subtitle = "${folder.trackCount}",
                    kind = AutoNodeKind.FOLDER,
                    isBrowsable = true,
                    isPlayable = false,
                ),
            )
        }
        for (track in tree.directTracks) {
            out.add(
                trackNode(
                    mediaId = "$PREFIX_PLAY_FOLDER$folderPath::${track.id}",
                    track = track,
                    unknownArtist = labels.unknownArtist,
                ),
            )
        }
        return out
    }

    private fun findAlbumById(albumId: String, snapshot: AutoLibrarySnapshot, labels: AutoTreeLabels): Album? {
        // Fast path: narrow 20k-track libraries down to the album's own folder prefix first,
        // falling back to a full root group only for cross-folder merged albums.
        val folderPrefix = PathNormalizer.normalizeRelativePath(albumId.substringBefore("#loose"))
        if (folderPrefix.isNotEmpty()) {
            val narrowTracks = snapshot.tracks.filter {
                PathNormalizer.isUnderNormalizedRoot(
                    PathNormalizer.normalizeRelativePath(it.relativeFolderPath),
                    folderPrefix,
                )
            }
            if (narrowTracks.isNotEmpty()) {
                val narrowMatch = LibraryCategoryBuilder.buildAllAlbums(
                    tracks = narrowTracks,
                    rootFolder = snapshot.rootFolder,
                    looseTracksLabel = labels.looseTracks,
                    overriddenTrackIds = snapshot.overriddenTrackIds,
                    sortDefault = false,
                ).firstOrNull { it.id == albumId }
                if (narrowMatch != null) return narrowMatch
            }
        }
        return LibraryCategoryBuilder.buildAllAlbums(
            tracks = snapshot.tracks,
            rootFolder = snapshot.rootFolder,
            looseTracksLabel = labels.looseTracks,
            overriddenTrackIds = snapshot.overriddenTrackIds,
            sortDefault = false,
        ).firstOrNull { it.id == albumId }
    }

    private fun queueForTrackId(tracks: List<Track>, trackId: Long): AutoResolvedQueue? {
        if (tracks.isEmpty()) return null
        val index = tracks.indexOfFirst { it.id == trackId }
        if (index < 0) return null
        return AutoResolvedQueue(tracks = tracks, startIndex = index)
    }

    private fun trackNode(mediaId: String, track: Track, unknownArtist: String): AutoBrowseNode = AutoBrowseNode(
        mediaId = mediaId,
        title = track.title,
        subtitle = track.effectiveArtist.ifBlank { unknownArtist },
        kind = AutoNodeKind.TRACK,
        isBrowsable = false,
        isPlayable = true,
        track = track,
    )
}
