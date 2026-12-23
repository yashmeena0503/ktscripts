@file:Dependencies(
    libraries = ["rotation", "cui", "nya", "pui"]
)

import kotlin.math.*
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.util.Mth
import net.minecraft.world.entity.monster.Creeper
import net.minecraft.world.level.ClipContext
import net.minecraft.world.phys.EntityHitResult
import net.minecraft.world.phys.HitResult

val name = "Ghost"
var enabled by state { false }
cui.register(name, { enabled }) { enabled = !enabled }
var areaOnly = true
var active = false
val mc = Minecraft.getInstance()
val ghostY = 76 // only account for ghosts that are standing on the flat area
var ghostCount = 0
// entity_id to time the entity was clicked/ignored at
// because of high ping we cache the entities we have clicked
// or also ignore them if we can't reach or click them under a certain threshold
// and remove them after n miliseconds, below in code
val ignored = mutableMapOf<Int, Long>()
var target: Creeper? = null
var lockedAt = 0L
var aimPitch = 0f
var aimYawOffset = 0f
// each random yaw/pitch moves at-most 1/4 of the range from the last one
// so if the min and max are 5 and -5, the range is 10, so the max increment at once can be 2.5
// example 5 -> 2.5 -> 0 -> -2.5 -> -5.0 (not increments of exactly 2.5 but at MAX 2.5)
// because otherwise u go from 5 to -5 which is weird
fun drift(last: Float, min: Float, max: Float): Float {
    val step = (max - min) / 4
    return (last + (Math.random().toFloat() * 2f - 1f) * step).coerceIn(min, max)
}
// how long a ghost must exist before we "see" it, mimicing human reaction time for noticing respawns
var reactionMs = 400L
// pause between stopping in front of ghost and left clicking it
var attackDelayMs = 150L
var stoppedAt = 0L
// stand idle after a click before moving onto new target
var clickDelayMs = 200L
var resumeAt = 0L
// after turning more than fov degrees or smth, hold still before walking/clicking
// simulating flicks behind you
// so like when you turn outside ur fov u gotta look and register whatever is in front of you before acting
var turnDelayMs = 150L
// max offset for when you turn uh more than fov
// simulates uh, well when you turn around obv u don't look straight at ur enemy
// this offsets ur aim so its just a regular turn
var wideTurnYawOffset = 45f
var wideTurn = false
var turnedAt = 0L
// how close to the ghost should you stop, should be <3 else ur out of hitrange
var stopDistance = 2.5
var coastTicks = 2.0
// full horizontal cone in degrees, ghosts inside it are prioritized when picking targets
var targetFov = 110f
val firstSeen = mutableMapOf<Int, Long>() // entity_id to spawn-noticed time

// corners (169, 41) and (117, 98)
fun inArea(c: Creeper) = !areaOnly || (c.blockX in 117..169 && c.blockZ in 41..98)

fun ghosts() = mc.level?.entitiesForRendering()
    ?.filterIsInstance<Creeper>()
    ?.filter { it.isAlive && it.blockY == ghostY && inArea(it) }
    .orEmpty()

// long raycast from the player's eye to the ghost's center
// if the first block hit is closer than the ghost, the ghost is behind a wall
fun isBehindWall(target: Creeper): Boolean {
    val player = mc.player ?: return true
    val eye = player.getEyePosition()
    val center = target.boundingBox.center
    val hit = mc.level?.clip(
        ClipContext(
            eye,
            center,
            ClipContext.Block.OUTLINE,
            ClipContext.Fluid.NONE,
            player
        )
    ) ?: return false
    return hit.type == HitResult.Type.BLOCK &&
        hit.location.distanceTo(eye) < eye.distanceTo(center) - 0.2 // 0.2 is tolerance
}

fun release() {
    mc.options.keyUp.setDown(false)
    rotation.stop()
}

fun stop() {
    release()
    target = null
}

on<TickEvent.Client.End> {
    if (!enabled || !active) return@on
    val found = ghosts()
    ghostCount = found.size
    val player = mc.player ?: return@on
    val now = System.currentTimeMillis()
    ignored.values.removeIf { now > it }
    // prune only on despawn, so a ghost knocked off ghostY isn't "new" again
    firstSeen.keys.removeIf { mc.level?.getEntity(it) == null }
    found.forEach { firstSeen.putIfAbsent(it.id, now) }
    if (now < resumeAt) return@on release()
    fun noticed(c: Creeper) = firstSeen[c.id]?.let { now - it >= reactionMs } == true
    fun yawTo(c: Creeper) = Math.toDegrees(atan2(c.z - player.z, c.x - player.x)).toFloat() - 90f
    fun inFov(c: Creeper) = abs(Mth.wrapDegrees(yawTo(c) - player.yRot)) <= targetFov / 2
    target?.let {
        if (!it.isAlive || !inArea(it)) target = null
        else if (now - lockedAt > 4000) { // can't reach or hit it
            ignored[it.id] = now + 5000
            target = null
        }
    }
    // target stays persistent while its under or 10 blocks further away
    // otherwise if there is another ghost more nearby, target = this nearby ghost
    // ghosts in fov are targetted first, if non only then closest ghost is picked
    val current = target
    if (current == null || player.distanceToSqr(current) > 100.0) {
        val visible = found.filter { noticed(it) && it.id !in ignored && !isBehindWall(it) }
        visible
            .filter { inFov(it) }
            .ifEmpty { visible }
            .minByOrNull { player.distanceToSqr(it) }
            // also stops the current target from resetting its own 4s timeout
            ?.takeIf { current == null || player.distanceToSqr(it) < player.distanceToSqr(current) }
            ?.let {
                target = it
                lockedAt = now
                stoppedAt = 0L
                wideTurn = !inFov(it)
                turnedAt = 0L
                aimPitch = drift(aimPitch, 4f, 13f)
                // NOTE the offset for yaw is here and also below in code
                val range = if (wideTurn) wideTurnYawOffset else 5f
                aimYawOffset = drift(aimYawOffset, -range, range)
            }
    }
    val locked = target ?: return@on release()
    val dist = hypot(locked.x - player.x, locked.z - player.z)
    val yaw = yawTo(locked)
    rotation.look(yaw + aimYawOffset, aimPitch)
    if (wideTurn) {
        if (turnedAt == 0L && abs(Mth.wrapDegrees(yaw + aimYawOffset - player.yRot)) < 5f) turnedAt = now
        if (turnedAt == 0L || now - turnedAt < turnDelayMs) return@on mc.options.keyUp.setDown(false)
        wideTurn = false
        // NOTE second place for yaw offset
        // correct back to target
        aimYawOffset = drift(0f, -5f, 5f)
    }
    // a wide stop radius instead of an exact point, sliding past it still should leave the mob in reach
    // speed toward the ghost, used to predict the slide after releasing W
    val v = player.deltaMovement
    val closing = (v.x * (locked.x - player.x) + v.z * (locked.z - player.z)) / max(dist, 0.1)
    val inRange = dist - max(closing, 0.0) * coastTicks <= stopDistance
    val facing = abs(Mth.wrapDegrees(yaw - player.yRot)) < 45f
    mc.options.keyUp.setDown(!inRange && facing)
    if (!inRange || !facing) stoppedAt = 0L
    else if (stoppedAt == 0L) stoppedAt = now

    val hit = (mc.hitResult as? EntityHitResult)?.entity as? Creeper ?: return@on
    if (hit.id in ignored || !inArea(hit) || !noticed(hit)) return@on
    if (hit.id == locked.id && (stoppedAt == 0L || now - stoppedAt < attackDelayMs)) return@on
    ignored[hit.id] = now + 500
    resumeAt = now + clickDelayMs
    KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString()))
    // hitting a different ghost on the way is a free click, the lock stays
    if (hit.id == locked.id) target = null
}

on<InputEvent.Keyboard.Press> {
    if (!enabled) return@on

    if (keyEvent.key() == InputConstants.KEY_G) {
        active = !active
        if (!active) stop()
    }
}

on<GuiEvent.Render.Any.Post> {
    if (!enabled) return@on
    val header = listOf(
        nya.state(name, active),
        "ghosts: $ghostCount",
    )
    pui.render(graphics, header)
}

unload { stop() }
