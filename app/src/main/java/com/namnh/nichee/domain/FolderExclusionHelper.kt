package com.namnh.nichee.domain

import com.namnh.nichee.core.model.Track
import com.namnh.nichee.data.scanner.PathNormalizer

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
            normExcluded.isNotEmpty() && PathNormalizer.isUnderRoot(norm, normExcluded)
        }
    }

    fun filterTracks(
        tracks: List<Track>,
        rootFolder: String,
        excludedPaths: Set<String>,
    ): List<Track> {
        val normRoot = PathNormalizer.normalizeRelativePath(rootFolder)
        val normExcluded = excludedPaths
            .map { PathNormalizer.normalizeRelativePath(it) }
            .filter { it.isNotEmpty() }
            .toSet()

        return tracks.filter { track ->
            val inRoot = normRoot.isEmpty() || PathNormalizer.isUnderRoot(track.relativeFolderPath, normRoot)
            if (!inRoot) return@filter false
            if (normExcluded.isEmpty()) return@filter true
            val trackPath = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
            normExcluded.none { ex -> PathNormalizer.isUnderRoot(trackPath, ex) }
        }
    }

    /**
     * Builds a flat pre-order list of folder nodes under [rootFolder] (excluding [rootFolder] itself)
     * so UI can render a clean collapsible subfolder tree with indentation.
     */
    fun buildFolderTreeNodes(
        tracksInRoot: List<Track>,
        rootFolder: String,
    ): List<FolderFilterNode> {
        val normRoot = PathNormalizer.normalizeRelativePath(rootFolder)
        val rootSegments = if (normRoot.isEmpty()) emptyList() else normRoot.split('/')
        val countsByPath = LinkedHashMap<String, Int>()
        val childrenByParent = LinkedHashMap<String, MutableSet<String>>()

        tracksInRoot.forEach { track ->
            val normTrack = PathNormalizer.normalizeRelativePath(track.relativeFolderPath)
            if (normRoot.isNotEmpty() && !PathNormalizer.isUnderRoot(normTrack, normRoot)) return@forEach
            val segments = if (normTrack.isEmpty()) emptyList() else normTrack.split('/')
            if (segments.size <= rootSegments.size) return@forEach

            for (endIdx in (rootSegments.size + 1)..segments.size) {
                val path = segments.subList(0, endIdx).joinToString("/")
                countsByPath[path] = (countsByPath[path] ?: 0) + 1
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

    fun selectionStateFor(
        nodePath: String,
        allNodes: List<FolderFilterNode>,
        excludedPaths: Set<String>,
    ): FolderSelectionState {
        val normNode = PathNormalizer.normalizeRelativePath(nodePath)
        if (isPathExcluded(normNode, excludedPaths)) {
            return FolderSelectionState.EXCLUDED
        }
        val descendants = allNodes.filter { candidate ->
            val normCand = PathNormalizer.normalizeRelativePath(candidate.path)
            !normCand.equals(normNode, ignoreCase = true) &&
                PathNormalizer.isUnderRoot(normCand, normNode)
        }
        if (descendants.isEmpty()) return FolderSelectionState.INCLUDED

        val anyExcluded = descendants.any { isPathExcluded(it.path, excludedPaths) }
        if (!anyExcluded) return FolderSelectionState.INCLUDED

        val allExcluded = descendants.all { isPathExcluded(it.path, excludedPaths) }
        return if (allExcluded) FolderSelectionState.EXCLUDED else FolderSelectionState.PARTIAL
    }

    /**
     * Toggles [targetPath] cleanly:
     * - INCLUDED / PARTIAL -> excludes [targetPath] (and removes redundant nested exclusions inside it)
     * - EXCLUDED directly -> removes [targetPath] from exclusions
     * - EXCLUDED via an ancestor -> splits ancestor exclusions down to [targetPath] so ONLY [targetPath] is re-included
     */
    fun toggleFolder(
        targetPath: String,
        allNodes: List<FolderFilterNode>,
        currentExcluded: Set<String>,
    ): Set<String> {
        val normTarget = PathNormalizer.normalizeRelativePath(targetPath)
        val normalizedSet = currentExcluded
            .map { PathNormalizer.normalizeRelativePath(it) }
            .filter { it.isNotEmpty() }
            .toMutableSet()

        val currentState = selectionStateFor(normTarget, allNodes, normalizedSet)
        if (currentState != FolderSelectionState.EXCLUDED) {
            // Exclude target and prune any nested exclusions already covered by target
            normalizedSet.removeAll { existing -> PathNormalizer.isUnderRoot(existing, normTarget) }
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
        val nestedMatches = normalizedSet.filter { PathNormalizer.isUnderRoot(it, normTarget) }
        if (nestedMatches.isNotEmpty()) {
            normalizedSet.removeAll(nestedMatches.toSet())
            return normalizedSet
        }

        // Excluded via an ancestor: split each ancestor step along the chain so siblings remain excluded
        val ancestor = normalizedSet.firstOrNull { PathNormalizer.isUnderRoot(normTarget, it) }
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
