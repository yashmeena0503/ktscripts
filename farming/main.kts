import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import foo.starred.kontext.abstraction.client.extension.mainThread
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket
import net.minecraft.ChatFormatting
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

// NOTE config end

var enabled = false
// whether going backwards currently
// false = going left or right as configured
var goingBackwards = true
var stillTicks = 0 // ticks u have been standing still for
var lastX = 0.0
var lastZ = 0.0

fun stop() {
    mc.options.keyDown.isDown = false
    mc.options.keyLeft.isDown = false
    mc.options.keyRight.isDown = false
    if (holdLeft) mc.options.keyAttack.isDown = false
}

on<InputEvent.Keyboard.Press> {
    if (keyEvent.key() != InputConstants.KEY_G || !mc.mouseHandler.isMouseGrabbed) return@on
    enabled = !enabled
    if (enabled) {
        goingBackwards = true
        stillTicks = 0
    } else stop()
}

on<TickEvent.Client.Start> {
    if (!enabled) return@on
    val player = mc.player ?: return@on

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
    if (holdLeft) mc.options.keyAttack.isDown = true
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
fun serverInterrupted() {
    mainThread {
        if (!enabled) return@mainThread
        chat("server interrupted", name)
        enabled = false
        stop()
    }
}
on<PacketEvent.Receive, ClientboundPlayerRotationPacket> { serverInterrupted() }
on<PacketEvent.Receive, ClientboundPlayerPositionPacket> { serverInterrupted() }

unload {
    stop()
}
