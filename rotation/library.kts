import net.minecraft.client.Minecraft
import net.minecraft.util.Mth
import kotlin.math.*

// tween: t is time 0..1, the result is how much of the turn is done
enum class Easing(val at: (Double) -> Double) {
    LINEAR  ({ t -> t }),
    SINE    ({ t -> (1 - cos(PI * t)) / 2 }),                   // slow, fast, slow
    MINJERK ({ t -> t * t * t * (10 - 15 * t + 6 * t * t) }),   // model of human reaching
    OUT     ({ t -> 1 - (1 - t).pow(3) }),                      // snap, then settle
    BACK    ({ t -> 1 + 2 * (t - 1).pow(3) + (t - 1).pow(2) }), // ~4% overshoot, then correct
}

var speed = 150.0 // average deg/s
var easing = Easing.OUT
var active = false
    private set

private var fromYaw    = 0f
private var fromPitch  = 0f
private var deltaYaw   = 0f
private var deltaPitch = 0f
private var startedAt  = 0L
private var seconds    = 0.0
private var curve      = Easing.SINE

fun look(yaw: Float, pitch: Float, ease: Easing = easing) {
    val player = Minecraft.getInstance().player ?: return
    curve = ease
    fromYaw = player.yRot
    fromPitch = player.xRot
    deltaYaw = Mth.wrapDegrees(yaw - fromYaw)
    deltaPitch = pitch.coerceIn(-90f, 90f) - fromPitch
    seconds = (hypot(deltaYaw, deltaPitch) / speed).coerceAtLeast(0.05)
    startedAt = System.nanoTime()
    active = true
}

fun lookAt(x: Double, y: Double, z: Double, ease: Easing = easing) {
    val player = Minecraft.getInstance().player ?: return
    val eye = player.eyePosition
    val dx = x - eye.x
    val dz = z - eye.z
    val flat = hypot(dx, dz)
    val yaw = if (flat < 0.1) player.yRot else Math.toDegrees(atan2(dz, dx)).toFloat() - 90f
    val pitch = -Math.toDegrees(atan2(y - eye.y, flat)).toFloat()
    look(yaw, pitch, ease)
}

fun update() {
    if (!active) return
    val player = Minecraft.getInstance().player ?: return
    val t = ((System.nanoTime() - startedAt) / 1e9 / seconds).coerceAtMost(1.0)
    val k = curve.at(t).toFloat()
    player.yRot = fromYaw + deltaYaw * k
    player.xRot = (fromPitch + deltaPitch * k).coerceIn(-90f, 90f)
    active = t < 1.0
}

fun stop() {
    active = false
}

// TODO: silent rotation
// TODO: callback and progress

// initialize

on<WorldRenderEvent.Last> { update() }
