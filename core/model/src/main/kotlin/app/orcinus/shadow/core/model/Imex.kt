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

    /**
     * The plate's head to filament overrides in its settings (PartPlate::m_config):
     * "phys:slot,..." of the physical heads (from 0) and the filament slots (from 1).
     */
    const val HEAD_FILAMENT_MAP = "imex_head_filament_map"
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

/**
 * GCodeViewer::ImexMarkerPlan of a plate in [mode]: where the preview's
 * markers of the secondary carriages ([carriages]) stand from the primary's,
 * whose physical head is [primaryHead], and the toolhead boxes, [boxWidthX]
 * by [boxWidthY] (imex_nozzle_clearance_x and _y), each offset from its
 * nozzle by its box offsets. The terms are of the plate at the origin.
 */
data class ImexMarkerPlan(
    val mode: String,
    val primaryHead: Int,
    val primaryBoxOffsetX: Double,
    val primaryBoxOffsetY: Double,
    val boxWidthX: Double,
    val boxWidthY: Double,
    val carriages: List<ImexCarriage>,
)

/**
 * ImexMarkerPlan::Carriage: a secondary carriage, its physical [head], and on
 * each axis whether it mirrors the primary (term - pos) or tracks it
 * (pos + term).
 */
data class ImexCarriage(
    val head: Int,
    val mirrorX: Boolean,
    val mirrorY: Boolean,
    val xTerm: Double,
    val yTerm: Double,
    val boxOffsetX: Double,
    val boxOffsetY: Double,
)

/**
 * A ghost PartPlate::calc_imex_ghosts() bakes for every copy of a plate in
 * [mode]: the secondary [head] and imex_head_transform() of it on the plate at
 * the origin, which stands before the copy's own transformation.
 */
data class ImexGhostHead(val mode: String, val head: Int, val transform: Transform3)

/**
 * parse_imex_head_filament_map(): the overrides of [value], the filament slot
 * (from 1) of each physical head (from 0); a token it cannot read is left out.
 */
fun parseImexHeadFilamentMap(value: String): Map<Int, Int> {
    val result = sortedMapOf<Int, Int>()
    for (raw in value.split(',')) {
        val token = raw.trim()
        if (token.isEmpty()) continue
        val colon = token.indexOf(':')
        if (colon < 0) continue
        val phys = token.substring(0, colon).trim().toIntOrNull() ?: continue
        val slot = token.substring(colon + 1).trim().toIntOrNull() ?: continue
        // Same absolute sanity cap parse_imex_active_tools applies to its own physical index.
        if (phys in 0 until MAXIMUM_EXTRUDER_NUMBER && slot in 1..MAXIMUM_EXTRUDER_NUMBER) result[phys] = slot
    }
    return result
}

/** PartPlate::get_imex_head_filament_map() */
fun ModelSettings.imexHeadFilamentMap(): Map<Int, Int> = values[Imex.HEAD_FILAMENT_MAP]?.let(::parseImexHeadFilamentMap).orEmpty()

/**
 * PartPlate::set_imex_head_filament_map(): no overrides erase the key, others
 * are written "phys:slot" in the order of the heads.
 */
fun ModelSettings.withImexHeadFilamentMap(map: Map<Int, Int>): ModelSettings =
    if (map.isEmpty()) {
        ModelSettings(values - Imex.HEAD_FILAMENT_MAP)
    } else {
        ModelSettings(values + (Imex.HEAD_FILAMENT_MAP to map.toSortedMap().entries.joinToString(",") { (phys, slot) -> "$phys:$slot" }))
    }

/**
 * first_filament_for_physical_head(): the first filament slot (from 0) the
 * physical extruder map [pem] routes to [physical]; -1 for none.
 */
fun firstFilamentForPhysicalHead(pem: List<Int>, physical: Int): Int {
    // degenerate: treat as identity on head 0
    if (pem.isEmpty()) return if (physical == 0) 0 else -1
    return pem.indexOf(physical)
}

/**
 * resolve_filament_for_head(): the filament slot (from 0) the plate's
 * override [plateMap] gives [physical], when the map routes it, otherwise the
 * printer's own routing.
 */
fun resolveFilamentForHead(plateMap: Map<Int, Int>, pem: List<Int>, physical: Int): Int {
    plateMap[physical]?.let { slot ->
        val zeroBased = slot - 1
        if (zeroBased >= 0 && zeroBased < pem.size) return zeroBased
    }
    return firstFilamentForPhysicalHead(pem, physical)
}

/**
 * PartPlate::get_imex_head_filament_color(): the colour of the filament
 * [physical] prints with, the plate's override respected, among
 * [filamentColors] (project_config's filament_colour); null where
 * GLVolume::UNPRINTABLE_COLOR stands, no filament reaching the head.
 */
fun imexHeadFilamentColor(physical: Int, pem: List<Int>, plateMap: Map<Int, Int>, filamentColors: List<String>): ColorRgba? {
    val logical = resolveFilamentForHead(plateMap, pem, physical)
    if (logical < 0) return null
    return filamentColors.getOrNull(logical)?.let(::parseFilamentColor)
}

/** MAXIMUM_EXTRUDER_NUMBER of libslic3r.h. */
const val MAXIMUM_EXTRUDER_NUMBER = 64

/**
 * GCodeViewer::render_markers()' IDEX/IQEX carriages beside the tool marker:
 * the plan of the current plate's mode, the colour of the primary and of each
 * carriage in the plan's order ([colors], primary first), and whether the
 * toolhead boxes show (show_imex_toolhead_boxes).
 */
data class ImexMarkers(val plan: ImexMarkerPlan, val colors: List<ColorRgba>, val toolheadBoxes: Boolean)

/**
 * The ghosts of the current plate (PartPlate::get_imex_ghost_volumes()): the
 * secondary heads of its mode, the colour of each head's ghosts
 * (update_imex_ghost_colors()), and the copies standing on the plate
 * (obj_to_instance_set).
 */
data class ImexGhosts(val heads: List<ImexGhostHead>, val colors: Map<Int, ColorRgba>, val copies: Set<PlateInstanceId>)

/** render_markers()' s_carriage_colors: the Okabe-Ito palette, primary first, which the bed zones' orange and sky blue are kept out of. */
private val CARRIAGE_COLORS = listOf(
    // primary — white
    ColorRgba(1.000f, 1.000f, 1.000f, 0.65f),
    // secondary 1 — yellow (#F0E442)
    ColorRgba(0.941f, 0.894f, 0.259f, 0.65f),
    // secondary 2 — vermilion (#D55E00)
    ColorRgba(0.835f, 0.369f, 0.000f, 0.65f),
    // secondary 3 — reddish purple (#CC79A7)
    ColorRgba(0.800f, 0.475f, 0.655f, 0.65f),
)

/**
 * render_markers()' carriage_colors of [plan]: in the Filament view
 * ([byFilament]) a carriage takes its own head's filament colour, as
 * translucent as the palette makes them, so a marker, the ghost of what it
 * prints and the toolpaths under it agree; elsewhere, and for a head no
 * filament reaches, the palette's colour.
 */
fun imexMarkerColors(plan: ImexMarkerPlan, pem: List<Int>, plateMap: Map<Int, Int>, filamentColors: List<String>, byFilament: Boolean): List<ColorRgba> {
    fun colorFor(head: Int, paletteIndex: Int): ColorRgba {
        val fallback = CARRIAGE_COLORS[paletteIndex % CARRIAGE_COLORS.size]
        if (!byFilament || head < 0) return fallback
        val color = imexHeadFilamentColor(head, pem, plateMap, filamentColors) ?: return fallback
        return color.copy(alpha = fallback.alpha)
    }
    return listOf(colorFor(plan.primaryHead, 0)) + plan.carriages.mapIndexed { index, carriage -> colorFor(carriage.head, index + 1) }
}

/** PartPlate's IMEX_GHOST_ALPHA, the opacity update_imex_ghost_colors() stamps with every ghost's colour. */
const val IMEX_GHOST_ALPHA = 0.55f

/**
 * PartPlate::update_imex_ghost_colors(): the colour of [physical]'s ghosts,
 * its filament's at [IMEX_GHOST_ALPHA], or GLVolume::UNPRINTABLE_COLOR's when
 * no filament reaches the head.
 */
fun imexGhostColor(physical: Int, pem: List<Int>, plateMap: Map<Int, Int>, filamentColors: List<String>): ColorRgba =
    (imexHeadFilamentColor(physical, pem, plateMap, filamentColors) ?: ColorRgba(0f, 0f, 0f, 0.5f)).copy(alpha = IMEX_GHOST_ALPHA)

/**
 * Plater::format_imex_ghost_tooltip() and on_imex_ghost_click() of a ghost of
 * the physical [head]: the filament slot (from 1) the head prints with, -1
 * when none is routed to it, and the swatch of the tooltip; the slots of the
 * head's lanes (pem entries naming it, from 1) with their colours, which the
 * filament picker (IMEXFilamentPickerPopover) offers once there are two, and
 * the one it selects.
 */
data class ImexGhostTooltip(
    val head: Int,
    val slot: Int,
    val swatch: ColorRgba,
    val lanes: List<Int>,
    val laneColors: List<ColorRgba?>,
    val selected: Int,
) {
    /** on_imex_ghost_click(): a single-lane head's click is a no-op, the tooltip conveyed its status. */
    val picks: Boolean get() = lanes.size >= 2
}

/** The tooltip and the picker of [head]'s ghosts on a plate with [plateMap], [pem] the printer's map. */
fun imexGhostTooltip(head: Int, pem: List<Int>, plateMap: Map<Int, Int>, filamentColors: List<String>): ImexGhostTooltip {
    val logical = resolveFilamentForHead(plateMap, pem, head)
    // The tooltip swatch opaque; GLVolume::UNPRINTABLE_COLOR as it is when no slot resolves to the head.
    val swatch = if (logical < 0) {
        ColorRgba(0f, 0f, 0f, 0.5f)
    } else {
        (imexHeadFilamentColor(head, pem, plateMap, filamentColors) ?: ColorRgba(0f, 0f, 0f, 0.5f)).copy(alpha = 1f)
    }
    // IMEXFilamentPickerPopover::build_row(): the lanes of the head, the override's slot or the first lane selected.
    val lanes = pem.indices.filter { pem[it] == head }
    val selected = plateMap[head] ?: lanes.firstOrNull()?.let { it + 1 } ?: -1
    return ImexGhostTooltip(
        head = head,
        slot = if (logical < 0) -1 else logical + 1,
        swatch = swatch,
        lanes = lanes.map { it + 1 },
        laneColors = lanes.map { filamentColors.getOrNull(it)?.let(::parseFilamentColor) },
        selected = selected,
    )
}
