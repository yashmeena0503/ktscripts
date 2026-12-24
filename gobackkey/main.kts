import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.Items

on<GuiEvent.Input.Key.Press> {
    if (keyEvent.key() != InputConstants.KEY_TAB) return@on
    val mc = Minecraft.getInstance()
    val player = mc.player ?: return@on
    val menu = player.containerMenu

    val back = menu.slots.dropLast(36).takeLast(9).firstOrNull {
        it.item.item == Items.ARROW && it.item.hoverName.string == "Go Back"
    } ?: return@on

    mc.gameMode?.handleContainerInput(menu.containerId, back.index, 0, ContainerInput.PICKUP, player)
    cancel()
}
