@file:Dependencies(
    libraries = ["cui", "nya"]
)

import foo.starred.kontext.abstraction.client.extension.mainThread
import net.minecraft.client.Minecraft
import net.minecraft.network.protocol.game.ServerboundUseItemPacket
import net.minecraft.world.InteractionHand
import com.github.noamm9.utils.items.ItemUtils.skyblockId

var enabled by state { false }
cui.register("Fire Veil Overlay", { enabled }) { enabled = !enabled }

val mc = Minecraft.getInstance()
val ABILITY_MS = 5_000L
val READY_MS = 2_000L
val RADIUS = 3.5
var castAt = 0L
var cx = 0.0
var cy = 0.0
var cz = 0.0

on<PacketEvent.Send, ServerboundUseItemPacket> {
    if (!enabled || hand != InteractionHand.MAIN_HAND) return@on
    mainThread {
        val p = mc.player ?: return@mainThread
        val id = p.mainHandItem.skyblockId ?: return@mainThread
        if (id != "FIRE_VEIL_WAND") return@mainThread
        castAt = System.currentTimeMillis()
        cx = p.x
        cy = p.y + 0.02
        cz = p.z
    }
}

on<GuiEvent.Render.Any.Main> {
    if (!enabled || castAt == 0L) return@on
    val e = System.currentTimeMillis() - castAt
    val text = when {
        e <= ABILITY_MS -> "Fire Veil " + "%.1f".format((ABILITY_MS - e) / 1000.0) + "s"
        e <= ABILITY_MS + READY_MS -> "Fire Veil READY"
        else -> return@on
    }
    val x = (mc.window.guiScaledWidth - mc.font.width(text)) / 2
    graphics.text(mc.font, text, x, mc.window.guiScaledHeight / 2 + 20, 0xFFFFA500.toInt())
}
