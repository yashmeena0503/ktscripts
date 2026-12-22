import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.world.inventory.Slot

object InventoryHighlight {
    class Rule(
        val screen: (AbstractContainerScreen<*>) -> Boolean,
        val color: (Slot) -> Int?,
        val label: (Slot) -> String?
    )
    val rules = LinkedHashMap<String, Rule>()
    fun unregister(name: String) = rules.remove(name)
}

fun register(
    name: String,
    whitelist: List<String>? = null,
    blacklist: List<String>? = null,
    screen: (AbstractContainerScreen<*>) -> Boolean = { true },
    color: (Slot) -> Int? = { null },
    label: (Slot) -> String? = { null }
) {
    InventoryHighlight.rules[name] = InventoryHighlight.Rule({ s ->
        val t = s.title.string
        (whitelist?.any { t.endsWith(it, true) } ?: true) &&
        (blacklist?.none { t.endsWith(it, true) } ?: true) && screen(s)
    }, color, label)
}

on<GuiEvent.Slots.Render.Any.Pre> {
    val screen = Minecraft.getInstance().gui.screen() as? AbstractContainerScreen<*> ?: return@on
    val color = InventoryHighlight.rules.values.firstNotNullOfOrNull { if (it.screen(screen)) it.color(slot) else null } ?: return@on
    graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color)
}

on<GuiEvent.Slots.Render.Any.Post> {
    val screen = Minecraft.getInstance().gui.screen() as? AbstractContainerScreen<*> ?: return@on
    val text = InventoryHighlight.rules.values.firstNotNullOfOrNull { if (it.screen(screen)) it.label(slot) else null } ?: return@on
    val font = Minecraft.getInstance().font
    graphics.text(font, text, slot.x + 17 - font.width(text), slot.y + 9, 0xFFFFFFFF.toInt(), true)
}
