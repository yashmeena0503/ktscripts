@file:Dependencies(
    libraries = ["inventory_highlight", "cui"]
)

import net.minecraft.client.Minecraft
import net.minecraft.core.component.DataComponents
import net.minecraft.world.inventory.Slot

val name = "Party Finder"
var enabled by state { true }
cui.register(name, { enabled }) { enabled = !enabled }

val partySlots = (10..16) + (19..25) + (28..34)

val adg = Regex("""\badg\b""", RegexOption.IGNORE_CASE)
val time = Regex("""(?:(?<=\bsub\s?)|(?<!\d)(?=(?:[1-9])(?::?[0-5][\dxX])))([1-9])(?::?([0-5])[\dxX])?(?!\d)""")

fun lore(slot: Slot) = slot.item.get(DataComponents.LORE)?.lines()?.map { it.string }.orEmpty()
fun third(slot: Slot) = lore(slot).getOrNull(2).orEmpty()

inventory_highlight.register(
    name,
    whitelist = listOf("Party Finder"),
    color = { slot ->
        when {
            slot.index !in partySlots || !slot.hasItem() -> null
            "Click to join!" !in lore(slot).lastOrNull().orEmpty() -> 0xFFFF0000.toInt()
            adg.containsMatchIn(third(slot)) -> 0xFF0000FF.toInt()
            else -> 0xFF00FF00.toInt()
        }
    },
    label = { slot ->
        if (slot.index !in partySlots) null
        else time.find(third(slot))?.let { it.groupValues[1] + it.groupValues[2] }
    },
)
