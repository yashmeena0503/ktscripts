@file:Dependencies(
    libraries = ["cui", "pui", "nya", "bscan", "rotation"]
)

import net.minecraft.client.Minecraft
import com.mojang.blaze3d.platform.InputConstants
import ktscript.scripts.bscan.BlockConfig
import ktscript.scripts.bscan.Target
import ktscript.scripts.bscan.Angle
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import foo.starred.kontext.abstraction.client.extension.mainThread

val name = "Mining"
var enabled by state { false }
cui.register(name, { enabled }) { enabled = !enabled }

val mc = Minecraft.getInstance()
var active = false
val groupTitanium = "titanium"
val groupMithril3 = "mithril3"
val groupMithril2 = "mithril2"
val testGroups = mapOf(
    "minecraft:polished_diorite" to BlockConfig(groupTitanium, 1),
    "minecraft:light_blue_wool" to BlockConfig(groupMithril3, 2),
    "minecraft:prismarine" to BlockConfig(groupMithril2, 3),
    "minecraft:dark_prismarine" to BlockConfig(groupMithril2, 3),
    "minecraft:prismarine_bricks" to BlockConfig(groupMithril2, 3),
)
var lastLookTarget: Target? = null
var lastLookAngle: Angle? = null

fun startScan() {
    bscan.instance.setGroups(testGroups)
    bscan.instance.start()
    mc.options.keyAttack.setDown(true)
}
fun stopScan() {
    bscan.instance.stop()
    rotation.stop()
    lastLookTarget = null
    lastLookAngle = null
    mc.options.keyAttack.setDown(false)
}

on<InputEvent.Keyboard.Press> {
    if (!enabled) return@on
    if (keyEvent.key() == InputConstants.KEY_G) {
        active = !active
        if (active) startScan() else stopScan()
    }
}

fun serverInterrupted() = mainThread {
    if (!active) return@mainThread
    nya.chat("server interrupted", "mining")
    active = false
    stopScan()
}
on<PacketEvent.Receive, ClientboundPlayerRotationPacket> { serverInterrupted() }
on<PacketEvent.Receive, ClientboundPlayerPositionPacket> { serverInterrupted() }

on<TickEvent.Client.End> {
    if (!active) return@on
    val cur = bscan.instance.current() ?: return@on
    val ang = cur.targetAngle ?: return@on
    if (cur !== lastLookTarget || ang !== lastLookAngle) {
        lastLookTarget = cur
        lastLookAngle = ang
        rotation.look(ang.yaw, ang.pitch)
    }
}

on<GuiEvent.Render.Any.Post> {
    if (!enabled) return@on
    val cur = bscan.instance.current()
    val totalAngles = bscan.instance.targets().sumOf { it.angles.size }
    val header = listOf(
        nya.state("Mining", active),
        "targets: ${bscan.instance.targets().size}",
        "rays: $totalAngles",
        "dominant: ${bscan.instance.dominantOrLast() ?: "-"}",
    )
    val currentLines = cur?.let {
        val distance = kotlin.math.sqrt(it.eyeDistSq)
        listOf(
            "",
            "position: ${it.pos.x}, ${it.pos.y}, ${it.pos.z}",
            "id: ${it.identifier}",
            "group: ${it.group}, priority: ${it.priority}",
            "distance: %.1f".format(distance),
            "mined ticks: ${it.minedTicks}",
            "has arrived: ${it.hasArrived}",
            "angles: ${it.angles.size}",
        )
    } ?: listOf("cur: -")
    pui.render(graphics, header + currentLines)
}

unload {
    stopScan()
}
