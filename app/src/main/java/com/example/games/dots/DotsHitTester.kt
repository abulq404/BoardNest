package com.example.games.dots

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * Pure Kotlin point coordinate shared between rendering math and hit-testing.
 * Zero Android/Compose imports.
 */
data class BoardPoint(val x: Float, val y: Float)

/**
 * Single source of truth for Dots & Boxes board geometry.
 * Computed once from actual Canvas width/height and shared identically by drawing and touch input.
 */
data class BoardLayoutMetrics(
    val width: Float,
    val height: Float,
    val gridSize: Int,
    val originX: Float,
    val originY: Float,
    val cellSpacing: Float,
) {
    fun dotPoint(row: Int, col: Int): BoardPoint = BoardPoint(
        x = originX + col * cellSpacing,
        y = originY + row * cellSpacing,
    )

    fun edgeEndpoints(edge: DotsEdgeMove): Pair<BoardPoint, BoardPoint> = when (edge.orientation) {
        EdgeOrientation.HORIZONTAL -> dotPoint(edge.row, edge.col) to dotPoint(edge.row, edge.col + 1)
        EdgeOrientation.VERTICAL -> dotPoint(edge.row, edge.col) to dotPoint(edge.row + 1, edge.col)
    }

    fun edgeMidpoint(edge: DotsEdgeMove): BoardPoint {
        val (a, b) = edgeEndpoints(edge)
        return BoardPoint((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
    }

    companion object {
        fun fromCanvas(
            width: Float,
            height: Float,
            gridSize: Int,
            paddingFraction: Float = 0.11f,
        ): BoardLayoutMetrics {
            val safeGrid = gridSize.coerceAtLeast(1)
            val boardSpan = min(width, height)
            val pad = boardSpan * paddingFraction
            val usable = (boardSpan - pad * 2f).coerceAtLeast(1f)
            val cell = usable / safeGrid
            val originX = (width - usable) * 0.5f
            val originY = (height - usable) * 0.5f
            return BoardLayoutMetrics(
                width = width,
                height = height,
                gridSize = safeGrid,
                originX = originX,
                originY = originY,
                cellSpacing = cell,
            )
        }
    }
}

sealed interface HitTestResult {
    data class ValidEdge(val edge: DotsEdgeMove) : HitTestResult
    data class BlockedClaimedEdge(val edge: DotsEdgeMove) : HitTestResult
    data object None : HitTestResult
}

/**
 * Strict, pure-Kotlin hit-tester eliminating both perpendicular drag drift and
 * unintended fallback snapping onto adjacent unclaimed edges.
 */
object DotsHitTester {
    const val DRAG_LOCK_THRESHOLD_RATIO = 0.22f
    const val AXIS_DOMINANCE_RATIO = 1.35f
    const val DRAG_PERP_CORRIDOR_RATIO = 0.32f

    const val TAP_CORNER_DEADZONE_MIN = 0.14f
    const val TAP_CORNER_DEADZONE_MAX = 0.86f
    const val TAP_MAX_PERP_DISTANCE_RATIO = 0.24f
    const val TAP_AMBIGUITY_MARGIN_RATIO = 0.05f

    /**
     * Evaluate a live pointer gesture from [startPoint] to [currentPoint].
     *
     * - If drag distance >= `0.22 * cellSpacing`, switches to strict axis-locked dragging:
     *   requires `dominant >= other * 1.35` and never guesses on diagonal drags.
     * - Otherwise performs strict tap hit-testing against ALL edges (claimed + unclaimed) FIRST,
     *   with corner deadzone, max perpendicular distance, and ambiguity margin.
     * - If the closest overall edge is already claimed, returns [HitTestResult.BlockedClaimedEdge]
     *   and NEVER redirects to a nearby unclaimed edge.
     */
    fun hitTest(
        startPoint: BoardPoint,
        currentPoint: BoardPoint,
        metrics: BoardLayoutMetrics,
        state: DotsState,
    ): HitTestResult {
        val dx = currentPoint.x - startPoint.x
        val dy = currentPoint.y - startPoint.y
        val dragDist = hypot(dx, dy)
        val dragLockThreshold = DRAG_LOCK_THRESHOLD_RATIO * metrics.cellSpacing

        return if (dragDist >= dragLockThreshold) {
            hitTestAxisLockedDrag(startPoint, currentPoint, dx, dy, metrics, state)
        } else {
            hitTestTap(currentPoint, metrics, state)
        }
    }

    /**
     * Convenience helper returning the valid unclaimed edge if hit, or null otherwise.
     */
    fun findValidEdge(
        startPoint: BoardPoint,
        currentPoint: BoardPoint,
        metrics: BoardLayoutMetrics,
        state: DotsState,
    ): DotsEdgeMove? = (hitTest(startPoint, currentPoint, metrics, state) as? HitTestResult.ValidEdge)?.edge

    fun hitTestAxisLockedDrag(
        startPoint: BoardPoint,
        currentPoint: BoardPoint,
        dx: Float,
        dy: Float,
        metrics: BoardLayoutMetrics,
        state: DotsState,
    ): HitTestResult {
        val absDx = abs(dx)
        val absDy = abs(dy)
        val lockedAxis = when {
            absDx >= absDy * AXIS_DOMINANCE_RATIO -> EdgeOrientation.HORIZONTAL
            absDy >= absDx * AXIS_DOMINANCE_RATIO -> EdgeOrientation.VERTICAL
            else -> return HitTestResult.None // Ambiguous diagonal drag: do not guess!
        }

        val midPoint = BoardPoint(
            x = (startPoint.x + currentPoint.x) * 0.5f,
            y = (startPoint.y + currentPoint.y) * 0.5f,
        )
        val maxPerp = DRAG_PERP_CORRIDOR_RATIO * metrics.cellSpacing
        val alongTolerance = metrics.cellSpacing * 0.52f

        var bestEdge: DotsEdgeMove? = null
        var bestScore = Float.MAX_VALUE
        var secondScore = Float.MAX_VALUE

        forEachEdgeOfAxis(state.size, lockedAxis) { edge ->
            val (a, b) = metrics.edgeEndpoints(edge)
            val perpDist: Float
            val alongOffset: Float
            val mid = metrics.edgeMidpoint(edge)
            if (lockedAxis == EdgeOrientation.HORIZONTAL) {
                perpDist = abs(midPoint.y - a.y)
                alongOffset = abs(midPoint.x - mid.x)
            } else {
                perpDist = abs(midPoint.x - a.x)
                alongOffset = abs(midPoint.y - mid.y)
            }

            if (perpDist <= maxPerp && alongOffset <= alongTolerance) {
                // Strongly weight perpendicular closeness while breaking ties by path midpoint proximity.
                val score = perpDist * 1.4f + alongOffset * 0.35f
                if (score < bestScore) {
                    secondScore = bestScore
                    bestScore = score
                    bestEdge = edge
                } else if (score < secondScore) {
                    secondScore = score
                }
            }
        }

        val chosen = bestEdge ?: return HitTestResult.None
        if (secondScore - bestScore < TAP_AMBIGUITY_MARGIN_RATIO * metrics.cellSpacing * 0.5f) {
            return HitTestResult.None
        }
        return if (state.isEdgeClaimed(chosen.orientation, chosen.row, chosen.col)) {
            HitTestResult.BlockedClaimedEdge(chosen)
        } else {
            HitTestResult.ValidEdge(chosen)
        }
    }

    fun hitTestTap(
        point: BoardPoint,
        metrics: BoardLayoutMetrics,
        state: DotsState,
    ): HitTestResult {
        val maxPerp = TAP_MAX_PERP_DISTANCE_RATIO * metrics.cellSpacing
        val ambiguityMargin = TAP_AMBIGUITY_MARGIN_RATIO * metrics.cellSpacing

        var bestEdge: DotsEdgeMove? = null
        var bestDist = Float.MAX_VALUE
        var secondDist = Float.MAX_VALUE
        var rejectedByDeadzone = false

        // CRITICAL: Iterate ALL edges (BOTH claimed and unclaimed) FIRST!
        forEachAllEdges(state.size) { edge ->
            val (a, b) = metrics.edgeEndpoints(edge)
            val segDx = b.x - a.x
            val segDy = b.y - a.y
            val lenSq = segDx * segDx + segDy * segDy
            if (lenSq <= 0f) return@forEachAllEdges

            val t = ((point.x - a.x) * segDx + (point.y - a.y) * segDy) / lenSq
            if (t < 0f || t > 1f) return@forEachAllEdges

            val projX = a.x + t * segDx
            val projY = a.y + t * segDy
            val perpDist = hypot(point.x - projX, point.y - projY)

            if (perpDist <= maxPerp) {
                if (t < TAP_CORNER_DEADZONE_MIN || t > TAP_CORNER_DEADZONE_MAX) {
                    // Track nearest deadzone hit so dot corners never snap elsewhere.
                    if (perpDist < bestDist) {
                        rejectedByDeadzone = true
                    }
                    return@forEachAllEdges
                }
                if (perpDist < bestDist) {
                    secondDist = bestDist
                    bestDist = perpDist
                    bestEdge = edge
                    rejectedByDeadzone = false
                } else if (perpDist < secondDist) {
                    secondDist = perpDist
                }
            }
        }

        // Also check direct dot-intersection radius to be 100% certain dot taps are ignored.
        val cornerRadius = TAP_CORNER_DEADZONE_MIN * metrics.cellSpacing
        for (r in 0..state.size) {
            for (c in 0..state.size) {
                val dot = metrics.dotPoint(r, c)
                if (hypot(point.x - dot.x, point.y - dot.y) <= cornerRadius) {
                    return HitTestResult.None
                }
            }
        }

        if (rejectedByDeadzone) return HitTestResult.None
        val chosen = bestEdge ?: return HitTestResult.None
        if (secondDist - bestDist < ambiguityMargin) {
            return HitTestResult.None
        }
        // CRITICAL: Never redirect away from an already-claimed edge!
        return if (state.isEdgeClaimed(chosen.orientation, chosen.row, chosen.col)) {
            HitTestResult.BlockedClaimedEdge(chosen)
        } else {
            HitTestResult.ValidEdge(chosen)
        }
    }

    private inline fun forEachAllEdges(size: Int, block: (DotsEdgeMove) -> Unit) {
        forEachEdgeOfAxis(size, EdgeOrientation.HORIZONTAL, block)
        forEachEdgeOfAxis(size, EdgeOrientation.VERTICAL, block)
    }

    private inline fun forEachEdgeOfAxis(
        size: Int,
        axis: EdgeOrientation,
        block: (DotsEdgeMove) -> Unit,
    ) {
        when (axis) {
            EdgeOrientation.HORIZONTAL -> {
                for (r in 0..size) {
                    for (c in 0 until size) {
                        block(DotsEdgeMove(EdgeOrientation.HORIZONTAL, r, c))
                    }
                }
            }
            EdgeOrientation.VERTICAL -> {
                for (r in 0 until size) {
                    for (c in 0..size) {
                        block(DotsEdgeMove(EdgeOrientation.VERTICAL, r, c))
                    }
                }
            }
        }
    }
}
