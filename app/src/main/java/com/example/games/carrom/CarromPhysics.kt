package com.example.games.carrom

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure-Kotlin deterministic fixed-timestep 2D Carrom physics engine.
 * - Fixed dt = 1/120s with adaptive sub-stepping to prevent high-speed tunneling.
 * - Exact elastic/restitution impulse resolution between circles and board cushions.
 * - Soft-lip corner pocket capture.
 * - Hard 8.0s safety timeout so shots always terminate deterministically.
 */
object CarromPhysics {
    const val FIXED_DT = 1.0 / 120.0
    const val FRAME_STRIDE = 2 // 60 Hz recorded playback frames
    const val POCKET_SHRINK_STEPS = 22 // ~183ms shrink at 120 Hz
    const val MAX_SIM_SECONDS = 8.0
    const val COIN_RESTITUTION = 0.85
    const val WALL_RESTITUTION = 0.72
    const val FRICTION_DECEL = 0.38
    const val STOP_EPSILON = 0.012
    const val MAX_SHOT_SPEED = 1.15
    const val MIN_SHOT_SPEED = 0.24
    const val MAX_SUBSTEP_DISPLACEMENT = CarromGeometry.COIN_RADIUS * 0.28

    private const val MASS_COIN = 1.0
    private const val MASS_STRIKER = 2.0

    data class SimulationResult(
        val finalPieces: List<CarromPiece>,
        val pocketedEvents: List<CarromPocketEvent>,
        val touchedAnyCoin: Boolean,
        val frames: List<CarromShotFrame>,
        val playbackEvents: List<CarromPlaybackEvent>,
        val elapsedSeconds: Double,
    )

    /**
     * Generates the standard concentric Carrom pack:
     * 1 Red Queen at center, 6 coins in inner ring, 12 coins in outer ring (9 White, 9 Black).
     */
    fun createInitialPieces(includeQueen: Boolean): List<CarromPiece> {
        val list = mutableListOf<CarromPiece>()
        val c = CarromGeometry.CENTER
        val r = CarromGeometry.COIN_RADIUS
        val innerDist = r * 2.05
        val outerDist = r * 4.02

        if (includeQueen) {
            list.add(CarromPiece(CarromGeometry.QUEEN_ID, CarromCoinType.QUEEN, c, c))
        }

        var whiteCount = 0
        var blackCount = 0
        var nextId = 1

        // Inner ring of 6 coins (alternating white/black -> 3 W, 3 B)
        for (i in 0 until 6) {
            val angle = i * (PI / 3.0)
            val isWhite = i % 2 == 0
            val type = if (isWhite) {
                whiteCount++; CarromCoinType.WHITE
            } else {
                blackCount++; CarromCoinType.BLACK
            }
            list.add(
                CarromPiece(
                    id = nextId++,
                    type = type,
                    x = c + innerDist * cos(angle),
                    y = c + innerDist * sin(angle),
                )
            )
        }

        // Outer ring of 12 coins (alternating -> 6 W, 6 B)
        for (i in 0 until 12) {
            val angle = i * (PI / 6.0) + (PI / 12.0)
            val isWhite = if (i % 2 == 0 && whiteCount < 9) true else if (blackCount >= 9) true else false
            val type = if (isWhite) {
                whiteCount++; CarromCoinType.WHITE
            } else {
                blackCount++; CarromCoinType.BLACK
            }
            list.add(
                CarromPiece(
                    id = nextId++,
                    type = type,
                    x = c + outerDist * cos(angle),
                    y = c + outerDist * sin(angle),
                )
            )
        }

        val strikerPos = CarromGeometry.baselinePoint(0, 0.5)
        list.add(CarromPiece(CarromGeometry.STRIKER_ID, CarromCoinType.STRIKER, strikerPos.first, strikerPos.second))
        return list
    }

    /**
     * Checks whether placing the striker at (x, y) overlaps any active coin on the board.
     */
    fun isStrikerOverlapping(pieces: List<CarromPiece>, x: Double, y: Double): Boolean {
        val sr = CarromGeometry.STRIKER_RADIUS
        for (p in pieces) {
            if (p.pocketed || p.type == CarromCoinType.STRIKER) continue
            val minDist = sr + p.radius - 0.0005
            if (hypot(p.x - x, p.y - y) < minDist) return true
        }
        return false
    }

    /**
     * Finds a valid respawn spot for a returned coin (or Queen) at center;
     * if occupied, spirals along the line behind center toward the given baseline side.
     */
    fun findRespawnPosition(
        pieces: List<CarromPiece>,
        towardsBaselineSide: Int,
        coinRadius: Double = CarromGeometry.COIN_RADIUS,
    ): Pair<Double, Double> {
        val cx = CarromGeometry.CENTER
        val cy = CarromGeometry.CENTER
        if (!overlapsAnyActive(pieces, cx, cy, coinRadius)) return Pair(cx, cy)

        val (nx, ny) = CarromGeometry.inwardNormal(towardsBaselineSide)
        // Line away from next shooter (opposite inward normal is behind center towards shooter)
        val backX = -nx
        val backY = -ny
        val step = coinRadius * 2.08
        for (k in 1..12) {
            val px = (cx + backX * step * k).coerceIn(CarromGeometry.BOARD_MIN + coinRadius, CarromGeometry.BOARD_MAX - coinRadius)
            val py = (cy + backY * step * k).coerceIn(CarromGeometry.BOARD_MIN + coinRadius, CarromGeometry.BOARD_MAX - coinRadius)
            if (!overlapsAnyActive(pieces, px, py, coinRadius)) return Pair(px, py)
        }
        // Fallback radial spiral search
        for (ring in 1..8) {
            val dist = coinRadius * 2.1 * ring
            for (s in 0 until 16) {
                val a = s * (2.0 * PI / 16.0)
                val px = (cx + dist * cos(a)).coerceIn(CarromGeometry.BOARD_MIN + coinRadius, CarromGeometry.BOARD_MAX - coinRadius)
                val py = (cy + dist * sin(a)).coerceIn(CarromGeometry.BOARD_MIN + coinRadius, CarromGeometry.BOARD_MAX - coinRadius)
                if (!overlapsAnyActive(pieces, px, py, coinRadius)) return Pair(px, py)
            }
        }
        return Pair(cx, cy)
    }

    private fun overlapsAnyActive(pieces: List<CarromPiece>, x: Double, y: Double, radius: Double): Boolean {
        for (p in pieces) {
            if (p.pocketed || p.type == CarromCoinType.STRIKER) continue
            if (hypot(p.x - x, p.y - y) < p.radius + radius + 0.001) return true
        }
        return false
    }

    private class SimBody(
        val id: Int,
        val type: CarromCoinType,
        var x: Double,
        var y: Double,
        var vx: Double,
        var vy: Double,
        var pocketed: Boolean,
        val radius: Double,
        val invMass: Double,
        var pocketedAtStep: Int = -1,
    )

    /**
     * Simulates a full Carrom shot deterministically until all pieces come to rest
     * or MAX_SIM_SECONDS elapses.
     */
    fun simulateShot(
        initialPieces: List<CarromPiece>,
        strikerX: Double,
        strikerY: Double,
        dirX: Double,
        dirY: Double,
        power: Double,
        recordFrames: Boolean = true,
    ): SimulationResult {
        val norm = hypot(dirX, dirY).coerceAtLeast(1e-9)
        val ux = dirX / norm
        val uy = dirY / norm
        val clampedPower = power.coerceIn(0.05, 1.0)
        val speed = MIN_SHOT_SPEED + clampedPower * (MAX_SHOT_SPEED - MIN_SHOT_SPEED)

        return simulateWithSpeed(
            initialPieces = initialPieces,
            strikerX = strikerX,
            strikerY = strikerY,
            vx0 = ux * speed,
            vy0 = uy * speed,
            recordFrames = recordFrames,
        )
    }

    /**
     * Low-level deterministic simulator accepting explicit initial striker velocity
     * (useful for anti-tunneling unit tests and energy-conservation verification).
     */
    fun simulateWithSpeed(
        initialPieces: List<CarromPiece>,
        strikerX: Double,
        strikerY: Double,
        vx0: Double,
        vy0: Double,
        recordFrames: Boolean = true,
    ): SimulationResult {
        val bodies = initialPieces.map { p ->
            if (p.type == CarromCoinType.STRIKER) {
                SimBody(
                    id = p.id,
                    type = p.type,
                    x = strikerX,
                    y = strikerY,
                    vx = vx0,
                    vy = vy0,
                    pocketed = false,
                    radius = p.radius,
                    invMass = 1.0 / MASS_STRIKER,
                )
            } else {
                SimBody(
                    id = p.id,
                    type = p.type,
                    x = p.x,
                    y = p.y,
                    vx = 0.0,
                    vy = 0.0,
                    pocketed = p.pocketed,
                    radius = p.radius,
                    invMass = 1.0 / MASS_COIN,
                )
            }
        }

        val pocketEvents = mutableListOf<CarromPocketEvent>()
        val playbackEvents = mutableListOf<CarromPlaybackEvent>()
        val frames = if (recordFrames) mutableListOf<CarromShotFrame>() else mutableListOf()
        var touchedAnyCoin = false
        var elapsed = 0.0
        var stepIndex = 0
        val maxSteps = (MAX_SIM_SECONDS / FIXED_DT).toInt()
        var lastCoinSoundStep = -10
        var lastWallSoundStep = -10

        if (recordFrames) {
            frames.add(snapshotBodies(bodies, stepIndex, 0.0))
        }

        while (stepIndex < maxSteps) {
            var maxSpeed = 0.0
            for (b in bodies) {
                if (b.pocketed) continue
                val s = hypot(b.vx, b.vy)
                if (s > maxSpeed) maxSpeed = s
            }
            if (maxSpeed < STOP_EPSILON) break

            val subSteps = ((maxSpeed * FIXED_DT) / MAX_SUBSTEP_DISPLACEMENT).toInt().coerceAtLeast(1)
            val subDt = FIXED_DT / subSteps

            repeat(subSteps) {
                // 1. Advance positions
                for (b in bodies) {
                    if (b.pocketed) continue
                    b.x += b.vx * subDt
                    b.y += b.vy * subDt
                }

                // 2. Check pockets (soft lip capture)
                for (b in bodies) {
                    if (b.pocketed) continue
                    for (pIdx in CarromGeometry.POCKETS.indices) {
                        val (px, py) = CarromGeometry.POCKETS[pIdx]
                        val d = hypot(b.x - px, b.y - py)
                        if (d < CarromGeometry.POCKET_CAPTURE_DIST) {
                            b.pocketed = true
                            b.pocketedAtStep = stepIndex
                            b.vx = 0.0
                            b.vy = 0.0
                            b.x = px
                            b.y = py
                            pocketEvents.add(CarromPocketEvent(b.id, b.type, pIdx))
                            if (recordFrames) {
                                val evtType = when (b.type) {
                                    CarromCoinType.STRIKER -> CarromPlaybackEventType.POCKET_FOUL
                                    CarromCoinType.QUEEN -> CarromPlaybackEventType.POCKET_QUEEN
                                    else -> CarromPlaybackEventType.POCKET_COIN
                                }
                                playbackEvents.add(
                                    CarromPlaybackEvent(
                                        frameIndex = frames.size,
                                        type = evtType,
                                        intensity = 0.9,
                                    ),
                                )
                            }
                            break
                        }
                    }
                }

                // 3. Cushion wall bounces
                for (b in bodies) {
                    if (b.pocketed) continue
                    val minBound = CarromGeometry.BOARD_MIN + b.radius
                    val maxBound = CarromGeometry.BOARD_MAX - b.radius
                    var wallHitSpeed = 0.0
                    if (b.x < minBound) {
                        b.x = minBound
                        if (b.vx < 0) {
                            wallHitSpeed = maxOf(wallHitSpeed, abs(b.vx))
                            b.vx = -b.vx * WALL_RESTITUTION
                        }
                    } else if (b.x > maxBound) {
                        b.x = maxBound
                        if (b.vx > 0) {
                            wallHitSpeed = maxOf(wallHitSpeed, abs(b.vx))
                            b.vx = -b.vx * WALL_RESTITUTION
                        }
                    }
                    if (b.y < minBound) {
                        b.y = minBound
                        if (b.vy < 0) {
                            wallHitSpeed = maxOf(wallHitSpeed, abs(b.vy))
                            b.vy = -b.vy * WALL_RESTITUTION
                        }
                    } else if (b.y > maxBound) {
                        b.y = maxBound
                        if (b.vy > 0) {
                            wallHitSpeed = maxOf(wallHitSpeed, abs(b.vy))
                            b.vy = -b.vy * WALL_RESTITUTION
                        }
                    }
                    if (recordFrames && wallHitSpeed > 0.08 && stepIndex - lastWallSoundStep >= 6) {
                        lastWallSoundStep = stepIndex
                        playbackEvents.add(
                            CarromPlaybackEvent(
                                frameIndex = frames.size,
                                type = CarromPlaybackEventType.WALL_HIT,
                                intensity = (wallHitSpeed / MAX_SHOT_SPEED).coerceIn(0.2, 0.9),
                            ),
                        )
                    }
                }

                // 4. Pairwise circle-circle collisions
                val count = bodies.size
                for (i in 0 until count) {
                    val a = bodies[i]
                    if (a.pocketed) continue
                    for (j in i + 1 until count) {
                        val b = bodies[j]
                        if (b.pocketed) continue
                        val dx = b.x - a.x
                        val dy = b.y - a.y
                        val distSq = dx * dx + dy * dy
                        val minDist = a.radius + b.radius
                        if (distSq < minDist * minDist) {
                            val dist = sqrt(distSq).coerceAtLeast(1e-9)
                            val nx = dx / dist
                            val ny = dy / dist
                            val overlap = minDist - dist

                            val totalInvMass = a.invMass + b.invMass
                            val sepA = overlap * (a.invMass / totalInvMass)
                            val sepB = overlap * (b.invMass / totalInvMass)
                            a.x -= nx * sepA
                            a.y -= ny * sepA
                            b.x += nx * sepB
                            b.y += ny * sepB

                            if (a.type == CarromCoinType.STRIKER || b.type == CarromCoinType.STRIKER) {
                                touchedAnyCoin = true
                            }

                            val rvx = b.vx - a.vx
                            val rvy = b.vy - a.vy
                            val velAlongNormal = rvx * nx + rvy * ny
                            if (velAlongNormal < 0.0) {
                                val jImpulse = -(1.0 + COIN_RESTITUTION) * velAlongNormal / totalInvMass
                                val ix = jImpulse * nx
                                val iy = jImpulse * ny
                                a.vx -= ix * a.invMass
                                a.vy -= iy * a.invMass
                                b.vx += ix * b.invMass
                                b.vy += iy * b.invMass

                                if (recordFrames && abs(velAlongNormal) > 0.06 && stepIndex - lastCoinSoundStep >= 4) {
                                    lastCoinSoundStep = stepIndex
                                    val isStrikerInvolved = a.type == CarromCoinType.STRIKER || b.type == CarromCoinType.STRIKER
                                    playbackEvents.add(
                                        CarromPlaybackEvent(
                                            frameIndex = frames.size,
                                            type = if (isStrikerInvolved) CarromPlaybackEventType.STRIKER_HIT else CarromPlaybackEventType.COIN_HIT,
                                            intensity = (abs(velAlongNormal) / MAX_SHOT_SPEED).coerceIn(0.2, 1.0),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Apply surface friction once per fixed step
            val decel = FRICTION_DECEL * FIXED_DT
            for (b in bodies) {
                if (b.pocketed) continue
                val s = hypot(b.vx, b.vy)
                if (s <= decel || s < STOP_EPSILON) {
                    b.vx = 0.0
                    b.vy = 0.0
                } else {
                    val scale = (s - decel) / s
                    b.vx *= scale
                    b.vy *= scale
                }
            }

            stepIndex++
            elapsed += FIXED_DT

            // Capture animation frame at 60 FPS (every 2 fixed steps)
            if (recordFrames && stepIndex % FRAME_STRIDE == 0) {
                frames.add(snapshotBodies(bodies, stepIndex, elapsed))
            }
        }

        // If any piece was pocketed near the very end, record tail shrink frames (~180ms)
        if (recordFrames) {
            val latestPocketStep = bodies.filter { it.pocketedAtStep >= 0 }.maxOfOrNull { it.pocketedAtStep } ?: -1
            if (latestPocketStep >= 0) {
                val targetStep = latestPocketStep + POCKET_SHRINK_STEPS
                while (stepIndex < targetStep) {
                    stepIndex += FRAME_STRIDE
                    elapsed += FIXED_DT * FRAME_STRIDE
                    frames.add(snapshotBodies(bodies, stepIndex, elapsed))
                }
            }
        }

        // Stop any residual drift after safety cap
        val finalPieces = bodies.map { b ->
            CarromPiece(
                id = b.id,
                type = b.type,
                x = round4(b.x),
                y = round4(b.y),
                vx = 0.0,
                vy = 0.0,
                pocketed = b.pocketed,
            )
        }

        if (recordFrames) {
            val finalSnapshot = snapshotBodies(bodies, stepIndex + POCKET_SHRINK_STEPS, elapsed)
            if (frames.isNotEmpty() && finalSnapshot.timeSec <= frames.last().timeSec) {
                frames[frames.lastIndex] = finalSnapshot.copy(timeSec = frames.last().timeSec)
            } else {
                frames.add(finalSnapshot)
            }
        }

        val maxFrameIdx = (frames.size - 1).coerceAtLeast(0)
        val clampedEvents = playbackEvents.map { it.copy(frameIndex = it.frameIndex.coerceIn(0, maxFrameIdx)) }

        return SimulationResult(
            finalPieces = finalPieces,
            pocketedEvents = pocketEvents,
            touchedAnyCoin = touchedAnyCoin,
            frames = frames,
            playbackEvents = clampedEvents,
            elapsedSeconds = elapsed,
        )
    }

    private fun snapshotBodies(bodies: List<SimBody>, currentStep: Int, elapsedSec: Double): CarromShotFrame =
        CarromShotFrame(
            timeSec = round4(elapsedSec),
            pieces = bodies.map { b ->
                val shrink = if (b.pocketedAtStep >= 0) {
                    val age = (currentStep - b.pocketedAtStep).coerceAtLeast(0)
                    (1.0 - age.toDouble() / POCKET_SHRINK_STEPS.toDouble()).coerceIn(0.0, 1.0)
                } else {
                    1.0
                }
                val alpha = if (b.pocketedAtStep >= 0) shrink else 1.0
                CarromPieceSnapshot(
                    id = b.id,
                    x = round4(b.x),
                    y = round4(b.y),
                    pocketed = b.pocketed && shrink <= 0.001,
                    scale = round4(shrink),
                    alpha = round4(alpha),
                )
            },
        )

    private fun round4(v: Double): Double =
        if (abs(v) < 1e-6) 0.0 else kotlin.math.round(v * 10000.0) / 10000.0
}
