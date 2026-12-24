import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import foo.starred.kontext.abstraction.client.extension.mainThread
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.ChatFormatting
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.entity.EquipmentSlot
import kotlin.math.abs

val name = "Farming"
val mc = Minecraft.getInstance()

// NOTE feel free to change these config

// false = presses A
// true = presses D
val useRight = false
// hold left click while enabled
// used for debugging
val holdLeft = false
// the amount of ticks (1 tick = 50ms, so 20 ticks = 1 second)
// to react in if you get watchdog'd ("react" here is just stopping completely for now)
val reactionTimeInTicks = 20

// NOTE config end

var enabled = false
// whether going backwards currently
// false = going left or right as configured
var goingBackwards = true
var stillTicks = 0 // ticks u have been standing still for
var lastX = 0.0
var lastZ = 0.0
// the hotbar slot that was selected when module was enabled
var startHotbar = 0
// the armor that was equpped when module was enabled
var startArmor = listOf<String>()
var stopDelayTicks = 0

fun takeArmorSnapshot(player: LocalPlayer) = listOf(
    EquipmentSlot.HEAD,
    EquipmentSlot.CHEST,
    EquipmentSlot.LEGS,
    EquipmentSlot.FEET,
).map {
    val stack = player.getItemBySlot(it)
    "${stack.item}|${stack.hoverName.string}"
}

fun stop() {
    mc.options.keyDown.isDown = false
    mc.options.keyLeft.isDown = false
    mc.options.keyRight.isDown = false
    if (holdLeft) mc.options.keyAttack.isDown = false
}

on<InputEvent.Keyboard.Press> {
    if (keyEvent.key() != InputConstants.KEY_G || !mc.mouseHandler.isMouseGrabbed) return@on
    enabled = !enabled
    stopDelayTicks = 0
    if (enabled) {
        goingBackwards = true
        stillTicks = 0
        if (holdLeft) mc.options.keyAttack.isDown = true
        mc.player?.let {
            startHotbar = it.inventory.selectedSlot
            startArmor = takeArmorSnapshot(it)
        }
    } else stop()
}

on<TickEvent.Client.Start> {
    if (!enabled) return@on
    if (mc.gui.screen() != null) {
        return@on
    }

    val player = mc.player ?: return@on

    if (stopDelayTicks > 0 && --stopDelayTicks == 0) {
        enabled = false
        stop()
        return@on
    }

    if (takeArmorSnapshot(player) != startArmor) {
        serverInterrupted("your armor got swapped!")
        return@on
    }
    else if (player.inventory.selectedSlot != startHotbar ) {
        serverInterrupted("your selected hotbar slot got changed!")
        return@on
    }
    else if (holdLeft && !mc.options.keyAttack.isDown) {
        serverInterrupted("left click got released!")
        return@on
    }
    // measure position change, 5 still ticks in a row = row end
    // a single still tick might happen on server lagback
    val moved = abs(player.x - lastX) + abs(player.z - lastZ) > 0.001
    lastX = player.x
    lastZ = player.z
    stillTicks = if (moved) 0 else stillTicks + 1
    if (stillTicks >= 5) {
        goingBackwards = !goingBackwards
        stillTicks = 0
    }

    val side = if (useRight) mc.options.keyRight else mc.options.keyLeft
    mc.options.keyDown.isDown = goingBackwards
    side.isDown = !goingBackwards
}

on<GuiEvent.Render.Any.Post> {
    val color = if (enabled) 0xFF55FF55 else 0xFFFF5555
    val x = 4
    val y = 4

    graphics.fill(x - 2, y - 2, x + mc.font.width(name) + 2, y + mc.font.lineHeight + 1, 0x90505050.toInt())
    graphics.text(mc.font, name, x, y, color.toInt())
}

fun chat(message: String, prefix: String? = null) {
    chat(Component.literal(message), prefix)
}
fun chat(message: Component, prefix: String? = null) {
    mainThread {
        val component = Component.empty().withStyle(ChatFormatting.GRAY)
        if (prefix != null) {
            component.append(Component.literal("[$prefix] ").withStyle(ChatFormatting.AQUA))
        }
        component.append(message)
        Minecraft.getInstance().player?.sendSystemMessage(component)
    }
}
fun serverInterrupted(reason: String? = "unknown") {
    mainThread {
        if (!enabled || stopDelayTicks > 0) return@mainThread
        chat("[AntiWatchDog] ${reason}", name)
        stopDelayTicks = reactionTimeInTicks
    }
}
on<PacketEvent.Receive, ClientboundPlayerRotationPacket> { serverInterrupted("you got rotated!") }
on<PacketEvent.Receive, ClientboundPlayerPositionPacket> { serverInterrupted("you got teleported!") }

unload {
    stop()
}
