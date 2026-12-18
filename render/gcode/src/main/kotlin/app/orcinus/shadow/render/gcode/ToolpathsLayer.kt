package app.orcinus.shadow.render.gcode

import android.os.Handler
import android.os.Looper
import app.orcinus.shadow.core.model.CenterOfMassKind
import app.orcinus.shadow.core.model.ClippingPlane
import app.orcinus.shadow.core.model.MassSum
import app.orcinus.shadow.core.model.PrintedMass
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.render.scene.LayerBounds
import app.orcinus.shadow.render.scene.LayerShadowCasters
import app.orcinus.shadow.render.scene.PlateLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * The toolpaths of a slice, drawn by OrcaSlicer's libvgcode over the plate as
 * the desktop Preview page draws G-code. Made by [load], which reads the file
 * off the main thread; the plate view it is given draws and releases it.
 *
 * What the viewer shows is changed through this layer, as the desktop legend
 * and sliders change GCodeViewer: the requests are kept here and applied to
 * the viewer on the GL thread before it draws, since libvgcode uploads
 * textures when they change, and [view] reports the result. Kept here, they
 * also survive a new GL context, which gets a new viewer. The requests have a
 * lock of their own, apart from the viewer's: loading a large G-code or
 * changing what it shows takes the GL thread seconds, which the main thread
 * asking for the next change must not wait for.
 */
class ToolpathsLayer private constructor(
    private val path: ScenePath,
    private var data: Long,
    override val bounds: LayerBounds,
    /** The slice's figures for the legend. */
    val statistics: ToolpathsStatistics,
    /** What the page keeps from the G-code before, and keeps for the next one. */
    private val memory: ToolpathsMemory,
    /** The preview's preferences when the G-code was loaded. */
    private var display: ToolpathsDisplay,
    /** A belt G-code shows its designed (upright) view, else its raw machine-frame G-code. */
    private val designed: Boolean,
    /** GCodeViewer::is_belt_view(): the belt view of a belt G-code; null for any other. */
    val belt: ToolpathsBelt?,
    /**
     * GCodeViewer's masses of the center of mass markers (m_plate_mass,
     * m_object_masses, m_support_masses, m_body_masses), in the toolpaths'
     * frame; the plate's alone for a G-code file the app opened.
     */
    val masses: List<PrintedMass> = emptyList(),
) : PlateLayer {
    private var viewer = 0L

    /** Guards what is requested, from onChanged to dirty; the viewer and what it has applied are the GL thread's. */
    private val requests = Any()
    private var onChanged: (() -> Unit)? = null

    // Requested, and what the current viewer has; the viewer's settings start as the G-code before left them.
    private var viewType = memory.viewType ?: ToolpathsViewType.FeatureType
    private var timeMode = memory.timeMode
    private var layerRange: Pair<Int, Int>? = null
    private var visibleMoves: Pair<Int, Int>? = null
    private val roleVisibility = HashMap(memory.roleVisibility)
    private val optionVisibility = HashMap(memory.optionVisibility)
    /** GCodeViewer::reset_visible() waits for the feature types the viewer has. */
    private var resetVisible = false
    /** What GCodeViewer::load() and update_layers_slider() do once for this G-code. */
    private var loaded = false
    private var dirty = true
    private var appliedViewType: ToolpathsViewType? = null
    private var appliedTimeMode: ToolpathsTimeMode? = null
    private var appliedLayerRange: Pair<Int, Int>? = null
    private var appliedVisibleMoves: Pair<Int, Int>? = null
    private var appliedDisplay: ToolpathsDisplay? = null
    private var clippingPlane: ClippingPlane? = null

    private val mutableView = MutableStateFlow<ToolpathsView?>(null)

    // The view the last frame was drawn from, and the frame of the whole print once the view keeps still.
    private var drawnView: FloatArray? = null
    private var drawnProjection: FloatArray? = null
    private var drawnClippingPlane: ClippingPlane? = null
    private val settler = Handler(Looper.getMainLooper())
    private val settle = Runnable { synchronized(requests) { onChanged }?.invoke() }

    /** A finger holds the view, which keeps drawing in part until it lets go. */
    @Volatile
    private var held = false

    /** The last frame drew the print in part. */
    @Volatile
    private var drawnInPart = false

    override fun setHeld(held: Boolean) {
        this.held = held
        settler.removeCallbacks(settle)
        if (!held && drawnInPart) settler.post(settle)
    }

    /** What the viewer shows, once it has drawn. */
    val view: StateFlow<ToolpathsView?> = mutableView.asStateFlow()

    override fun setOnChanged(listener: (() -> Unit)?) {
        synchronized(requests) { onChanged = listener }
    }

    /**
     * GCodeViewer::set_view_type() from the legend's combo box, and
     * reset_visible(): the feature types show again for their own view.
     */
    fun setViewType(type: ToolpathsViewType) = request {
        viewType = type
        if (type == ToolpathsViewType.FeatureType) resetVisible = true
    }

    /** The legend's "Show stealth mode" and "Show normal mode" (Viewer::set_time_mode()). */
    fun setTimeMode(mode: ToolpathsTimeMode) = request { timeMode = mode }

    /**
     * GCodeViewer::load_as_gcode(): the stealth mode the G-code before was
     * shown in gives way to the normal one when this G-code tells no other
     * time ([otherTimeShown] false).
     */
    fun keepTimeMode(otherTimeShown: Boolean) = request { if (!otherTimeShown) timeMode = ToolpathsTimeMode.Normal }

    /** GCodeViewer::set_layers_z_range(): the visible layers; every move of the top one shows. */
    fun setLayerRange(lower: Int, upper: Int) = request {
        layerRange = minOf(lower, upper) to maxOf(lower, upper)
        visibleMoves = null
    }

    /** GCodeViewer::update_sequential_view_current() from the moves slider: the top layer's moves up to [index] show. */
    fun setLastVisibleMove(index: Int) = request {
        val moves = mutableView.value?.moves.orEmpty()
        if (moves.isNotEmpty()) visibleMoves = moves.first() to moves[index.coerceIn(0, moves.lastIndex)]
    }

    /**
     * The preview's preferences, which the Preferences dialog applies at once
     * to the loaded preview; the view type it opens with waits for the next
     * G-code.
     */
    fun setDisplay(display: ToolpathsDisplay) = request { this.display = display }

    /** The legend's toggle of a feature type. */
    fun setRoleVisible(role: ToolpathsRole, visible: Boolean) = request { roleVisibility[role] = visible }

    /** The legend's toggle of a move option. */
    fun setOptionVisible(option: ToolpathsOption, visible: Boolean) = request { optionVisibility[option] = visible }

    /**
     * GCodeViewer::set_clipping_plane() of the canvas's section view, null for
     * none: a uniform of the shaders, so it waits for no [applyRequests].
     */
    fun setClippingPlane(plane: ClippingPlane?) {
        val listener = synchronized(requests) {
            if (plane == clippingPlane) return
            clippingPlane = plane
            onChanged
        }
        listener?.invoke()
    }

    private fun request(change: () -> Unit) {
        val listener = synchronized(requests) {
            change()
            dirty = true
            onChanged
        }
        listener?.invoke()
    }

    /**
     * GCodeViewer::export_toolpaths_to_obj(): the extrusions the viewer shows
     * now, in their colours, written to [path] with the materials beside it
     * (".mtl"); false before the viewer has drawn, or when it cannot be written.
     */
    @Synchronized
    fun exportToObj(path: String): Boolean {
        if (viewer == 0L) return false
        java.io.File(path).parentFile?.mkdirs()
        return NativeToolpaths.exportToObj(viewer, path)
    }

    /** m_show_marker of the G-code this layer shows. */
    private var markerShown = false
    private var speedProfile: ActualSpeedProfile? = null

    @Synchronized
    override fun onContextCreated() {
        // The viewer's GL objects died with the old context; its data is read again.
        destroyViewer()
    }

    /** [prepare] readied the frame [draw] draws next, and whether it moves. */
    private var prepared = false
    private var moving = false

    /** The plane the viewer clips with (a, b, c, d), as setClippingPlane() last gave it. */
    private val appliedClippingPlane = floatArrayOf(0f, 0f, 0f, 1f)

    /** The segments drawn at most, 0 for all, as setSegmentBudget() last gave it; the shadow casters are the same. */
    private var segmentBudget = 0

    /** GCodeViewer::m_paths_bounding_box of the loaded G-code, min x, y, z then max x, y, z. */
    private var pathsBounds: FloatArray? = null

    /** The viewer's state after the requests last applied, which the shadow casters are told from. */
    private var applied: NativeToolpathsSnapshot? = null

    @Synchronized
    override fun prepare(view: FloatArray, projection: FloatArray) {
        prepared = true
        if (viewer == 0L) {
            if (data == 0L) data = NativeToolpaths.read(path.value, FloatArray(BOUNDS_SIZE), designed)
            if (data == 0L) return
            viewer = NativeToolpaths.createViewer()
            if (viewer == 0L) return
            NativeToolpaths.load(viewer, data)
            data = 0L
            // GCodeViewer::load_as_gcode(): the box of the extrusions, found once.
            pathsBounds = FloatArray(BOUNDS_SIZE).also { NativeToolpaths.pathsBoundingBox(viewer, it) }
            synchronized(requests) { dirty = true }
        }
        val rangesMoved = synchronized(requests) { dirty.also { dirty = false } } && applyRequests()
        // GCodeViewer::set_clipping_plane(): the normal flipped to match
        // ClippingPlane::distance(), so the side it points to, the camera's, is
        // cut away; none clips nothing.
        val plane = synchronized(requests) { clippingPlane }
        if (plane == null) {
            appliedClippingPlane[0] = 0f
            appliedClippingPlane[1] = 0f
            appliedClippingPlane[2] = 0f
            appliedClippingPlane[3] = 1f
        } else {
            appliedClippingPlane[0] = -plane.normal.x.toFloat()
            appliedClippingPlane[1] = -plane.normal.y.toFloat()
            appliedClippingPlane[2] = -plane.normal.z.toFloat()
            appliedClippingPlane[3] = plane.offset.toFloat()
        }
        NativeToolpaths.setClippingPlane(viewer, appliedClippingPlane[0], appliedClippingPlane[1], appliedClippingPlane[2], appliedClippingPlane[3])
        // While the camera moves, or the layers, the moves shown or the section do,
        // a print of millions of segments draws one in so many, MOVING_SEGMENTS at
        // most, which a phone's GPU turns smoothly, where it draws the whole print
        // a frame a second.
        moving = held || rangesMoved || plane != drawnClippingPlane ||
            !view.contentEquals(drawnView) || !projection.contentEquals(drawnProjection)
        drawnView = view.copyOf()
        drawnProjection = projection.copyOf()
        drawnClippingPlane = plane
        segmentBudget = if (moving) MOVING_SEGMENTS else 0
        NativeToolpaths.setSegmentBudget(viewer, segmentBudget)
    }

    @Synchronized
    override fun draw(view: FloatArray, projection: FloatArray) {
        if (!prepared) prepare(view, projection)
        prepared = false
        if (viewer == 0L) return
        NativeToolpaths.render(viewer, view, projection)
        hasTranslucent = NativeToolpaths.hasTranslucent(viewer)
        drawnInPart = moving
        // While a finger holds the view the whole print waits for it to let go;
        // a change without one, as of the layer slider or the mouse wheel, for
        // the change to stop.
        if (moving && !held) {
            settler.removeCallbacks(settle)
            settler.postDelayed(settle, SETTLE_MILLIS)
        }
    }

    /** GCodeViewer::has_data(), and what the toolpaths it has cast for GLCanvas3D::_render_shadows(). */
    @Synchronized
    override fun shadowCasters(): LayerShadowCasters? {
        val state = applied ?: return null
        val bounds = pathsBounds ?: return null
        if (viewer == 0L || state.roles.isEmpty()) return null
        return LayerShadowCasters(
            pathsBounds = LayerBounds(
                min = Vector3(bounds[0].toDouble(), bounds[1].toDouble(), bounds[2].toDouble()),
                max = Vector3(bounds[3].toDouble(), bounds[4].toDouble(), bounds[5].toDouble()),
            ),
            layerZs = state.layersZs,
            layersRange = state.layersRange,
            beltView = belt != null,
            signature = NativeToolpaths.shadowCastersSignature(viewer, bounds, appliedClippingPlane, segmentBudget),
        )
    }

    @Synchronized
    override fun drawShadowCasters(lightView: FloatArray, lightProjection: FloatArray, lightPosition: FloatArray) {
        if (viewer != 0L) NativeToolpaths.renderShadowCasters(viewer, lightView, lightProjection, lightPosition)
    }

    @Synchronized
    override fun setShadowMap(textureUnit: Int, lightViewProjection: FloatArray, intensity: Float, texelSize: Float) {
        if (viewer != 0L) NativeToolpaths.setShadowMap(viewer, textureUnit, lightViewProjection, intensity, texelSize)
    }

    @Synchronized
    override fun setTone(exposure: Float, saturation: Float) {
        if (viewer != 0L) NativeToolpaths.setTone(viewer, exposure, saturation)
    }

    @Synchronized
    override fun setLightTopDir(direction: FloatArray) {
        if (viewer != 0L) NativeToolpaths.setLightTopDir(viewer, direction)
    }

    @Synchronized
    override fun setGloss(gloss: Boolean) {
        if (viewer != 0L) NativeToolpaths.setGloss(viewer, gloss)
    }

    /** The last [draw] left out the toolpaths of translucent filaments, which [drawTranslucent] draws. */
    private var hasTranslucent = false

    override fun hasTranslucent(): Boolean = hasTranslucent

    @Synchronized
    override fun drawTranslucent(view: FloatArray, projection: FloatArray) {
        if (viewer != 0L && hasTranslucent) NativeToolpaths.renderTranslucent(viewer, view, projection)
    }

    /** What is requested of the viewer when the GL thread applies it. */
    private class Requested(
        val roles: Map<ToolpathsRole, Boolean>,
        val options: Map<ToolpathsOption, Boolean>,
        val layerRange: Pair<Int, Int>?,
        val visibleMoves: Pair<Int, Int>?,
    )

    /** Applies what is requested; whether the layers or the moves shown changed. */
    private fun applyRequests(): Boolean {
        var rangesMoved = false
        if (!loaded) {
            loaded = true
            val first = snapshot()
            // GCodeViewer::load(): the view type the preview opens with.
            synchronized(requests) {
                synchronized(memory) {
                    applyDefaultViewType(first.usedExtruders.size > 1)
                    // update_layers_slider(): the span stays at its heights while the top height does.
                    if (layerRange == null) layerRange = spanAfterReload(memory.span, first.layersZs.toList())
                }
            }
        }
        val shownDisplay = synchronized(requests) { display }
        if (appliedDisplay != shownDisplay) {
            NativeToolpaths.setDisplay(viewer, shownDisplay.translucentFilaments, shownDisplay.dimPreviousLayers, 0.01f * shownDisplay.dimBrightness)
            appliedDisplay = shownDisplay
        }
        val (type, mode) = synchronized(requests) { viewType to timeMode }
        if (appliedViewType != type) {
            NativeToolpaths.setViewType(viewer, type.ordinal)
            appliedViewType = type
        }
        if (appliedTimeMode != mode) {
            NativeToolpaths.setTimeMode(viewer, mode.ordinal)
            appliedTimeMode = mode
        }
        var snapshot = snapshot()
        val requested = synchronized(requests) {
            if (resetVisible) {
                resetVisible = false
                snapshot.roles.forEach { role -> ToolpathsRole.entries.getOrNull(role)?.let { roleVisibility[it] = true } }
            }
            Requested(HashMap(roleVisibility), HashMap(optionVisibility), layerRange, visibleMoves)
        }
        var toggled = false
        snapshot.roles.forEachIndexed { index, role ->
            val wanted = ToolpathsRole.entries.getOrNull(role)?.let(requested.roles::get) ?: return@forEachIndexed
            if (wanted != snapshot.roleVisible[index]) {
                NativeToolpaths.toggleExtrusionRoleVisibility(viewer, role)
                toggled = true
            }
        }
        snapshot.options.forEachIndexed { index, option ->
            val wanted = ToolpathsOption.entries.getOrNull(option)?.let(requested.options::get) ?: return@forEachIndexed
            if (wanted != snapshot.optionVisible[index]) {
                NativeToolpaths.toggleOptionVisibility(viewer, option)
                toggled = true
            }
        }
        val layers = requested.layerRange
        if (layers != null && layers != appliedLayerRange) {
            val last = (snapshot.layersZs.size - 1).coerceAtLeast(0)
            NativeToolpaths.setLayersViewRange(viewer, layers.first.coerceIn(0, last), layers.second.coerceIn(0, last))
            rangesMoved = appliedLayerRange != null
            appliedLayerRange = layers
            appliedVisibleMoves = null
            toggled = true
        }
        val moves = requested.visibleMoves
        if (moves != null && (moves != appliedVisibleMoves || toggled)) {
            NativeToolpaths.setViewVisibleRange(viewer, moves.first, moves.second)
            rangesMoved = rangesMoved || moves != appliedVisibleMoves
            appliedVisibleMoves = moves
        }
        snapshot = snapshot()
        applied = snapshot
        remember(snapshot)
        // GCodeViewer::render(): m_show_marker stays on from the first time the
        // visible moves end before the last, until the G-code is loaded again.
        markerShown = markerShown || !snapshot.atEnd
        // The widget keeps the data it was last given (set_actual_speed_data()).
        snapshot.speedProfile()?.let { speedProfile = it }
        mutableView.value = snapshot.toView(markerShown, shownDisplay.translucentFilaments).copy(speedProfile = speedProfile)
        return rangesMoved
    }

    /**
     * The viewer's state; a belt G-code's layers are told by their print Z
     * (GCodeViewer::get_layers_zs() returns m_belt_layer_zs), which the slider
     * labels and the codes on the layers use, while there is one per layer.
     */
    private fun snapshot(): NativeToolpathsSnapshot = NativeToolpaths.snapshot(viewer).also { snapshot ->
        val zs = belt?.layerZs
        if (zs != null && zs.isNotEmpty() && zs.size == snapshot.layersZs.size) snapshot.layersZs = zs.toFloatArray()
    }

    /**
     * GCodeViewer::apply_default_view_type(), with the requests and the memory
     * locked: a fixed view type, the one picked last ("last"), or Filament for
     * a print of several filaments and Line Type for one ("auto"); applied only
     * when it changes, so a view type picked by hand survives a reslice.
     */
    private fun applyDefaultViewType(multiMaterial: Boolean) {
        val preference = display.defaultViewType
        var key = preference
        val type = if (preference == "last") {
            viewTypeOfConfigName(display.lastViewType) ?: ToolpathsViewType.FeatureType
        } else {
            // "auto", or an unknown value written by a newer version.
            viewTypeOfConfigName(preference) ?: run {
                key = if (multiMaterial) "auto_multi_material" else "auto_single_material"
                if (multiMaterial) ToolpathsViewType.ColorPrint else ToolpathsViewType.FeatureType
            }
        }
        if (memory.appliedDefaultViewTypeKey == key) return
        memory.appliedDefaultViewTypeKey = key
        viewType = type
    }

    /** What the next G-code starts from: the viewer's settings and the slider's span now. */
    private fun remember(snapshot: NativeToolpathsSnapshot) = synchronized(requests) { synchronized(memory) { rememberLocked(snapshot) } }

    private fun rememberLocked(snapshot: NativeToolpathsSnapshot) {
        memory.viewType = viewType
        memory.timeMode = timeMode
        memory.roleVisibility.clear()
        memory.roleVisibility.putAll(roleVisibility)
        memory.optionVisibility.clear()
        memory.optionVisibility.putAll(optionVisibility)
        val zs = snapshot.layersZs
        if (zs.isNotEmpty()) {
            val lower = snapshot.layersRange.getOrElse(0) { 0 }.coerceIn(0, zs.lastIndex)
            val upper = snapshot.layersRange.getOrElse(1) { zs.lastIndex }.coerceIn(0, zs.lastIndex)
            memory.span = LayerSpan(zs[lower], zs[upper], lower == 0, upper == zs.lastIndex, zs.last())
        }
    }

    @Synchronized
    override fun release() {
        settler.removeCallbacks(settle)
        destroyViewer()
        if (data != 0L) {
            NativeToolpaths.destroyData(data)
            data = 0L
        }
    }

    private fun destroyViewer() {
        if (viewer != 0L) {
            NativeToolpaths.destroyViewer(viewer)
            viewer = 0L
        }
        appliedViewType = null
        appliedTimeMode = null
        appliedLayerRange = null
        appliedVisibleMoves = null
        appliedDisplay = null
        applied = null
        pathsBounds = null
        prepared = false
        hasTranslucent = false
        synchronized(requests) { dirty = true }
    }

    companion object {
        private const val BOUNDS_SIZE = 6

        /** The segments drawn while the view moves: about forty frames a second on a Pixel 8 Pro. */
        private const val MOVING_SEGMENTS = 130_000

        /** How long the view keeps still before the whole print is drawn. */
        private const val SETTLE_MILLIS = 250L

        /**
         * Reads the toolpaths the engine wrote to [path], which start from what
         * [memory] kept of the G-code before; null when the file cannot be read.
         * A belt G-code shows its designed view while [designed], else its raw
         * machine-frame G-code (the View menu's "Show raw G-code (belt only)").
         */
        suspend fun load(
            path: ScenePath,
            memory: ToolpathsMemory = ToolpathsMemory(),
            display: ToolpathsDisplay = ToolpathsDisplay(),
            designed: Boolean = true,
        ): ToolpathsLayer? {
            // The read finishes even when the caller is cancelled, so the data is freed here, not lost.
            val layer = withContext(Dispatchers.IO + NonCancellable) {
                val box = FloatArray(BOUNDS_SIZE)
                val data = NativeToolpaths.read(path.value, box, designed)
                if (data == 0L) {
                    null
                } else {
                    ToolpathsLayer(
                        path = path,
                        data = data,
                        bounds = LayerBounds(
                            min = Vector3(box[0].toDouble(), box[1].toDouble(), box[2].toDouble()),
                            max = Vector3(box[3].toDouble(), box[4].toDouble(), box[5].toDouble()),
                        ),
                        statistics = NativeToolpaths.statistics(data).toStatistics(),
                        memory = memory,
                        display = display,
                        designed = designed,
                        belt = NativeToolpaths.belt(data)?.let { belt ->
                            ToolpathsBelt(
                                angle = belt.angle,
                                designedShown = designed && belt.designed,
                                nozzleAxis = Vector3(belt.nozzleAxis[0].toDouble(), belt.nozzleAxis[1].toDouble(), belt.nozzleAxis[2].toDouble()),
                                layerZs = belt.layerZs.toList(),
                            )
                        },
                        masses = NativeToolpaths.masses(data)?.toMasses().orEmpty(),
                    )
                }
            }
            try {
                currentCoroutineContext().ensureActive()
            } catch (cancellation: Exception) {
                layer?.release()
                throw cancellation
            }
            if (layer != null) synchronized(memory) { memory.beltView = layer.belt != null }
            return layer
        }
    }
}

private fun NativeToolpathsMasses.toMasses(): List<PrintedMass> {
    var layer = 0
    return kinds.indices.map { index ->
        val box = index * 6
        PrintedMass(
            kind = CenterOfMassKind.entries[kinds[index]],
            printedUpToLayer = List(layerCounts[index]) {
                val at = (layer + it) * 11
                MassSum(
                    mass = sums[at],
                    volume = sums[at + 1],
                    moment = Vector3(sums[at + 2], sums[at + 3], sums[at + 4]),
                    second = Vector3(sums[at + 5], sums[at + 6], sums[at + 7]),
                    cross = Vector3(sums[at + 8], sums[at + 9], sums[at + 10]),
                )
            }.also { layer += layerCounts[index] },
            boxMin = Vector3(boxes[box], boxes[box + 1], boxes[box + 2]).takeIf { boxDefined[index] },
            boxMax = Vector3(boxes[box + 3], boxes[box + 4], boxes[box + 5]).takeIf { boxDefined[index] },
            assembly = assembly[index],
        )
    }
}

private fun NativeToolpathsStatistics.toStatistics(): ToolpathsStatistics {
    fun usage(offset: Int, values: DoubleArray) = FilamentUsage(values[offset], values[offset + 1])
    return ToolpathsStatistics(
        time = time.firstOrNull() ?: 0f,
        stealthTime = time.getOrElse(1) { 0f },
        prepareTime = prepareTime.firstOrNull() ?: 0f,
        stealthPrepareTime = prepareTime.getOrElse(1) { 0f },
        filamentPerRole = roles.withIndex()
            .mapNotNull { (index, role) -> ToolpathsRole.entries.getOrNull(role)?.let { it to usage(index * 2, roleFilament) } }
            .toMap(),
        modelFilament = usage(0, filament),
        supportFilament = usage(2, filament),
        flushedFilament = usage(4, filament),
        wipeTowerFilament = usage(6, filament),
        totalUsedFilament = totalUsedFilament,
        totalWeight = totalWeight,
        totalCost = totalCost,
        totalTravelDistance = totalTravelDistance,
        totalTravelMoves = totalTravelMoves,
        totalSeamDistance = totalSeamDistance,
        totalFilamentChanges = totalFilamentChanges,
        totalExtruderChanges = totalExtruderChanges,
        totalToolChangeTime = totalToolChangeTime,
        moves = ToolpathsMoveType.entries
            .filter { it.ordinal < moveCounts.size }
            .associateWith { MoveStatistics(moveCounts[it.ordinal], moveTimes[it.ordinal * 2], moveDistances[it.ordinal], moveTimes[it.ordinal * 2 + 1]) },
        filamentPerExtruder = extruders.indices.filter { (it + 1) * 8 <= extruderFilament.size }.associate { index ->
            fun column(at: Int) = if (extruderListed[index] and (1 shl at) != 0) usage(index * 8 + at * 2, extruderFilament) else null
            extruders[index] to ExtruderFilament(column(0), column(1), column(2), column(3))
        },
    )
}

private fun NativeToolpathsSnapshot.toView(markerShown: Boolean, translucentFilaments: Boolean): ToolpathsView {
    // GCodeViewer::render_legend()'s append_range(): highest value first.
    val range = when {
        rangeValues.isEmpty() || rangePalette.isEmpty() -> emptyList()
        rangeValues.size == 1 -> listOf(RangeLegend(rangeValues[0], rangePalette[0]))
        rangeValues.size == 2 -> listOf(RangeLegend(rangeValues[1], rangePalette.last()), RangeLegend(rangeValues[0], rangePalette[0]))
        else -> (minOf(rangeValues.size, rangePalette.size) - 1 downTo 0).map { RangeLegend(rangeValues[it], rangePalette[it]) }
    }
    val visibleLast = visibleRange.getOrElse(1) { 0 }
    val lastVisibleMove = moves.indexOfLast { it <= visibleLast }.coerceAtLeast(0)
    return ToolpathsView(
        viewType = ToolpathsViewType.entries.getOrElse(viewType) { ToolpathsViewType.FeatureType },
        layerZs = layersZs.toList(),
        lowerLayer = layersRange.getOrElse(0) { 0 },
        upperLayer = layersRange.getOrElse(1) { 0 },
        roles = roles.indices.mapNotNull { index ->
            ToolpathsRole.entries.getOrNull(roles[index])?.let { RoleLegend(it, roleColors[index], roleVisible[index], roleTimes[index]) }
        },
        options = options.indices.mapNotNull { index ->
            ToolpathsOption.entries.getOrNull(options[index])?.let { OptionLegend(it, optionColors[index], optionVisible[index]) }
        },
        travelsTime = travelsTime,
        estimatedTime = estimatedTime,
        range = range,
        moves = moves.toList(),
        lastVisibleMove = lastVisibleMove,
        // GCodeViewer::shown_filament_color(): opaque unless the filaments are drawn translucent.
        toolColors = toolColors.map { if (translucentFilaments) it else it or OPAQUE },
        usedExtruders = usedExtruders.toList(),
        currentLine = currentLine,
        marker = markerPosition.takeIf { markerShown && it.size == 3 }?.let { Vector3(it[0].toDouble(), it[1].toDouble(), it[2].toDouble()) },
        vertex = takeIf { markerShown }?.vertex(),
        timeMode = ToolpathsTimeMode.entries.getOrElse(timeMode) { ToolpathsTimeMode.Normal },
        layerTimes = layerTimes.toList(),
        canExportToolpaths = visibleExtrusion,
    )
}

private fun NativeToolpathsSnapshot.vertex(): ToolpathsVertex? {
    if (vertexValues.size < VERTEX_VALUES || vertexKinds.size < VERTEX_KINDS) return null
    val values = vertexValues
    return ToolpathsVertex(
        position = Vector3(values[0].toDouble(), values[1].toDouble(), values[2].toDouble()),
        type = ToolpathsMoveType.entries.getOrElse(vertexKinds[0]) { ToolpathsMoveType.Noop },
        role = ToolpathsRole.entries.getOrNull(vertexKinds[1]),
        extrusion = vertexKinds[2] != 0,
        width = values[3],
        height = values[4],
        feedrate = values[5],
        acceleration = values[6],
        jerk = values[7],
        volumetricRate = values[8],
        fanSpeed = values[9],
        temperature = values[10],
        pressureAdvance = values[11],
        layerDuration = values[12],
        estimatedTime = values[13],
        time = values[14],
        layer = vertexKinds[3],
        extruder = vertexKinds[4],
        color = vertexKinds[5],
    )
}

private fun NativeToolpathsSnapshot.speedProfile(): ActualSpeedProfile? {
    if (speedProfile.isEmpty() || speedRange.size < 2) return null
    return ActualSpeedProfile(
        points = List(speedProfile.size / 3) { ActualSpeedPoint(speedProfile[it * 3], speedProfile[it * 3 + 1], speedProfile[it * 3 + 2] != 0f) },
        lowest = speedRange[0],
        highest = speedRange[1],
        levels = speedLevels.indices.map { speedLevels[it] to speedLevelColors.getOrElse(it) { 0 } },
    )
}

/** The alpha of an opaque ARGB colour. */
private const val OPAQUE = 0xFF000000.toInt()

private const val VERTEX_VALUES = 15
private const val VERTEX_KINDS = 6
