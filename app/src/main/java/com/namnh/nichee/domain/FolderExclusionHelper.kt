package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.scanner.PathNormalizer
import java.util.Locale

enum class FolderSelectionState {
    INCLUDED,
    PARTIAL,
    EXCLUDED,
}

data class FolderFilterNode(
    val path: String,
    val name: String,
    val depth: Int,
    val totalTrackCount: Int,
    val hasChildren: Boolean,
    val parentPath: String?,
    val directTrackCount: Int = 0,
)

/**
 * Pure-Kotlin helper for hierarchical folder include/exclude filtering (read-only; never touches user files).
 */
object FolderExclusionHelper {

    fun isPathExcluded(folderPath: String, excludedPaths: Set<String>): Boolean {
        if (excludedPaths.isEmpty()) return false
        val norm = PathNormalizer.normalizeRelativePath(folderPath)
        return excludedPaths.any { excluded ->
            val normExcluded = PathNormalizer.normalizeRelativePath(excluded)
            normExcluded.isNotEmpty() && PathNormalizer.isUnderNormalizedRoot(norm, normExcluded)
        }
    }

    fun filterTracks(tracks: List<Track>, rootFolder: String, excludedPaths: Set<String>): List<Track> {
        val normRoot = PathNormalizer.normalizeRelativePath(rootFolder)
        val normExcluded = excludedPaths
            .map { PathNormalizer.normalizeRelativePath(it) }
            .filter { it.isNotEmpty() }

        // Memoize inclusion per unique raw relativeFolderPath (~14x fewer path checks on large libraries)
        val decisionCache = HashMap<String, Boolean>(256)
        return tracks.filter { track ->
            decisionCache.getOrPut(track.relativeFolderPath) {
                val normTrack = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
                if (normRoot.isNotEmpty() && !PathNormalizer.isUnderNormalizedRoot(normTrack, normRoot)) {
                    false
                } else if (normExcluded.isEmpty()) {
                    true
                } else {
                    normExcluded.none { ex -> PathNormalizer.isUnderNormalizedRoot(normTrack, ex) }
                }
            }
        }
    }

    /**
     * Builds a flat pre-order list of folder nodes under [rootFolder] (excluding [rootFolder] itself)
     * so UI can render a clean collapsible subfolder tree with indentation.
     */
    fun buildFolderTreeNodes(tracksInRoot: List<Track>, rootFolder: String): List<FolderFilterNode> {
        val normRoot = PathNormalizer.normalizeRelativePath(rootFolder)
        val rootSegments = if (normRoot.isEmpty()) emptyList() else normRoot.split('/')
        val countsByPath = LinkedHashMap<String, Int>()
        val directCountsByPath = HashMap<String, Int>()
        val childrenByParent = LinkedHashMap<String, MutableSet<String>>()
        val normFolderCounts = HashMap<String, Int>(256)

        // Group counts by raw folder first so each unique folder path is normalized & split only once.
        for (track in tracksInRoot) {
            normFolderCounts[track.relativeFolderPath] = (normFolderCounts[track.relativeFolderPath] ?: 0) + 1
        }

        normFolderCounts.forEach { (rawFolder, count) ->
            val normTrack = PathNormalizer.normalizeRelativePath(rawFolder)
            if (normRoot.isNotEmpty() && !PathNormalizer.isUnderNormalizedRoot(normTrack, normRoot)) return@forEach
            val segments = if (normTrack.isEmpty()) emptyList() else normTrack.split('/')
            if (segments.size <= rootSegments.size) return@forEach

            directCountsByPath[normTrack] = (directCountsByPath[normTrack] ?: 0) + count
            for (endIdx in (rootSegments.size + 1)..segments.size) {
                val path = segments.subList(0, endIdx).joinToString("/")
                countsByPath[path] = (countsByPath[path] ?: 0) + count
                val parent = if (endIdx == rootSegments.size + 1) {
                    normRoot
                } else {
                    segments.subList(0, endIdx - 1).joinToString("/")
                }
                childrenByParent.getOrPut(parent) { LinkedHashSet() }.add(path)
            }
        }

        val result = ArrayList<FolderFilterNode>(countsByPath.size)
        fun visit(parentPath: String, depth: Int) {
            val children = childrenByParent[parentPath]
                ?.sortedWith(NaturalSort)
                .orEmpty()
            children.forEach { childPath ->
                val childHasChildren = !childrenByParent[childPath].isNullOrEmpty()
                result.add(
                    FolderFilterNode(
                        path = childPath,
                        name = childPath.substringAfterLast('/'),
                        depth = depth,
                        totalTrackCount = countsByPath[childPath] ?: 0,
                        hasChildren = childHasChildren,
                        parentPath = if (depth == 0) null else parentPath,
                        directTrackCount = directCountsByPath[childPath] ?: 0,
                    ),
                )
                if (childHasChildren) {
                    visit(childPath, depth + 1)
                }
            }
        }
        visit(normRoot, 0)
        return result
    }

    /**
     * Computes selection state for every node in a single O(M + E) pass (top-down exclusion + bottom-up aggregation),
     * avoiding O(M²·E) per-row scans during LazyColumn scrolling.
     */
    fun computeSelectionStates(
        allNodes: List<FolderFilterNode>,
        excludedPaths: Set<String>,
    ): Map<String, FolderSelectionState> {
        if (allNodes.isEmpty()) return emptyMap()
        if (excludedPaths.isEmpty()) {
            return allNodes.associate { it.path to FolderSelectionState.INCLUDED }
        }
        val excludedLower = excludedPaths
            .map { PathNormalizer.normalizeRelativePath(it).lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .toHashSet()
        if (excludedLower.isEmpty()) {
            return allNodes.associate { it.path to FolderSelectionState.INCLUDED }
        }

        // Top-down pass (pre-order guarantees parent appears before child; only depth-0 nodes can
        // inherit an exclusion from an ancestor outside the rendered tree).
        val directlyOrAncestorExcluded = HashMap<String, Boolean>(allNodes.size)
        for (node in allNodes) {
            val parentExcluded = node.parentPath?.let { directlyOrAncestorExcluded[it] } == true
            val isEx = if (parentExcluded) {
                true
            } else {
                val normLower = PathNormalizer.normalizeRelativePath(node.path).lowercase(Locale.ROOT)
                normLower in excludedLower ||
                    (
                        node.parentPath == null &&
                            excludedLower.any { ex -> PathNormalizer.isUnderNormalizedRoot(normLower, ex) }
                        )
            }
            directlyOrAncestorExcluded[node.path] = isEx
        }

        // Group immediate children by parent for bottom-up roll-up
        val childrenByParent = HashMap<String, MutableList<FolderFilterNode>>()
        for (node in allNodes) {
            val p = node.parentPath ?: continue
            childrenByParent.getOrPut(p) { ArrayList() }.add(node)
        }

        val states = HashMap<String, FolderSelectionState>(allNodes.size)
        // Reverse pre-order guarantees every child is computed before its parent
        for (i in allNodes.indices.reversed()) {
            val node = allNodes[i]
            if (directlyOrAncestorExcluded[node.path] == true) {
                states[node.path] = FolderSelectionState.EXCLUDED
                continue
            }
            val children = childrenByParent[node.path]
            if (children.isNullOrEmpty()) {
                states[node.path] = FolderSelectionState.INCLUDED
                continue
            }
            var hasExcludedOrPartial = false
            var allChildrenExcluded = true
            for (child in children) {
                val childState = states[child.path] ?: FolderSelectionState.INCLUDED
                if (childState != FolderSelectionState.INCLUDED) hasExcludedOrPartial = true
                if (childState != FolderSelectionState.EXCLUDED) allChildrenExcluded = false
            }
            states[node.path] = when {
                !hasExcludedOrPartial -> FolderSelectionState.INCLUDED
                // If this folder itself holds direct loose tracks, it stays PARTIAL even when all subfolders are excluded
                allChildrenExcluded && node.directTrackCount == 0 -> FolderSelectionState.EXCLUDED
                else -> FolderSelectionState.PARTIAL
            }
        }
        return states
    }

    fun selectionStateFor(
        nodePath: String,
        allNodes: List<FolderFilterNode>,
        excludedPaths: Set<String>,
    ): FolderSelectionState {
        val normNode = PathNormalizer.normalizeRelativePath(nodePath)
        val precomputed = computeSelectionStates(allNodes, excludedPaths)
        precomputed[nodePath]?.let { return it }
        precomputed.entries.firstOrNull { (k, _) ->
            PathNormalizer.normalizeRelativePath(k).equals(normNode, ignoreCase = true)
        }?.let { return it.value }
        return if (isPathExcluded(normNode, excludedPaths)) {
            FolderSelectionState.EXCLUDED
        } else {
            FolderSelectionState.INCLUDED
        }
    }

    /**
     * Toggles [targetPath] cleanly:
     * - INCLUDED / PARTIAL -> excludes [targetPath] (and removes redundant nested exclusions inside it)
     * - EXCLUDED directly -> removes [targetPath] from exclusions
     * - EXCLUDED via an ancestor -> splits ancestor exclusions down to [targetPath] so ONLY [targetPath] is re-included
     */
    fun toggleFolder(targetPath: String, allNodes: List<FolderFilterNode>, currentExcluded: Set<String>): Set<String> {
        val normTarget = PathNormalizer.normalizeRelativePath(targetPath)
        val normalizedSet = currentExcluded
            .map { PathNormalizer.normalizeRelativePath(it) }
            .filter { it.isNotEmpty() }
            .toMutableSet()

        val currentState = selectionStateFor(normTarget, allNodes, normalizedSet)
        if (currentState != FolderSelectionState.EXCLUDED) {
            // Exclude target and prune any nested exclusions already covered by target
            normalizedSet.removeAll { existing -> PathNormalizer.isUnderNormalizedRoot(existing, normTarget) }
            normalizedSet.add(normTarget)
            return normalizedSet
        }

        // Currently EXCLUDED -> include targetPath
        val directMatch = normalizedSet.firstOrNull { it.equals(normTarget, ignoreCase = true) }
        if (directMatch != null) {
            normalizedSet.remove(directMatch)
            return normalizedSet
        }

        // Check if excluded because every child was individually excluded
        val nestedMatches = normalizedSet.filter { PathNormalizer.isUnderNormalizedRoot(it, normTarget) }
        if (nestedMatches.isNotEmpty()) {
            normalizedSet.removeAll(nestedMatches.toSet())
            return normalizedSet
        }

        // Excluded via an ancestor: split each ancestor step along the chain so siblings remain excluded
        val ancestor = normalizedSet.firstOrNull { PathNormalizer.isUnderNormalizedRoot(normTarget, it) }
            ?: return normalizedSet
        normalizedSet.remove(ancestor)

        val ancestorSegments = ancestor.split('/')
        val targetSegments = normTarget.split('/')
        for (depthIdx in ancestorSegments.size until targetSegments.size) {
            val stepParent = targetSegments.subList(0, depthIdx).joinToString("/")
            val stepKeep = targetSegments.subList(0, depthIdx + 1).joinToString("/")
            val siblings = allNodes
                .filter { node ->
                    val parent = node.path.substringBeforeLast('/', "")
                    parent.equals(stepParent, ignoreCase = true)
                }
                .map { PathNormalizer.normalizeRelativePath(it.path) }
            siblings.forEach { sibling ->
                if (!sibling.equals(stepKeep, ignoreCase = true)) {
                    normalizedSet.add(sibling)
                }
            }
        }
        return normalizedSet
    }
}
