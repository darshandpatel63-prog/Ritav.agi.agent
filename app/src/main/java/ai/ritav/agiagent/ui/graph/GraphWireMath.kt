package ai.ritav.agiagent.ui.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import ai.ritav.agiagent.domain.AgentNode
import ai.ritav.agiagent.domain.AgentPort
import ai.ritav.agiagent.domain.PortType
import ai.ritav.agiagent.security.SecurityEngine
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure geometry, Bezier curve, hit-testing, magnetic snapping, and Scissors intersection math
 * for the Pro-Max Blueprint Visual Agent Graph Engine.
 */
object GraphWireMath {
    const val NODE_WIDTH_DP = 252f
    const val NODE_HEIGHT_DP = 188f
    const val GRID_SNAP_DP = 24f

    data class CubicBezier(
        val p0: Offset,
        val c1: Offset,
        val c2: Offset,
        val p3: Offset
    )

    data class MagneticSnapResult(
        val targetNode: AgentNode,
        val targetPort: AgentPort,
        val screenAnchor: Offset,
        val isCompatible: Boolean,
        val distancePx: Float
    )

    fun snapValue(v: Float, gridDp: Float = GRID_SNAP_DP): Float {
        return (v / gridDp).roundToInt() * gridDp
    }

    /**
     * Computes exact world-space anchor (in dp) for a port socket on a node card.
     * Input ports sit along the left edge; Output ports sit along the right edge.
     */
    fun portWorldAnchorDp(node: AgentNode, port: AgentPort): Offset {
        val list = if (port.isInput) node.inputPorts else node.outputPorts
        val idx = list.indexOfFirst { it.id == port.id }.coerceAtLeast(0)
        val anchorX = if (port.isInput) node.x + 6f else node.x + NODE_WIDTH_DP - 6f
        val anchorY = node.y + 92f + idx * 25f
        return Offset(anchorX, anchorY)
    }

    fun portWorldAnchorByIdDp(node: AgentNode, portId: String, isInput: Boolean): Offset {
        val list = if (isInput) node.inputPorts else node.outputPorts
        val port = list.firstOrNull { it.id == portId } ?: list.firstOrNull()
        return if (port != null) {
            portWorldAnchorDp(node, port)
        } else {
            Offset(
                x = if (isInput) node.x + 6f else node.x + NODE_WIDTH_DP - 6f,
                y = node.y + 102f
            )
        }
    }

    fun worldDpToScreenPx(worldDp: Offset, panPx: Offset, zoom: Float, density: Float): Offset {
        return Offset(
            x = worldDp.x * density * zoom + panPx.x,
            y = worldDp.y * density * zoom + panPx.y
        )
    }

    fun screenPxToWorldDp(screenPx: Offset, panPx: Offset, zoom: Float, density: Float): Offset {
        val scale = (density * zoom).coerceAtLeast(0.01f)
        return Offset(
            x = (screenPx.x - panPx.x) / scale,
            y = (screenPx.y - panPx.y) / scale
        )
    }

    /**
     * Adaptive Unreal-Blueprint style horizontal S-curve.
     * Handles both left-to-right forward wires and right-to-left loop-back wires smoothly.
     */
    fun buildWireCubic(start: Offset, end: Offset): CubicBezier {
        val dx = end.x - start.x
        val dy = end.y - start.y
        val handle = if (dx >= 0f) {
            (dx * 0.48f).coerceIn(52f, 240f)
        } else {
            (abs(dx) * 0.35f + abs(dy) * 0.25f + 78f).coerceIn(84f, 260f)
        }
        return CubicBezier(
            p0 = start,
            c1 = Offset(start.x + handle, start.y),
            c2 = Offset(end.x - handle, end.y),
            p3 = end
        )
    }

    fun samplePoint(cubic: CubicBezier, t: Float): Offset {
        val u = 1f - t
        val tt = t * t
        val uu = u * u
        val uuu = uu * u
        val ttt = tt * t
        val x = uuu * cubic.p0.x + 3f * uu * t * cubic.c1.x + 3f * u * tt * cubic.c2.x + ttt * cubic.p3.x
        val y = uuu * cubic.p0.y + 3f * uu * t * cubic.c1.y + 3f * u * tt * cubic.c2.y + ttt * cubic.p3.y
        return Offset(x, y)
    }

    fun sampleTangent(cubic: CubicBezier, t: Float): Offset {
        val u = 1f - t
        val dx = 3f * u * u * (cubic.c1.x - cubic.p0.x) +
            6f * u * t * (cubic.c2.x - cubic.c1.x) +
            3f * t * t * (cubic.p3.x - cubic.c2.x)
        val dy = 3f * u * u * (cubic.c1.y - cubic.p0.y) +
            6f * u * t * (cubic.c2.y - cubic.c1.y) +
            3f * t * t * (cubic.p3.y - cubic.c2.y)
        val len = hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(0.001f)
        return Offset(dx / len, dy / len)
    }

    /**
     * Shortest distance (in px) from a tap point to a cubic Bezier curve.
     */
    fun distanceToCubicPx(tap: Offset, cubic: CubicBezier, segments: Int = 26): Float {
        var minDist = Float.MAX_VALUE
        var prev = cubic.p0
        for (i in 1..segments) {
            val curr = samplePoint(cubic, i.toFloat() / segments.toFloat())
            val d = distancePointToSegment(tap, prev, curr)
            if (d < minDist) minDist = d
            prev = curr
        }
        return minDist
    }

    /**
     * Returns true if a swipe segment [cutA, cutB] slices across the cubic Bezier wire.
     */
    fun segmentIntersectsCubic(cutA: Offset, cutB: Offset, cubic: CubicBezier, segments: Int = 24): Boolean {
        var prev = cubic.p0
        for (i in 1..segments) {
            val curr = samplePoint(cubic, i.toFloat() / segments.toFloat())
            if (segmentsIntersect(cutA, cutB, prev, curr)) return true
            prev = curr
        }
        return false
    }

    /**
     * Finds the nearest Input port within magnetic snap radius during live drag-to-wire.
     */
    fun findMagneticSnapTarget(
        pointerScreenPx: Offset,
        sourceNodeId: String,
        sourcePortType: PortType,
        agents: List<AgentNode>,
        panPx: Offset,
        zoom: Float,
        density: Float,
        snapRadiusDp: Float = 46f
    ): MagneticSnapResult? {
        val snapRadiusPx = snapRadiusDp * density
        var best: MagneticSnapResult? = null
        for (node in agents) {
            if (node.id == sourceNodeId) continue
            for (inPort in node.inputPorts) {
                val anchorScreen = worldDpToScreenPx(
                    worldDp = portWorldAnchorDp(node, inPort),
                    panPx = panPx,
                    zoom = zoom,
                    density = density
                )
                val dist = hypot((pointerScreenPx.x - anchorScreen.x).toDouble(), (pointerScreenPx.y - anchorScreen.y).toDouble()).toFloat()
                if (dist <= snapRadiusPx && (best == null || dist < best.distancePx)) {
                    best = MagneticSnapResult(
                        targetNode = node,
                        targetPort = inPort,
                        screenAnchor = anchorScreen,
                        isCompatible = SecurityEngine.arePortsCompatible(sourcePortType, inPort.type),
                        distancePx = dist
                    )
                }
            }
        }
        return best
    }

    fun nodeRectScreenPx(node: AgentNode, panPx: Offset, zoom: Float, density: Float): Rect {
        val topLeft = worldDpToScreenPx(Offset(node.x, node.y), panPx, zoom, density)
        val bottomRight = worldDpToScreenPx(Offset(node.x + NODE_WIDTH_DP, node.y + NODE_HEIGHT_DP), panPx, zoom, density)
        return Rect(topLeft, bottomRight)
    }

    private fun distancePointToSegment(p: Offset, a: Offset, b: Offset): Float {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val abLenSq = abx * abx + aby * aby
        if (abLenSq < 0.0001f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / abLenSq).coerceIn(0f, 1f)
        val projX = a.x + t * abx
        val projY = a.y + t * aby
        return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
    }

    private fun segmentsIntersect(p1: Offset, p2: Offset, p3: Offset, p4: Offset): Boolean {
        val d1 = cross(p3, p4, p1)
        val d2 = cross(p3, p4, p2)
        val d3 = cross(p1, p2, p3)
        val d4 = cross(p1, p2, p4)
        if (((d1 > 0f && d2 < 0f) || (d1 < 0f && d2 > 0f)) &&
            ((d3 > 0f && d4 < 0f) || (d3 < 0f && d4 > 0f))
        ) return true
        return (d1 == 0f && onSegment(p3, p4, p1)) ||
            (d2 == 0f && onSegment(p3, p4, p2)) ||
            (d3 == 0f && onSegment(p1, p2, p3)) ||
            (d4 == 0f && onSegment(p1, p2, p4))
    }

    private fun cross(a: Offset, b: Offset, c: Offset): Float {
        return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
    }

    private fun onSegment(a: Offset, b: Offset, p: Offset): Boolean {
        return p.x >= min(a.x, b.x) - 0.5f && p.x <= max(a.x, b.x) + 0.5f &&
            p.y >= min(a.y, b.y) - 0.5f && p.y <= max(a.y, b.y) + 0.5f
    }
}
