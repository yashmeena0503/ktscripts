@file:Dependencies(
    libraries = ["cui"]
)

import foo.starred.parallax.api.primitives.ParallaxBox
import foo.starred.parallax.api.primitives.ParallaxLine
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.InteractionHand
import net.minecraft.world.item.component.SwingAnimation
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.AABB
import net.minecraft.world.phys.Vec3
import kotlin.math.abs

val name = "Gemstone Powder"
var enabled by state { false }
cui.register(name, { enabled }) { enabled = !enabled }

val mc = Minecraft.getInstance()
val color = 0xFFFF0000.toInt()
val chests = mutableSetOf<BlockPos>()
val ignored = mutableMapOf<BlockPos, Long>() // coord to expiry in ms

on<BlockEvent> {
    if (new.`is`(Blocks.CHEST)) chests.add(pos.immutable())
}

on<TickEvent.Client.End> {
    if (!enabled) return@on
    val player = mc.player ?: return@on
    if (mc.gui.screen() != null) return@on
    val level = mc.level ?: return@on
    val hit = mc.hitResult as? BlockHitResult ?: return@on
    val pos = hit.blockPos

    val now = System.currentTimeMillis()
    ignored.values.removeIf { it <= now }
    if (pos in ignored || !level.getBlockState(pos).`is`(Blocks.CHEST)) return@on

    mc.gameMode?.useItemOn(player, InteractionHand.MAIN_HAND, hit)
    player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false)
    ignored[pos] = now + 1000
}

on<WorldRenderEvent.Last> {
    if (!enabled) return@on
    val level = mc.level ?: return@on
    chests.removeIf { !level.getBlockState(it).`is`(Blocks.CHEST) }
    val me = mc.player?.blockPosition() ?: return@on
    for (pos in chests) {
        if (abs(pos.y - me.y) > 5 || abs(pos.x - me.x) > 40 || abs(pos.z - me.z) > 40) continue
        ParallaxBox.frame(AABB(pos), color, depth = false)
        ParallaxLine.tracer(Vec3.atCenterOf(pos).toVector3f(), color, depth = false)
    }
}
