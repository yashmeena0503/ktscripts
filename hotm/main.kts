@file:Dependencies(
    libraries = ["inventory_highlight", "cui"]
)

import net.minecraft.core.component.DataComponents

val name = "Hotm"
var enabled by state { false }
cui.register(name, { enabled }) { enabled = !enabled }

val levelRegex = Regex("""Level (\d+)""")

inventory_highlight.register(
    name,
    whitelist = listOf("Heart of the Mountain"),
    screen = { enabled },
    label = {
        it.item.get(DataComponents.LORE)?.lines()?.firstOrNull()?.string
            ?.let { line -> levelRegex.find(line)?.groupValues?.get(1) }
    }
)
