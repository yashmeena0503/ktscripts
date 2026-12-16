@file:Dependencies(
    libraries = ["cui", "rotation", "location"]
)

import net.minecraft.client.Minecraft
import foo.starred.kommand.scopes.KommandCommandScope
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import com.mojang.brigadier.CommandDispatcher
import foo.starred.kontext.abstraction.client.extension.mainThread

val name = "Debug"
var enabled by state { false }
cui.register(name, { enabled }) { enabled = !enabled }

val commands = KommandCommandScope<FabricClientCommandSource>()
commands.command("nya") {
    "rotation".then {
        "yawpitch".then {
            float("yaw").then {
                float("pitch") {
                    rotation.look(float("yaw"), float("pitch"))
                }
            }
        }
        "coords".then {
            double("x").then {
                double("y").then {
                    double("z") {
                        rotation.lookAt(double("x"), double("y"), double("z"))
                    }
                }
            }
        }
    }
}
// register on world join
ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ -> commands.register(dispatcher) }
// manual register, so you don't have to switch worlds after a reload
mainThread {
    ClientCommands.getActiveDispatcher()?.let { commands.register(it) }
    val tree = Minecraft.getInstance().connection?.commands as CommandDispatcher<FabricClientCommandSource>?
    tree?.let { commands.register(it) }
}

on<GuiEvent.Render.Any.Post> {
    if (!enabled) return@on
    val mc = Minecraft.getInstance()
    val level = mc.level ?: return@on
    val lines = listOf(
        "Entities: ${level.entitiesForRendering().count()}",
        "World: ${location.world}"
    )

    lines.forEachIndexed { i, line ->
        val y = 2 + i * 10
        graphics.fill(2, y, mc.font.width(line) + 6, y + 10, 0x90505050.toInt())
        graphics.text(mc.font, line, 4, y + 1, 0xFFE0E0E0.toInt())
    }
}
