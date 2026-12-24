package com.example.games.shologuti

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SholoGutiLayoutTest {

    @Test
    fun all37NodesAndBeadsStayUnclippedAcrossAllTargetViewports() {
        val viewports = listOf(
            320f to 640f,
            360f to 780f,
            412f to 915f,
            720f to 1280f,
            1080f to 2400f,
        )

        assertEquals(37, SholoTopology.nodes.size)

        for ((w, h) in viewports) {
            for (rotated in listOf(false, true)) {
                val metrics = SholoBoardMetrics.fromCanvas(
                    width = w,
                    height = h,
                    rotate180 = rotated,
                )
                val bevelAndShadowAllowance = metrics.beadRadius * 0.2f
                val boardLeft = (w - metrics.boardVisualWidth) * 0.5f
                val boardRight = boardLeft + metrics.boardVisualWidth
                val boardTop = (h - metrics.boardVisualHeight) * 0.5f
                val boardBottom = boardTop + metrics.boardVisualHeight

                assertTrue("boardLeft >= 0 for ${w}x${h}", boardLeft >= -0.5f)
                assertTrue("boardRight <= w for ${w}x${h}", boardRight <= w + 0.5f)
                assertTrue("boardTop >= 0 for ${w}x${h}", boardTop >= -0.5f)
                assertTrue("boardBottom <= h for ${w}x${h}", boardBottom <= h + 0.5f)
                assertTrue("safeEdgeMargin > beadRadius for ${w}x${h}", metrics.safeEdgeMargin > metrics.beadRadius)

                for (node in SholoTopology.nodes) {
                    val (nx, ny) = metrics.nodeCenter(node.id)
                    assertTrue(
                        "node ${node.id} left unclipped on ${w}x${h} rot=$rotated",
                        nx - metrics.beadRadius - bevelAndShadowAllowance >= boardLeft,
                    )
                    assertTrue(
                        "node ${node.id} right unclipped on ${w}x${h} rot=$rotated",
                        nx + metrics.beadRadius + bevelAndShadowAllowance <= boardRight,
                    )
                    assertTrue(
                        "node ${node.id} top unclipped on ${w}x${h} rot=$rotated",
                        ny - metrics.beadRadius - bevelAndShadowAllowance >= boardTop,
                    )
                    assertTrue(
                        "node ${node.id} bottom unclipped on ${w}x${h} rot=$rotated",
                        ny + metrics.beadRadius + bevelAndShadowAllowance <= boardBottom,
                    )
                }
            }
        }
    }
}
