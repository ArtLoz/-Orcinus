package app.orcinus.shadow.render.gcode

/** OrcaSlicer's libvgcode, as toolpaths_bridge.cpp exposes it. Handles are native pointers; 0 is none. */
internal object NativeToolpaths {
    init {
        System.loadLibrary("orcinus_toolpaths")
    }

    /**
     * Reads a toolpaths file; [bounds] receives min x, y, z then max x, y, z. A belt G-code
     * shows its designed (upright) view when [designed], else its raw machine-frame G-code.
     * Returns 0 when it cannot be read.
     */
    external fun read(path: String, bounds: FloatArray, designed: Boolean): Long

    /** The legend's figures of data that was read and not yet loaded. */
    external fun statistics(data: Long): NativeToolpathsStatistics

    /** The belt view of data that was read and not yet loaded; null unless it is belt G-code (GCodeViewer::is_belt_view()). */
    external fun belt(data: Long): NativeToolpathsBelt?

    /** The masses of the center of mass markers of data that was read and not yet loaded; null for a file of none. */
    external fun masses(data: Long): NativeToolpathsMasses?

    external fun destroyData(data: Long)

    /** On the GL thread: a viewer for the current context, or 0 when libvgcode cannot run in it. */
    external fun createViewer(): Long

    /** On the GL thread: the viewer takes [data], which is no longer valid afterwards. */
    external fun load(viewer: Long, data: Long)

    /** On the GL thread: draws with column-major [view] and [projection] matrices. */
    external fun render(viewer: Long, view: FloatArray, projection: FloatArray)

    /** On the GL thread, after the opaque scene: the toolpaths of the translucent filaments [render] left out. */
    external fun renderTranslucent(viewer: Long, view: FloatArray, projection: FloatArray)

    /** Whether the last [render] left out toolpaths for [renderTranslucent]. */
    external fun hasTranslucent(viewer: Long): Boolean

    /** The preview's preferences: translucent filaments, and the lower layers dimmed to [brightness] (0..1). */
    external fun setDisplay(viewer: Long, translucent: Boolean, dim: Boolean, brightness: Float)

    /** On the GL thread of the viewer's context, or after that context is gone. */
    external fun destroyViewer(viewer: Long)

    // What the viewer shows. On the GL thread: the changes upload textures.

    /** libvgcode::EViewType. */
    external fun setViewType(viewer: Long, type: Int)

    external fun setLayersViewRange(viewer: Long, min: Int, max: Int)

    /** libvgcode::ETimeMode. */
    external fun setTimeMode(viewer: Long, mode: Int)

    /** Vertex ids of the first and last visible move. */
    external fun setViewVisibleRange(viewer: Long, first: Int, last: Int)

    /** At most [budget] of the segments shown are drawn, every n-th of them; 0 draws every one. */
    external fun setSegmentBudget(viewer: Long, budget: Int)

    /** Viewer::set_clipping_plane(): cuts away where a·x + b·y + c·z + d < 0; (0, 0, 0, 1) keeps all. */
    external fun setClippingPlane(viewer: Long, a: Float, b: Float, c: Float, d: Float)

    /** GCodeViewer's m_paths_bounding_box: [bounds] receives min x, y, z then max x, y, z, the minimum above the maximum for none. */
    external fun pathsBoundingBox(viewer: Long, bounds: FloatArray)

    /**
     * GCodeViewer::shadow_casters_signature() with the [pathsBounds] of
     * [pathsBoundingBox], the plane of [setClippingPlane] (a, b, c, d) and
     * the budget of [setSegmentBudget].
     */
    external fun shadowCastersSignature(viewer: Long, pathsBounds: FloatArray, clippingPlane: FloatArray, budget: Int): Long

    /** On the GL thread: the depth of the toolpaths seen from the light, column-major matrices, into the bound shadow map. */
    external fun renderShadowCasters(viewer: Long, view: FloatArray, projection: FloatArray, lightPosition: FloatArray)

    /** Viewer::set_shadow_map(): the map the toolpaths sample in [textureUnit]; an [intensity] of 0 samples none. */
    external fun setShadowMap(viewer: Long, textureUnit: Int, lightViewProjection: FloatArray, intensity: Float, texelSize: Float)

    /** Viewer::set_tone(): 1 and 1 change nothing. */
    external fun setTone(viewer: Long, exposure: Float, saturation: Float)

    /** Viewer::set_light_top_dir(): the direction to the top light in eye space, x, y, z. */
    external fun setLightTopDir(viewer: Long, direction: FloatArray)

    /** Viewer::set_gloss(): the untinted highlight of the filaments. */
    external fun setGloss(viewer: Long, gloss: Boolean)

    /** libvgcode::EGCodeExtrusionRole. */
    external fun toggleExtrusionRoleVisibility(viewer: Long, role: Int)

    /** libvgcode::EOptionType. */
    external fun toggleOptionVisibility(viewer: Long, option: Int)

    external fun snapshot(viewer: Long): NativeToolpathsSnapshot

    /** GCodeViewer::export_toolpaths_to_obj(): false when the OBJ file or its materials cannot be written. */
    external fun exportToObj(viewer: Long, path: String): Boolean
}

/** Constructed by the native bridge; see Statistics in toolpaths_file.hpp. */
internal class NativeToolpathsStatistics(
    /** Per libvgcode::ETimeMode. */
    @JvmField val time: FloatArray,
    @JvmField val prepareTime: FloatArray,
    /** libvgcode::EGCodeExtrusionRole of every used_filament_per_role entry. */
    @JvmField val roles: IntArray,
    /** Metres and grams per entry of [roles]. */
    @JvmField val roleFilament: DoubleArray,
    /** Metres and grams of the model, support, flushed, and wipe tower filament. */
    @JvmField val filament: DoubleArray,
    @JvmField val totalUsedFilament: Double,
    @JvmField val totalWeight: Double,
    @JvmField val totalCost: Double,
    @JvmField val totalTravelDistance: Float,
    @JvmField val totalTravelMoves: Int,
    @JvmField val totalSeamDistance: Float,
    @JvmField val totalFilamentChanges: Int,
    @JvmField val totalExtruderChanges: Int,
    @JvmField val totalToolChangeTime: Float,
    /** Per libvgcode::EMoveType. */
    @JvmField val moveCounts: IntArray,
    /** Per libvgcode::EMoveType, then per time mode. */
    @JvmField val moveTimes: FloatArray,
    @JvmField val moveDistances: FloatArray,
    /**
     * The extruders the volume maps list, which of the model, support,
     * flushed and wipe tower maps list each (bits 1, 2, 4, 8), and for each
     * extruder metres and grams of the four.
     */
    @JvmField val extruders: IntArray,
    @JvmField val extruderListed: IntArray,
    @JvmField val extruderFilament: DoubleArray,
)

/** Constructed by the native bridge; see Belt in toolpaths_file.hpp. */
internal class NativeToolpathsBelt(
    @JvmField val angle: Float,
    /** The designed view maps the toolpaths (apply_belt). */
    @JvmField val designed: Boolean,
    /** The tool marker's axis in the designed view, x, y, z. */
    @JvmField val nozzleAxis: FloatArray,
    /** m_belt_layer_zs: the print Z of every layer. */
    @JvmField val layerZs: FloatArray,
)

/** Constructed by the native bridge; see Mass in toolpaths_file.hpp. */
internal class NativeToolpathsMasses(
    /** CenterOfMass::MarkerKind of every mass: the plate, an object, its supports or a body. */
    @JvmField val kinds: IntArray,
    @JvmField val assembly: BooleanArray,
    /** Whether it has a box, and the box's min x, y, z then max x, y, z. */
    @JvmField val boxDefined: BooleanArray,
    @JvmField val boxes: DoubleArray,
    /** The layers of every mass, then of every layer the mass, volume, moment, second and cross sums. */
    @JvmField val layerCounts: IntArray,
    @JvmField val sums: DoubleArray,
)

/** Constructed by the native bridge: what the viewer shows after the commands so far. */
internal class NativeToolpathsSnapshot(
    @JvmField val viewType: Int,
    /** The belt view's print Z of every layer replaces the toolpaths' heights (ToolpathsLayer.snapshot()). */
    @JvmField var layersZs: FloatArray,
    /** Lower and upper visible layer. */
    @JvmField val layersRange: IntArray,
    @JvmField val roles: IntArray,
    /** RGB per role. */
    @JvmField val roleColors: IntArray,
    @JvmField val roleVisible: BooleanArray,
    /** Seconds per role, in the normal time mode. */
    @JvmField val roleTimes: FloatArray,
    @JvmField val options: IntArray,
    @JvmField val optionColors: IntArray,
    @JvmField val optionVisible: BooleanArray,
    @JvmField val travelsTime: Float,
    @JvmField val estimatedTime: Float,
    /** The colour range legend of the view type, when it has one. */
    @JvmField val rangeValues: FloatArray,
    @JvmField val rangePalette: IntArray,
    /** Vertex ids of the first and last visible move. */
    @JvmField val visibleRange: IntArray,
    /** Vertex id of every move of the top layer, one per G-code line. */
    @JvmField val moves: IntArray,
    /** G-code line id of every move. */
    @JvmField val moveLines: IntArray,
    /** RGB per tool. */
    @JvmField val toolColors: IntArray,
    @JvmField val usedExtruders: IntArray,
    /** G-code line id of the current move (get_current_vertex()), 0 for none. */
    @JvmField val currentLine: Int,
    /** The current vertex's position, empty for none; whether the visible range ends where the full one does. */
    @JvmField val markerPosition: FloatArray,
    @JvmField val atEnd: Boolean,
    /**
     * The vertex the position window describes: x, y, z, width, height,
     * feedrate, acceleration, jerk, volumetric rate, fan speed, temperature,
     * pressure advance, layer duration, estimated time at it, its own time;
     * and its move type, extrusion role, whether it extrudes, layer, extruder
     * and colour. Empty for none.
     */
    @JvmField val vertexValues: FloatArray,
    @JvmField val vertexKinds: IntArray,
    /**
     * The actual speed along the current move's line: position, speed and
     * whether the point is internal (1) for every point, empty for none; the
     * actual speed range, its levels and their colours (RGB).
     */
    @JvmField val speedProfile: FloatArray,
    @JvmField val speedRange: FloatArray,
    @JvmField val speedLevels: FloatArray,
    @JvmField val speedLevelColors: IntArray,
    /** libvgcode::ETimeMode, and the time of every layer in it (get_layers_estimated_times()). */
    @JvmField val timeMode: Int,
    @JvmField val layerTimes: FloatArray,
    /** GCodeViewer::can_export_toolpaths(): an extrusion among the visible moves. */
    @JvmField val visibleExtrusion: Boolean,
)
