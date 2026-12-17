// stands for persistent ui, meaning it always stays on screen

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component

fun render(graphics: GuiGraphicsExtractor, lines: List<*>) {
    val mc = Minecraft.getInstance()

    lines.forEachIndexed { i, line ->
        val component = if (line is Component) line else Component.literal(line.toString())
        val y = 2 + i * 10
        graphics.fill(2, y, mc.font.width(component) + 6, y + 10, 0x90505050.toInt())
        graphics.text(mc.font, component, 4, y + 1, 0xFFE0E0E0.toInt())
    }
}
