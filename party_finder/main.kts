@file:Dependencies(
    libraries = ["inventory_highlight", "cui"]
)

import net.minecraft.core.component.DataComponents

val name = "Party Finder"
var enabled by state { true }
cui.register(name, { enabled }) { enabled = !enabled }

val partySlots = (10..16) + (19..25) + (28..34)

inventory_highlight.register(
    name,
    whitelist = listOf("Party Finder"),
    color = { slot ->
        val lastLine = slot.item.get(DataComponents.LORE)?.lines()?.lastOrNull()?.string.orEmpty()

        if (slot.index in partySlots && slot.hasItem() && "Click to join!" !in lastLine) 0xFFFF0000.toInt()
        else null
    },
)
