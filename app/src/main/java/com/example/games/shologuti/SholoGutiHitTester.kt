package com.example.games.shologuti

import kotlin.math.hypot
import kotlin.math.min

/**
 * Shared single-source-of-truth geometry for the 37-point Sholo Guti board.
 * Used identically by Canvas rendering and touch hit-testing.
 */
data class SholoBoardMetrics(
    val width: Float,
    val height: Float,
    val originX: Float,
    val originY: Float,
    val stepX: Float,
    val stepY: Float,
    val beadRadius: Float,
    val hitRadius: Float,
    val rotate180: Boolean = false,
    val cellStep: Float = min(stepX, stepY),
    val safeEdgeMargin: Float = cellStep * SAFE_EDGE_MARGIN_RATIO,
    val boardVisualWidth: Float = (SholoTopology.GRID_COLS - 1) * cellStep + 2f * safeEdgeMargin,
    val boardVisualHeight: Float = (SholoTopology.GRID_ROWS - 1) * cellStep + 2f * safeEdgeMargin,
) {
    fun nodeCenter(nodeId: Int): Pair<Float, Float> {
        val node = SholoTopology.node(nodeId)
        val col = if (rotate180) (SholoTopology.GRID_COLS - 1) - node.col else node.col
        val row = if (rotate180) (SholoTopology.GRID_ROWS - 1) - node.row else node.row
        return (originX + col * stepX) to (originY + row * stepY)
    }

    companion object {
        const val BEAD_RADIUS_RATIO = 0.30f
        const val SAFE_EDGE_MARGIN_RATIO = 0.62f
        const val HIT_RADIUS_MAX_STEP_RATIO = 0.46f

        fun fromCanvas(
            width: Float,
            height: Float,
            minHitRadiusPx: Float = 24f,
            horizontalPaddingDpPx: Float = 0f,
            verticalPaddingDpPx: Float = 0f,
            rotate180: Boolean = false,
            beadRadiusRatio: Float = BEAD_RADIUS_RATIO,
            safeEdgeMarginRatio: Float = SAFE_EDGE_MARGIN_RATIO,
            maxBeadRadiusPx: Float = Float.MAX_VALUE,
            minBeadRadiusPx: Float = 5.5f,
        ): SholoBoardMetrics {
            val colsSpan = (SholoTopology.GRID_COLS - 1).toFloat()
            val rowsSpan = (SholoTopology.GRID_ROWS - 1).toFloat()
            val availW = (width - horizontalPaddingDpPx * 2f).coerceAtLeast(40f)
            val availH = (height - verticalPaddingDpPx * 2f).coerceAtLeast(80f)

            val stepByWidth = availW / (colsSpan + 2f * safeEdgeMarginRatio)
            val stepByHeight = availH / (rowsSpan + 2f * safeEdgeMarginRatio)
            val cellStep = min(stepByWidth, stepByHeight)
            val safeEdgeMargin = cellStep * safeEdgeMarginRatio
            val gridW = colsSpan * cellStep
            val gridH = rowsSpan * cellStep
            val boardVisualWidth = gridW + 2f * safeEdgeMargin
            val boardVisualHeight = gridH + 2f * safeEdgeMargin

            val rawBeadRadius = cellStep * beadRadiusRatio
            val beadRadius = rawBeadRadius.coerceIn(minBeadRadiusPx.coerceAtMost(rawBeadRadius), maxBeadRadiusPx)
            // Keep touch targets generous while strictly preventing overlap between adjacent nodes.
            val hitRadius = min(cellStep * HIT_RADIUS_MAX_STEP_RATIO, maxOf(beadRadius * 1.55f, minHitRadiusPx))

            return SholoBoardMetrics(
                width = width,
                height = height,
                originX = (width - gridW) * 0.5f,
                originY = (height - gridH) * 0.5f,
                stepX = cellStep,
                stepY = cellStep,
                beadRadius = beadRadius,
                hitRadius = hitRadius,
                rotate180 = rotate180,
                cellStep = cellStep,
                safeEdgeMargin = safeEdgeMargin,
                boardVisualWidth = boardVisualWidth,
                boardVisualHeight = boardVisualHeight,
            )
        }
    }
}

sealed interface SholoHitResult {
    data class Node(val nodeId: Int) : SholoHitResult
    data object None : SholoHitResult
}

/**
 * Pure-Kotlin strict node hit-tester for Sholo Guti.
 * Returns the nearest node within hitRadius — never silently snaps across invalid nodes or enemies.
 */
object SholoGutiHitTester {
    fun hitTestNode(
        x: Float,
        y: Float,
        metrics: SholoBoardMetrics,
    ): SholoHitResult {
        var bestId = -1
        var bestDist = Float.MAX_VALUE
        for (node in SholoTopology.nodes) {
            val (nx, ny) = metrics.nodeCenter(node.id)
            val d = hypot(x - nx, y - ny)
            if (d <= metrics.hitRadius && d < bestDist) {
                bestDist = d
                bestId = node.id
            }
        }
        return if (bestId >= 0) SholoHitResult.Node(bestId) else SholoHitResult.None
    }

    /**
     * Resolves a human tap on a node against the currently selected node and legal moves.
     * Rejects enemy/empty invalid taps cleanly without snapping to another bead.
     */
    sealed interface TapAction {
        data class SelectNode(val nodeId: Int) : TapAction
        data class ExecuteMove(val move: SholoGutiMove) : TapAction
        data object ClearSelection : TapAction
        data object Blocked : TapAction
    }

    fun resolveTap(
        nodeId: Int,
        selectedNodeId: Int?,
        state: SholoGutiState,
        engine: SholoGutiEngine = SholoGutiEngine(),
    ): TapAction {
        val seat = state.currentSeatIndex
        val occupant = state.board.getOrNull(nodeId) ?: return TapAction.Blocked

        // While mid-chain, only jumps from activeChainNodeId are legal.
        val chainNode = state.activeChainNodeId
        if (chainNode != null) {
            val legalFromChain = engine.legalMovesFromNode(state, chainNode)
            val matching = legalFromChain.firstOrNull { move ->
                move is SholoGutiMove.Capture && move.to == nodeId
            }
            return if (matching != null) TapAction.ExecuteMove(matching) else TapAction.Blocked
        }

        // If a bead is already selected and user taps a legal destination, execute it.
        if (selectedNodeId != null) {
            val legalFromSelected = engine.legalMovesFromNode(state, selectedNodeId)
            val moveToTarget = legalFromSelected.firstOrNull { move ->
                when (move) {
                    is SholoGutiMove.Step -> move.to == nodeId
                    is SholoGutiMove.Capture -> move.to == nodeId
                    SholoGutiMove.EndChain -> false
                }
            }
            if (moveToTarget != null) return TapAction.ExecuteMove(moveToTarget)
            if (nodeId == selectedNodeId) return TapAction.ClearSelection
        }

        // Tapping own bead selects it if it has legal moves; otherwise rejects cleanly.
        if (occupant == seat) {
            val legalFromHere = engine.legalMovesFromNode(state, nodeId)
            return if (legalFromHere.isNotEmpty()) {
                TapAction.SelectNode(nodeId)
            } else {
                TapAction.Blocked
            }
        }

        return TapAction.Blocked
    }
}
