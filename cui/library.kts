import com.mojang.blaze3d.platform.InputConstants
import foo.starred.cascade.screen.CascadeScreen
import foo.starred.cascade.events.impl.MouseEvent
import foo.starred.cascade.graphics.geometry.CascadeGeometricColor
import foo.starred.cascade.graphics.font.CascadeFonts
import foo.starred.cascade.primitives.impl.RectanglePrimitive.Companion.rectangle
import foo.starred.cascade.primitives.impl.TextPrimitive.Companion.text
import net.minecraft.network.chat.Component
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.Minecraft

class CuiEntry(
    val name: String,
    val isOn: () -> Boolean,
    val toggle: () -> Unit
)

val entries = LinkedHashMap<String, CuiEntry>()

fun register(name: String, isOn: () -> Boolean, toggle: () -> Unit) {
    entries[name] = CuiEntry(name, isOn, toggle)
}

class CuiScreen(entries: Collection<CuiEntry>) : CascadeScreen("Cui") {
    init {
        val window = Minecraft.getInstance().window
        val left = (window.guiScaledWidth - 112) / 2f
        val startY = 4f

        entries.forEachIndexed { i, entry ->
            val top = startY + i * 16f

            val box = rectangle {
                x = left
                y = top
                width = 112f
                height = 14f
            }

            val label = text {
                y = top + 3f
                text = Component.literal(entry.name)
                textSize = 8f
                shadow = true
            }
            label.x = left + (box.width - CascadeFonts.sans.width(entry.name, size = 8f)) / 2f

            fun refresh() {
                val on = entry.isOn()
                box.color = CascadeGeometricColor((
                    if (on) 0xCC1E7B34
                    else 0xCC7B1E1E
                ).toInt())
            }
            refresh()

            box.on<MouseEvent.Press> {
                if (button == InputConstants.MOUSE_BUTTON_LEFT) {
                    entry.toggle()
                    refresh()
                    cancel()
                }
            }

            scene.adopt(box)
            scene.adopt(label)
        }
    }
}

fun open() = CuiScreen(entries.values).open()

// instantiate

var currentScreen: Screen? = null
on<GuiEvent.Open.Any> { currentScreen = screen }
on<GuiEvent.Close.Any> {
    if (currentScreen === screen) currentScreen = null
}

on<InputEvent.Keyboard.Press> {
    if (keyEvent.key() == InputConstants.KEY_SEMICOLON) {
        val current = currentScreen
        if (current == null) open()
        else if (current is CuiScreen) current.onClose()
    }
}
