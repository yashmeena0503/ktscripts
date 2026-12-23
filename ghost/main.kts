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
var active = false
val mc = Minecraft.getInstance()
val ghostY = 76 // only account for ghosts that are standing on the flat area
var ghostCount = 0
// entity_id to time the entity was clicked at
// because of high ping we cache the entities we have clicked
// and remove them after n miliseconds, below in code
val clicked = mutableMapOf<Int, Long>()

fun ghosts() = mc.level?.entitiesForRendering()
    ?.filterIsInstance<Creeper>()
    ?.filter { it.isAlive && it.blockY == ghostY }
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
}

on<TickEvent.Client.End> {
    if (!enabled || !active) return@on
    val found = ghosts()
    ghostCount = found.size
    val player = mc.player ?: return@on
    val now = System.currentTimeMillis()
    clicked.values.removeIf { now - it > 500 } // remove after n miliseconds
    val target = found
        .filter { it.id !in clicked && !isBehindWall(it) }
        .minByOrNull { player.distanceToSqr(it) }
        ?: return@on release()
    val dx = target.x - player.x
    val dz = target.z - player.z
    val dist = hypot(dx, dz)
    val yaw = Math.toDegrees(atan2(dz, dx)).toFloat() - 90f
    // TODO vary pitch instead of constant 0
    rotation.look(yaw, 0f)
    // a wide stop radius instead of an exact point, sliding past it still should leave the mob in reach
    mc.options.keyUp.setDown(dist > 2.5 && abs(Mth.wrapDegrees(yaw - player.yRot)) < 45f)

    val hit = (mc.hitResult as? EntityHitResult)?.entity as? Creeper ?: return@on
    if (hit.id in clicked) return@on
    clicked[hit.id] = now
    KeyMapping.click(InputConstants.getKey(mc.options.keyAttack.saveString()))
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
