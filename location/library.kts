import com.github.noamm9.utils.location.LocationUtils

val world: String
    get() = LocationUtils.world?.name ?: "-"
