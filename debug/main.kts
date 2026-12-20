@file:Dependencies(
    libraries = ["cui", "pui", "rotation", "location"]
)

import net.minecraft.client.Minecraft
import foo.starred.kommand.scopes.KommandCommandScope
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import com.mojang.brigadier.CommandDispatcher
import foo.starred.kontext.abstraction.client.extension.mainThread
import com.github.noamm9.utils.items.ItemUtils.skyblockId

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
    val held = mc.player?.mainHandItem
    val lines = listOf(
        "Entities: ${level.entitiesForRendering().count()}",
        "World: ${location.world}",
        "SkyblockId: ${held?.skyblockId?.ifEmpty { "none" } ?: "none"}",
    )
    pui.render(graphics, lines)
}
