package app.orcinus.shadow.core.model

/**
 * IDEX/IQEX (IMEX) parallel printing of the plates, as OrcaSlicer's PartPlate
 * keeps it: a plate prints in one of the modes the printer's table names
 * (imex_mode_names), "primary" ([PRIMARY]) for one carriage alone, and while
 * it prints in another, the bed is divided into zones the other tools copy or
 * mirror the primary tool's into.
 */
object Imex {
    /** kImexPrimaryMode of IMEXHelpers.hpp: the reserved, always present Primary mode. */
    const val PRIMARY = "primary"

    /** The plate's own mode in its settings (PartPlate::m_config), which round-trips through the 3MF. */
    const val PARALLEL_MODE = "imex_parallel_mode"
}

/**
 * ImexModeKind of IMEXHelpers.hpp: what a mode does, as the plate's mode icon
 * shows it (plate_imex_normal_mode, plate_imex_copy_mode, ...).
 */
enum class ImexModeKind {
    PRIMARY,
    COPY,
    MIRROR,
    CUSTOM,
}

/** A mode a plate can be set to (imex_plate_mode_choices()), and its icon. */
data class ImexModeChoice(val name: String, val kind: ImexModeKind)

/** ImexZoneKind of orca_engine_adapter.hpp: what a zone of PartPlate::render_imex_zones() is. */
enum class ImexZoneKind {
    /** A Copy tool's zone. */
    COPY,

    /** A Mirror tool's zone. */
    MIRROR,

    /** A carriage collision strip inside the primary zone. */
    COLLISION,

    /** The advisory band of imex_carriage_margin inside a strip. */
    MARGIN,
}

/** ImexVizTheme of PrintConfig.hpp: the colours render_imex_zones() draws the zones in (imex_viz_theme). */
enum class ImexVizTheme {
    STANDARD,
    DEUTERANOPIA,
    TRITANOPIA,
    HIGH_CONTRAST,
}

/**
 * A zone a plate in [mode] shows (PartPlate::calc_imex_zones()): its kind and
 * its triangles on the plate, from the plate's origin.
 */
data class ImexZone(val mode: String, val kind: ImexZoneKind, val triangles: List<Point2>)

/** PartPlate::get_imex_mode(): the plate's own mode, Primary when it sets none. */
fun ModelSettings.imexMode(): String = values[Imex.PARALLEL_MODE]?.takeIf { it.isNotEmpty() } ?: Imex.PRIMARY

/**
 * PartPlate::set_imex_mode(): Primary erases the key, which lets the process
 * preset's mode reach the slicer; another mode is written.
 */
fun ModelSettings.withImexMode(mode: String): ModelSettings =
    if (mode.isEmpty() || mode == Imex.PRIMARY) ModelSettings(values - Imex.PARALLEL_MODE) else ModelSettings(values + (Imex.PARALLEL_MODE to mode))

/**
 * PartPlate::get_effective_imex_mode(): the plate's own mode takes priority
 * over the process preset's ([processMode]), which a plate on Primary prints in.
 */
fun ModelSettings.effectiveImexMode(processMode: String): String {
    val own = imexMode()
    return if (own != Imex.PRIMARY) own else processMode.ifEmpty { Imex.PRIMARY }
}

/**
 * Plater::select_plate_by_hover_id()'s left click on the plate's mode icon:
 * the mode after the plate's own among [choices], the first once the plate's
 * is not among them.
 */
fun List<ImexModeChoice>.nextImexMode(current: String): String? {
    if (isEmpty()) return null
    val index = indexOfFirst { it.name == current }
    return this[if (index < 0) 0 else (index + 1) % size].name
}

/**
 * The RichMessageDialog Plater's on_action_slice_plate() and
 * on_action_slice_all() show before they slice: the concerns of the plates in
 * a parallel IDEX/IQEX mode (collect_imex_warnings()), for "Slice all" when
 * [all], else for the current plate alone.
 */
data class ImexSliceWarning(val all: Boolean, val plates: List<ImexPlateWarnings>)

/** The concerns of the plate numbered [plate], from 1. */
data class ImexPlateWarnings(val plate: Int, val warnings: List<String>)
