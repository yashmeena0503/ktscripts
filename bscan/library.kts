// stands for block scan

import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.BlockPos
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.util.Mth
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3
import net.minecraft.world.phys.AABB
import foo.starred.kontext.abstraction.client.extension.mainThread
import foo.starred.parallax.api.primitives.ParallaxBox
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.sin

data class BlockConfig(val group: String, val priority: Int)

data class Angle(
    val yaw: Float,
    val pitch: Float,
    val location: Vec3,
    val centerScore: Double,
)

class Target(
    val pos: BlockPos,
    var identifier: String,
    var group: String,
    var priority: Int,
    val angles: MutableList<Angle> = mutableListOf(),
    var angleDiff: Double = 999999.0,
    var eyeDistSq: Double = 0.0,
    var minedTicks: Int = 0,
    var hasArrived: Boolean = false,
    var targetAngle: Angle? = null,
)

class Bscan {
    var enabled = false
        private set

    // optionally change these before start()
    var scanStep = 1.37f
    var scanRange = 4.5
    var edgeMargin = 0.15
    var maxTargetDist = 5.5
    var maxMinedTicks = 150
    var ignoreTicks = 100

    private var configs: Map<String, BlockConfig> = emptyMap()

    private var lastCachedPos: BlockPos? = null
    private val worldMap = HashMap<BlockPos, Target>()
    private val ignored = HashMap<BlockPos, Int>()

    private var dominantGroup: String? = null
    private var lastValidDominantGroup: String? = null
    private var currentTarget: Target? = null
    private var sortedTargets: List<Target> = emptyList()
    private var nextTargetAllowed = 0
    private var ticks = 0

    private val scanner = Executors.newSingleThreadExecutor { r ->
        Thread(r, "block-scan").apply { isDaemon = true }
    }

    fun setGroups(groups: Map<String, BlockConfig>) { configs = groups }

    fun start() {
        if (enabled) return
        enabled = true
        clearState()
        val mc = Minecraft.getInstance()
        val pos = mc.player?.blockPosition() ?: return
        lastCachedPos = pos
        scheduleScan(mc, pos)
    }

    fun stop() {
        if (!enabled) return
        enabled = false
        clearState()
    }

    fun current(): Target? = currentTarget
    fun targets(): List<Target> = sortedTargets
    fun dominant(): String? = dominantGroup
    fun dominantOrLast(): String? = dominantGroup ?: lastValidDominantGroup

    private fun clearState() {
        worldMap.clear()
        ignored.clear()
        dominantGroup = null
        lastValidDominantGroup = null
        currentTarget = null
        sortedTargets = emptyList()
        lastCachedPos = null
        nextTargetAllowed = 0
    }

    private fun scheduleScan(mc: Minecraft, pos: BlockPos) {
        val level = mc.level ?: return
        val player = mc.player ?: return
        val eye = player.eyePosition

        scanner.submit {
            try {
                val newMap = doScan(level, eye, player)
                mainThread {
                    if (!enabled) return@mainThread
                    worldMap.clear()
                    worldMap.putAll(newMap)
                    computeDominant(level)
                }
            } catch (_: Throwable) {
                // swallow, scan thread must stay alive
            }
        }
    }

    private fun doScan(level: Level, eye: Vec3, player: LocalPlayer): Map<BlockPos, Target> {
        val out = HashMap<BlockPos, Target>()
        val step = scanStep

        var yaw = -180f
        while (yaw <= 180f) {
            var pitch = 90f
            while (pitch >= -90f) {
                val hit = raycast(level, eye, yaw, pitch, scanRange, player)
                if (hit != null) {
                    val pos = hit.blockPos
                    val cfg = configs[blockId(level.getBlockState(pos))]
                    if (cfg != null) {
                        val loc = hit.location
                        val fx = (loc.x - pos.x).toFloat()
                        val fy = (loc.y - pos.y).toFloat()
                        val fz = (loc.z - pos.z).toFloat()

                        val dx = minOf(fx, 1f - fx)
                        val dy = minOf(fy, 1f - fy)
                        val dz = minOf(fz, 1f - fz)

                        // sorted[0] = face we hit, sorted[1] = nearest edge on that face
                        val sorted = floatArrayOf(dx, dy, dz).also { it.sort() }
                        val centerScore = sorted[1]

                        if (centerScore >= edgeMargin) {
                            val ang = Angle(yaw, pitch, loc, centerScore.toDouble())
                            val existing = out[pos]
                            if (existing == null) {
                                out[pos] = Target(
                                    pos = pos,
                                    identifier = blockId(level.getBlockState(pos)),
                                    group = cfg.group,
                                    priority = cfg.priority,
                                ).also { it.angles.add(ang) }
                            } else {
                                existing.angles.add(ang)
                            }
                        }
                    }
                }
                pitch -= step
            }
            yaw += step
        }
        return out
    }

    private fun raycast(
        level: Level, from: Vec3, yaw: Float, pitch: Float, range: Double, player: LocalPlayer,
    ): BlockHitResult? {
        val dir = dirFromRot(yaw, pitch)
        val to = from.add(dir.scale(range))
        val ctx = ClipContext(from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player)
        val hit = level.clip(ctx)
        return if (hit.type == HitResult.Type.BLOCK) hit else null
    }

    private fun dirFromRot(yaw: Float, pitch: Float): Vec3 {
        val yr = Math.toRadians(yaw.toDouble())
        val pr = Math.toRadians(pitch.toDouble())
        val f = cos(-yr - Math.PI)
        val f1 = sin(-yr - Math.PI)
        val f2 = -cos(-pr)
        val f3 = sin(-pr)
        return Vec3(f1 * f2, f3, f * f2)
    }

    private fun blockId(state: BlockState): String =
        BuiltInRegistries.BLOCK.getKey(state.block).toString()

    private fun computeDominant(level: Level) {
        val counts = HashMap<String, Int>()
        for (pos in worldMap.keys) {
            val cfg = configs[blockId(level.getBlockState(pos))] ?: continue
            counts[cfg.group] = (counts[cfg.group] ?: 0) + 1
        }

        var bestGroup: String? = null
        var bestCount = 0
        for ((g, c) in counts) if (c > bestCount) { bestCount = c; bestGroup = g }

        if (bestGroup != null && bestGroup != dominantGroup) {
            dominantGroup = bestGroup
            lastValidDominantGroup = bestGroup
        } else if (bestGroup == null) {
            dominantGroup = null
        }
    }

    fun tick() {
        if (!enabled) return
        val mc = Minecraft.getInstance()
        val player = mc.player ?: return
        val level = mc.level ?: return

        ticks++

        val pos = player.blockPosition()
        if (pos != lastCachedPos) {
            lastCachedPos = pos
            scheduleScan(mc, pos)
        }

        if (ticks % 2 == 0) computeDominant(level)

        // validate current target
        val cur = currentTarget
        if (cur != null) {
            val cfg = configs[blockId(level.getBlockState(cur.pos))]
            val invalid = cfg == null
                || (ignored[cur.pos]?.let { ticks < it } ?: false)

            if (invalid) {
                currentTarget = null
                nextTargetAllowed = ticks + 2
            } else {
                val eye = player.eyePosition
                val dx = cur.pos.x + 0.5 - eye.x
                val dy = cur.pos.y + 0.5 - eye.y
                val dz = cur.pos.z + 0.5 - eye.z
                val distSq = dx * dx + dy * dy + dz * dz

                if (distSq > maxTargetDist * maxTargetDist) {
                    currentTarget = null
                    nextTargetAllowed = ticks + 2
                } else {
                    cur.minedTicks++
                    if (cur.minedTicks >= maxMinedTicks) {
                        ignored[cur.pos] = ticks + ignoreTicks
                        currentTarget = null
                        nextTargetAllowed = ticks + 2
                    }
                }
            }
        }

        // arrival latch
        val cur2 = currentTarget
        val ang = cur2?.targetAngle
        if (cur2 != null && ang != null && !cur2.hasArrived) {
            val dyaw = Mth.wrapDegrees(ang.yaw - player.yRot)
            val dpitch = ang.pitch - player.xRot
            if (dyaw * dyaw + dpitch * dpitch < 0.36) cur2.hasArrived = true
        }

        if (currentTarget == null && ticks >= nextTargetAllowed) pickTarget(player, level)
    }

    private fun pickTarget(player: LocalPlayer, level: Level) {
        val eye = player.eyePosition
        val candidates = ArrayList<Target>(worldMap.size)

        for ((pos, t) in worldMap) {
            if (ignored[pos]?.let { ticks < it } ?: false) continue

            val id = blockId(level.getBlockState(pos))
            val cfg = configs[id] ?: continue

            val dx = pos.x + 0.5 - eye.x
            val dy = pos.y + 0.5 - eye.y
            val dz = pos.z + 0.5 - eye.z
            t.eyeDistSq = dx * dx + dy * dy + dz * dz
            t.priority = cfg.priority
            t.group = cfg.group
            t.identifier = id

            var minDiff = 999999.0
            for (a in t.angles) {
                val dyaw = Mth.wrapDegrees(a.yaw - player.yRot)
                val dpitch = a.pitch - player.xRot
                val d = (dyaw * dyaw + dpitch * dpitch).toDouble()
                if (d < minDiff) minDiff = d
            }
            t.angleDiff = minDiff
            candidates.add(t)
        }

        candidates.sortWith(compareBy({ it.priority }, { it.angleDiff * it.eyeDistSq }))
        sortedTargets = candidates

        val best = candidates.firstOrNull() ?: return
        best.minedTicks = 0
        best.hasArrived = false
        best.targetAngle = pickAngle(best)
        currentTarget = best
    }

    private fun pickAngle(t: Target): Angle? {
        if (t.angles.isEmpty()) return null
        val total = t.angles.sumOf { it.centerScore }
        if (total <= 0.0) return t.angles.first()
        val r = Math.random() * total
        var acc = 0.0
        for (a in t.angles) { acc += a.centerScore; if (r <= acc) return a }
        return t.angles.last()
    }

    fun onBlockChange(old: BlockState, new: BlockState, pos: BlockPos) {
        if (!enabled) return
        val oldIsOre = configs[blockId(old)] != null
        val newIsOre = configs[blockId(new)] != null

        if (oldIsOre && !newIsOre) {
            // ore was mined, drop cache entry + clear target
            worldMap.remove(pos)
            if (currentTarget?.pos == pos) {
                currentTarget = null
                nextTargetAllowed = ticks + 2
            }
        } else if (!oldIsOre && newIsOre) {
            // respawn, force rescan next tick
            lastCachedPos = null
        } else if (oldIsOre && newIsOre && blockId(old) != blockId(new) && currentTarget?.pos == pos) {
            // current target turned into a different ore (example mithril to titanium)
            // ignore it for 5 ticks so pickTarget moves on
            ignored[pos.immutable()] = ticks + 5
            currentTarget = null
            nextTargetAllowed = ticks + 2
        }
    }
}

// instantiate

val instance = Bscan()

on<TickEvent.Client.End> { instance.tick() }

on<BlockEvent> { instance.onBlockChange(old, new, pos) }

on<WorldRenderEvent.Last> {
    if (!instance.enabled) return@on
    val cur = instance.current()
    for (t in instance.targets()) {
        val box = AABB(
            t.pos.x.toDouble(), t.pos.y.toDouble(), t.pos.z.toDouble(),
            t.pos.x + 1.0, t.pos.y + 1.0, t.pos.z + 1.0,
        )
        if (t === cur) {
            ParallaxBox.frame(box, 0xFF00FF00.toInt(), width = 10.0f)
        } else {
            ParallaxBox.frame(box, 0xFFFF00FF.toInt(), width = 2.0f)
        }
    }
}
