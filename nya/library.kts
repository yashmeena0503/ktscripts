import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import foo.starred.kontext.abstraction.client.extension.mainThread
import foo.starred.ktscript.api.lifecycle.singleton.impl.KTScriptSingletons
import java.util.concurrent.atomic.AtomicReference
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.ItemStack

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

fun nameOf(obj: Any): String = obj.javaClass.name.substringAfterLast('.')

// cuts a string to "max" characters and adds "..." if its longer
fun truncate(text: String, max: Int = 27): String =
    if (text.length <= max) text else text.take(max) + "..."

fun state(text: String, on: Boolean): Component =
    Component.literal(text).withStyle(if (on) ChatFormatting.GREEN else ChatFormatting.RED)

fun ItemStack.getCustomIdOrNull(): String? =
    get(DataComponents.CUSTOM_DATA)
    ?.copyTag()
    ?.getString("id")
    ?.orElse(null)
