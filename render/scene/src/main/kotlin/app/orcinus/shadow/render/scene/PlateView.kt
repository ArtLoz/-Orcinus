package app.orcinus.shadow.render.scene

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.areAnyPressed
import androidx.compose.ui.input.pointer.isAltPressed
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.orcinus.shadow.core.designsystem.theme.OrcaTheme
import app.orcinus.shadow.core.model.ClippingPlane
import app.orcinus.shadow.core.model.BoundingSphere
import app.orcinus.shadow.core.model.CameraView
import app.orcinus.shadow.core.model.CenterOfMassDetails
import app.orcinus.shadow.core.model.CenterOfMassKind
import app.orcinus.shadow.core.model.CenterOfMassView
import app.orcinus.shadow.core.model.GcodeCenterOfMass
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ImexGhosts
import app.orcinus.shadow.core.model.ImexMarkers
import app.orcinus.shadow.core.model.CoordinateSystem
import app.orcinus.shadow.core.model.CopyClearance
import app.orcinus.shadow.core.model.FlatteningPlane
import app.orcinus.shadow.core.model.Manipulation
import app.orcinus.shadow.core.model.PaintKind
import app.orcinus.shadow.core.model.PaintRay
import app.orcinus.shadow.core.model.PaintState
import app.orcinus.shadow.core.model.PlateDescription
import app.orcinus.shadow.core.model.PlateInstanceId
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.ShadowMode
import app.orcinus.shadow.core.model.TextureCamera
import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.core.model.VolumeBox
import app.orcinus.shadow.core.model.VolumeManipulation
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.WipeTower
import app.orcinus.shadow.core.model.beltPurgeTowerObject
import app.orcinus.shadow.core.model.extruderNumber
import app.orcinus.shadow.core.model.mesh
import app.orcinus.shadow.core.model.parseFilamentColor
import app.orcinus.shadow.core.model.rotationPart
import app.orcinus.shadow.core.model.scalingFactor
import app.orcinus.shadow.render.scene.math.Affine3
import app.orcinus.shadow.render.scene.math.Box3
import app.orcinus.shadow.render.scene.math.Line3
import app.orcinus.shadow.render.scene.math.Matrix4
import app.orcinus.shadow.render.scene.math.Vec3
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The scale gizmo of a volume selected alone: the transformation of the
 * reference system (Selection::get_bounding_box_in_reference_system()'s
 * trafo — none, the copy's, or the volume's own in the world) and the
 * volume's box there; the copy's transformation and the volume's own in it,
 * which the scale a drag reaches is told by (GLGizmoScale3D::get_tooltip()).
 */
data class VolumeScaleFrame(
    val reference: Transform3,
    val box: VolumeBox,
    val instance: Transform3 = Transform3.IDENTITY,
    val volume: Transform3 = Transform3.IDENTITY,
)

/**
 * OrcaSlicer's 3D plate view: the printer's plate with the objects on it,
 * drawn with OrcaSlicer's shaders and camera.
 *
 * As on OrcaSlicer's canvas, touching an object selects it and dragging it
 * moves it over the plate; touching empty space clears the selection. Holding
 * an object, as a right click does, asks for its context menu. The active
 * [gizmo] shows on the selected object, and dragging its grabbers manipulates
 * the object. One finger elsewhere orbits, two fingers pan and pinch to zoom
 * and, twisted, turn the view about the vertical, and a double tap on empty
 * space returns to the plate view. A mouse works as on the desktop: the left
 * button picks and turns the view, the middle and right buttons pan, a right
 * click opens the menu a held finger opens, the wheel zooms, and what the
 * pointer rests on shows as the desktop shows it hovered.
 *
 * [plate] is the engine's description of the plate, null until it arrives;
 * [objects] are the plate's objects, painted with the filament colour, and
 * [selectedObject] indexes them. Objects change only while [editable]; a
 * finished manipulation reports the object's new placement to [onPlaceObject],
 * a selection of several dragged together the placements of its copies to
 * [onPlaceObjects], and a held object its index and the finger's position in the view to
 * [onOpenObjectMenu]. A [layer], such as the G-code toolpaths of the preview,
 * is drawn after the bed; the view owns it and releases it when it is replaced.
 */
@Composable
fun PlateView(
    plate: PlateDescription?,
    objects: List<PlateObject>,
    /** The wipe tower of the plate, drawn when the plate prints with several filaments. */
    wipeTower: WipeTower? = null,
    /** The colour of every filament of the plate, which the tower takes its own from. */
    filamentColors: List<ColorRgba> = emptyList(),
    /** The tower the last slice built, which replaces the estimated box. */
    builtWipeTower: ScenePath? = null,
    /** GLCanvas3D::WipeTowerInfo::apply_wipe_tower(): the tower was dragged to that corner. */
    onMoveWipeTower: (x: Double, y: Double) -> Unit = { _, _ -> },
    /** The painting tool open on an object: a finger on it paints instead of moving it. */
    painting: PaintingView? = null,
    /**
     * A touch of the finger painting, as rays in world coordinates: where it
     * is, then its path on the screen back to its last touch, which [rays]
     * ends with (get_projected_mouse_positions()); [starts] is true for the
     * first touch of a stroke.
     */
    onPaint: (rays: List<PaintRay>, starts: Boolean) -> Unit = { _, _ -> },
    /** The finger that painted let go: the stroke ended. */
    onPaintEnd: () -> Unit = {},
    /**
     * The texture displacement tool's "Adjust placement" while it is on: its
     * handle is drawn on the model, a finger on it moves the texture and two
     * fingers on it scale and turn it; elsewhere the finger turns the camera
     * and paints nothing. Null while it is off.
     */
    textureAdjust: TextureAdjustView? = null,
    /** The placement the handle left the texture in. */
    onTextureAdjust: (TextureAdjustTouch) -> Unit = {},
    /**
     * The texture displacement tool's views of the part it textures ("Fast",
     * "Checker", "Distortion"), the islands selected in its UV editor and the
     * seams marked on its layer; null while the tool is closed.
     */
    textureView: TextureView? = null,
    /** The cut gizmo open on a copy: the view shows that copy alone, cut by the plane with its grabbers. */
    cut: CutView? = null,
    /** The plane a grabber moved or turned it to; [finished] once the finger let go. */
    onCutPlane: (plane: Transform3, finished: Boolean) -> Unit = { _, _ -> },
    /** A tap on the plane outside the section: flip_cut_plane(). */
    onFlipCutPlane: () -> Unit = {},
    /** What a finger does to the connectors while their window is open. */
    onCutConnector: (CutConnectorEvent) -> Unit = {},
    /** A long press with the cut gizmo open (a right click): the piece under the finger goes to the other part. */
    onCutPart: (origin: Vector3, direction: Vector3) -> Unit = { _, _ -> },
    /** The cut line a finger draws while "Draw cut line" is on. */
    onCutLine: (CutLineEvent) -> Unit = {},
    /** GLGizmoBase::INV_ZOOM as it changes: millimetres per desktop pixel at the camera's target. */
    onPixelSize: (Double) -> Unit = {},
    selectedObject: Int?,
    /** Every selected object, which the scene draws as selected; the tools work on a single one. */
    selectedObjects: Set<Int> = setOfNotNull(selectedObject),
    gizmo: PlateGizmo?,
    flatteningPlanes: List<FlatteningPlane>,
    /** The meshes drawn with the edges of their triangles over them. */
    wireframes: Set<ScenePath> = emptySet(),
    editable: Boolean,
    onSelectObject: (Int?) -> Unit,
    /** The assembly view's "Part" selection: a tap on the volume drawn as a mesh (its key) of the copy at an index. */
    onSelectVolume: (index: Int, key: String) -> Unit = { _, _ -> },
    /** A double tap on the volume drawn as a mesh (its key) of the copy at an index: GLCanvas3D's double click on a text or an SVG. */
    onDoubleTapVolume: (index: Int, key: String) -> Unit = { _, _ -> },
    /**
     * Any double tap of the 3D view, after its taps changed the selection:
     * GLCanvas3D::on_mouse()'s double click, which switches the settings to
     * the selected object or to the global ones. The assembly view has none.
     */
    onDoubleTap: () -> Unit = {},
    /**
     * The page's selection mode, which stands in for the keys a phone has not:
     * a tap on a copy adds it to the selection or takes it out (a Ctrl click),
     * and a finger drawn over empty space draws a rectangle that adds what it
     * covers (Ctrl and Shift held).
     */
    selectionMode: Boolean = false,
    /** A Ctrl click on the copy at an index: it joins the selection, or leaves it. */
    onToggleObject: (Int) -> Unit = {},
    /** GLCanvas3D::_update_selection_from_hover() of the rectangle: the copies at the indexes join the selection. */
    onAddObjects: (Set<Int>) -> Unit = {},
    onPlaceObject: (index: Int, placement: Transform3, manipulation: Manipulation) -> Unit,
    onOpenObjectMenu: (index: Int, position: Offset) -> Unit,
    onPlaceObjects: (placements: List<Pair<Int, Transform3>>, manipulation: Manipulation) -> Unit = { _, _ -> },
    contentDescription: String,
    modifier: Modifier = Modifier,
    layer: PlateLayer? = null,
    /**
     * A finger held on empty space: the canvas's menu there, at that position:
     * the menu of the plate under the finger (on_plate_right_click(),
     * MenuFactory::plate_menu()), or off the plates MenuFactory::default_menu
     * (plate null); null for none.
     */
    onOpenPlateMenu: ((position: Offset, plate: Int?) -> Unit)? = null,
    /** Where every plate stands, in their order (PartPlateList); the objects stand among them. */
    plateOrigins: List<Point2> = listOf(Point2(0.0, 0.0)),
    /** The plate the view works on, which the bed model stands under and the objects are judged by. */
    currentPlate: Int = 0,
    /** A tap on another plate, which selects it (Plater::select_plate_by_hover_id); null where plates are not picked. */
    onSelectPlate: ((Int) -> Unit)? = null,
    /** Another current plate turns the view to it, as the preview's plate bar does (Plater::select_sliced_plate). */
    followCurrentPlate: Boolean = false,
    /** What the view writes over every plate (PartPlate::generate_plate_name_texture). */
    plateNames: List<String> = emptyList(),
    /** The IDEX/IQEX mode every plate prints in, whose zones it shows (PartPlate::render_imex_zones()). */
    plateImexModes: List<String> = emptyList(),
    /** The Preferences' orbit speed multiplier (camera_orbit_mult). */
    orbitSpeed: Double = 1.0,
    /** The Preferences' "Use free camera" (use_free_camera): the finger turns the view freely, not about the vertical. */
    freeCamera: Boolean = false,
    /** The Preferences' "Zoom to mouse position" (zoom_to_mouse): a pinch zooms towards the fingers, not the view's centre. */
    zoomToFingers: Boolean = false,
    /** The Preferences' multisampling (opengl_antialiasing_samples); unsupported counts fall back to none. */
    antialiasingSamples: Int = 4,
    /** The Preferences' graphics: FXAA, the FPS cap and the FPS overlay. */
    graphics: PlateGraphics = PlateGraphics(),
    /** The View menu's projection, axes and grid. */
    options: PlateViewOptions = PlateViewOptions(),
    /** Camera::set_type() by Auto Perspective, which OrcaSlicer.conf keeps (use_perspective_camera). */
    onPerspectiveChange: (Boolean) -> Unit = {},
    /** The View menu's commands to the camera: its views and the zoom button. */
    camera: PlateViewCamera? = null,
    /** The canvas's "Overhangs": slope.normal_z they are tinted from; null while they are hidden. */
    overhangNormalZ: Float? = null,
    /** The canvas's "Labels": what each labelled copy's label reads, by the copy's index; none while they are hidden. */
    labels: Map<Int, PlateLabel> = emptyMap(),
    /** "Smooth normals" (opengl_phong_smooth_normals): the meshes are read with smooth normals. */
    smoothNormals: Boolean = false,
    /** The sequential printing's clearances while the plate's validation fails; null for none. */
    clearance: PlateClearance? = null,
    /** The height range the object list edits (Selection::render_sidebar_layers_hints()); null for none. */
    layerRangeHint: LayerRangeHint? = null,
    /** The field of the move, rotate or scale window being edited, shown as arrows at the selection; null for none. */
    sidebarHint: SidebarHint? = null,
    /** The plate prints by object (print_sequence), so a gizmo's drag shows no sinking contours. */
    printsByObject: Boolean = false,
    /**
     * The extruder's clearance heights while the plate prints by object: the
     * current plate shows its height limits (PartPlate::render_height_limit());
     * null while it prints by layer.
     */
    sequentialPrint: ExtruderClearance? = null,
    /**
     * Every copy's clearance outline about its offset, by the copy's index,
     * which a finger dragging copies shows where they go
     * (GLCanvas3D::update_sequential_clearance()); empty for none.
     */
    copyClearances: List<CopyClearance> = emptyList(),
    /** The plate type of the current plate (PartPlate::get_bed_type()), whose pictures a Bambu Lab plate shows. */
    bedType: String? = null,
    /** The calibration lines a Bambu Lab plate shows in the 3D view (_render_platelist()'s render_cali). */
    calibrationLogo: Boolean = false,
    /** GizmoObjectManipulation::get_coordinates_type(): the axes the selection's box stands along. */
    selectionCoordinates: CoordinateSystem = CoordinateSystem.WORLD,
    /** GLGizmosManager::is_running(): a tool is open, which hides the selection's box. */
    gizmoRunning: Boolean = false,
    /** The preview's shells (GCodeViewer::load_shells()); null for none. */
    shells: PlateShells? = null,
    /** GCodeViewer's tool marker, the plate's hotend model standing at this point; null while it hides. */
    toolMarker: Vector3? = null,
    /** Marker::set_nozzle_axis(): the nozzle's axis, tilted in a belt print's designed view; null for straight down. */
    toolMarkerAxis: Vector3? = null,
    /**
     * GCodeViewer::render_markers()' IDEX/IQEX carriages: the markers of the
     * secondary carriages beside [toolMarker] and the toolhead boxes, while the
     * current plate prints in a parallel mode; null for none.
     */
    imexMarkers: ImexMarkers? = null,
    /**
     * The ghosts of the current plate's secondary IDEX/IQEX heads
     * (PartPlate::get_imex_ghost_volumes()), drawn after the transparent
     * volumes; null for none.
     */
    imexGhosts: ImexGhosts? = null,
    /**
     * The printer's toolhead collision volumes on the plates beside their
     * geometry (PartPlate::render_exclusion_volume_previews()): the prisms'
     * heights, the borders' colours and the copies' intersections, which a
     * drag of the copies hides until new ones come; null for none.
     */
    exclusion: PlateExclusion? = null,
    /** A tap on a ghost (Plater::on_imex_ghost_click()): the physical head it is of. */
    onImexGhostTap: (head: Int) -> Unit = {},
    /**
     * The canvas's center of mass markers (GLCanvas3D::CenterOfMass) while
     * "Center of mass" shows them; null while they hide. A tap on a marker
     * shows its details, a tap elsewhere hides them.
     */
    centerOfMass: CenterOfMassView? = null,
    /**
     * The preview's center of mass markers, of the G-code's masses: of the
     * finished print and of what is printed up to the top layer shown; null
     * while they hide.
     */
    gcodeCenterOfMass: GcodeCenterOfMass? = null,
    /** CenterOfMass::render_details(): the window of the picked marker's details, which [onClose] closes. */
    centerOfMassDetails: @Composable (details: CenterOfMassDetails, onClose: () -> Unit) -> Unit = { _, _ -> },
    /**
     * The variable layer height while it is on: the object it edits is drawn
     * in the colours of its layers, and the bar the page placed with
     * [LayerHeightBar] shows them too.
     */
    layerEditing: LayerEditingView? = null,
    /** The text tool's text, which a finger drags over its object's surface (SurfaceDrag); null while it is closed. */
    textDrag: TextDragView? = null,
    /** The text's transformation in its object where the finger let it go. */
    onTextDragged: (Transform3) -> Unit = {},
    /** The text or SVG let go on its rotation ring, turned by the angle (radians) about its own Z axis. */
    onTextTurned: (Double) -> Unit = {},
    /**
     * The measuring tool while it is open (GLGizmoMeasure): the view shows the
     * measured volumes alone, a finger on them explores their features and
     * selects one where it lets go, and the selections are highlighted and
     * dimensioned. Null while it is closed.
     */
    measure: MeasureView? = null,
    /** What a finger does with the measuring tool open. */
    onMeasure: (MeasureTouch) -> Unit = {},
    /** The distance label's "Edit to scale", with the distance it reads in millimetres. */
    onEditMeasureDistance: (Double) -> Unit = {},
    /**
     * The brim ears tool while it is open (GLGizmoBrimEars): its ears are
     * drawn, a finger on the copy places one and a finger on an ear selects,
     * drags or removes it. Null while it is closed.
     */
    brimEars: BrimEarsView? = null,
    /** What a finger does with the brim ears tool open. */
    onBrimEars: (BrimEarsTouch) -> Unit = {},
    /**
     * The mesh boolean tool while it is open (GLGizmoMeshBoolean): its volumes
     * are framed, and a finger on a volume of its copy picks it. Null while
     * it is closed.
     */
    meshBoolean: MeshBooleanView? = null,
    /** The mesh file of the volume a finger picked with the mesh boolean tool open. */
    onMeshBooleanPick: (String) -> Unit = {},
    /**
     * The move and scale gizmos' reference system for their windows' "Object
     * coordinates": the selected copy's placement, which turns the gizmo's box,
     * arrows and grabbers to the copy's axes; null for world coordinates.
     */
    moveFrame: Transform3? = null,
    /**
     * The assembly view while it shows (AssembleView): every copy's model parts
     * where they stand in the assembly, spread by its explosion ratio, under a
     * camera of the view's own; null for the 3D view.
     */
    assembly: AssemblyView? = null,
    /** The size of the assembly view's selection, which its "Assembly Info" tells; null while nothing is selected. */
    onAssemblySelection: (Vector3?) -> Unit = {},
    /** A gizmo of the assembly view placed the copy at [index]: its new assemble transformation. */
    onPlaceInAssembly: (index: Int, assemble: Transform3, manipulation: Manipulation) -> Unit = { _, _, _ -> },
    /** The plane of the assembly view's section view, its normal and offset, as it changes while it clips. */
    onAssemblySection: (normal: Vector3, offset: Double) -> Unit = { _, _ -> },
    /** The canvas section view (GLCanvas3D::SectionView) of the 3D view or of the assembly view; null for none. */
    canvasSection: CanvasSectionView? = null,
    /** align_section_view_to_camera(): the direction the view aims the section along, -get_dir_forward(). */
    onSectionAim: (normal: Vector3) -> Unit = {},
    /**
     * Selection::Volume: the mesh of the selected copy's volume the object
     * list selected alone, which is drawn selected and which the move gizmo
     * and a finger move alone; null while copies are selected.
     */
    selectedVolume: String? = null,
    /** Volumes of the selected copy drawn selected while no volume is selected alone, as its cut connectors. */
    highlightedVolumes: Set<String> = emptySet(),
    /**
     * Selection::get_bounding_sphere() of the selected volume in the world,
     * which the rotation gizmo turns it about; null until the engine measured
     * it, when the gizmo waits.
     */
    selectedVolumeSphere: BoundingSphere? = null,
    /**
     * A group of copies holds a part of a cut (GUI_ObjectList's
     * disable_ununiform_scale), so its scale gizmo keeps the corner grabbers alone.
     */
    groupUniformScale: Boolean = false,
    /** Selection::get_bounding_sphere() of a group of copies while the rotation gizmo shows, which its window turns them about. */
    onGroupSphere: (BoundingSphere?) -> Unit = {},
    /** The scale gizmo of the selected volume: its reference system and box there; null until the engine measured it. */
    selectedVolumeScale: VolumeScaleFrame? = null,
    /** The painting tool's section plane as the view placed it, its normal and offset. */
    onPaintSection: (normal: Vector3, offset: Double) -> Unit = { _, _ -> },
    /**
     * GLCanvas3D::do_move() and do_rotate() of a volume: the selected volume
     * of the copy at [index] changed by [change] in the world; the app places it.
     */
    onPlaceVolume: (index: Int, change: Transform3, manipulation: VolumeManipulation) -> Unit = { _, _, _ -> },
    /**
     * A press of the view, by a finger or a mouse button, before the view
     * takes it: GLCanvas3D::on_mouse() takes the keyboard to the canvas on a
     * button down (m_canvas->SetFocus()).
     */
    onPress: () -> Unit = {},
    /**
     * GLGizmosManager::on_mouse_wheel(), and the assembly view's: a turn of the
     * wheel with Ctrl or Alt held, which the open tool takes (true) before the
     * view zooms (false).
     */
    onToolWheel: (ToolWheel) -> Boolean = { false },
) {
    // OpenGLManager::create_wxglcanvas(): the samples are chosen with the
    // surface, so another count builds the view anew.
    key(antialiasingSamples) {
        val context = LocalContext.current
        val density = LocalDensity.current.density
        val colors = OrcaTheme.colors
        val surface = remember { PlateSurfaceView(context, antialiasingSamples) }
        val controller = surface.controller
        // The assembly view's canvas shows no overhangs ("Overhangs" works on the
        // Prepare page's 3D view alone), no clearance and no labels.
        val inAssembly = assembly != null
        val shownLabels = if (inAssembly) emptyMap() else labels
        val labelPlacements by controller.labelPlacements.collectAsState()
        val measureDimensions by controller.measureDimensions.collectAsState()
        val fps by controller.fps.collectAsState()
        PlateViewSettings(
            controller = controller,
            surface = surface,
            inAssembly = inAssembly,
            shownLabels = shownLabels,
            plate = plate,
            layer = layer,
            plateOrigins = plateOrigins,
            currentPlate = currentPlate,
            followCurrentPlate = followCurrentPlate,
            plateNames = plateNames,
            plateImexModes = plateImexModes,
            orbitSpeed = orbitSpeed,
            freeCamera = freeCamera,
            zoomToFingers = zoomToFingers,
            graphics = graphics,
            options = options,
            onPerspectiveChange = onPerspectiveChange,
            camera = camera,
            overhangNormalZ = overhangNormalZ,
            smoothNormals = smoothNormals,
            clearance = clearance,
            layerRangeHint = layerRangeHint,
            sidebarHint = sidebarHint,
            printsByObject = printsByObject,
            sequentialPrint = sequentialPrint,
            copyClearances = copyClearances,
            bedType = bedType,
            calibrationLogo = calibrationLogo,
            selectionCoordinates = selectionCoordinates,
            gizmoRunning = gizmoRunning,
        )
        PlateSceneLoading(
            controller = controller,
            inAssembly = inAssembly,
            plate = plate,
            objects = objects,
            wipeTower = wipeTower,
            filamentColors = filamentColors,
            builtWipeTower = builtWipeTower,
            painting = painting,
            wireframes = wireframes,
            plateOrigins = plateOrigins,
            currentPlate = currentPlate,
            smoothNormals = smoothNormals,
            shells = shells,
            toolMarker = toolMarker,
            toolMarkerAxis = toolMarkerAxis,
            imexMarkers = imexMarkers,
            assembly = assembly,
        )

        PlateToolMeshes(
            controller = controller,
            painting = painting,
            textureView = textureView,
            cut = cut,
            smoothNormals = smoothNormals,
            brimEars = brimEars,
            assembly = assembly,
            canvasSection = canvasSection,
        )
        // The copies of the object the variable layer height edits, numbered as the scene numbers the copies.
        val layerEditingIndexes = layerEditing?.let { open ->
            var index = 0
            buildSet {
                for (plateObject in objects) {
                    for (instance in plateObject.instances.indices) {
                        if (plateObject.mesh == open.mesh) add(index)
                        index++
                    }
                }
            }
        }.orEmpty()

        PlateControllerBinding(
            controller = controller,
            objects = objects,
            onMoveWipeTower = onMoveWipeTower,
            painting = painting,
            onPaint = onPaint,
            onPaintEnd = onPaintEnd,
            textureAdjust = textureAdjust,
            onTextureAdjust = onTextureAdjust,
            textureView = textureView,
            cut = cut,
            onCutPlane = onCutPlane,
            onFlipCutPlane = onFlipCutPlane,
            onCutConnector = onCutConnector,
            onCutPart = onCutPart,
            onCutLine = onCutLine,
            onPixelSize = onPixelSize,
            selectedObject = selectedObject,
            selectedObjects = selectedObjects,
            gizmo = gizmo,
            flatteningPlanes = flatteningPlanes,
            editable = editable,
            onSelectObject = onSelectObject,
            onSelectVolume = onSelectVolume,
            onDoubleTapVolume = onDoubleTapVolume,
            onDoubleTap = onDoubleTap,
            selectionMode = selectionMode,
            onToggleObject = onToggleObject,
            onAddObjects = onAddObjects,
            onPlaceObject = onPlaceObject,
            onOpenObjectMenu = onOpenObjectMenu,
            onPlaceObjects = onPlaceObjects,
            onOpenPlateMenu = onOpenPlateMenu,
            onSelectPlate = onSelectPlate,
            imexGhosts = imexGhosts,
            exclusion = exclusion,
            onImexGhostTap = onImexGhostTap,
            centerOfMass = centerOfMass,
            gcodeCenterOfMass = gcodeCenterOfMass,
            textDrag = textDrag,
            onTextDragged = onTextDragged,
            onTextTurned = onTextTurned,
            measure = measure,
            onMeasure = onMeasure,
            brimEars = brimEars,
            onBrimEars = onBrimEars,
            meshBoolean = meshBoolean,
            onMeshBooleanPick = onMeshBooleanPick,
            moveFrame = moveFrame,
            assembly = assembly,
            onAssemblySelection = onAssemblySelection,
            onPlaceInAssembly = onPlaceInAssembly,
            onAssemblySection = onAssemblySection,
            canvasSection = canvasSection,
            onSectionAim = onSectionAim,
            selectedVolume = selectedVolume,
            highlightedVolumes = highlightedVolumes,
            selectedVolumeSphere = selectedVolumeSphere,
            groupUniformScale = groupUniformScale,
            onGroupSphere = onGroupSphere,
            selectedVolumeScale = selectedVolumeScale,
            onPaintSection = onPaintSection,
            onPlaceVolume = onPlaceVolume,
        )

        val touchSlop = LocalViewConfiguration.current.touchSlop
        val doubleTapTimeout = LocalViewConfiguration.current.doubleTapTimeoutMillis
        val longPressTimeout = LocalViewConfiguration.current.longPressTimeoutMillis
        val edgePx = with(LocalDensity.current) { GESTURE_EDGE.toPx() }
        // The 3D navigator, which the view draws and takes the touches of where the page placed it.
        val navigatorInput = remember(controller) { NavigatorInput(controller) }
        val press = rememberUpdatedState(onPress)
        val toolWheel = rememberUpdatedState(onToolWheel)
        // The hand that holds the scene while a mouse button pans it.
        val panning by controller.panning.collectAsState()
        var viewOrigin by remember { mutableStateOf<Offset?>(null) }
        val navigatorSlot = camera?.navigatorSlot
        val navigatorSquare = navigatorSlot?.let { slot -> viewOrigin?.let { slot.bounds.translate(-it) } }
        val layerBar = camera?.layerBarSlot?.let { slot -> viewOrigin?.let { slot.translate(-it) } }
        SideEffect {
            controller.setLayerEditing(layerEditing.takeUnless { inAssembly }, layerEditingIndexes, layerBar)
            navigatorInput.square = navigatorSquare
            navigatorInput.density = density
            navigatorInput.touchSlop = touchSlop
        }
        Box(modifier.onGloballyPositioned { viewOrigin = it.boundsInRoot().topLeft }) {
            AndroidView(factory = { surface }, modifier = Modifier.fillMaxSize())
            Box(
                Modifier
                    .fillMaxSize()
                    .semantics { this.contentDescription = contentDescription }
                    .pointerInput(surface) {
                        detectPlateGestures(controller, navigatorInput, touchSlop, doubleTapTimeout, longPressTimeout, edgePx) { press.value() }
                    }
                    .pointerInput(surface) { observeMouse(controller, touchSlop) { toolWheel.value(it) } }
                    .pointerInput(surface) { observeHold(controller) }
                    .pointerHoverIcon(if (panning) PointerIcon(android.view.PointerIcon.TYPE_GRABBING) else PointerIcon.Default),
            )
            SelectionRectangle(controller, colors.accent)
            PaintCursorOverlay(controller)
            if (navigatorSlot != null && navigatorSquare != null) NavigatorCube(controller, navigatorInput, navigatorSquare, navigatorSlot.faceLabels)
            if (shownLabels.isNotEmpty()) ObjectLabels(labelPlacements, shownLabels, Modifier.fillMaxSize())
            CenterOfMassDetailsWindow(controller, centerOfMassDetails)
            GizmoHintLabel(controller)
            measureDimensions?.let { dimensions ->
                MeasureDimensionsOverlay(
                    dimensions = dimensions,
                    imperial = measure?.imperial == true,
                    units = measure?.units.orEmpty(),
                    editDescription = measure?.editToScaleDescription.orEmpty(),
                    dark = colors.isDark,
                    onEditDistance = onEditMeasureDistance,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // GLCanvas3D::_render_fps_overlay(): nothing until the first second is measured.
            if (graphics.fpsOverlay && fps >= 0) {
                BasicText(
                    text = "FPS: $fps",
                    style = OrcaTheme.typography.body12.copy(color = Color.White),
                    modifier = Modifier
                        .align(graphics.fpsAlignment)
                        .padding(graphics.fpsPadding)
                        .background(Color.Black.copy(alpha = FPS_BACKGROUND_ALPHA), RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
    }
}

/** GLSelectionRectangle::render(): the rectangle in dashes of the ORCA colour while a finger draws it. */
@Composable
private fun SelectionRectangle(controller: PlateViewController, color: Color) {
    val rect by controller.rectangle.collectAsState()
    val shown = rect ?: return
    val dash = with(LocalDensity.current) { SELECTION_DASH.toPx() }
    val width = with(LocalDensity.current) { SELECTION_LINE.toPx() }
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            color = color,
            topLeft = shown.topLeft,
            size = shown.size,
            style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.75f))),
        )
    }
}

private val SELECTION_DASH = 6.dp
private val SELECTION_LINE = 1.5.dp

/**
 * CenterOfMass::render_details(): the picked marker's details in a window
 * beside it, its left edge two marker radii right of the marker and centred
 * on it, kept on the view. ImGui draws it over everything the canvas shows,
 * so it stands in a window of its own over the screen's controls (the layer
 * slider and the buttons the screen lays over the view). That window takes
 * no touch: a finger on it reaches the view, which turns as over empty space,
 * as a drag on the desktop's window moves the view, and a tap on it closes it.
 */
@Composable
private fun CenterOfMassDetailsWindow(controller: PlateViewController, content: @Composable (CenterOfMassDetails, () -> Unit) -> Unit) {
    val shown by controller.centerOfMassShown.collectAsState()
    val details = shown ?: return
    // The view's bounds the window keeps to, filling the view as the Box of the view does.
    Box(Modifier.fillMaxSize()) {
        val position = remember(controller, details) {
            object : PopupPositionProvider {
                override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                    val x = details.x.roundToInt().coerceIn(0, (anchorBounds.width - popupContentSize.width).coerceAtLeast(0))
                    val y = (details.y - popupContentSize.height / 2f).roundToInt()
                        .coerceIn(0, (anchorBounds.height - popupContentSize.height).coerceAtLeast(0))
                    controller.centerOfMassDetailsBounds =
                        Rect(x.toFloat(), y.toFloat(), (x + popupContentSize.width).toFloat(), (y + popupContentSize.height).toFloat())
                    return IntOffset(anchorBounds.left + x, anchorBounds.top + y)
                }
            }
        }
        Popup(
            popupPositionProvider = position,
            properties = PopupProperties(
                flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            content(details.details) { controller.hideCenterOfMass() }
        }
    }
}

/** A gizmo's value as a finger drags its grabber, and the finger's place in the view's pixels. */
internal data class GizmoHint(val text: String, val position: Offset)

/**
 * GLCanvas3D::_render_tooltip() of a grabber being dragged
 * (GLGizmosManager::get_tooltip()): the gizmo's value in a small label above
 * the finger, which would hide one beside it, kept on the view.
 */
@Composable
private fun GizmoHintLabel(controller: PlateViewController) {
    val hint by controller.gizmoHint.collectAsState()
    val shown = hint ?: return
    val lift = with(LocalDensity.current) { GIZMO_HINT_LIFT.roundToPx() }
    BasicText(
        text = shown.text,
        style = OrcaTheme.typography.body12.copy(color = Color.White),
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
                val height = if (constraints.hasBoundedHeight) constraints.maxHeight else placeable.height
                layout(width, height) {
                    val x = (shown.position.x - placeable.width / 2f).roundToInt().coerceIn(0, (width - placeable.width).coerceAtLeast(0))
                    val y = (shown.position.y - lift - placeable.height).roundToInt().coerceIn(0, (height - placeable.height).coerceAtLeast(0))
                    placeable.place(x, y)
                }
            }
            .background(Color.Black.copy(alpha = GIZMO_HINT_ALPHA), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 3.dp),
    )
}

/** How far above the finger the gizmo's value shows, and how dark its label is. */
private val GIZMO_HINT_LIFT = 56.dp
private const val GIZMO_HINT_ALPHA = 0.75f

/** The axes' names in the gizmos' tooltips. */
private val AXIS_NAMES = listOf("X", "Y", "Z")

private val DEFAULT_FILAMENT_COLOR = ColorRgba(0xF2 / 255f, 0x75 / 255f, 0x4E / 255f)

/**
 * The View menu's settings of the view (OrcaSlicer.conf): [perspective]
 * (use_perspective_camera), [autoPerspective] (auto_perspective), [axes]
 * (show_axes), [gridlines] (show_plate_gridlines) and [outline]
 * (show_outline, which the preview has not).
 */
data class PlateViewOptions(
    val perspective: Boolean = true,
    val autoPerspective: Boolean = false,
    val axes: Boolean = true,
    val gridlines: Boolean = true,
    val outline: Boolean = false,
    /**
     * GLCanvas3D::_is_realistic_view_enabled(): opengl_realistic_mode, which
     * the Preview page takes with opengl_realistic_preview alone.
     */
    val realistic: Boolean = false,
    /** opengl_realistic_phong: the realistic view's volumes take the phong shader. */
    val phong: Boolean = true,
    /** opengl_realistic_shadows: the realistic view's shadows, none in the assembly view. */
    val shadows: ShadowMode = ShadowMode.OFF,
    /** opengl_phong_ssao: the realistic view's SSAO pass. */
    val ssao: Boolean = false,
    /** opengl_realistic_gloss: the realistic view's glossy toolpaths. */
    val gloss: Boolean = true,
    /** Plater::is_show_xray(): the canvas menu's "X-Ray", which draws the volumes see-through. */
    val xray: Boolean = false,
)

/**
 * The View menu's commands to the camera of the [PlateView] it is given to:
 * a view of the camera, "Default View", and the canvas's zoom button.
 */
class PlateViewCamera internal constructor(
    /** The camera's view the page kept through the activity's recreation, until the view takes it. */
    private var restoredState: DoubleArray?,
) {
    constructor() : this(null)

    /** The view's controller while it is shown. */
    internal var controller: PlateViewController? by mutableStateOf(null)

    internal fun takeRestoredState(): DoubleArray? = restoredState.also { restoredState = null }

    internal companion object {
        /** The camera's view, kept through the page's saved state as a desktop window keeps it while it is resized. */
        val Saver = Saver<PlateViewCamera, DoubleArray>(
            save = { it.controller?.savedCameraState() ?: it.restoredState },
            restore = { PlateViewCamera(it) },
        )
    }

    /** Where the page placed the 3D navigator ([PlateNavigator]); null while it shows none. */
    internal var navigatorSlot: NavigatorSlot? by mutableStateOf(null)

    /** Where the page placed the variable layer height bar ([LayerHeightBar]), in the root's pixels; null while it shows none. */
    internal var layerBarSlot: Rect? by mutableStateOf(null)

    /** GLCanvas3D::select_view() */
    fun selectView(view: CameraView) {
        controller?.selectView(view)
    }

    /** The View menu's "Default View": the plate view framing the plate. */
    fun defaultView() {
        controller?.defaultView()
    }

    /** The zoom button of the canvas toolbar: the plate view framing the selection, or the plate. */
    fun zoomToFit() {
        controller?.zoomToFit()
    }

    /** GLCanvas3D::zoom_to_bed(), the Speed Dial's "Fit Bed to View": the plate framed, the view kept. */
    fun zoomToBed() {
        controller?.zoomToBed()
    }

    /** GLCanvas3D::zoom_to_selection(): the camera frames the selection as it looks; nothing without one. */
    fun zoomToSelection() {
        controller?.zoomToSelection()
    }

    /**
     * Plater::new_project() and load_project(): the view from the front and
     * above (select_view("topfront")), framing the bed of a new project
     * (requires_zoom_to_bed) or, [allPlates], every plate of an opened one
     * (requires_zoom_to_plate = REQUIRES_ZOOM_TO_ALL_PLATE), once the view
     * has its plates, as the next frame does.
     */
    fun projectView(allPlates: Boolean) {
        controller?.requestProjectView(allPlates)
    }

    /**
     * Plater::priv::apply_free_camera_correction() of update_ui_from_settings(),
     * which the View menu's "Use Perspective View" and "Use Orthogonal View"
     * run: with "Use free camera" on, the camera stands up again.
     */
    fun applyFreeCameraCorrection() {
        controller?.applyFreeCameraCorrection()
    }

    /**
     * Where a ray through [at] of the view (the copy's volume whose outline
     * on the screen centres nearest the view's centre without it, as
     * start_create_volume_without_position() looks) hits the copy [copy]
     * first, with the surface's normal there; null where it misses.
     */
    fun surfaceHit(copy: Int, at: Offset? = null): SurfaceHit? = controller?.surfaceHit(copy, at?.x, at?.y)?.let { (point, normal) ->
        SurfaceHit(Vector3(point.x, point.y, point.z), Vector3(normal.x, normal.y, normal.z))
    }

    /** CameraUtils::get_z0_position(): where a ray through [at] of the view, or through its centre, meets the bed. */
    fun bedPoint(at: Offset? = null): Point2? = controller?.bedPoint(at?.x, at?.y)

    /** Where the camera stands, where it looks and whether in perspective (Camera::get_position(), get_dir_forward()). */
    fun eye(): CameraEye? = controller?.eye()

    /**
     * Camera::get_view_matrix(), get_projection_matrix() and get_viewport() as
     * the view drew its last frame, the matrices column-major; the viewport's
     * pixels are the view's own, from its top left.
     */
    fun matrices(): TextureCamera? = controller?.matrices()

    /** GLCanvas3D::_update_camera_zoom(1.0) of 'I', or (-1.0) of 'O'. */
    fun zoomStep(zoomIn: Boolean) {
        controller?.zoomStep(if (zoomIn) 1.0 else -1.0)
    }

    /**
     * The arrow keys (TranslationProcessor): the selection moves by [x] and
     * [y] steps of 10 mm, 1 mm when [fine], along the camera's axes with
     * [cameraSpace]; false when nothing moves.
     */
    fun moveSelection(x: Int, y: Int, fine: Boolean, cameraSpace: Boolean): Boolean = controller?.keyMove(x, y, fine, cameraSpace) == true

    /** Page Up and Page Down: the selection turns by 45° about Z; false when nothing turns. */
    fun rotateSelection(counterclockwise: Boolean): Boolean = controller?.keyRotate(counterclockwise) == true

    /** The arrow or page key let go: what the keys did is placed (do_move(), do_rotate()). */
    fun endKeyManipulation() {
        controller?.endKeyManipulation()
    }
}

/** The camera's position and forward direction, in world coordinates, and whether it looks in perspective. */
data class CameraEye(val position: Vector3, val forward: Vector3, val perspective: Boolean)

/** A point of a surface, with the surface's normal there, in world coordinates. */
data class SurfaceHit(val position: Vector3, val normal: Vector3)

/** A [PlateViewCamera] for as long as the page is shown, its view kept when a turn or a resized window builds the page anew. */
@Composable
fun rememberPlateViewCamera(): PlateViewCamera = rememberSaveable(saver = PlateViewCamera.Saver) { PlateViewCamera() }

/** Camera::select_view()'s auto_type(): the side views are orthographic, the others in perspective. */
private val CameraView.prefersPerspective: Boolean
    get() = this == CameraView.ISO || this == CameraView.TOP_FRONT || this == CameraView.PLATE

/** ImGui::SetNextWindowBgAlpha(0.35f) of the FPS overlay. */
private const val FPS_BACKGROUND_ALPHA = 0.35f

/**
 * The Preferences' graphics (the Graphics tab): [fxaa] (opengl_fxaa_enabled),
 * [fpsCap] (opengl_fps_cap, 0 for none) and [fpsOverlay]
 * (opengl_show_fps_overlay), which the page places at [fpsAlignment] with
 * [fpsPadding], clear of its own controls.
 */
data class PlateGraphics(
    val fxaa: Boolean = false,
    val fpsCap: Int = 0,
    val fpsOverlay: Boolean = false,
    val fpsAlignment: Alignment = Alignment.TopEnd,
    val fpsPadding: PaddingValues = PaddingValues(10.dp),
)

/** Gestures that start this close to the start edge are left to the app's drawer and the system. */
private val GESTURE_EDGE = 20.dp

/**
 * GLCanvas3D::on_mouse() for a touch screen. A finger pressing a gizmo grabber
 * takes it; one pressing an object selects it at once, as the left button
 * does. What the finger holds moves once it travels past the touch slop, so a
 * tap never nudges an object; held in place for a long press, an object opens
 * its context menu instead, as the right button does. A second finger ends the
 * move and pans and zooms instead; two fingers twisted past [TWIST_SLOP] turn
 * the view as a rotate gesture does (on_gesture()), so a pinch does not turn it.
 */
private suspend fun PointerInputScope.detectPlateGestures(
    controller: PlateViewController,
    navigator: NavigatorInput,
    touchSlop: Float,
    doubleTapTimeoutMillis: Long,
    longPressTimeoutMillis: Long,
    edgePx: Float,
    onPress: () -> Unit,
) {
    var lastTapUptime = 0L
    var lastObjectTapUptime = 0L
    val clicks = MouseClicks()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = true)
        if (down.type == PointerType.Mouse) {
            onPress()
            mouseGesture(controller, navigator, down, touchSlop, doubleTapTimeoutMillis, clicks)
            return@awaitEachGesture
        }
        if (down.position.x < edgePx) return@awaitEachGesture
        onPress()
        if (with(navigator) { handle(down) }) return@awaitEachGesture
        down.consume()
        // CenterOfMass::on_left_down() after the gizmos: a press on a marker shows its details instead of
        // selecting, and one on their window is no press on the canvas (details_contain()); either lets the
        // finger turn the view, as the 2.5.1 window lets a drag on it.
        val onMassDetails = controller.inCenterOfMassDetails(down.position.x, down.position.y)
        val massMarker = if (onMassDetails) {
            null
        } else {
            controller.centerOfMassAt(down.position.x, down.position.y, touchSlop)
                ?.takeUnless { controller.gizmoAt(down.position.x, down.position.y, touchSlop * GRABBER_TOUCH_SLOPS) }
        }
        val pressedObject = !onMassDetails && massMarker == null && controller.press(down.position.x, down.position.y, touchSlop * GRABBER_TOUCH_SLOPS)
        var positions = mapOf(down.id to down.position)
        var dragging = false
        var multiTouch = false
        var menuOpened = false
        var longPressed = false
        var rectangle = false
        var travelled = 0f
        var twisted = 0.0
        var twisting = false
        while (true) {
            // A finger held still on an object, or on empty space, asks for a menu.
            val holding = (controller.holdsObject || !pressedObject) && !dragging && !multiTouch && !longPressed && !onMassDetails
            val event = if (holding) {
                val remaining = down.uptimeMillis + longPressTimeoutMillis - SystemClock.uptimeMillis()
                withTimeoutOrNull(remaining.coerceAtLeast(0L)) { awaitPointerEvent() }
            } else {
                awaitPointerEvent()
            }
            if (event == null) {
                longPressed = true
                // A right click off the details hides them (CenterOfMass::hide_details()).
                controller.hideCenterOfMass()
                // GLCanvas3D::on_mouse() for a right click: the object's context
                // menu, and the finger no longer moves it; over empty space the
                // canvas's own menu. Over a marker, the object under it is pressed first.
                menuOpened = if (pressedObject || (massMarker != null && controller.press(down.position.x, down.position.y, touchSlop * GRABBER_TOUCH_SLOPS))) {
                    controller.openObjectMenu(down.position.x, down.position.y)
                } else {
                    controller.openPlateMenu(down.position.x, down.position.y)
                }
                continue
            }
            val pressed = event.changes.filter(PointerInputChange::pressed)
            val current = pressed.associate { it.id to it.position }
            val common = current.keys.intersect(positions.keys)
            if (pressed.size >= 2 && !multiTouch) {
                multiTouch = true
                // The texture's handle keeps its drag: two fingers scale and turn it.
                if (!controller.adjustsTexture) controller.endMove(cancelled = true)
                if (rectangle) {
                    rectangle = false
                    controller.cancelRectangle()
                }
            }
            if (menuOpened) {
                event.changes.forEach(PointerInputChange::consume)
                if (pressed.isEmpty()) break
                continue
            }
            if (common.size == 1 && pressed.size == 1) {
                val id = common.first()
                val position = current.getValue(id)
                val delta = position - positions.getValue(id)
                travelled += delta.getDistance()
                if (dragging || travelled > touchSlop) {
                    when {
                        controller.moving -> controller.moveTo(position.x, position.y)
                        // GLSelectionRectangle::start_dragging() of a Shift press over empty space.
                        !dragging && !pressedObject && controller.drawsRectangle -> {
                            rectangle = true
                            controller.startRectangle(down.position.x, down.position.y)
                            controller.dragRectangle(position.x, position.y)
                        }
                        rectangle -> controller.dragRectangle(position.x, position.y)
                        dragging -> controller.rotate(delta.x, delta.y)
                    }
                    dragging = true
                }
            } else if (common.size >= 2) {
                val ids = common.take(2)
                val before = ids.map(positions::getValue)
                val after = ids.map(current::getValue)
                val centroidBefore = (before[0] + before[1]) / 2f
                val centroidAfter = (after[0] + after[1]) / 2f
                val spanBefore = (before[0] - before[1]).getDistance()
                val spanAfter = (after[0] - after[1]).getDistance()
                if (controller.adjustsTexture) {
                    if (spanBefore > 0f && spanAfter > 0f) controller.pinchTexture(spanAfter.toDouble() / spanBefore, twistAngle(before[1] - before[0], after[1] - after[0]))
                    dragging = true
                    event.changes.forEach(PointerInputChange::consume)
                    positions = current
                    if (pressed.isEmpty()) break
                    continue
                }
                controller.pan(centroidAfter.x - centroidBefore.x, centroidAfter.y - centroidBefore.y)
                if (spanBefore > 0f && spanAfter > 0f) controller.zoom(spanAfter / spanBefore, centroidAfter.x, centroidAfter.y)
                val turn = twistAngle(before[1] - before[0], after[1] - after[0])
                if (twisting) {
                    controller.twist(turn)
                } else {
                    twisted += turn
                    twisting = abs(twisted) > TWIST_SLOP
                }
                dragging = true
            }
            event.changes.forEach(PointerInputChange::consume)
            positions = current
            if (pressed.isEmpty()) break
        }
        controller.endMove()
        if (rectangle) controller.finishRectangle()

        // CenterOfMass::on_left_down(): a tap on a marker shows its details; a tap elsewhere hides
        // them before it does what it does there. The window takes no touch of its own (it stands
        // over the screen's controls), so a tap on it is its close button's.
        if (!dragging && !multiTouch && !menuOpened) {
            if (onMassDetails || massMarker != null) {
                if (onMassDetails) controller.hideCenterOfMass()
                massMarker?.let(controller::showCenterOfMass)
                lastTapUptime = 0L
                lastObjectTapUptime = 0L
                return@awaitEachGesture
            }
            controller.hideCenterOfMass()
        }
        if (!dragging && !multiTouch && !pressedObject && !menuOpened) {
            // The connectors' window: a touch on the section places a connector, elsewhere unselects them.
            if (controller.isCutting) controller.tapCut(down.position.x, down.position.y)
            // A painting tool and the cut gizmo keep their object while the finger turns the camera around it,
            // and the variable layer height its selection (GLCanvas3D::on_mouse() for a left up).
            // With Shift held, as the selection mode holds it, a click there keeps the selection.
            // A tap on an IDEX/IQEX ghost is the ghost's click, which takes the place of both.
            if (!controller.isPainting && !controller.isCutting && !controller.isEditingLayers && !controller.isMeasuring && !controller.isBrimEars &&
                !controller.tapImexGhost(down.position.x, down.position.y)
            ) {
                if (!controller.selectionMode) controller.clearSelection()
                // A tap on another plate selects it.
                controller.selectPlateAt(down.position.x, down.position.y)
            }
            val now = down.uptimeMillis
            if (now - lastTapUptime <= doubleTapTimeoutMillis) {
                controller.resetView()
                controller.doubleClicked()
                lastTapUptime = 0L
            } else {
                lastTapUptime = now
            }
            lastObjectTapUptime = 0L
        } else if (!dragging && !multiTouch && pressedObject && !menuOpened && !longPressed) {
            // _picking_pass_imex_ghosts() runs after the volumes' picking: a ghost in front of the
            // object the finger pressed still takes the click.
            if (!controller.isPainting && !controller.isCutting && !controller.isEditingLayers && !controller.isMeasuring && !controller.isBrimEars) {
                controller.tapImexGhost(down.position.x, down.position.y)
            }
            // GLCanvas3D::on_mouse()'s double click on an object: a text or an SVG opens its tool.
            val now = down.uptimeMillis
            if (now - lastObjectTapUptime <= doubleTapTimeoutMillis) {
                controller.doubleClicked()
                controller.doubleTap(down.position.x, down.position.y)
                lastObjectTapUptime = 0L
            } else {
                lastObjectTapUptime = now
            }
            lastTapUptime = 0L
        }
    }
}

private fun Offset.getDistance() = hypot(x, y)

/** A turn of the mouse wheel, up (away from the user) or down, and the modifiers held with it (GLGizmosManager::on_mouse_wheel()). */
data class ToolWheel(val up: Boolean, val ctrl: Boolean, val alt: Boolean, val shift: Boolean)

/** When the left button last clicked the view, on empty space or on an object, for the double click. */
private class MouseClicks {
    var empty = 0L
    var onObject = 0L
}

/**
 * GLCanvas3D::on_mouse() for a mouse, whose buttons do what they do on the
 * desktop with the default left_mouse_drag_action (rotate) and the middle's
 * and right's (pan): the left button picks, moves what it pressed, or turns
 * the view over empty space or with a tool open, and with Shift draws the
 * selection rectangle, with Ctrl adds a copy to the selection or takes it
 * out; the middle and right buttons pan; the right button let go where it
 * pressed opens the context menu a finger held there opens, and a double
 * click is on_mouse()'s LeftDClick.
 */
private suspend fun AwaitPointerEventScope.mouseGesture(
    controller: PlateViewController,
    navigator: NavigatorInput,
    down: PointerInputChange,
    slop: Float,
    doubleClickMillis: Long,
    clicks: MouseClicks,
) {
    val buttons = currentEvent.buttons
    val modifiers = currentEvent.keyboardModifiers
    if (!buttons.isPrimaryPressed) {
        // The middle and right buttons pan the view (is_camera_pan()); the right one, let go unmoved, asks for the menu.
        down.consume()
        val right = buttons.isSecondaryPressed
        // A right click off the center of mass details hides them; on them it is the window's.
        val onMassDetails = controller.inCenterOfMassDetails(down.position.x, down.position.y)
        if (right && !onMassDetails) controller.hideCenterOfMass()
        var last = down.position
        var travelled = 0f
        var panned = false
        while (true) {
            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
            change.consume()
            if (!change.pressed) break
            val delta = change.position - last
            last = change.position
            travelled += delta.getDistance()
            if (panned || travelled > slop) {
                if (!panned) controller.setPanning(true)
                panned = true
                controller.pan(delta.x, delta.y)
            }
        }
        controller.setPanning(false)
        // m_mouse.ignore_right_up after a pan.
        if (right && !panned && !onMassDetails) controller.contextClick(down.position.x, down.position.y, slop)
        return
    }
    if (with(navigator) { handle(down) }) return
    down.consume()
    val ctrl = modifiers.isCtrlPressed
    // CenterOfMass::on_left_down() after the gizmos: a click on a marker shows its details instead of
    // selecting, one elsewhere hides them; one on their window is the window's (details_contain()).
    // Either leaves a drag to turn the view.
    val onMassDetails = controller.inCenterOfMassDetails(down.position.x, down.position.y)
    val massMarker = if (onMassDetails) {
        null
    } else {
        controller.centerOfMassAt(down.position.x, down.position.y, 0f)?.takeUnless { controller.gizmoAt(down.position.x, down.position.y, slop) }
    }
    if (massMarker != null) controller.showCenterOfMass(massMarker) else if (!onMassDetails) controller.hideCenterOfMass()
    // GLSelectionRectangle::start_dragging() of a left press with Shift, over an object too.
    val rectangleOnly = !onMassDetails && massMarker == null && modifiers.isShiftPressed && controller.drawsRectangle(shift = true)
    val pressedObject = !onMassDetails && massMarker == null && !rectangleOnly && controller.pressWithKeys(down.position.x, down.position.y, slop, additive = ctrl)
    var last = down.position
    var travelled = 0f
    var dragging = false
    var rectangle = false
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
        change.consume()
        if (!change.pressed) break
        val delta = change.position - last
        last = change.position
        travelled += delta.getDistance()
        if (!dragging && travelled <= slop) continue
        when {
            rectangleOnly -> {
                if (!rectangle) controller.startRectangle(down.position.x, down.position.y)
                rectangle = true
                controller.dragRectangle(change.position.x, change.position.y)
            }
            controller.moving -> controller.moveTo(change.position.x, change.position.y)
            // is_camera_rotate(): over empty space, or with a gizmo open, the left button turns the view.
            dragging && (!pressedObject || controller.toolOpen) -> controller.rotate(delta.x, delta.y)
        }
        dragging = true
    }
    controller.endMove()
    // _update_selection_from_hover(): the rectangle with Shift alone takes the place of the selection.
    if (rectangle) controller.finishRectangle(replace = !ctrl)
    // A click on the details window, which takes no click of its own, is its close button's.
    if (onMassDetails && !dragging) controller.hideCenterOfMass()
    // m_mouse.ignore_left_up of a click on a marker.
    if (dragging || rectangleOnly || onMassDetails || massMarker != null) return
    val now = down.uptimeMillis
    if (!pressedObject) {
        if (controller.isCutting) controller.tapCut(down.position.x, down.position.y)
        // A left up over empty space deselects all, but with Ctrl or a tool holding its object;
        // over an IDEX/IQEX ghost it is the ghost's click instead.
        if (!controller.isPainting && !controller.isCutting && !controller.isEditingLayers && !controller.isMeasuring && !controller.isBrimEars &&
            !controller.tapImexGhost(down.position.x, down.position.y)
        ) {
            if (!ctrl) controller.clearSelection()
            controller.selectPlateAt(down.position.x, down.position.y)
        }
        if (now - clicks.empty <= doubleClickMillis) {
            controller.doubleClicked()
            clicks.empty = 0L
        } else {
            clicks.empty = now
        }
        clicks.onObject = 0L
    } else {
        // LeftDClick on a volume: the settings switch to the object, and a text or an SVG opens its tool.
        if (now - clicks.onObject <= doubleClickMillis) {
            controller.doubleClicked()
            controller.doubleTap(down.position.x, down.position.y)
            clicks.onObject = 0L
        } else {
            clicks.onObject = now
        }
        clicks.empty = 0L
    }
}

/** Whether a finger or a mouse button holds the view, whatever the gesture it makes. */
private suspend fun PointerInputScope.observeHold(controller: PlateViewController) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            controller.setHeld(event.changes.any(PointerInputChange::pressed))
        }
    }
}

/**
 * GLCanvas3D::on_mouse_wheel() and on_mouse()'s Moving for a mouse: the wheel
 * zooms, unless the open tool takes it with Ctrl or Alt held ([toolWheel]),
 * and the pointer moving with no button down shows what is under it
 * (_picking_pass()); it leaving the view, nothing.
 */
private suspend fun PointerInputScope.observeMouse(controller: PlateViewController, slop: Float, toolWheel: (ToolWheel) -> Boolean) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull() ?: continue
            when (event.type) {
                PointerEventType.Scroll -> {
                    // A wheel turned away from the user scrolls up, which Compose gives as a negative y.
                    val rotation = -change.scrollDelta.y
                    // Ignore the wheel events if the middle button is pressed.
                    if (rotation != 0f && !event.buttons.isTertiaryPressed) {
                        val keys = event.keyboardModifiers
                        val wheel = ToolWheel(up = rotation > 0f, ctrl = keys.isCtrlPressed, alt = keys.isAltPressed, shift = keys.isShiftPressed)
                        if (!((wheel.ctrl || wheel.alt) && toolWheel(wheel))) controller.wheelZoom(rotation, change.position.x, change.position.y)
                    }
                    change.consume()
                }
                PointerEventType.Move, PointerEventType.Enter ->
                    if (change.type == PointerType.Mouse && !event.buttons.areAnyPressed) controller.hover(change.position, slop)
                PointerEventType.Exit -> if (change.type == PointerType.Mouse) controller.hover(null, slop)
            }
        }
    }
}

/** The angle, clockwise on the screen and within ±π, that turns [from] to [to]. */
private fun twistAngle(from: Offset, to: Offset): Double {
    val angle = atan2(to.y.toDouble(), to.x.toDouble()) - atan2(from.y.toDouble(), from.x.toDouble())
    return when {
        angle > PI -> angle - 2.0 * PI
        angle < -PI -> angle + 2.0 * PI
        else -> angle
    }
}

/** How far two fingers twist, in radians, before they turn the view: a pinch twists them a little. */
private const val TWIST_SLOP = 15.0 * PI / 180.0

/** How far from a grabber, in touch slops, a finger still takes it: a fingertip is wider than a mouse pointer. */
private const val GRABBER_TOUCH_SLOPS = 3f

/** The view's settings, the plate and the tools' markers it draws, told to its [controller] as they change. */
@Composable
private fun PlateViewSettings(
    controller: PlateViewController,
    surface: PlateSurfaceView,
    inAssembly: Boolean,
    shownLabels: Map<Int, PlateLabel>,
    plate: PlateDescription?,
    layer: PlateLayer?,
    plateOrigins: List<Point2>,
    currentPlate: Int,
    followCurrentPlate: Boolean,
    plateNames: List<String>,
    plateImexModes: List<String>,
    orbitSpeed: Double,
    freeCamera: Boolean,
    zoomToFingers: Boolean,
    graphics: PlateGraphics,
    options: PlateViewOptions,
    onPerspectiveChange: (Boolean) -> Unit,
    camera: PlateViewCamera?,
    overhangNormalZ: Float?,
    smoothNormals: Boolean,
    clearance: PlateClearance?,
    layerRangeHint: LayerRangeHint?,
    sidebarHint: SidebarHint?,
    printsByObject: Boolean,
    sequentialPrint: ExtruderClearance?,
    copyClearances: List<CopyClearance>,
    bedType: String?,
    calibrationLogo: Boolean,
    selectionCoordinates: CoordinateSystem,
    gizmoRunning: Boolean,
) {
    LaunchedEffect(orbitSpeed) { controller.orbitSpeed = orbitSpeed }
    LaunchedEffect(graphics.fxaa) { controller.setFxaa(graphics.fxaa) }
    LaunchedEffect(options) { controller.setOptions(options) }
    LaunchedEffect(overhangNormalZ, inAssembly) { controller.setOverhangs(overhangNormalZ.takeUnless { inAssembly }) }
    LaunchedEffect(clearance, inAssembly) { controller.setClearance(clearance.takeUnless { inAssembly }) }
    LaunchedEffect(layerRangeHint, inAssembly) { controller.setLayerRangeHint(layerRangeHint.takeUnless { inAssembly }) }
    LaunchedEffect(sidebarHint) { controller.setSidebarHint(sidebarHint) }
    SideEffect { controller.printsByObject = printsByObject }
    // The assembly view's canvas has no plates, so no height limits, and no clearance.
    LaunchedEffect(sequentialPrint, copyClearances, inAssembly) {
        controller.setSequentialPrint(sequentialPrint.takeUnless { inAssembly }, copyClearances.takeUnless { inAssembly }.orEmpty())
    }
    LaunchedEffect(bedType, calibrationLogo) { controller.setPlateLogo(bedType, calibrationLogo) }
    LaunchedEffect(selectionCoordinates, gizmoRunning) { controller.setSelectionBox(selectionCoordinates, gizmoRunning) }
    LaunchedEffect(shownLabels.keys) { controller.setLabelled(shownLabels.keys) }
    SideEffect { controller.onPerspectiveChange = onPerspectiveChange }
    DisposableEffect(camera, controller) {
        camera?.takeRestoredState()?.let(controller::restoreCameraState)
        camera?.controller = controller
        onDispose { if (camera?.controller === controller) camera.controller = null }
    }
    LaunchedEffect(graphics.fpsCap) { surface.fpsCap = graphics.fpsCap }
    LaunchedEffect(freeCamera, zoomToFingers) {
        controller.freeCamera = freeCamera
        controller.zoomToFingers = zoomToFingers
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> surface.onResume()
                Lifecycle.Event.ON_PAUSE -> surface.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) surface.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            surface.onPause()
        }
    }

    val colors = OrcaTheme.colors
    val density = LocalDensity.current.density
    LaunchedEffect(colors.canvas, colors.isDark, density) {
        controller.setAppearance(colors.canvas, colors.isDark, density)
    }

    val bed by produceState<SceneBed?>(null, plate, smoothNormals) {
        value = plate?.let { description ->
            withContext(Dispatchers.IO) { runCatching { SceneLoader.loadBed(description, smoothNormals) }.getOrNull() }
        }
    }
    LaunchedEffect(bed) { controller.setBed(bed) }
    LaunchedEffect(plateOrigins, currentPlate, plateNames, plateImexModes) {
        controller.setPlates(plateOrigins, currentPlate, followCurrentPlate, plateNames, plateImexModes)
    }
    LaunchedEffect(layer) { controller.setLayer(layer) }
}

/** What the scene shows: the hotend marker, the shells, the wipe tower and the plate's objects, loaded as they change. */
@Composable
private fun PlateSceneLoading(
    controller: PlateViewController,
    inAssembly: Boolean,
    plate: PlateDescription?,
    objects: List<PlateObject>,
    wipeTower: WipeTower?,
    filamentColors: List<ColorRgba>,
    builtWipeTower: ScenePath?,
    painting: PaintingView?,
    wireframes: Set<ScenePath>,
    plateOrigins: List<Point2>,
    currentPlate: Int,
    smoothNormals: Boolean,
    shells: PlateShells?,
    toolMarker: Vector3?,
    toolMarkerAxis: Vector3?,
    imexMarkers: ImexMarkers?,
    assembly: AssemblyView?,
) {
    val color = plate?.filamentColor ?: DEFAULT_FILAMENT_COLOR
    val meshes = remember { MeshCache(hulls = true) }
    val shellMeshes = remember { MeshCache(hulls = true) }
    // Marker::init(): the hotend of the printer, read once for the plate.
    val hotendPath = plate?.hotendModel
    val hotend by produceState<MeshData?>(null, hotendPath) {
        value = hotendPath?.let { path -> withContext(Dispatchers.IO) { runCatching { MeshFiles.read(File(path.value)) }.getOrNull() } }
    }
    LaunchedEffect(hotend, toolMarker, imexMarkers, toolMarkerAxis) {
        controller.setToolMarker(hotend, toolMarker?.let { Vec3(it.x, it.y, it.z) }, imexMarkers, toolMarkerAxis?.let { Vec3(it.x, it.y, it.z) })
    }
    LaunchedEffect(shells, color, filamentColors, smoothNormals) {
        val loaded = withContext(Dispatchers.IO) {
            shellMeshes.smoothNormals = smoothNormals
            val objects = shells?.objects.orEmpty().map { it.first }
            shellMeshes.retain(objects.flatMapTo(HashSet()) { listOf(it.mesh.value) + it.parts.map { part -> part.mesh.value } })
            shells?.let { runCatching { ShellLoader.load(it, filamentColors, color, shellMeshes) }.getOrNull() }.orEmpty()
        }
        controller.setShells(loaded)
    }
    // The tower stands on the current plate, where wipe_tower_x and wipe_tower_y of the plate put it.
    val towerOrigin = plateOrigins.getOrElse(currentPlate) { Point2(0.0, 0.0) }
    LaunchedEffect(wipeTower, filamentColors, builtWipeTower, towerOrigin, smoothNormals, inAssembly) {
        // GLCanvas3D::reload_scene(): the assembly view loads no wipe tower.
        val tower = withContext(Dispatchers.IO) {
            wipeTower?.takeUnless { inAssembly }?.let { SceneLoader.loadWipeTower(it, filamentColors, builtWipeTower, towerOrigin, smoothNormals) }.orEmpty()
        }
        controller.setWipeTower(tower)
    }
    val paintedByTool = painting?.takeIf { it.kind != PaintKind.COLOR }?.mesh
    // GLCanvas3D::toggle_model_objects_visibility() under GLGizmoTextureDisplacement: the object
    // shows its model parts alone, its modifiers and other volumes hidden.
    val modelPartsOnly = painting?.takeIf { it.kind == PaintKind.TEXTURE_DISPLACEMENT }?.mesh
    val hiddenCopies = assembly?.hidden.orEmpty()
    // GLCanvas3D::reload_scene() for every change of what the scene shows. A reload under way is let
    // finish rather than dropped for a newer one, as a painting tool's stroke changes the painted
    // meshes at every touch: the newest change waiting loads next, the ones between are skipped.
    val sceneInput = rememberUpdatedState(
        SceneInput(objects, color, filamentColors, wireframes, paintedByTool, modelPartsOnly, smoothNormals, inAssembly, hiddenCopies),
    )
    LaunchedEffect(controller) {
        var trees: Job? = null
        snapshotFlow { sceneInput.value }.conflate().collect { input ->
            val loaded = withContext(Dispatchers.IO) { loadSceneObjects(input, meshes) }
            controller.setObjects(loaded, input.inAssembly, source = input.objects)
            // The trees a tap finds large meshes' triangles with are built now, not on the tap;
            // a newer scene's take their place.
            trees?.cancel()
            trees = launch(Dispatchers.Default) {
                loaded.forEach {
                    ensureActive()
                    it.mesh.tree
                }
            }
        }
    }
}

/** What the scene's reload takes; equal inputs load the same scene. */
private data class SceneInput(
    val objects: List<PlateObject>,
    val color: ColorRgba,
    val filamentColors: List<ColorRgba>,
    val wireframes: Set<ScenePath>,
    val paintedByTool: ScenePath?,
    val modelPartsOnly: ScenePath?,
    val smoothNormals: Boolean,
    val inAssembly: Boolean,
    val hiddenCopies: Set<PlateInstanceId>,
)

/** GLCanvas3D::reload_scene(): the volumes of every copy of the plate's objects, with their parts and paint. */
private fun loadSceneObjects(input: SceneInput, meshes: MeshCache): List<SceneObject> {
    val objects = input.objects
    val color = input.color
    val filamentColors = input.filamentColors
    val wireframes = input.wireframes
    val paintedByTool = input.paintedByTool
    val modelPartsOnly = input.modelPartsOnly
    val smoothNormals = input.smoothNormals
    val inAssembly = input.inAssembly
    val hiddenCopies = input.hiddenCopies
    meshes.smoothNormals = smoothNormals
    meshes.retain(
        objects.flatMapTo(HashSet()) { plateObject ->
            listOf(plateObject.mesh.value) +
                plateObject.parts.map { part -> part.mesh.value } +
                plateObject.paintedMeshes.map { painted -> painted.mesh.value }
        },
    )
    // The scene draws every copy of every object, numbered in the
    // plate's order, as the app's selection counts them.
    var index = 0
    return objects.flatMap { plateObject ->
        plateObject.instances.flatMapIndexed { instanceIndex, instance ->
            // The copy itself is picked and moved; its parts carry its
            // own index, so they are picked and moved with it.
            val copyIndex = index++
            // GLVolumeCollection::update_colors_by_extruder(): every
            // volume is drawn in the colour of the filament it prints
            // with; a part without one of its own takes its object's.
            val objectColor = filamentColors.getOrNull(plateObject.extruderNumber - 1) ?: color
            // GLGizmoPainterBase: a painting tool of another kind than
            // colour draws the model parts of its object itself, the
            // facets it has not painted in the neutral colour.
            val byTool = plateObject.mesh == paintedByTool
            // GLCanvas3D::reload_scene(): the volumes of the belt purge prism are translucent.
            val prism = plateObject.settings.beltPurgeTowerObject
            val copy = runCatching { SceneLoader.loadObject(copyIndex, plateObject, instance, objectColor, meshes) }.getOrNull()
                ?.let { if (prism) it.asBeltPurgeTower() else it }
                ?.let { it.withWireframe(instance.inspection.mesh in wireframes) }
                ?.let { if (byTool) it.paintedByTool(GizmoColors.NEUTRAL) else it }
            val shownParts = if (plateObject.mesh == modelPartsOnly) plateObject.parts.filter { it.type == VolumeType.PART } else plateObject.parts
            val parts = shownParts.mapNotNull { part ->
                val extruder = part.settings.extruderNumber.takeIf { it > 0 } ?: plateObject.extruderNumber
                val partColor = filamentColors.getOrNull(extruder - 1) ?: color
                runCatching { SceneLoader.loadPart(copyIndex, part, instance, partColor, meshes) }.getOrNull()
                    ?.let { if (prism) it.asBeltPurgeTower() else it }
                    ?.let { it.withWireframe(part.mesh in wireframes) }
                    ?.let { if (byTool && part.type == VolumeType.PART) it.paintedByTool(GizmoColors.NEUTRAL) else it }
                    ?.let { part to it }
            }
            // The colours the object is painted with, over its surface, or
            // the paint of the open painting tool of another kind.
            val painted = plateObject.paintedMeshes.mapNotNull { mesh ->
                val paint = when (mesh.kind) {
                    // A colour of its own: the texture tool's preview of a mix no slot has yet.
                    PaintKind.COLOR -> mesh.color?.let(::parseFilamentColor) ?: filamentColors.getOrNull(mesh.state - 1) ?: color
                    PaintKind.TEXTURE_DISPLACEMENT -> GizmoColors.TEXTURE_DISPLACEMENT
                    else -> if (mesh.state == PaintState.BLOCKER) GizmoColors.BLOCKERS else GizmoColors.ENFORCERS
                }
                // The paint of a part lies on the part, where it stands in the object.
                val part = plateObject.parts.getOrNull(mesh.volume - 1)
                runCatching { SceneLoader.loadPaintedMesh(copyIndex, mesh, instance, paint, meshes, part) }.getOrNull()
                    ?.let { if (byTool) it.paintedByTool(paint) else it }
                    ?.let { part to it }
            }
            if (!inAssembly) {
                listOfNotNull(copy) + parts.map { it.second } + painted.map { it.second }
            } else {
                // GLCanvas3D::reload_scene() for the assembly view: the
                // copy's model parts alone, where it stands in the assembly.
                val placement = AssemblyPlacement(instance, (plateObject as? PlateObject.ImportedModel)?.frame ?: Transform3.IDENTITY)
                val hidden = PlateInstanceId(plateObject.mesh, instanceIndex) in hiddenCopies
                // GLVolume::render(): a hidden volume under paint keeps the paint's colours.
                val faint = hidden && painted.isNotEmpty()
                listOfNotNull(copy?.let { placement.place(it, hidden = hidden && !faint, faint = faint) }) +
                    parts.filter { (part, _) -> part.type == VolumeType.PART }.map { (part, volume) -> placement.place(volume, part.placement, hidden = hidden) } +
                    painted.map { (part, volume) -> placement.place(volume, part?.placement, faint = hidden) }
            }
        }
    }
}

/** The meshes the open tools show, which the engine writes for them: the texture tool's view, the cut's and the sections'. */
@Composable
private fun PlateToolMeshes(
    controller: PlateViewController,
    painting: PaintingView?,
    textureView: TextureView?,
    cut: CutView?,
    smoothNormals: Boolean,
    brimEars: BrimEarsView?,
    assembly: AssemblyView?,
    canvasSection: CanvasSectionView?,
) {
    // GLGizmoTextureDisplacement's view of its part: the file the engine wrote for it, with its images.
    val textureViewPath = textureView?.view
    LaunchedEffect(textureViewPath) {
        val loaded = withContext(Dispatchers.IO) { textureViewPath?.let { LoadedTextureView.load(it) } }
        controller.setTextureViewFile(loaded)
    }
    // GLGizmoCut3D: the outline and the section of the plane, which the
    // engine writes for every position of it.
    LaunchedEffect(cut?.contour, cut?.section) {
        val contour = cut?.contour
        val section = cut?.section
        val loaded = withContext(Dispatchers.IO) {
            listOf(contour, section).map { path -> path?.let { runCatching { MeshFiles.read(java.io.File(it.value)).cornerPositions() }.getOrNull() } }
        }
        controller.setCutMeshes(loaded[0], loaded[1])
    }
    // ModelObjectsClipper::render_cut(): the cut the engine made of the assembly view's section.
    val sectionPath = assembly?.section
    LaunchedEffect(sectionPath) {
        val loaded = withContext(Dispatchers.IO) {
            sectionPath?.let { runCatching { MeshFiles.read(java.io.File(it.value)).cornerPositions() }.getOrNull() }
        }
        controller.setAssemblySection(loaded)
    }
    // _render_section_view_caps(): the cut faces the engine made of the plate's objects.
    val canvasCutPath = canvasSection?.cut
    LaunchedEffect(canvasCutPath) {
        val loaded = withContext(Dispatchers.IO) {
            canvasCutPath?.let { runCatching { MeshFiles.read(java.io.File(it.value)).cornerPositions() }.getOrNull() }
        }
        controller.setCanvasSectionCut(loaded)
    }
    // ObjectClipper::render_cut() of the painting tool's section, or of the brim ears tool's.
    val paintCutPath = (painting?.section ?: brimEars?.section)?.cut
    LaunchedEffect(paintCutPath) {
        val loaded = withContext(Dispatchers.IO) {
            paintCutPath?.let { runCatching { MeshFiles.read(java.io.File(it.value)).cornerPositions() }.getOrNull() }
        }
        controller.setPaintSectionCut(loaded)
    }
    // The dovetail's plane, and the pieces shown in the object's place.
    val dovetailPaths = listOfNotNull(cut?.groovePlane?.value) + cut?.previewParts?.map { it.mesh.value }.orEmpty()
    LaunchedEffect(dovetailPaths, smoothNormals) {
        val loaded = withContext(Dispatchers.IO) {
            dovetailPaths.mapNotNull { path -> runCatching { MeshFiles.read(java.io.File(path), smoothNormals) }.getOrNull()?.let { path to it } }.toMap()
        }
        controller.setCutPartMeshes(loaded)
    }
    // The shapes of the cut's connectors.
    val connectorMeshPaths = cut?.connectors?.mapNotNull { it.mesh?.value }?.distinct().orEmpty()
    LaunchedEffect(connectorMeshPaths, smoothNormals) {
        val loaded = withContext(Dispatchers.IO) {
            connectorMeshPaths.mapNotNull { path -> runCatching { MeshFiles.read(java.io.File(path), smoothNormals) }.getOrNull()?.let { path to it } }.toMap()
        }
        controller.setCutConnectorMeshes(loaded)
    }
}

/** What the view's [controller] draws for the open tools and the selection, and what it calls back, as they are now. */
@Composable
private fun PlateControllerBinding(
    controller: PlateViewController,
    objects: List<PlateObject>,
    onMoveWipeTower: (x: Double, y: Double) -> Unit,
    painting: PaintingView?,
    onPaint: (rays: List<PaintRay>, starts: Boolean) -> Unit,
    onPaintEnd: () -> Unit,
    textureAdjust: TextureAdjustView?,
    onTextureAdjust: (TextureAdjustTouch) -> Unit,
    textureView: TextureView?,
    cut: CutView?,
    onCutPlane: (plane: Transform3, finished: Boolean) -> Unit,
    onFlipCutPlane: () -> Unit,
    onCutConnector: (CutConnectorEvent) -> Unit,
    onCutPart: (origin: Vector3, direction: Vector3) -> Unit,
    onCutLine: (CutLineEvent) -> Unit,
    onPixelSize: (Double) -> Unit,
    selectedObject: Int?,
    selectedObjects: Set<Int>,
    gizmo: PlateGizmo?,
    flatteningPlanes: List<FlatteningPlane>,
    editable: Boolean,
    onSelectObject: (Int?) -> Unit,
    onSelectVolume: (index: Int, key: String) -> Unit,
    onDoubleTapVolume: (index: Int, key: String) -> Unit,
    onDoubleTap: () -> Unit,
    selectionMode: Boolean,
    onToggleObject: (Int) -> Unit,
    onAddObjects: (Set<Int>) -> Unit,
    onPlaceObject: (index: Int, placement: Transform3, manipulation: Manipulation) -> Unit,
    onOpenObjectMenu: (index: Int, position: Offset) -> Unit,
    onPlaceObjects: (placements: List<Pair<Int, Transform3>>, manipulation: Manipulation) -> Unit,
    onOpenPlateMenu: ((position: Offset, plate: Int?) -> Unit)?,
    onSelectPlate: ((Int) -> Unit)?,
    imexGhosts: ImexGhosts?,
    exclusion: PlateExclusion?,
    onImexGhostTap: (head: Int) -> Unit,
    centerOfMass: CenterOfMassView?,
    gcodeCenterOfMass: GcodeCenterOfMass?,
    textDrag: TextDragView?,
    onTextDragged: (Transform3) -> Unit,
    onTextTurned: (Double) -> Unit,
    measure: MeasureView?,
    onMeasure: (MeasureTouch) -> Unit,
    brimEars: BrimEarsView?,
    onBrimEars: (BrimEarsTouch) -> Unit,
    meshBoolean: MeshBooleanView?,
    onMeshBooleanPick: (String) -> Unit,
    moveFrame: Transform3?,
    assembly: AssemblyView?,
    onAssemblySelection: (Vector3?) -> Unit,
    onPlaceInAssembly: (index: Int, assemble: Transform3, manipulation: Manipulation) -> Unit,
    onAssemblySection: (normal: Vector3, offset: Double) -> Unit,
    canvasSection: CanvasSectionView?,
    onSectionAim: (normal: Vector3) -> Unit,
    selectedVolume: String?,
    highlightedVolumes: Set<String>,
    selectedVolumeSphere: BoundingSphere?,
    groupUniformScale: Boolean,
    onGroupSphere: (BoundingSphere?) -> Unit,
    selectedVolumeScale: VolumeScaleFrame?,
    onPaintSection: (normal: Vector3, offset: Double) -> Unit,
    onPlaceVolume: (index: Int, change: Transform3, manipulation: VolumeManipulation) -> Unit,
) {
    // The copy the cut gizmo is open on, numbered as the scene numbers the copies.
    val cutIndex = cut?.let { open ->
        var index = 0
        var found: Int? = null
        for (plateObject in objects) {
            for (instance in plateObject.instances.indices) {
                if (plateObject.mesh == open.mesh && instance == open.instance) found = index
                index++
            }
        }
        found
    }

    // The copies the measuring tool measures, numbered as the scene numbers the copies.
    val measuredIndexes = measure?.let { open ->
        var index = 0
        buildSet {
            for (plateObject in objects) {
                for (instance in plateObject.instances.indices) {
                    if (PlateInstanceId(plateObject.mesh, instance) in open.copies) add(index)
                    index++
                }
            }
        }
    }.orEmpty()

    // The copy the mesh boolean tool is open on, numbered as the scene numbers the copies.
    val meshBooleanIndex = meshBoolean?.let { open ->
        var index = 0
        var found: Int? = null
        for (plateObject in objects) {
            for (instance in plateObject.instances.indices) {
                if (PlateInstanceId(plateObject.mesh, instance) == open.copy) found = index
                index++
            }
        }
        found
    }

    // The copy the brim ears tool is open on, numbered as the scene numbers the copies.
    val brimEarsIndex = brimEars?.let { open ->
        var index = 0
        var found: Int? = null
        for (plateObject in objects) {
            for (instance in plateObject.instances.indices) {
                if (PlateInstanceId(plateObject.mesh, instance) == open.copy) found = index
                index++
            }
        }
        found
    }

    // The copies of the current plate the ghosts are of, numbered as the scene numbers the copies.
    val sceneGhosts = remember(imexGhosts, objects) {
        imexGhosts?.let { ghosts ->
            var index = 0
            val copies = buildSet {
                for (plateObject in objects) {
                    for (instance in plateObject.instances.indices) {
                        if (PlateInstanceId(plateObject.mesh, instance) in ghosts.copies) add(index)
                        index++
                    }
                }
            }
            SceneImexGhosts(
                ghosts.heads.map { head ->
                    SceneImexGhostHead(head.head, Affine3(head.transform.columns.toDoubleArray()), ghosts.colors[head.head] ?: ColorRgba(0f, 0f, 0f, 0.55f))
                },
                copies,
            )
        }
    }

    // The copies the center of mass markers weigh, numbered as the scene numbers the copies:
    // the object's own mesh, which stands at the copy's transformation, and its model parts.
    val sceneMasses = remember(centerOfMass, objects) {
        centerOfMass?.let { view ->
            var index = 0
            objects.flatMap { plateObject ->
                val parts = plateObject.parts.filter { it.type == VolumeType.PART }.map { it.mesh.value }
                plateObject.instances.mapIndexedNotNull { instanceIndex, instance ->
                    val copyIndex = index++
                    view.objects[plateObject.mesh]?.let { mass ->
                        val own = instance.inspection.mesh.value
                        SceneCopyMass(copyIndex, own, setOf(own) + parts, mass, view.plates[PlateInstanceId(plateObject.mesh, instanceIndex)])
                    }
                }
            }
        }
    }

    val haptics = LocalHapticFeedback.current
    SideEffect {
        controller.setCenterOfMass(sceneMasses, gcodeCenterOfMass)
        controller.setImexGhosts(sceneGhosts)
        controller.setExclusion(exclusion)
        controller.onImexGhostTap = onImexGhostTap
        controller.onSelectObject = onSelectObject
        controller.onSelectVolume = onSelectVolume
        controller.onDoubleTapVolume = onDoubleTapVolume
        controller.onDoubleTap = onDoubleTap
        controller.selectionMode = selectionMode
        controller.onToggleObject = onToggleObject
        controller.onAddObjects = onAddObjects
        controller.onSelectPlate = onSelectPlate
        controller.onPlaceObject = onPlaceObject
        controller.onPlaceObjects = onPlaceObjects
        controller.onMoveWipeTower = onMoveWipeTower
        controller.onPaint = { rays, starts ->
            onPaint(
                rays.map { ray ->
                    val direction = ray.b - ray.a
                    PaintRay(Vector3(ray.a.x, ray.a.y, ray.a.z), Vector3(direction.x, direction.y, direction.z))
                },
                starts,
            )
        }
        controller.onPaintEnd = onPaintEnd
        controller.onTextureAdjust = onTextureAdjust
        controller.setTextureAdjust(textureAdjust)
        controller.setTextureView(textureView)
        controller.onCutPlane = { plane, finished -> onCutPlane(Transform3(plane.elements().toList()), finished) }
        controller.onFlipCutPlane = onFlipCutPlane
        controller.onCutConnector = onCutConnector
        controller.onCutPart = { ray ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            val direction = ray.b - ray.a
            onCutPart(Vector3(ray.a.x, ray.a.y, ray.a.z), Vector3(direction.x, direction.y, direction.z))
        }
        controller.onCutLine = onCutLine
        controller.onTextDragged = { volume -> onTextDragged(Transform3(volume.elements().toList())) }
        controller.onTextTurned = onTextTurned
        controller.setTextDrag(textDrag)
        controller.onMeasure = onMeasure
        controller.setMeasure(measure, measuredIndexes)
        controller.onBrimEars = { touch ->
            if (touch is BrimEarsTouch.Delete) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onBrimEars(touch)
        }
        controller.setBrimEars(brimEars, brimEarsIndex)
        controller.onMeshBooleanPick = onMeshBooleanPick
        controller.setMeshBoolean(meshBoolean, meshBooleanIndex)
        controller.setMoveFrame(moveFrame)
        controller.onPixelSize = onPixelSize
        controller.setCut(cut, cutIndex)
        controller.setPainting(painting != null)
        controller.setPaintCursor(painting?.cursor)
        controller.setVerticalOnly(painting?.verticalOnly == true)
        controller.setHorizontalOnly(painting?.horizontalOnly == true)
        // GLGizmoFdmSupports::on_opening() turns the slope on; the painting's
        // highlight angle sets it (-cos of m_highlight_by_angle_threshold_deg).
        controller.setSlope(painting?.takeIf { it.kind == PaintKind.SUPPORTS }?.let { -cos(Math.toRadians(it.overhangAngle)).toFloat() })
        controller.onOpenObjectMenu = { index, x, y ->
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onOpenObjectMenu(index, Offset(x, y))
        }
        controller.onOpenPlateMenu = onOpenPlateMenu?.let { open ->
            { x, y, plate ->
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                open(Offset(x, y), plate)
            }
        }
        controller.onAssemblySelection = onAssemblySelection
        controller.onPlaceInAssembly = onPlaceInAssembly
        controller.onPlaceVolume = onPlaceVolume
        controller.onAssemblySection = onAssemblySection
        controller.onSectionAim = onSectionAim
        controller.setAssembly(assembly)
        controller.setCanvasSection(canvasSection)
        controller.setSelection(selectedObject)
        controller.setSelected(selectedObjects)
        controller.setGizmo(gizmo)
        controller.setFlatteningPlanes(flatteningPlanes)
        controller.setEditable(editable)
        controller.setSelectedVolume(selectedVolume)
        controller.setHighlightedVolumes(highlightedVolumes)
        controller.volumeSphere = selectedVolumeSphere
        controller.groupUniformScale = groupUniformScale
        controller.onGroupSphere = onGroupSphere
        controller.volumeScale = selectedVolumeScale
        controller.onPaintSection = onPaintSection
        controller.setPaintSection(painting?.section ?: brimEars?.section)
        controller.settleVolume(editable, objects)
    }
}

/**
 * The camera and scene on the main thread. Every change recomputes the frame
 * the way GLCanvas3D::render() prepares the camera and hands it to the renderer.
 */
internal class PlateViewController(private val surface: GLSurfaceView, private val renderer: PlateRenderer) {
    private val camera = OrcaCamera()
    private var bed: SceneBed? = null
    private var objects: List<SceneObject> = emptyList()
    /** The objects of the plate alone; the scene also draws the wipe tower. */
    private var plateObjects: List<SceneObject> = emptyList()
    /** The wipe tower's volumes (its stripes, or the tower the slice built), which move together. */
    private var wipeTower: List<SceneObject> = emptyList()
    /** A painting tool is open, so a finger on the object paints (GLGizmoPainterBase). */
    private var painting = false

    val isPainting: Boolean get() = painting
    private var paintingStroke = false

    /** GLGizmoMeasure open on the copies at [measuredIndexes], which the scene shows alone. */
    private var measure: MeasureView? = null
    private var measuredIndexes: Set<Int> = emptySet()
    private val measureMeshes = MeasureMeshes()
    val isMeasuring: Boolean get() = measure != null
    var onMeasure: (MeasureTouch) -> Unit = {}

    /** The ray of the finger exploring the measured volumes, and how far around a selection's centre it takes the sphere, in millimetres. */
    private var measureRay: Line3? = null
    private var measureRadius = 0.0
    private val measureDimensionsState = MutableStateFlow<MeasureDimensions?>(null)
    val measureDimensions: StateFlow<MeasureDimensions?> = measureDimensionsState.asStateFlow()

    /** GLGizmoTextureDisplacement's "Adjust placement" handle, and the drag of it. */
    private var textureAdjust: TextureAdjustView? = null
    private var textureAdjustDrag: TextureAdjustDrag? = null
    var onTextureAdjust: (TextureAdjustTouch) -> Unit = {}
    var onPaintEnd: () -> Unit = {}

    /** A finger pressed the texture's handle, which two fingers then pinch and twist. */
    val adjustsTexture: Boolean get() = textureAdjustDrag != null

    /** "Adjust placement" turns on, off, or the layer's placement changed. */
    fun setTextureAdjust(view: TextureAdjustView?) {
        if (textureAdjust == view) return
        textureAdjust = view
        if (view == null) textureAdjustDrag = null
        invalidate()
    }

    /**
     * on_mouse_adjust_texture()'s LeftDown: a press on an arrow or the panel
     * grabs it, from the offset and the planar point under the finger then;
     * elsewhere the finger turns the camera, as the gizmo leaves it the mouse.
     */
    private fun pressTextureAdjust(view: TextureAdjustView, x: Float, y: Float, grabberRadius: Float): Boolean {
        val handle = TextureAdjustGizmo.pick(view, x.toDouble(), y.toDouble(), grabberRadius.toDouble()) { camera.project(it) } ?: return false
        val start = camera.mouseRay(x.toDouble(), y.toDouble())?.let { TextureAdjustGizmo.planarAt(view, it) }
        textureAdjustDrag = TextureAdjustDrag(
            handle,
            view.offsetU,
            view.offsetV,
            start,
            TextureAdjustTouch(view.offsetU, view.offsetV, view.tileSize, view.rotation, finished = false),
        )
        invalidate()
        return true
    }

    /** Two fingers on the texture's handle: [factor] apart and turned by [turn] radians on the screen. */
    fun pinchTexture(factor: Double, turn: Double) {
        val held = textureAdjustDrag ?: return
        held.pinched = true
        held.moved = true
        held.touch = TextureAdjustGizmo.pinched(held.touch, factor, turn)
        onTextureAdjust(held.touch)
    }

    /** GLGizmoBrimEars open on the copy at [brimEarsIndex]. */
    private var brimEars: BrimEarsView? = null
    private var brimEarsIndex: Int? = null
    val isBrimEars: Boolean get() = brimEars != null
    var onBrimEars: (BrimEarsTouch) -> Unit = {}

    /** The ray of the finger on the copy, which places an ear where it lets go. */
    private var brimRay: Line3? = null

    /** GLGizmoMeshBoolean open on the copy at [meshBooleanIndex]. */
    private var meshBoolean: MeshBooleanView? = null
    private var meshBooleanIndex: Int? = null
    var onMeshBooleanPick: (String) -> Unit = {}

    /** GLGizmoCut3D open on the copy at [cutIndex], which the scene shows alone. */
    private var cut: CutView? = null
    private var cutIndex: Int? = null
    private var cutContour: FloatArray? = null
    private var cutSection: FloatArray? = null
    val isCutting: Boolean get() = cut != null
    var onCutPlane: (Affine3, Boolean) -> Unit = { _, _ -> }
    var onFlipCutPlane: () -> Unit = {}
    var onCutConnector: (CutConnectorEvent) -> Unit = {}
    var onCutPart: (Line3) -> Unit = {}
    var onCutLine: (CutLineEvent) -> Unit = {}
    var onPixelSize: (Double) -> Unit = {}
    private var reportedPixel = 0.0
    private var cutConnectorMeshes: Map<String, MeshData> = emptyMap()
    private var cutPartMeshes: Map<String, MeshData> = emptyMap()
    private var layer: PlateLayer? = null
    private var layerBox: Box3? = null
    private var selectedIndex: Int? = null
    private var selectedIndexes: Set<Int> = emptySet()

    /** Selection::Volume: the mesh of the selected copy's volume selected alone; null while copies are. */
    private var selectedVolume: String? = null

    /** See [PlateView]'s selectionMode. */
    var selectionMode = false
    var onToggleObject: (Int) -> Unit = {}
    var onAddObjects: (Set<Int>) -> Unit = {}

    /** GLSelectionRectangle while a finger draws it, in the view's pixels; null otherwise. */
    private val rectangleState = MutableStateFlow<Rect?>(null)
    val rectangle: StateFlow<Rect?> = rectangleState.asStateFlow()
    private var rectangleStart = Offset.Zero

    /**
     * GLGizmosManager::get_tooltip() while a finger drags a grabber of the
     * move, rotate or scale gizmo: the value it reaches, and where the finger is.
     */
    private val gizmoHintState = MutableStateFlow<GizmoHint?>(null)
    val gizmoHint: StateFlow<GizmoHint?> = gizmoHintState.asStateFlow()

    /**
     * GLCanvas3D::on_mouse(): the rectangle starts with Shift over empty space,
     * but not while a painting tool, the cut or the assembly view holds the canvas.
     */
    val drawsRectangle: Boolean
        get() = drawsRectangle(shift = false)

    /** [drawsRectangle] with Shift held on a keyboard, which the selection mode stands in for. */
    fun drawsRectangle(shift: Boolean): Boolean =
        (selectionMode || shift) && assembly == null && !painting && cut == null && measure == null && brimEars == null && !isEditingLayers

    /** Ctrl held with a mouse's left press, which adds a copy to the selection or takes it out as the selection mode does. */
    private var keyAdditive = false

    /** [press] of a mouse's left button, with Ctrl held when [additive]. */
    fun pressWithKeys(x: Float, y: Float, grabberRadius: Float, additive: Boolean): Boolean {
        keyAdditive = additive
        try {
            return press(x, y, grabberRadius)
        } finally {
            keyAdditive = false
        }
    }

    /** A mouse button pans the view, which shows the hand that holds it. */
    private val panningState = MutableStateFlow(false)
    val panning: StateFlow<Boolean> = panningState.asStateFlow()

    fun setPanning(value: Boolean) {
        panningState.value = value
    }

    /** GLGizmosManager::get_current() != nullptr: a tool holds the canvas, so the left button turns the view over its object too. */
    val toolOpen: Boolean
        get() = gizmo != null || painting || cut != null || measure != null || brimEars != null || meshBoolean != null || textDrag != null
    private var highlightedVolumes: Set<String> = emptySet()

    /** The selected volume's sphere in the world, which the rotation gizmo turns it about; null until known. */
    var volumeSphere: BoundingSphere? = null
    /** enable_ununiversal_scale(false) of a group: its scale gizmo keeps the corner grabbers alone. */
    var groupUniformScale = false
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    var onGroupSphere: (BoundingSphere?) -> Unit = {}
    private var reportedGroupSphere: Pair<Vec3, Double>? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** The selected volume's reference system and box, which the scale gizmo stands on; null until known. */
    var volumeScale: VolumeScaleFrame? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }
    private var gizmo: PlateGizmo? = null
    private var flatteningPlanes: List<FlatteningPlane> = emptyList()
    private var layOnFace = LayOnFaceGizmo(emptyList())
    private var editable = false
    private var drag: Drag? = null
    private var background = floatArrayOf(0f, 0f, 0f, 1f)
    private var dark = false
    private var density = 1f
    private var framedBed: SceneBed? = null
    private var plates = ScenePlates.SINGLE

    /** The assembly view while it shows (GLCanvas3D::CanvasAssembleView). */
    private var assembly: AssemblyView? = null

    /** Whether [plateObjects] were made for the assembly view, which shows no others. */
    private var objectsInAssembly = false

    /**
     * The camera's view the 3D view and the assembly view each keep while the
     * other shows (their canvases' cameras); the assembly view has none before
     * it first shows, when it frames its volumes (first_enter_assemble and
     * Camera::requires_zoom_to_volumes).
     */
    private var plateCameraView: OrcaCamera.View? = null
    private var assemblyCameraView: OrcaCamera.View? = null
    private var zoomToVolumes = false

    /** Camera::requires_zoom_to_bed (false) or requires_zoom_to_plate of every plate (true) of a project started or opened; null for none. */
    private var projectViewOfPlates: Boolean? = null

    /** The camera holds the view its page kept through the activity's recreation, which the bed keeps rather than being framed anew. */
    private var restoredView = false

    /** _render_assemble_info(): the size of the assembly view's selection, told as it changes. */
    var onAssemblySelection: (Vector3?) -> Unit = {}
    var onPlaceInAssembly: (Int, Transform3, Manipulation) -> Unit = { _, _, _ -> }
    var onPlaceVolume: (Int, Transform3, VolumeManipulation) -> Unit = { _, _, _ -> }

    /**
     * The objects of the plate the scene was last made from, and the volumes
     * made of them, which a volume a gizmo left goes back to when the app
     * placed none ([settleVolume]); [volumeLeft] while a volume stands where
     * a gizmo left it for the app to place it.
     */
    private var source: List<PlateObject>? = null
    private var loaded: List<SceneObject> = emptyList()
    private var volumeLeft = false

    /**
     * The section view of the assembly view's canvas: its plane over the
     * spread volumes, normal and offset, and the cut the engine made of it.
     */
    private var sectionPlane: Pair<Vec3, Double>? = null
    private var sectionCut: FloatArray? = null
    var onAssemblySection: (Vector3, Double) -> Unit = { _, _ -> }

    /** The canvas section view as the page has it, and the cut faces of the plate's objects. */
    private var canvasSection: CanvasSectionView? = null
    private var canvasSectionCut: FloatArray? = null
    var onSectionAim: (Vector3) -> Unit = {}
    private var assemblySelection: Vector3? = null

    var onSelectObject: (Int?) -> Unit = {}
    var onSelectVolume: (Int, String) -> Unit = { _, _ -> }
    var onDoubleTapVolume: (Int, String) -> Unit = { _, _ -> }
    var onDoubleTap: () -> Unit = {}
    var onMoveWipeTower: (Double, Double) -> Unit = { _, _ -> }
    var onPaint: (List<Line3>, starts: Boolean) -> Unit = { _, _ -> }
    var onPlaceObject: (Int, Transform3, Manipulation) -> Unit = { _, _, _ -> }
    var onPlaceObjects: (List<Pair<Int, Transform3>>, Manipulation) -> Unit = { _, _ -> }
    var onOpenObjectMenu: (Int, Float, Float) -> Unit = { _, _, _ -> }
    var onOpenPlateMenu: ((Float, Float, Int?) -> Unit)? = null
    /** A tap on another plate, with its index; null where plates are not picked. */
    var onSelectPlate: ((Int) -> Unit)? = null

    /**
     * A press that may become a manipulation of the object [index], which
     * stood at [startWorld]; of its volume [key] alone (Selection::Volume),
     * or of the copy with its parts when null.
     */
    private sealed class Drag(val index: Int, val startWorld: Affine3, val key: String? = null) {
        var moved = false

        /** The other copies of a group a grabber holds, from where they stood. */
        var group: List<Pair<Int, Affine3>> = emptyList()
    }

    /** The other copies that go with [this]: the ones a finger drags along, or a gizmo's group. */
    private fun Drag.together(): List<Pair<Int, Affine3>> = (this as? ObjectDrag)?.others?.takeIf { it.isNotEmpty() } ?: group

    /**
     * GLCanvas3D::Mouse::Drag: the object itself, touched at [startPosition].
     * A copy of a multiple selection is [held]: the finger keeps the selection
     * for its menu, as a right click does, and moved, drags the whole
     * selection, the [others] copies from where they stood.
     */
    private class ObjectDrag(
        index: Int,
        startWorld: Affine3,
        val startPosition: Vec3,
        key: String? = null,
        val held: Boolean = false,
        val others: List<Pair<Int, Affine3>> = emptyList(),
        /** The selection mode's press on a selected copy: let go where it was pressed, the copy leaves the selection. */
        val leaves: Boolean = false,
    ) : Drag(index, startWorld, key)

    /** GLGizmoBase::use_grabbers(): the move gizmo's grabber of [axis] at [startGrabber], the box centre at [startCenter]. */
    private class MoveGrabberDrag(index: Int, startWorld: Affine3, val axis: Int, val startGrabber: Vec3, val startCenter: Vec3, key: String?) :
        Drag(index, startWorld, key)

    /**
     * The scale gizmo's grabber [id], scaling about the box [center] as the
     * grabber moves from [start], or the selected volume [key] as [volume] says.
     */
    private class ScaleGrabberDrag(
        index: Int,
        startWorld: Affine3,
        val id: Int,
        val start: Vec3,
        val bottomCenter: Vec3,
        val center: Vec3,
        key: String?,
        val volume: VolumeScaling?,
    ) : Drag(index, startWorld, key) {
        /** The scale reached, along the axes of the gizmo's frame. */
        var scale = Vec3(1.0, 1.0, 1.0)
    }

    /**
     * Selection::scale_and_translate() of a volume, which is independent:
     * along the reference system's [linear] part about the volume's [origin]
     * in the world; [frame] the reference's rotation and [box] the volume's
     * box along it, as the drag began.
     */
    private class VolumeScaling(val linear: Affine3, val origin: Vec3, val frame: Affine3, val box: Box3)

    /**
     * GLGizmoCut3D's [grabber], or the plane itself, pressed at [startPoint]
     * while the plane stood at [startPlane]; the plane it has taken, and for a
     * rotation the angle it turned by.
     */
    private class CutDrag(index: Int, val grabber: CutGrabber, val startPlane: Affine3, val startPoint: Vec3) : Drag(index, startPlane) {
        var plane: Affine3 = startPlane
        var angle = 0.0
    }

    /** An ear of the brim ears tool ([ear]), which the finger holds. */
    private class BrimEarDrag(index: Int, val ear: Int, start: Affine3) : Drag(index, start)

    /** A connector of the cut, held at [index], where the finger dragged it last. */
    private class CutConnectorDrag(index: Int, val connector: Int, start: Affine3) : Drag(index, start) {
        var position: Vec3? = null
    }

    /**
     * The cut line (m_line_beg and m_line_end), from where the finger went down
     * to where it is, a millimetre past the near plane, and the direction the
     * finger's ray looks along there.
     */
    private class CutLineDrag(index: Int, start: Affine3, val begin: Vec3) : Drag(index, start) {
        var end: Vec3 = begin
        var direction: Vec3 = Vec3.UNIT_Z
    }

    /**
     * SurfaceDrag of the text tool's text, from [start], with the scene as it
     * stood then; the transformation in its object it has taken.
     */
    private class TextDrag(val start: TextDragStart, startWorld: Affine3, val startScene: List<SceneObject>) : Drag(start.index, startWorld) {
        var volume: Affine3? = null
    }

    /**
     * The rotation ring of the text or SVG tool held by its grabber
     * (m_rotate_gizmo): the ring as it stood when the drag began, the ring's
     * angle (up, PI / 2, at rest), and the scene as it stood then.
     */
    private class TextRotateDrag(index: Int, startWorld: Affine3, val ring: RotateGizmo, val startScene: List<SceneObject>) : Drag(index, startWorld) {
        var angle = 0.5 * PI
    }

    /** The text tool's text, which a finger drags over its object's surface. */
    private var textDrag: TextDragView? = null
    var onTextDragged: (Affine3) -> Unit = {}
    var onTextTurned: (Double) -> Unit = {}

    fun setTextDrag(view: TextDragView?) {
        if (textDrag == view) return
        textDrag = view
        if (drag is TextDrag || drag is TextRotateDrag) drag = null
        invalidate()
    }

    /** The 3D view's camera, which the page keeps through the activity's recreation; null before it framed the bed. */
    fun savedCameraState(): DoubleArray? = when {
        framedBed == null && !restoredView -> null
        assembly != null -> plateCameraView?.let { OrcaCamera().apply { loadView(it) }.saveState() }
        else -> camera.saveState()
    }

    /** The camera's view the page kept through the activity's recreation (savedCameraState()). */
    fun restoreCameraState(state: DoubleArray) {
        if (camera.restoreState(state)) {
            restoredView = true
            invalidate()
        }
    }

    /** The camera's matrices and viewport (GLGizmoTextureDisplacement's view projection). */
    fun matrices(): TextureCamera = TextureCamera(
        view = camera.viewMatrix.elements().toList(),
        projection = camera.projectionMatrix.toList(),
        viewport = listOf(0.0, 0.0, camera.viewportWidth.toDouble(), camera.viewportHeight.toDouble()),
    )

    /** Where the camera stands and looks, for the text tool's "Set text to face camera". */
    fun eye(): CameraEye {
        val position = camera.position()
        val forward = camera.dirForward()
        return CameraEye(Vector3(position.x, position.y, position.z), Vector3(forward.x, forward.y, forward.z), !camera.orthographic)
    }

    /** The rotation gizmo's grabber of [axis], turning about the sphere [center] by [angle]. */
    private class RotateGrabberDrag(index: Int, startWorld: Affine3, val axis: Int, val center: Vec3, val sphereRadius: Double, key: String?) :
        Drag(index, startWorld, key) {
        var angle = 0.0
    }

    /**
     * Whether a finger holds an object or a grabber it can move, or paints a
     * stroke that follows it, instead of orbiting the camera.
     */
    val moving: Boolean get() = drag != null || paintingStroke || measureRay != null || brimRay != null || textureAdjustDrag != null

    /** Whether a finger holds an object it has not moved yet, which a long press turns into its context menu. */
    val holdsObject: Boolean
        get() = (drag as? ObjectDrag)?.moved == false || (drag as? CutConnectorDrag)?.moved == false || (drag as? BrimEarDrag)?.moved == false ||
            (drag as? CutDrag)?.let { it.grabber == CutGrabber.PLANE && !it.moved } == true

    /** GLGizmoCut3D::on_mouse() takes a right click on the pieces of a planar cut outside the connectors' window. */
    private val selectsCutParts: Boolean get() = cut?.let { !it.editingConnectors && !it.dovetail && !it.drawingLine } == true

    /**
     * Plater::priv::on_right_click() for the object the finger holds: asks for
     * its menu at the point ([x], [y]) and lets the object go. Returns false
     * when the finger holds no object.
     */
    fun openObjectMenu(x: Float, y: Float): Boolean {
        (drag as? BrimEarDrag)?.takeIf { !it.moved }?.let { held ->
            // GLGizmoBrimEars::gizmo_event(RightDown) over an ear: it goes.
            drag = null
            onBrimEars(BrimEarsTouch.Delete(held.ear))
            invalidate()
            return true
        }
        (drag as? CutDrag)?.takeIf { it.grabber == CutGrabber.PLANE && !it.moved }?.let {
            // A right click on the plane: the piece under it (m_part_selection.toggle_selection()).
            drag = null
            invalidate()
            return selectCutPart(x, y)
        }
        (drag as? CutConnectorDrag)?.takeIf { !it.moved }?.let { held ->
            // A connector held still joins the selection or leaves it, as a click with Shift or Alt does.
            drag = null
            onCutConnector(CutConnectorEvent.Select(held.connector, toggle = true))
            return true
        }
        val held = drag as? ObjectDrag ?: return false
        // GLCanvas3D::on_mouse(): no right click while the variable layer height is on.
        if (held.moved || isEditingLayers) return false
        drag = null
        onOpenObjectMenu(held.index, x, y)
        return true
    }

    /**
     * Plater::priv::on_right_click() over empty space: the canvas's menu at the
     * point ([x], [y]), the plate's own over a plate (on_plate_right_click()).
     * Returns false when the view has none.
     */
    fun openPlateMenu(x: Float, y: Float): Boolean {
        if (cut != null) return selectCutPart(x, y)
        if (isEditingLayers) return false
        val open = onOpenPlateMenu ?: return false
        if (assembly != null) {
            // The assembly view picks no plate, and has no menu over empty space while something is selected.
            if (selectedIndex != null || selectedIndexes.isNotEmpty()) return false
            open(x, y, null)
            return true
        }
        // A right click on a plate selects it first.
        selectPlateAt(x, y)
        open(x, y, plateAt(x, y))
        return true
    }

    /**
     * GLCanvas3D::on_mouse()'s double click, after its taps: the page switches
     * the settings. The assembly view's canvas posts no such event.
     */
    fun doubleClicked() {
        if (assembly == null) onDoubleTap()
    }

    /** GLGizmoCut3D::on_mouse() for a right click: the pieces, the one under the point ([x], [y]) turned over. */
    private fun selectCutPart(x: Float, y: Float): Boolean {
        if (!selectsCutParts) return false
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
        onCutPart(ray)
        return true
    }

    /**
     * GLCanvas3D::on_mouse() for a click on a plate (m_hover_plate_idxs): the
     * plate under the point ([x], [y]) becomes the current one.
     */
    fun selectPlateAt(x: Float, y: Float) {
        if (assembly != null) return
        val select = onSelectPlate ?: return
        val index = plateAt(x, y) ?: return
        if (index != plates.current) select(index)
    }

    /** m_hover_plate_idxs: the plate under the point ([x], [y]) on the bed, null for none. */
    private fun plateAt(x: Float, y: Float): Int? {
        if (assembly != null) return null
        val bed = bed ?: return null
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return null
        val direction = ray.b - ray.a
        if (abs(direction.z) < 1e-12) return null
        val t = -ray.a.z / direction.z
        if (t < 0.0) return null
        val point = ray.a + direction * t
        val area = bed.buildVolume
        return plates.origins.indexOfFirst { origin ->
            point.x >= area.min.x + origin.x && point.x <= area.max.x + origin.x &&
                point.y >= area.min.y + origin.y && point.y <= area.max.y + origin.y
        }.takeIf { it >= 0 }
    }

    fun setAppearance(canvas: Color, dark: Boolean, density: Float) {
        background = floatArrayOf(canvas.red, canvas.green, canvas.blue, canvas.alpha)
        this.dark = dark
        this.density = density
        invalidate()
    }

    fun setViewport(width: Int, height: Int) {
        camera.setViewport(width, height)
        invalidate()
    }

    fun setBed(bed: SceneBed?) {
        this.bed = bed
        renderer.setBed(bed)
        invalidate()
    }

    /**
     * The plates at [origins], with the one at [current] current. After a
     * plate joins them, the view frames them all
     * (Plater::priv::on_action_add_plate: REQUIRES_ZOOM_TO_ALL_PLATE); when
     * the view [follows] the current plate, another one turns it to that plate.
     */
    fun setPlates(origins: List<Point2>, current: Int, follows: Boolean, names: List<String>, imexModes: List<String> = emptyList()) {
        val added = origins.size > plates.origins.size
        val moved = current != plates.current
        plates = ScenePlates(origins.map { Vec3(it.x, it.y, 0.0) }, current, names, imexModes)
        renderer.setPlates(plates)
        val bed = bed
        if (bed != null && framedBed === bed && camera.viewportWidth > 1) {
            if (added) {
                camera.sceneBox = sceneBox()
                allPlatesBox()?.let { camera.zoomToBox(it, ZOOM_TO_PLATE_MARGIN_FACTOR) }
            } else if (follows && moved) {
                currentPlateBox()?.let { camera.selectPlateView(it.center()) }
            }
        }
        invalidate()
    }

    fun setShells(shells: List<SceneObject>) {
        renderer.setShells(shells)
        invalidate()
    }

    fun setToolMarker(mesh: MeshData?, position: Vec3?, imex: ImexMarkers? = null, axis: Vec3? = null) {
        renderer.setToolMarker(mesh, position, imex, axis)
        invalidate()
    }

    /** The ghosts of the current plate's secondary IDEX/IQEX heads, which the scene draws and a tap picks. */
    private var imexGhosts: SceneImexGhosts? = null

    /** A tap on a ghost: its physical head (Plater::on_imex_ghost_click()). */
    var onImexGhostTap: (Int) -> Unit = {}

    /**
     * The plates' collision volume previews. GLCanvas3D::on_mouse() clears the
     * intersections while a drag moves the copies
     * (PartPlate::clear_exclusion_volume_intersections()); they show again
     * with the next ones, worked out where the copies were left.
     */
    private var exclusion: PlateExclusion? = null
    private var exclusionIntersectionsCleared = false

    fun setExclusion(value: PlateExclusion?) {
        if (value == exclusion) return
        if (value?.intersections !== exclusion?.intersections) exclusionIntersectionsCleared = false
        exclusion = value
        renderer.setExclusion(shownExclusion())
        invalidate()
    }

    private fun shownExclusion(): PlateExclusion? =
        exclusion?.let { if (exclusionIntersectionsCleared && it.intersections.isNotEmpty()) it.copy(intersections = emptyList()) else it }

    private fun clearExclusionIntersections() {
        if (exclusionIntersectionsCleared) return
        exclusionIntersectionsCleared = true
        renderer.setExclusion(shownExclusion())
    }

    /** GLGizmoTextureDisplacement's view of the part it textures, and its file as it was read. */
    private var textureView: TextureView? = null
    private var textureViewFile: LoadedTextureView? = null

    fun setTextureView(view: TextureView?) {
        if (view == textureView) return
        textureView = view
        renderer.setTextureView(view, textureViewFile)
        invalidate()
    }

    fun setTextureViewFile(loaded: LoadedTextureView?) {
        if (loaded === textureViewFile) return
        textureViewFile = loaded
        renderer.setTextureView(textureView, loaded)
        invalidate()
    }

    fun setImexGhosts(ghosts: SceneImexGhosts?) {
        if (ghosts === imexGhosts) return
        imexGhosts = ghosts
        renderer.setImexGhosts(ghosts)
        invalidate()
    }

    /**
     * GLCanvas3D::_picking_pass_imex_ghosts() and the left up that follows it:
     * the ray under the finger against every ghost of the current plate's box
     * (transformed_bounding_box()), in the order the ghosts are baked, copy by
     * copy and head by head; the first hit is clicked. Whether one was.
     */
    fun tapImexGhost(x: Float, y: Float): Boolean {
        val ghosts = imexGhosts ?: return false
        if (ghosts.heads.isEmpty()) return false
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
        val direction = ray.b - ray.a
        if (direction.x == 0.0 && direction.y == 0.0 && direction.z == 0.0) return false
        val origin = plates.currentOrigin
        val copies = objects.filter(ghosts::ghosts).groupBy(SceneObject::index).toSortedMap()
        for ((_, volumes) in copies) {
            for (head in ghosts.heads) {
                val box = volumes.map { volume -> volume.mesh.bounds.transformed(head.world(origin, volume.world)) }.reduce(Box3::merge)
                if (rayHitsBox(ray.a, direction, box)) {
                    onImexGhostTap(head.head)
                    return true
                }
            }
        }
        return false
    }

    /** The copies the center of mass markers weigh (GLCanvas3D::CenterOfMass); null while they hide. */
    private var centerOfMassCopies: List<SceneCopyMass>? = null

    /** The preview's: the G-code's masses and the top layer shown; null while they hide. */
    private var gcodeCenterOfMass: GcodeCenterOfMass? = null

    /** The markers as they stood the last time, and what they were worked out from. */
    private var massMarkers: List<CenterOfMassMarkers> = emptyList()
    private var massMarkersOf: List<Any>? = null

    /**
     * CenterOfMass::m_drawn: the markers drawn last, which a tap picks from, of
     * the finished print and, in the preview, of what is printed up to the top
     * layer shown; and m_picked, the one whose details show.
     */
    private var drawnMarkers: List<CenterOfMassMarkers> = emptyList()
    private var massPick: CenterOfMassPick? = null

    private val centerOfMassState = MutableStateFlow<CenterOfMassShown?>(null)

    /** The details of the picked marker and where their window stands beside it, while they show. */
    val centerOfMassShown: StateFlow<CenterOfMassShown?> = centerOfMassState.asStateFlow()

    /** Where the details' window stands on the view, which takes no tap but lets a finger turn the view (details_contain()). */
    var centerOfMassDetailsBounds: Rect? = null

    fun setCenterOfMass(copies: List<SceneCopyMass>?, gcode: GcodeCenterOfMass?) {
        if (copies === centerOfMassCopies && gcode == gcodeCenterOfMass) return
        centerOfMassCopies = copies
        gcodeCenterOfMass = gcode
        invalidate()
    }

    /**
     * CenterOfMass::render(): the markers of the copies as they stand now,
     * none while a tool but the move, rotate, scale and lay on face ones works
     * on the surface a marker would cover, nor in the assembly view; the
     * section view cuts them away by their centers, as it does the toolpaths'
     * option markers.
     */
    private fun drawnCenterOfMass(): List<CenterOfMassMarkers> {
        val gcode = gcodeCenterOfMass
        val copies = centerOfMassCopies?.takeIf {
            assembly == null && !painting && cut == null && measure == null && brimEars == null && meshBoolean == null && textDrag == null
        }
        val sets = when {
            gcode != null -> {
                if (massMarkersOf?.singleOrNull() != gcode) {
                    massMarkers = CenterOfMass.gcodeMarkers(gcode)
                    massMarkersOf = listOf(gcode)
                }
                massMarkers
            }
            copies != null -> {
                val of = massMarkersOf
                if (of == null || of.size != 2 || of[0] !== objects || of[1] !== copies) {
                    massMarkers = listOf(CenterOfMass.modelMarkers(copies, objects))
                    massMarkersOf = listOf(objects, copies)
                }
                massMarkers
            }
            else -> emptyList()
        }
        val plane = canvasClippingPlane()
        drawnMarkers = if (plane == null) {
            sets
        } else {
            sets.map { markers ->
                markers.map { ofKind -> ofKind.filterNot { marker -> marker.center.let { plane[0] * it.x + plane[1] * it.y + plane[2] * it.z + plane[3] < 0.0 } } }
            }
        }
        return drawnMarkers
    }

    /**
     * CenterOfMass::render_details(): the picked marker's details beside it,
     * gone with the markers or with what it stood for.
     */
    private fun placeCenterOfMassDetails() {
        val pick = massPick
        val ofKind = pick?.let { drawnMarkers.getOrNull(it.set)?.getOrNull(it.kind.ordinal) }
        if (pick == null || ofKind == null || ofKind.size != pick.count) {
            massPick = null
            centerOfMassState.value = null
            return
        }
        val marker = ofKind[pick.index]
        centerOfMassState.value = camera.project(marker.center)?.let { (x, y) ->
            CenterOfMassShown(
                CenterOfMass.details(pick, marker, gcodeCenterOfMass),
                (x + 2.0 * CenterOfMass.MARKER_RADII[pick.kind.ordinal] * density).toFloat(),
                y.toFloat(),
            )
        }
    }

    /**
     * CenterOfMass::on_left_down(): the marker at the point of the view, in
     * the order they cover each other; a finger takes one [slop] pixels off
     * its disc when none holds the point. Null for none.
     */
    fun centerOfMassAt(x: Float, y: Float, slop: Float): CenterOfMassPick? {
        if (drawnMarkers.all { set -> set.all(List<CenterOfMassMarker>::isEmpty) }) return null
        val right = camera.dirRight()
        return CenterOfMass.pick(drawnMarkers, x.toDouble(), y.toDouble(), slop.toDouble(), right, { CenterOfMass.MARKER_RADII[it.ordinal] * pixel() }, camera::project)
    }

    /**
     * GLGizmosManager::on_mouse() takes a press before the canvas: a grabber of
     * the open move, rotate or scale gizmo, or a face of the lay on face tool,
     * under the point.
     */
    fun gizmoAt(x: Float, y: Float, grabberRadius: Float): Boolean {
        if (grabberAt(x.toDouble(), y.toDouble(), grabberRadius.toDouble()) != null) return true
        if (gizmo != PlateGizmo.LAY_ON_FACE || !editable) return false
        val target = objects.firstOrNull { it.index == selectedIndex } ?: return false
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
        return layOnFace.faceAt(target.world, ray) != null
    }

    /** The details of the marker a click picked show (m_picked). */
    fun showCenterOfMass(pick: CenterOfMassPick) {
        massPick = pick
        invalidate()
    }

    /** CenterOfMass::hide_details(): whether they showed. */
    fun hideCenterOfMass(): Boolean {
        if (massPick == null) return false
        massPick = null
        invalidate()
        return true
    }

    /** details_contain(): the details' window covers the point. */
    fun inCenterOfMassDetails(x: Float, y: Float): Boolean = massPick != null && centerOfMassDetailsBounds?.contains(Offset(x, y)) == true

    /** A finger or a mouse button down on the view, which [layer] is told of. */
    private var held = false

    fun setHeld(held: Boolean) {
        if (held == this.held) return
        this.held = held
        layer?.setHeld(held)
    }

    fun setLayer(layer: PlateLayer?) {
        if (layer === this.layer) return
        this.layer?.setOnChanged(null)
        this.layer?.setHeld(false)
        this.layer = layer
        layer?.setHeld(held)
        layerBox = layer?.bounds?.let { Box3(Vec3(it.min.x, it.min.y, it.min.z), Vec3(it.max.x, it.max.y, it.max.z)) }
        layer?.setOnChanged(surface::requestRender)
        renderer.setLayer(layer)
        invalidate()
    }

    /** New objects replace what a finger was moving: the scene no longer has it where the move began. */
    /** The volumes of the copies, made for the assembly view when [inAssembly], at an explosion ratio of 1. */
    fun setObjects(objects: List<SceneObject>, inAssembly: Boolean = false, source: List<PlateObject>? = null) {
        drag = null
        liveClearance = null
        this.source = source
        copyOwners = source.orEmpty().flatMapIndexed { objectIndex, plateObject ->
            val ownVolume = Affine3(((plateObject as? PlateObject.ImportedModel)?.frame ?: Transform3.IDENTITY).columns.toDoubleArray())
            plateObject.instances.map { CopyOwner(objectIndex, it.inspection.mesh.value, ownVolume) }
        }
        meshExtents.retain(objects.map(SceneObject::mesh))
        loaded = objects
        volumeLeft = false
        objectsInAssembly = inAssembly
        plateObjects = if (inAssembly) objects.map { it.exploded((assembly?.explosionRatio ?: 1.0) - 1.0) } else objects
        showObjects(plateObjects + wipeTower)
        if (inAssembly) placeAssemblySection()
    }

    /** The cut of the assembly view's section the engine made, GL_TRIANGLES corners; null for none. */
    fun setAssemblySection(cut: FloatArray?) {
        sectionCut = cut
        invalidate()
    }

    /**
     * The canvas section view as the page has it. The view aims it
     * (align_section_view_to_camera()): the first cut faces the camera, and
     * "Set viewing angle" ([CanvasSectionView.aims]) takes its direction anew.
     */
    fun setCanvasSection(section: CanvasSectionView?) {
        val previous = canvasSection
        if (previous == section) return
        canvasSection = section
        val again = previous != null && section != null && previous.assembly == section.assembly && previous.aims != section.aims
        if (section != null && ((section.ratio > 0.0 && section.normal == null) || again)) {
            val forward = -camera.dirForward()
            onSectionAim(Vector3(forward.x, forward.y, forward.z))
        }
        if (assembly != null) placeAssemblySection()
        invalidate()
    }

    /** The plane the canvas section view clips at now, normal and offset; null while it clips nothing. */
    private fun sectionViewPlane(): Pair<Vec3, Double>? =
        if (assembly != null) sectionPlane else canvasSection?.plane?.let { Vec3(it.normal.x, it.normal.y, it.normal.z) to it.offset }

    fun setCanvasSectionCut(cut: FloatArray?) {
        canvasSectionCut = cut
        invalidate()
    }

    /**
     * _get_section_view_plane() of the assembly view's canvas: the plane
     * sweeping the sphere of its spread volumes' box from the camera's side,
     * told to the page while it clips.
     */
    private fun placeAssemblySection() {
        val section = canvasSection?.takeIf { assembly != null && it.assembly && it.ratio > 0.0 }
        val normal = section?.normal
        val box = objectsBox()
        if (section == null || normal == null || box == null) {
            sectionPlane = null
            return
        }
        val n = Vec3(normal.x, normal.y, normal.z)
        val radius = 0.5 * box.size().norm()
        val plane = n to (n.dot(box.center()) + radius - 2.0 * radius * section.ratio)
        if (plane == sectionPlane) return
        sectionPlane = plane
        onAssemblySection(normal, plane.second)
    }

    /**
     * Plater::priv::set_current_panel() between the 3D view and the assembly
     * view: each keeps its view of the camera while the other shows. While the
     * assembly view shows, the volumes move on with its explosion ratio
     * (GLVolume::explosion_ratio).
     */
    fun setAssembly(view: AssemblyView?) {
        val previous = assembly
        if (previous == view) return
        assembly = view
        if ((previous == null) != (view == null)) {
            drag = null
            if (view != null) {
                plateCameraView = camera.view()
                val kept = assemblyCameraView
                if (kept != null) {
                    camera.loadView(kept)
                } else {
                    camera.loadView(OrcaCamera().view())
                    zoomToVolumes = true
                }
            } else {
                assemblyCameraView = camera.view()
                plateCameraView?.let(camera::loadView)
                zoomToVolumes = false
            }
            if (view == null) sectionPlane = null
            showObjects(plateObjects + wipeTower)
        } else if (objectsInAssembly && previous != null && view != null && previous.explosionRatio != view.explosionRatio) {
            plateObjects = plateObjects.map { it.exploded(view.explosionRatio - previous.explosionRatio) }
            showObjects(plateObjects + wipeTower)
        }
        if (view != null) {
            placeAssemblySection()
            invalidate()
        }
    }

    /**
     * The cut gizmo on the copy at [index], or none. While it is open the scene
     * shows that copy alone (InstancesHider and toggle_model_objects_visibility).
     */
    /**
     * GLGizmoMeasure opens, changes or closes: the scene shows the measured
     * volumes alone (toggle_selected_volume_visibility()).
     */
    fun setMeasure(view: MeasureView?, indexes: Set<Int>) {
        if (measure == view && measuredIndexes == indexes) return
        val shownChanged = (measure == null) != (view == null) || measuredIndexes != indexes || measure?.volumes != view?.volumes
        measure = view
        measuredIndexes = indexes
        if (view == null) measureRay = null
        if (shownChanged) showObjects(plateObjects + wipeTower) else invalidate()
    }

    /** GLGizmoBrimEars opens, changes or closes. */
    fun setBrimEars(view: BrimEarsView?, index: Int?) {
        if (brimEars == view && brimEarsIndex == index) return
        brimEars = view
        brimEarsIndex = index
        if (view == null) {
            brimRay = null
            if (drag is BrimEarDrag) drag = null
        }
        showHiddenCopies()
    }

    /** The move and scale gizmos' reference system: the copy's placement in object coordinates, null in the world's. */
    private var moveFrame: Affine3? = null

    fun setMoveFrame(frame: Transform3?) {
        val affine = frame?.let { Affine3(it.columns.toDoubleArray()) }
        if (affine?.elements()?.contentEquals(moveFrame?.elements()) ?: (moveFrame == null)) return
        moveFrame = affine
        invalidate()
    }

    /** GLGizmoMeshBoolean opens, takes other volumes, or closes. */
    fun setMeshBoolean(view: MeshBooleanView?, index: Int?) {
        if (meshBoolean == view && meshBooleanIndex == index) return
        meshBoolean = view
        meshBooleanIndex = index
        showHiddenCopies()
    }

    fun setCut(cut: CutView?, index: Int?) {
        if (this.cut == cut && cutIndex == index) return
        val opened = (this.cut == null) != (cut == null) || cutIndex != index
        this.cut = cut
        cutIndex = index
        if (cut == null) {
            cutContour = null
            cutSection = null
        }
        if (opened) {
            if (drag is CutDrag || cut != null) drag = null
            showObjects(plateObjects + wipeTower)
        } else if (cut?.previewParts.orEmpty().isNotEmpty() != this.shownPreview) {
            showObjects(plateObjects + wipeTower)
        } else {
            invalidate()
        }
    }

    fun setCutPartMeshes(meshes: Map<String, MeshData>) {
        cutPartMeshes = meshes
        // The object gives way to its parts once they are there (toggle_model_objects_visibility()).
        showObjects(plateObjects + wipeTower)
    }

    fun setCutConnectorMeshes(meshes: Map<String, MeshData>) {
        cutConnectorMeshes = meshes
        invalidate()
    }

    /** The outline and the section of the cut plane, as GL_TRIANGLES corners. */
    fun setCutMeshes(contour: FloatArray?, section: FloatArray?) {
        cutContour = contour
        cutSection = section
        invalidate()
    }

    fun setPainting(value: Boolean) {
        if (painting == value) return
        painting = value
        paintingStroke = false
        clearPaintCursor()
        drag = null
        showHiddenCopies()
    }

    /** The painting tool's brush cursor (GLGizmoPainterBase::render_cursor()); null for a tool without one. */
    private var paintCursor: PaintCursor? = null

    /** Where the finger painting meets the painted copy, in the world (m_rr.hit), while it does. */
    private var paintCursorHit: Vec3? = null

    private val paintCircleState = MutableStateFlow<PaintCursorCircle?>(null)

    /** render_cursor_circle()'s circle while a finger paints with the circle. */
    val paintCircle: StateFlow<PaintCursorCircle?> = paintCircleState.asStateFlow()

    fun setPaintCursor(cursor: PaintCursor?) {
        if (paintCursor == cursor) return
        paintCursor = cursor
        clearPaintCursor()
        hoverPosition?.takeIf { painting && !paintingStroke }?.let { at ->
            showPaintCursor(at.x, at.y, camera.mouseRay(at.x.toDouble(), at.y.toDouble())?.let(::paintedHit))
        }
        invalidate()
    }

    /**
     * update_raycast_cache() of the 3D view: the nearest point where [ray]
     * meets the painted copy's model parts, past what the section clips and,
     * but in the assembly view, what sinks under the plate; null off them.
     */
    private fun paintedHit(ray: Line3): Vec3? {
        // get_raycaster_clipping_plane(): the tool's clipper, else (texture displacement) the section view's.
        val plane = paintSectionPlane?.takeIf { (paintSection?.position ?: 0.0) > 0.0 } ?: sectionViewPlane()?.takeIf { paintSection == null }
        val clipped = { point: Vec3 -> plane != null && plane.first.dot(point) > plane.second }
        return objects.filter { it.index == selectedIndex && !it.modifier && !it.overlay }
            .mapNotNull { it.unproject(ray, assembly == null, clipped) }
            .minByOrNull { (it - ray.a).norm() }
    }

    /**
     * render_cursor(): the cursor where the finger at ([x], [y]) meets the
     * painted copy at [hit], none off it; the circle's radius is
     * m_cursor_radius at the camera's zoom.
     */
    private fun showPaintCursor(x: Float, y: Float, hit: Vec3?) {
        val cursor = paintCursor
        paintCursorHit = hit.takeIf { cursor != null }
        paintCircleState.value = if (cursor?.shape == PaintCursorShape.CIRCLE && hit != null) {
            PaintCursorCircle(Offset(x, y), (cursor.radius * camera.zoom).toFloat(), circleCursorSteps(camera.zoom / density), cursor.rightButton)
        } else {
            null
        }
        invalidate()
    }

    private fun clearPaintCursor() {
        paintCursorHit = null
        paintCircleState.value = null
    }

    /**
     * get_projected_mouse_positions()'s mouse positions as rays: the finger's
     * at ([x], [y]), then, once it moved a desktop pixel or more since the
     * stroke's last touch, the positions a desktop pixel apart from here back
     * to there, that touch last. Null when the finger's own ray is not cast.
     */
    private fun strokeRays(x: Float, y: Float): List<Line3>? {
        val current = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return null
        val rays = arrayListOf(current)
        val dx = (lastStrokeX - x).toDouble()
        val dy = (lastStrokeY - y).toDouble()
        val between = (hypot(dx, dy) / density).toInt()
        if (between > 0) {
            for (patch in 1..between) camera.mouseRay(x + patch * dx / (between + 1), y + patch * dy / (between + 1))?.let(rays::add)
            camera.mouseRay(lastStrokeX.toDouble(), lastStrokeY.toDouble())?.let(rays::add)
        }
        return rays
    }

    /** render_cursor()'s sphere and height range, which the 3D view draws at the finger; the circle is the page's. */
    private fun paintCursorFrame(): GizmoFrame? {
        val cursor = paintCursor ?: return null
        val hit = paintCursorHit ?: return null
        return when (cursor.shape) {
            PaintCursorShape.CIRCLE -> null
            PaintCursorShape.SPHERE -> sphereCursorFrame(cursor, hit)
            PaintCursorShape.HEIGHT_RANGE -> {
                // bounding_box() of the model parts; the contours of every volume of the object.
                val volumes = objects.filter { it.index == selectedIndex && !it.overlay }
                val box = volumes.filter { !it.modifier }.map(SceneObject::bounds).reduceOrNull(Box3::merge) ?: return null
                heightRangeCursorFrame(cursor, hit, box, volumes.map { it.mesh to it.world }, density)
            }
        }
    }

    /**
     * The painting tool's section (ObjectClipper): as the page has it, the
     * normal its plane keeps, the plane itself (m_clp), and the cut.
     */
    private var paintSection: PaintSectionView? = null
    private var paintSectionPlane: Pair<Vec3, Double>? = null
    private var paintSectionCut: FloatArray? = null
    var onPaintSection: (Vector3, Double) -> Unit = { _, _ -> }

    /**
     * GLGizmosManager::update_section_view(): the tool's ObjectClipper at the
     * canvas section's ratio and normal (set_position_by_ratio()), over the
     * copy's box; the brim ears tool's plane is always level; the tool
     * closing lets the plane go (on_release()).
     */
    fun setPaintSection(section: PaintSectionView?) {
        val previous = paintSection
        if (previous == section) return
        paintSection = section
        val normal = section?.let { if (it.level) Vec3(0.0, 0.0, 1.0) else it.normal?.let { n -> Vec3(n.x, n.y, n.z) } }
        if (section == null || normal == null || section.position <= 0.0) {
            paintSectionPlane = null
        } else {
            val center = Vec3(section.center.x, section.center.y, section.center.z)
            val plane = normal to (normal.dot(center) + section.radius - section.position * 2.0 * section.radius)
            if (plane != paintSectionPlane) {
                paintSectionPlane = plane
                onPaintSection(Vector3(normal.x, normal.y, normal.z), plane.second)
            }
        }
        invalidate()
    }

    fun setPaintSectionCut(cut: FloatArray?) {
        paintSectionCut = cut
        invalidate()
    }

    /**
     * GLGizmoPainterBase::get_clipping_plane_data(), and GLGizmosManager::get_clipping_plane()
     * for the brim ears tool: the section's plane while it is past 0, as the shader takes it.
     */
    private fun paintingClippingPlane(): FloatArray? {
        if ((!painting && brimEars == null) || (paintSection?.position ?: 0.0) <= 0.0) return null
        val (normal, offset) = paintSectionPlane ?: return null
        return floatArrayOf(-normal.x.toFloat(), -normal.y.toFloat(), -normal.z.toFloat(), offset.toFloat())
    }

    /** The wipe tower stands in the scene beside the objects, and is picked and moved like one. */
    fun setWipeTower(tower: List<SceneObject>) {
        val same = wipeTower.size == tower.size && wipeTower.zip(tower).all { (shown, given) ->
            shown.key == given.key && shown.color == given.color && shown.world.elements().contentEquals(given.world.elements())
        }
        if (same) return
        wipeTower = tower
        showObjects(plateObjects + tower)
    }

    fun setFlatteningPlanes(planes: List<FlatteningPlane>) {
        if (planes == flatteningPlanes) return
        flatteningPlanes = planes
        layOnFace = LayOnFaceGizmo(planes)
        invalidate()
    }

    fun setGizmo(gizmo: PlateGizmo?) {
        if (this.gizmo == gizmo) return
        this.gizmo = gizmo
        hoveredGrabber = null
        hoveredFace = null
        if (drag != null && drag !is ObjectDrag) drag = null
        invalidate()
    }

    fun setSelected(indexes: Set<Int>) {
        if (selectedIndexes == indexes) return
        selectedIndexes = indexes
        invalidate()
    }

    fun setSelection(index: Int?) {
        if (selectedIndex == index) return
        selectedIndex = index
        showHiddenCopies()
    }

    /** The support painting tool's overhang highlight, slope.normal_z; null while it is closed. */
    private var slopeNormalZ: Float? = null

    /** "Vertical" and "Horizontal", and the screen column and row the stroke started in. */
    private var verticalOnly = false
    private var horizontalOnly = false
    private var strokeX = 0f
    private var strokeY = 0f

    /** Where the stroke's last touch was on the screen (m_last_mouse_click), which its path goes back to. */
    private var lastStrokeX = 0f
    private var lastStrokeY = 0f

    fun setVerticalOnly(vertical: Boolean) {
        verticalOnly = vertical
    }

    fun setHorizontalOnly(horizontal: Boolean) {
        horizontalOnly = horizontal
    }

    fun setSlope(normalZ: Float?) {
        if (slopeNormalZ == normalZ) return
        slopeNormalZ = normalZ
        invalidate()
    }

    fun setEditable(editable: Boolean) {
        this.editable = editable
    }

    fun setSelectedVolume(key: String?) {
        if (selectedVolume == key) return
        selectedVolume = key
        if (drag?.key != null) drag = null
        invalidate()
    }

    fun setHighlightedVolumes(keys: Set<String>) {
        if (highlightedVolumes == keys) return
        highlightedVolumes = keys
        invalidate()
    }

    /**
     * Once the plate can be edited again after a volume was left for the app
     * to place, and the plate's [objects] are still those the scene was made
     * from (the engine placed nothing), the volume goes back where they have it.
     */
    fun settleVolume(editable: Boolean, objects: List<PlateObject>) {
        if (!volumeLeft || !editable) return
        volumeLeft = false
        if (objects == source) setObjects(loaded, objectsInAssembly, source)
    }

    /**
     * Selection::Volume in the 3D view: the volume the move, rotation and
     * scale gizmos and a finger change alone. Lay on face, and the assembly
     * view, still work on the copy.
     */
    private fun volumeMode(): String? = selectedVolume?.takeIf { gizmo != PlateGizmo.LAY_ON_FACE }

    /**
     * What the gizmos stand around: the selected volume, the selected copy,
     * the first copy of a group, whose gizmos take the box of them all, or
     * the wipe tower picked alone (Selection::is_wipe_tower()), whose
     * volumes move together.
     */
    private fun selectedTarget(): SceneObject? =
        volumeMode()?.let { key -> objects.firstOrNull { it.index == selectedIndex && it.key == key } }
            ?: objects.firstOrNull { it.index == selectedIndex }
            ?: groupIndexes()?.first()?.let { first -> objects.firstOrNull { it.index == first } }
            ?: objects.firstOrNull { it.index == WIPE_TOWER_INDEX }?.takeIf { selectedIndex == null && selectedIndexes == setOf(WIPE_TOWER_INDEX) }

    /** What [drag] moves: its volume, or the copy. */
    private fun targetOf(drag: Drag): SceneObject? =
        drag.key?.let { key -> objects.firstOrNull { it.index == drag.index && it.key == key } } ?: objects.firstOrNull { it.index == drag.index }

    /** The volumes drawn selected while one is selected alone: it, with the paint on it; null while copies are. */
    private fun selectedVolumes(): Set<String>? {
        if (selectedVolume == null && highlightedVolumes.isNotEmpty() && assembly == null) return highlightedVolumes
        val key = selectedVolume ?: return null
        return plateObjects.filter { it.index == selectedIndex && (it.key == key || it.paintedOn == key) }.mapTo(HashSet()) { it.key }
    }

    /**
     * GLCanvas3D::on_mouse() for a left press. Gizmo grabbers come first, as
     * they are drawn over the scene: within [grabberRadius] pixels of one, the
     * finger takes it. Otherwise the object under the finger, found as the
     * scene raycaster finds the hovered volume, becomes the selection, and an
     * editable scene gets ready to move it from the touched point. Returns
     * false when the finger is on neither.
     */
    fun press(x: Float, y: Float, grabberRadius: Float): Boolean {
        if (cut != null) return pressCut(x.toDouble(), y.toDouble(), grabberRadius.toDouble())
        measure?.let { open ->
            // GLGizmoMeasure::on_mouse(): over the measured volumes, or a
            // selection's sphere, the finger is the tool's, which shows what is
            // under it and selects that where it lets go; elsewhere it turns
            // the camera, as the desktop tool leaves the mouse to the canvas.
            val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
            // The sphere is 7.5 pixels wide on the desktop; a fingertip takes it from further.
            val radius = maxOf(MEASURE_SPHERE_RADIUS * pixel(), grabberRadius / camera.zoom)
            if (!onMeasured(open, ray, radius)) return false
            measureRay = ray
            measureRadius = radius
            onMeasure(measureTouch(ray, select = false))
            return true
        }
        if (meshBoolean != null) {
            // GLGizmoMeshBoolean::gizmo_event(LeftDown): the copy's volume the
            // ray hits closest to the eye, modifiers too; elsewhere the finger
            // turns the camera.
            val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
            val hit = objects.filter { it.index == meshBooleanIndex && !it.overlay }
                .mapNotNull { volume -> volume.raycast(ray)?.let { point -> volume to (point - ray.a).norm() } }
                .minByOrNull { it.second }
                ?: return false
            onMeshBooleanPick(hit.first.key)
            return true
        }
        brimEars?.let { open ->
            // GLGizmoBrimEars::gizmo_event(LeftDown): an ear's grabber first,
            // then the copy's model parts, where an ear goes once the finger
            // lets go; elsewhere the finger turns the camera.
            val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
            brimEarAt(open, ray, grabberRadius / camera.zoom)?.let { ear ->
                drag = BrimEarDrag(brimEarsIndex ?: -1, ear, Affine3())
                invalidate()
                return true
            }
            // unproject_on_mesh2(): the model parts' raycasters, which pass by what
            // the section clips and what sinks under the plate.
            val plane = paintSectionPlane?.takeIf { (paintSection?.position ?: 0.0) > 0.0 }
            val clipped = { point: Vec3 -> plane != null && plane.first.dot(point) > plane.second }
            if (objects.none { it.index == brimEarsIndex && !it.modifier && it.unproject(ray, true, clipped) != null }) return false
            brimRay = ray
            onBrimEars(BrimEarsTouch.Explore(ray.a.toVector(), (ray.b - ray.a).toVector()))
            return true
        }
        // GLGizmoTextureDisplacement::on_mouse() with "Adjust placement" on: the handle, never a stroke.
        textureAdjust?.let { view -> return pressTextureAdjust(view, x, y, grabberRadius) }
        if (painting) {
            // GLGizmoPainterBase::gizmo_event(): a press on the painted object
            // starts a stroke there, and the engine finds the triangle under
            // it; off the object the finger turns the camera, as the gizmo
            // leaves the mouse to the canvas.
            val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
            val hit = paintedHit(ray) ?: return false
            paintingStroke = true
            strokeX = x
            strokeY = y
            lastStrokeX = x
            lastStrokeY = y
            showPaintCursor(x, y, hit)
            onPaint(listOf(ray), true)
            return true
        }
        textDrag?.let { text ->
            // on_mouse_for_rotation() before on_mouse_for_translate(): the ring's grabber first.
            pressTextRing(text, x, y, grabberRadius)?.let { started ->
                drag = started
                invalidate()
                return true
            }
            pressText(text, x, y)?.let { start ->
                drag = TextDrag(start, start.world, plateObjects)
                return true
            }
        }
        if (gizmo == PlateGizmo.LAY_ON_FACE && editable) {
            val target = objects.firstOrNull { it.index == selectedIndex }
            val ray = camera.mouseRay(x.toDouble(), y.toDouble())
            val face = if (target != null && ray != null) layOnFace.faceAt(target.world, ray) else null
            if (target != null && face != null) {
                // GLGizmoFlatten::on_mouse(): a press on a face lays the object on it.
                onPlaceObject(target.index, Transform3(target.world.elements().toList()), Manipulation.LayOnFace(face.second))
                return true
            }
        }
        grabberAt(x.toDouble(), y.toDouble(), grabberRadius.toDouble())?.let { (target, axis) ->
            drag = when (gizmo) {
                PlateGizmo.ROTATE -> rotationSphere(target)?.let { (center, radius) -> RotateGrabberDrag(target.index, target.world, axis, center, radius, volumeMode()) }
                PlateGizmo.SCALE -> scaleGizmo(target)?.let {
                    val key = volumeMode()
                    val scaling = if (key != null) volumeScaling(target) else if (groupIndexes() == null) instanceScaling(target) else null
                    ScaleGrabberDrag(target.index, target.world, axis, it.grabberCenter(axis), it.grabberCenter(4), it.center, key, scaling)
                }
                else -> moveGizmo(target).let { MoveGrabberDrag(target.index, target.world, axis, it.grabberCenter(axis), it.center, volumeMode()) }
            }
            drag?.group = groupStarts(target.index)
            invalidate()
            return true
        }
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return false
        // get_raycaster_clipping_plane(): what the section view cuts away is not picked.
        val section = sectionViewPlane()?.takeIf { !toolOwnsClipper() }
        val (volume, hit) = objects
            .mapNotNull { sceneObject ->
                val point = if (section == null) sceneObject.raycast(ray) else sceneObject.unproject(ray, false) { section.first.dot(it) > section.second }
                point?.let { sceneObject to it }
            }
            .minByOrNull { (_, hit) -> (hit - ray.a).norm() }
            ?: return false
        if (assembly?.partSelection == true && volume.index != WIPE_TOWER_INDEX) {
            // Selection::Volume, locked: the volume itself is picked, and the
            // assembly view moves nothing a finger drags.
            onSelectVolume(volume.index, volume.paintedOn ?: volume.key)
            drag = null
            return true
        }
        if ((selectionMode || keyAdditive) && assembly == null && volume.index != WIPE_TOWER_INDEX) {
            // GLCanvas3D::on_mouse() for a Ctrl click: another copy joins the
            // selection, and the finger moves the whole selection. A selected
            // copy leaves it once the finger lets go where it pressed, so a long
            // press still opens the selection's menu and a drag moves it.
            val target = objects.firstOrNull { it.index == volume.index } ?: volume
            val selected = target.index in selectedIndexes
            val others = selectedIndexes.filter { it != target.index }.mapNotNull { index -> objects.firstOrNull { it.index == index }?.let { index to it.world } }
            // A plate that takes no change moves nothing: the copy leaves at once.
            if (!selected || !editable) onToggleObject(target.index)
            drag = if (editable) ObjectDrag(target.index, target.world, hit, others = others, leaves = selected) else null
            return true
        }
        if (volume.modifier && assembly == null && volume.index != WIPE_TOWER_INDEX && selectedIndexes.size <= 1) {
            // Selection::add() of a modifier as the only selection: the modifier alone (Selection::Volume).
            onSelectVolume(volume.index, volume.key)
            drag = if (editable) ObjectDrag(volume.index, volume.world, hit, volume.key) else null
            return true
        }
        val volumeKey = volumeMode()
        if (volumeKey != null && volume.index == selectedIndex && volume.key == volumeKey) {
            // Selection::add() of the selected volume keeps the selection, and the
            // finger drags the volume alone.
            drag = if (editable) ObjectDrag(volume.index, volume.world, hit, volume.key) else null
            return true
        }
        // A part of an object is picked with the object it belongs to, as the
        // desktop canvas moves the instance, not the volume (Selection::add()
        // of a model part takes the instance mode, even of the copy whose
        // volume was selected).
        val target = objects.firstOrNull { it.index == volume.index } ?: volume
        if (volumeKey == null && selectedIndexes.size > 1 && target.index in selectedIndexes) {
            val others = selectedIndexes.filter { it != target.index }.mapNotNull { index -> objects.firstOrNull { it.index == index }?.let { index to it.world } }
            drag = if (editable) ObjectDrag(target.index, target.world, hit, held = true, others = others) else null
            return true
        }
        if (volumeKey != null && target.index == selectedIndex) onSelectObject(target.index) else select(target.index)
        drag = if (editable) ObjectDrag(target.index, target.world, hit) else null
        return true
    }

    /**
     * GLCanvas3D::on_mouse() while dragging a selected object: the object
     * follows the finger in the horizontal plane through the touched point, or
     * in the plane of the screen when the camera looks along the plate.
     */
    fun moveTo(x: Float, y: Float) {
        textureAdjustDrag?.let { held ->
            // on_mouse_adjust_texture()'s Dragging: the offset from the planar delta since the press.
            val view = textureAdjust ?: return
            if (held.pinched) return
            val planar = camera.mouseRay(x.toDouble(), y.toDouble())?.let { TextureAdjustGizmo.planarAt(view, it) } ?: return
            val (offsetU, offsetV) = TextureAdjustGizmo.offsetFor(view, held, planar)
            held.moved = true
            held.touch = held.touch.copy(offsetU = offsetU, offsetV = offsetV)
            onTextureAdjust(held.touch)
            return
        }
        if (brimRay != null) {
            camera.mouseRay(x.toDouble(), y.toDouble())?.let { ray ->
                brimRay = ray
                onBrimEars(BrimEarsTouch.Explore(ray.a.toVector(), (ray.b - ray.a).toVector()))
            }
            return
        }
        (drag as? BrimEarDrag)?.let { held ->
            // on_dragging(): the ear follows the point of the copy under the finger.
            camera.mouseRay(x.toDouble(), y.toDouble())?.let { ray ->
                held.moved = true
                onBrimEars(BrimEarsTouch.Drag(held.ear, ray.a.toVector(), (ray.b - ray.a).toVector()))
            }
            return
        }
        if (measureRay != null) {
            camera.mouseRay(x.toDouble(), y.toDouble())?.let { ray ->
                measureRay = ray
                onMeasure(measureTouch(ray, select = false))
            }
            return
        }
        if (paintingStroke) {
            // The brush follows the finger, as the desktop gizmo paints while
            // the left button is held; "Vertical" keeps the finger's x where
            // the stroke started (_mouse_position.x() = m_last_mouse_click.x()),
            // "Horizontal" its y. The cursor stays at the finger.
            val column = if (verticalOnly) strokeX else x
            val row = if (horizontalOnly) strokeY else y
            if (paintCursor != null) showPaintCursor(x, y, camera.mouseRay(x.toDouble(), y.toDouble())?.let(::paintedHit))
            val rays = strokeRays(column, row) ?: return
            lastStrokeX = column
            lastStrokeY = row
            onPaint(rays, false)
            return
        }
        val drag = drag ?: return
        if (drag is TextDrag) {
            dragText(drag, x, y)
            return
        }
        if (drag is TextRotateDrag) {
            turnText(drag, x, y)
            return
        }
        if (drag is CutDrag) {
            camera.mouseRay(x.toDouble(), y.toDouble())?.let { dragCut(drag, it) }
            return
        }
        if (drag is CutLineDrag) {
            // process_cut_line() while the finger moves: the line follows it.
            val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return
            drag.direction = ray.unitVector()
            drag.end = ray.a + drag.direction
            drag.moved = true
            invalidate()
            return
        }
        if (drag is CutConnectorDrag) {
            // dragging_connector(): the connector follows the finger over the section.
            val point = camera.mouseRay(x.toDouble(), y.toDouble())?.let(::cutPlaneHit) ?: return
            if (!insideSection(point)) return
            drag.moved = true
            drag.position = point
            onCutConnector(CutConnectorEvent.Move(drag.connector, Vector3(point.x, point.y, point.z), finished = false))
            return
        }
        val target = targetOf(drag) ?: return
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return
        if (drag is RotateGrabberDrag) {
            // GLGizmoRotate3D::on_mouse(): the object turns about the sphere's centre by the ring's angle.
            drag.angle = RotateGizmo(drag.center, drag.sphereRadius, pixel()).dragAngle(drag.axis, ray)
            drag.moved = true
            // GLGizmoRotate::get_tooltip(): the ring's angle in degrees.
            showGizmoHint(x, y, "${AXIS_NAMES[drag.axis]}: ${hintNumber(Math.toDegrees(drag.angle), 2)}")
            replaceObject(target.withWorld(RotateGizmo.rotated(drag.startWorld, drag.axis, drag.angle, drag.center)), alone = drag.key != null)
            // Selection::rotate() in world coordinates: the group turns about its sphere's centre.
            drag.group.forEach { (index, start) ->
                objects.firstOrNull { it.index == index }?.let { replaceObject(it.withWorld(RotateGizmo.rotated(start, drag.axis, drag.angle, drag.center))) }
            }
            return
        }
        if (drag is ScaleGrabberDrag) {
            // GLGizmoScale3D::do_scale_along_axis() and do_scale_uniform().
            val up = drag.volume?.frame?.transformVector(Vec3.UNIT_Z) ?: Vec3.UNIT_Z
            val ratio = ScaleGizmo.ratio(drag.id, drag.start, drag.bottomCenter, ray, up)
            if (ratio <= 0.0 || !ratio.isFinite()) return
            val scale = when (drag.id) {
                0, 1 -> Vec3(ratio, 1.0, 1.0)
                2, 3 -> Vec3(1.0, ratio, 1.0)
                4, 5 -> Vec3(1.0, 1.0, ratio)
                else -> Vec3(ratio, ratio, ratio)
            }
            drag.moved = true
            drag.scale = scale
            val world = drag.volume?.let { volume ->
                Affine3().translated(volume.origin) * volume.linear * Affine3.assemble(Vec3.ZERO, Vec3.ZERO, scale) * volume.linear.inverse() *
                    Affine3().translated(-volume.origin) * drag.startWorld
            } ?: ScaleGizmo.scaled(drag.startWorld, scale, drag.center)
            replaceObject(target.withWorld(world), alone = drag.key != null)
            // Selection::scale_and_translate() of a group: every copy about the box's centre.
            drag.group.forEach { (index, start) ->
                objects.firstOrNull { it.index == index }?.let { replaceObject(it.withWorld(ScaleGizmo.scaled(start, scale, drag.center))) }
            }
            showGizmoHint(x, y, scaleHint(drag, world))
            return
        }
        val offset = when (drag) {
            is RotateGrabberDrag, is ScaleGrabberDrag, is BrimEarDrag -> return
            // GLCanvas3D::on_mouse(): the assembly view moves nothing a finger drags.
            is ObjectDrag -> if (assembly != null) return else objectOffset(drag, ray) ?: return
            is MoveGrabberDrag -> {
                // GLGizmoMove3D::on_dragging(): the displacement along the grabber's
                // axis, the world's or the copy's (Selection::translate() in instance coordinates).
                val displacement = MoveGizmo.projection(drag.startGrabber, drag.startCenter, ray)
                if (!displacement.isFinite()) return
                (drag.startGrabber - drag.startCenter).normalized() * displacement
            }
        }
        drag.moved = true
        replaceObject(target.withWorld(drag.startWorld.withTranslation(drag.startWorld.translation() + offset)), alone = drag.key != null)
        // Selection::translate(): the other copies of the selection go the same way.
        drag.together().forEach { (index, start) ->
            objects.firstOrNull { it.index == index }?.let { replaceObject(it.withWorld(start.withTranslation(start.translation() + offset))) }
        }
        // GLCanvas3D::on_mouse(): a finger dragging the selection over a plate printed by object
        // shows where the clearances go; a grabber's drag does not (m_gizmos.is_dragging()).
        if (drag is ObjectDrag && sequentialPrint != null) {
            updateSequentialClearance()
            invalidate()
        }
        if (drag is MoveGrabberDrag) {
            // GLGizmoMove3D::get_tooltip(): the centre of the box of a single full instance, else the displacement.
            val value = if (drag.key == null && drag.group.isEmpty() && drag.index != WIPE_TOWER_INDEX) {
                objects.filter { it.index == drag.index && !it.overlay }.map(SceneObject::bounds).reduceOrNull(Box3::merge)?.center()?.component(drag.axis) ?: 0.0
            } else {
                offset.dot((drag.startGrabber - drag.startCenter).normalized())
            }
            showGizmoHint(x, y, "${AXIS_NAMES[drag.axis]}: ${hintNumber(value, 2)}")
        }
    }

    /** The gizmo's value while its grabber is dragged, over the finger at ([x], [y]). */
    private fun showGizmoHint(x: Float, y: Float, text: String) {
        gizmoHintState.value = GizmoHint(text, Offset(x, y))
    }

    /**
     * GLGizmoScale3D::get_tooltip(): the scaling factor of a single full
     * instance, or of a single volume, in percent (100 for anything else),
     * along the dragged grabber's axis, or along all three for a corner; the
     * object stands at [world].
     */
    private fun scaleHint(drag: ScaleGrabberDrag, world: Affine3): String {
        val factor = when {
            drag.group.isNotEmpty() -> Vector3(1.0, 1.0, 1.0)
            drag.key == null -> Transform3(world.elements().toList()).scalingFactor()
            else -> volumeScale?.let { frame ->
                // ModelVolume's own transformation: the change in the world, brought into the copy.
                val instance = Affine3(frame.instance.columns.toDoubleArray())
                val volume = Affine3(frame.volume.columns.toDoubleArray())
                Transform3((instance.inverse() * world * drag.startWorld.inverse() * instance * volume).elements().toList()).scalingFactor()
            } ?: Vector3(1.0, 1.0, 1.0)
        }
        val percent = Vec3(factor.x * 100.0, factor.y * 100.0, factor.z * 100.0)
        return when (drag.id) {
            0, 1, 2, 3, 4, 5 -> "${AXIS_NAMES[drag.id / 2]}: ${hintNumber(percent.component(drag.id / 2), 4)}%"
            else -> (0 until 3).joinToString("\n") { axis -> "${AXIS_NAMES[axis]}: ${hintNumber(percent.component(axis), 2)}%" }
        }
    }

    private fun Vec3.component(axis: Int) = when (axis) {
        0 -> x
        1 -> y
        else -> z
    }

    /** GLGizmoBase::format(): "%.*f". */
    private fun hintNumber(value: Double, decimals: Int) = String.format(Locale.ROOT, "%.${decimals}f", value)

    private fun objectOffset(drag: ObjectDrag, ray: Line3): Vec3? {
        val start = drag.startPosition
        val direction = ray.b - ray.a
        val position = if (abs(camera.dirForward().z) < EPSILON) {
            // Side view: the point of the ray closest to the start, projected on the camera's axes.
            val intersection = ray.a + direction * ((start - ray.a).dot(direction) / direction.dot(direction))
            val offset = intersection - start
            val right = camera.dirRight()
            val up = camera.dirUp()
            start + right * offset.dot(right) + up * offset.dot(up)
        } else {
            ray.intersectPlane(start.z)
        }
        // Above the horizon the ray meets the plane behind the eye; the object stays where it was.
        if (!position.isFinite() || (position - ray.a).dot(direction) < 0.0) return null
        return position - start
    }

    /**
     * GLCanvas3D::do_move() when the finger lifts: an object above the plate
     * drops onto it unless its auto drop is off, one sunk into the plate stays,
     * and the placement goes to the app. A press that never moved changes nothing.
     */
    /** The finger let go, or [cancelled] as another finger came. */
    fun endMove(cancelled: Boolean = false) {
        gizmoHintState.value = null
        // do_move(): reset_sequential_print_clearance(); the plate's validation shows it again.
        liveClearance = null
        brimRay?.let { ray ->
            brimRay = null
            onBrimEars(if (cancelled) BrimEarsTouch.Leave else BrimEarsTouch.Place(ray.a.toVector(), (ray.b - ray.a).toVector()))
            return
        }
        (drag as? BrimEarDrag)?.let { held ->
            // on_stop_dragging(), or a tap on the ear, which selects it alone (on_start_dragging()).
            drag = null
            when {
                held.moved -> onBrimEars(BrimEarsTouch.Dropped(held.ear))
                !cancelled -> onBrimEars(BrimEarsTouch.Select(held.ear))
            }
            invalidate()
            return
        }
        measureRay?.let { ray ->
            measureRay = null
            onMeasure(if (cancelled) MeasureTouch.Leave else measureTouch(ray, select = true))
            return
        }
        textureAdjustDrag?.let { held ->
            // LeftUp: the placement is kept, and the view rebuilt from it.
            textureAdjustDrag = null
            if (held.moved) onTextureAdjust(held.touch.copy(finished = true))
            invalidate()
            return
        }
        if (paintingStroke) {
            paintingStroke = false
            clearPaintCursor()
            invalidate()
            onPaintEnd()
            return
        }
        val drag = drag ?: return
        this.drag = null
        if (drag is ObjectDrag && drag.leaves && !drag.moved) {
            onToggleObject(drag.index)
            return
        }
        if (drag is ObjectDrag && drag.held && !drag.moved) {
            // Let go without the menu, the copy is a click on it: it is selected alone (Selection::add()).
            selectedIndex = drag.index
            invalidate()
            onSelectObject(drag.index)
            return
        }
        if (drag is TextDrag) {
            // write transformation from UI into model
            drag.volume?.let(onTextDragged)
            return
        }
        if (drag is TextRotateDrag) {
            // on_stop_dragging(): the rotation is applied, and the grabber stands up again.
            if (drag.moved) onTextTurned(drag.angle - 0.5 * PI)
            invalidate()
            return
        }
        if (drag is CutConnectorDrag) {
            val position = drag.position
            if (drag.moved && position != null) {
                onCutConnector(CutConnectorEvent.Move(drag.connector, Vector3(position.x, position.y, position.z), finished = true))
            } else {
                onCutConnector(CutConnectorEvent.Select(drag.connector, toggle = false))
            }
            invalidate()
            return
        }
        if (drag is CutLineDrag) {
            // process_cut_line() for the left button let go: the plane is laid across the line.
            onCutLine(
                CutLineEvent.Drawn(
                    Vector3(drag.begin.x, drag.begin.y, drag.begin.z),
                    Vector3(drag.end.x, drag.end.y, drag.end.z),
                    Vector3(drag.direction.x, drag.direction.y, drag.direction.z),
                ),
            )
            invalidate()
            return
        }
        if (drag is CutDrag) {
            // on_stop_dragging(): the plane is where the drag left it; a click on
            // the plane outside the section turns it over (on_mouse()).
            when {
                drag.moved -> onCutPlane(drag.plane, true)
                drag.grabber == CutGrabber.PLANE && !insideSection(drag.startPoint) -> onFlipCutPlane()
            }
            invalidate()
            return
        }
        if (!drag.moved) {
            if (drag !is ObjectDrag) invalidate()
            return
        }
        val target = targetOf(drag) ?: return
        if (target.index == WIPE_TOWER_INDEX) {
            // apply_wipe_tower(): the tower keeps to the plate, so only its
            // corner on the current plate is written back.
            val corner = target.world.translation() - plates.currentOrigin
            onMoveWipeTower(corner.x, corner.y)
            return
        }
        if (drag.key != null) {
            // GLCanvas3D::do_move() of a volume: the app places it and drops the
            // copies; the volume stands where it was left until then.
            volumeLeft = true
            val manipulation = when (drag) {
                is RotateGrabberDrag -> VolumeManipulation.ROTATE
                is ScaleGrabberDrag -> VolumeManipulation.SCALE
                else -> VolumeManipulation.MOVE
            }
            onPlaceVolume(target.index, Transform3((target.world * drag.startWorld.inverse()).elements().toList()), manipulation)
            return
        }
        val manipulation = when (drag) {
            is RotateGrabberDrag -> Manipulation.Rotate
            is ScaleGrabberDrag -> Manipulation.Scale
            else -> Manipulation.Move
        }
        assembly?.let { view ->
            // do_move() and do_rotate() of the assembly view: the copy's assemble
            // transformation, the explosion's offsets turned with it and taken off,
            // with nothing dropped on the plate.
            val spread = (target.world * drag.startWorld.inverse()).transformVector(target.explosion) * (view.explosionRatio - 1.0)
            val assemble = target.world.withTranslation(target.world.translation() - spread)
            onPlaceInAssembly(target.index, Transform3(assemble.elements().toList()), manipulation)
            return
        }
        val together = drag.together()
        if (together.isNotEmpty()) {
            // do_move(), do_rotate() and do_scale() of the selection: each copy rests on
            // the plate as its manipulation lets it, and the app places them all as one step.
            val starts = together.toMap() + (target.index to drag.startWorld)
            val placed = (listOf(target) + together.mapNotNull { (index, _) -> objects.firstOrNull { it.index == index } }).map { copy ->
                dropped(copy, starts[copy.index] ?: copy.world, manipulation)
            }
            placed.forEach(::replaceObject)
            onPlaceObjects(placed.map { it.index to Transform3(it.world.elements().toList()) }, manipulation)
            return
        }
        val placed = dropped(target, drag.startWorld, manipulation)
        replaceObject(placed)
        onPlaceObject(placed.index, Transform3(placed.world.elements().toList()), manipulation)
    }

    /**
     * do_move(), do_rotate() and do_scale(): the copy [copy], which stood at
     * [start], rests on the plate unless its auto drop is off — moved, when it
     * floats; turned or scaled, unless it was sunk before.
     */
    private fun dropped(copy: SceneObject, start: Affine3, manipulation: Manipulation): SceneObject {
        val shiftZ = copy.minZ()
        val drops = copy.autoDrop && when (manipulation) {
            Manipulation.Move -> shiftZ > SINKING_Z_THRESHOLD
            // do_rotate(): an object that was not sunk before rests on the plate.
            else -> (copy.withWorld(start).minZ() >= SINKING_Z_THRESHOLD || shiftZ > SINKING_Z_THRESHOLD) && shiftZ != 0.0
        }
        return if (drops) copy.withWorld(copy.world.withTranslation(copy.world.translation() - Vec3(0.0, 0.0, shiftZ))) else copy
    }

    /**
     * Selection::is_multiple_full_instance() or is_multiple_full_object() in the
     * 3D view ("Group Operations"): the copies the gizmos work on together;
     * null for one copy, a volume or the assembly view.
     */
    private fun groupIndexes(): List<Int>? =
        selectedIndexes.filter { it != WIPE_TOWER_INDEX }.sorted().takeIf { it.size > 1 && volumeMode() == null && assembly == null }

    /** The other copies of the group but the copy [index], where they stand now. */
    private fun groupStarts(index: Int): List<Pair<Int, Affine3>> =
        groupIndexes().orEmpty().filter { it != index }.mapNotNull { other -> objects.firstOrNull { it.index == other }?.let { other to it.world } }

    /** Selection::get_bounding_box() of the group: every volume of its copies. */
    private fun groupBox(indexes: List<Int>): Box3? =
        objects.filter { it.index in indexes && !it.overlay }.map(SceneObject::bounds).reduceOrNull(Box3::merge)

    /** The group's sphere as the volumes stood when it was found: their keys and places. */
    private var groupSphereCache: Pair<List<Pair<String, List<Double>>>, Pair<Vec3, Double>?>? = null

    /**
     * Selection::get_bounding_sphere() of the group: the smallest sphere around
     * the points of its volumes in the world (Min_sphere_of_spheres_d).
     */
    private fun groupSphere(indexes: List<Int>): Pair<Vec3, Double>? {
        val volumes = objects.filter { it.index in indexes && !it.overlay }
        val key = volumes.map { it.key to it.world.elements().toList() }
        groupSphereCache?.takeIf { it.first == key }?.let { return it.second }
        val points = ArrayList<Vec3>()
        for (volume in volumes) {
            volume.mesh.forEachOuterPoint { x, y, z -> points += volume.world.transformPoint(Vec3(x.toDouble(), y.toDouble(), z.toDouble())) }
        }
        val sphere = MinimalSphere.of(points)
        groupSphereCache = key to sphere
        return sphere
    }

    /**
     * start_dragging() of SurfaceDrag.cpp: a press on the text of the
     * selected copy, the nearest of what the finger's ray meets, holds it;
     * a text that is its object's only part moves with the object.
     */
    private fun pressText(text: TextDragView, x: Float, y: Float): TextDragStart? {
        if (text.onlyPart || !editable) return null
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return null
        val hovered = objects
            .mapNotNull { sceneObject -> sceneObject.raycast(ray)?.let { sceneObject to it } }
            .minByOrNull { (_, hit) -> (hit - ray.a).norm() }
            ?.first ?: return null
        if (hovered.key !in text.keys || hovered.index != selectedIndex) return null
        val placement = Affine3(text.placement.columns.toDoubleArray())
        val fix = text.fix?.let { Affine3(it.columns.toDoubleArray()) }
        // The copy, from the scene's transformation of the text's mesh.
        val instance = hovered.world * Affine3(text.sceneFrame.columns.toDoubleArray()).inverse()
        // world_matrix_fixed() without sla shift
        val world = instance * (fix?.let { placement * it.inverse() } ?: placement)
        // screen coordinate of volume center
        val (screenX, screenY) = camera.project(world.translation()) ?: return null
        val upLimit = UP_LIMIT.takeIf { text.keepUp }
        val startAngle = upLimit?.let { calcUp(world, it) }?.let { if (world.isLeftHanded) -it else it }
        return TextDragStart(hovered.index, screenX - x, screenY - y, world, instance.inverse(), startAngle, fix, upLimit)
    }

    /**
     * The rotation ring of the text or SVG tool (m_rotate_gizmo, the Z ring
     * in the volume's own axes, set_force_local_coordinate()): about the
     * selection's bounding sphere, in the axes of the text's transformation
     * to the world (get_bounding_box_in_reference_system(Local)).
     */
    private fun textRing(text: TextDragView): RotateGizmo? {
        val target = selectedTarget() ?: return null
        val (center, radius) = rotationSphere(target) ?: return null
        val volume = objects.firstOrNull { it.index == selectedIndex && it.key in text.keys } ?: return null
        val placement = Affine3(text.placement.columns.toDoubleArray())
        val sceneFrame = Affine3(text.sceneFrame.columns.toDoubleArray())
        val world = volume.world * sceneFrame.inverse() * placement
        val orientation = Affine3(Transform3(world.elements().toList()).rotationPart().columns.toDoubleArray())
        return RotateGizmo(center, radius, pixel(), orientation)
    }

    /** use_grabbers() of the ring: a press on its grabber, which stands up (set_angle(PI / 2)). */
    private fun pressTextRing(text: TextDragView, x: Float, y: Float, grabberRadius: Float): TextRotateDrag? {
        if (!editable) return null
        val ring = textRing(text) ?: return null
        val index = selectedIndex ?: return null
        val (from, to) = ring.grabberEnds(RotateGizmo.Z, 0.5 * PI)
        val base = camera.project(from) ?: return null
        val tip = camera.project(to) ?: return null
        if (distanceToSegment(x.toDouble(), y.toDouble(), base, tip) > grabberRadius) return null
        val start = objects.firstOrNull { it.index == index } ?: return null
        return TextRotateDrag(index, start.world, ring, plateObjects)
    }

    /**
     * dragging_rotate_gizmo(): the ring's angle less the grabber's up turns
     * the text about its own Z axis (Selection::rotate() in local
     * coordinates), on every copy of the object.
     */
    private fun turnText(drag: TextRotateDrag, x: Float, y: Float) {
        val text = textDrag ?: return
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return
        drag.angle = drag.ring.dragAngle(RotateGizmo.Z, ray)
        drag.moved = true
        val placement = Affine3(text.placement.columns.toDoubleArray())
        val sceneFrame = Affine3(text.sceneFrame.columns.toDoubleArray())
        val volume = placement * Affine3.assemble(Vec3.ZERO, Vec3(0.0, 0.0, drag.angle - 0.5 * PI), Vec3(1.0, 1.0, 1.0))
        val toScene = volume * placement.inverse() * sceneFrame
        plateObjects = drag.startScene.map { sceneObject ->
            if (sceneObject.key in text.keys) sceneObject.withWorld(sceneObject.world * sceneFrame.inverse() * toScene) else sceneObject
        }
        showObjects(plateObjects + wipeTower)
    }

    /**
     * dragging() of SurfaceDrag.cpp: the text stands where the finger's ray,
     * moved by the offset it was held at, meets the copy's other model parts,
     * facing out of them with its up kept, on every copy of the object.
     */
    private fun dragText(drag: TextDrag, x: Float, y: Float) {
        val text = textDrag ?: return
        val start = drag.start
        val ray = camera.mouseRay(x + start.offsetX, y + start.offsetY) ?: return
        val (position, normal) = objects
            .filter { it.index == start.index && !it.overlay && !it.modifier && it.key !in text.keys }
            .mapNotNull { it.raycastHit(ray) }
            .minByOrNull { (point, _) -> (point - ray.a).norm() }
            ?: return
        val volume = volumeTransformation(start.world, normal, position, start.fix, start.instanceInv, start.startAngle, start.upLimit)
        drag.volume = volume
        drag.moved = true
        // Update transformation for all instances: the scene's mesh of the text after the copy's.
        val placement = Affine3(text.placement.columns.toDoubleArray())
        val sceneFrame = Affine3(text.sceneFrame.columns.toDoubleArray())
        val toScene = volume * placement.inverse() * sceneFrame
        plateObjects = drag.startScene.map { sceneObject ->
            if (sceneObject.key in text.keys) sceneObject.withWorld(sceneObject.world * sceneFrame.inverse() * toScene) else sceneObject
        }
        showObjects(plateObjects + wipeTower)
    }

    /** GLCanvas3D::deselect_all() after a click on empty space. */
    fun clearSelection() = select(null)

    /** camera_orbit_mult of the Preferences. */
    var orbitSpeed = 1.0

    /** GLCanvas3D::m_render_stats: the frames per second, -1 before the first measure. */
    private val fpsState = MutableStateFlow(-1)
    val fps: StateFlow<Int> = fpsState.asStateFlow()

    init {
        renderer.onFps = { value -> fpsState.value = value }
    }

    /** opengl_fxaa_enabled, which takes effect at once. */
    fun setFxaa(enabled: Boolean) {
        if (renderer.fxaa == enabled) return
        renderer.fxaa = enabled
        invalidate()
    }

    /** use_free_camera and zoom_to_mouse of the Preferences. */
    var freeCamera = false
    var zoomToFingers = false

    /**
     * GLCanvas3D::on_mouse() rotation: desktop pixels map to device-independent
     * pixels. Every turn ends with Camera::auto_type(Perspective).
     */
    fun rotate(dx: Float, dy: Float) {
        val factor = Math.PI * TRACKBALL_SIZE / 180.0 / density * orbitSpeed
        val rotX = dx * factor
        val rotY = dy * factor
        when {
            // The assembly view and the painting gizmos turn about the selection, or every volume, past the limits, whatever the camera.
            assembly != null || painting -> camera.rotateOnSphereWithTarget(rotX, rotY, false, (selectedVolumesBox() ?: objectsBox())?.center() ?: Vec3.ZERO)
            // Virtual track ball (similar to the 3DConnexion mouse).
            freeCamera -> camera.rotateLocalAroundTarget(Vec3(rotY, rotX, 0.0))
            else -> {
                // The constrained camera keeps its right vector parallel to the plate.
                camera.recoverFromFreeCamera()
                // The preview, which shows no objects, turns about the current plate; the 3D view about the selection,
                // else the volumes over the current plate, else that plate when it is empty.
                val rotationTarget = (selectedVolumesBox() ?: currentPlateVolumesBox() ?: currentPlateBox())?.center() ?: Vec3.ZERO
                if (!rotationTarget.isZero()) camera.rotateOnSphereWithTarget(rotX, rotY, true, rotationTarget) else camera.rotateOnSphere(rotX, rotY, true)
            }
        }
        autoType(true)
        invalidate()
    }

    /**
     * GLCanvas3D::on_gesture() for wxEVT_GESTURE_ROTATE: two fingers twisting by
     * [radians], clockwise on the screen, turn the view as far about the
     * vertical through the current plate's centre, and Auto Perspective turns
     * it back to perspective.
     */
    fun twist(radians: Double) {
        val plate = currentPlateBox()
        if (plate != null) camera.rotateOnSphereWithTarget(-radians, 0.0, true, plate.center()) else camera.rotateOnSphere(-radians, 0.0, true)
        autoType(true)
        invalidate()
    }

    /**
     * Moves the scene with the fingers. OrcaSlicer pans by the pointer's motion
     * on the near plane; on a touch screen the plate should stay under the
     * fingers, so the motion is taken on the plane through the target, where
     * one pixel spans 1 / zoom millimetres.
     */
    fun pan(dx: Float, dy: Float) {
        // A constrained camera is levelled before it pans; the assembly view's is not.
        if (!freeCamera && assembly == null) camera.recoverFromFreeCamera()
        val scale = 1.0 / camera.zoom
        camera.setTarget(camera.target - camera.dirRight() * (dx * scale) + camera.dirUp() * (dy * scale))
        invalidate()
    }

    /** Over the measured volumes, or within [radius] millimetres of a selection's sphere. */
    private fun onMeasured(open: MeasureView, ray: Line3, radius: Double): Boolean {
        val direction = ray.unitVector()
        val onSphere = measureSpheres(open.measurement).any { center ->
            val along = (center - ray.a).dot(direction)
            along >= 0.0 && (center - ray.a - direction * along).norm() <= radius
        }
        return onSphere || objects.any { it.index != WIPE_TOWER_INDEX && it.raycast(ray) != null }
    }

    /**
     * GLCanvas3D::on_mouse_wheel(): the wheel's [rotation] in notches,
     * Camera::update_zoom() of it, about the view's centre or, with "Zoom to
     * mouse position", about the pointer at ([x], [y]).
     */
    fun wheelZoom(rotation: Float, x: Float, y: Float) = zoom(updatedZoom(rotation.toDouble()).toFloat(), x, y)

    /** GLCanvas3D::_update_camera_zoom() of 'I' (1) and 'O' (-1), about the view's centre. */
    fun zoomStep(delta: Double) {
        camera.setZoom(camera.zoom * updatedZoom(delta))
        invalidate()
    }

    /** Camera::update_zoom(): how much [delta] notches multiply the zoom, four at most (ZoomUnit). */
    private fun updatedZoom(delta: Double): Double = 1.0 / (1.0 - delta.coerceIn(-MAX_ZOOM_NOTCHES, MAX_ZOOM_NOTCHES) * ZOOM_UNIT)

    /** Where the mouse rests over the view with no button down; null off it. */
    private var hoverPosition: Offset? = null

    /** GLGizmoBase::m_hover_id of the move, rotate or scale gizmo's grabber, and of the flatten gizmo's plane. */
    private var hoveredGrabber: Int? = null
    private var hoveredFace: Int? = null

    /** The measuring and brim ears tools show what the mouse is over. */
    private var hoveringTool = false

    /**
     * GLCanvas3D::_picking_pass() and the gizmos' Moving events as the mouse
     * moves at [at] with no button down, [radius] pixels about it picking a
     * grabber: the grabber or the plane under it in its hover colour, the
     * brush of a painting tool where it would paint, and the feature or the ear
     * the measuring and brim ears tools would take; null as it leaves the view.
     */
    fun hover(at: Offset?, radius: Float) {
        hoverPosition = at
        if (drag != null || paintingStroke || measureRay != null || brimRay != null) return
        val ray = at?.let { camera.mouseRay(it.x.toDouble(), it.y.toDouble()) }
        val open = measure
        val ears = brimEars
        when {
            open != null -> {
                measureRadius = maxOf(MEASURE_SPHERE_RADIUS * pixel(), radius / camera.zoom)
                if (ray != null && onMeasured(open, ray, measureRadius)) {
                    hoveringTool = true
                    onMeasure(measureTouch(ray, select = false))
                } else if (hoveringTool) {
                    hoveringTool = false
                    onMeasure(MeasureTouch.Leave)
                }
            }
            ears != null -> {
                // gizmo_event(Moving): the ear where the mouse is over the copy's model parts.
                val plane = paintSectionPlane?.takeIf { (paintSection?.position ?: 0.0) > 0.0 }
                val clipped = { point: Vec3 -> plane != null && plane.first.dot(point) > plane.second }
                if (ray != null && objects.any { it.index == brimEarsIndex && !it.modifier && it.unproject(ray, true, clipped) != null }) {
                    hoveringTool = true
                    onBrimEars(BrimEarsTouch.Explore(ray.a.toVector(), (ray.b - ray.a).toVector()))
                } else if (hoveringTool) {
                    hoveringTool = false
                    onBrimEars(BrimEarsTouch.Leave)
                }
            }
            painting -> {
                if (at == null) clearPaintCursor() else showPaintCursor(at.x, at.y, ray?.let(::paintedHit))
                invalidate()
            }
            else -> {
                val grabber = if (at != null && (gizmo == PlateGizmo.MOVE || gizmo == PlateGizmo.ROTATE || gizmo == PlateGizmo.SCALE)) {
                    grabberAt(at.x.toDouble(), at.y.toDouble(), radius.toDouble())?.second
                } else {
                    null
                }
                val face = if (ray != null && gizmo == PlateGizmo.LAY_ON_FACE) selectedTarget()?.let { layOnFace.faceAt(it.world, ray)?.first } else null
                if (grabber != hoveredGrabber || face != hoveredFace) {
                    hoveredGrabber = grabber
                    hoveredFace = face
                    invalidate()
                }
            }
        }
    }

    /**
     * GLCanvas3D::on_mouse() for a right click that panned nothing: the menu
     * a finger held at ([x], [y]) asks for, or what the open tool does with a
     * right click there (an ear goes, a piece of the cut turns over). The
     * painting, measuring and mesh boolean tools and the variable layer height
     * take no right click here, nor the cut while its line is drawn.
     */
    fun contextClick(x: Float, y: Float, grabberRadius: Float) {
        if (painting || measure != null || meshBoolean != null || isEditingLayers || cut?.drawingLine == true) return
        val pressed = press(x, y, grabberRadius)
        if (pressed) openObjectMenu(x, y) else openPlateMenu(x, y)
        // What the press held is let go, as a finger held still lets it go.
        endMove(cancelled = true)
    }

    /** The arrow or page keys move or turn the selection until they are let go ([endKeyManipulation]). */
    private var keyDrag = false

    /**
     * GLCanvas3D::on_key()'s TranslationProcessor: the selection moves by
     * [x] and [y] steps of 10 mm, 1 mm when [fine], along X and Y or, with
     * [cameraSpace], along the camera's right and up, which lose their height.
     * False when nothing could move.
     */
    fun keyMove(x: Int, y: Int, fine: Boolean, cameraSpace: Boolean): Boolean {
        val step = if (fine) 1.0 else 10.0
        val direction = if (cameraSpace) camera.dirRight() * x.toDouble() + camera.dirUp() * y.toDouble() else Vec3(x.toDouble(), y.toDouble(), 0.0)
        val displacement = Vec3(direction.x, direction.y, 0.0) * step
        val held = (drag as? ObjectDrag)?.takeIf { keyDrag } ?: startKeyDrag { target, key, others ->
            ObjectDrag(target.index, target.world, Vec3.ZERO, key, others = others)
        } ?: return false
        val target = targetOf(held) ?: return false
        held.moved = true
        val offset = target.world.translation() - held.startWorld.translation() + displacement
        replaceObject(target.withWorld(held.startWorld.withTranslation(held.startWorld.translation() + offset)), alone = held.key != null)
        held.together().forEach { (index, start) ->
            objects.firstOrNull { it.index == index }?.let { replaceObject(it.withWorld(start.withTranslation(start.translation() + offset))) }
        }
        if (sequentialPrint != null) {
            updateSequentialClearance()
            invalidate()
        }
        return true
    }

    /** Page Up and Page Down: the selection turns about Z through its box's centre by 45°, counterclockwise for Page Up. */
    fun keyRotate(counterclockwise: Boolean): Boolean {
        val held = (drag as? RotateGrabberDrag)?.takeIf { keyDrag } ?: startKeyDrag { target, key, others ->
            val box = (listOf(target) + others.mapNotNull { (index, _) -> objects.firstOrNull { it.index == index } })
                .map(SceneObject::bounds).reduceOrNull(Box3::merge) ?: return@startKeyDrag null
            RotateGrabberDrag(target.index, target.world, Z_AXIS, box.center(), 0.0, key).also { it.group = others }
        } ?: return false
        val target = targetOf(held) ?: return false
        held.moved = true
        held.angle += if (counterclockwise) KEY_ROTATION else -KEY_ROTATION
        replaceObject(target.withWorld(RotateGizmo.rotated(held.startWorld, held.axis, held.angle, held.center)), alone = held.key != null)
        held.group.forEach { (index, start) ->
            objects.firstOrNull { it.index == index }?.let { replaceObject(it.withWorld(RotateGizmo.rotated(start, held.axis, held.angle, held.center))) }
        }
        return true
    }

    /** The drag the keys hold of the selection, as [make] makes it of the target, its volume key and the other copies. */
    private inline fun <T : Drag> startKeyDrag(make: (SceneObject, String?, List<Pair<Int, Affine3>>) -> T?): T? {
        if (!editable || assembly != null || drag != null) return null
        val target = selectedTarget() ?: return null
        val key = volumeMode()
        val others = if (key != null) {
            emptyList()
        } else {
            selectedIndexes.filter { it != target.index }.mapNotNull { index -> objects.firstOrNull { it.index == index }?.let { index to it.world } }
        }
        val started = make(target, key, others) ?: return null
        drag = started
        keyDrag = true
        return started
    }

    /** The key let go: do_move("Tool Move") or do_rotate("Tool Rotate") of what the keys did. */
    fun endKeyManipulation() {
        if (!keyDrag) return
        keyDrag = false
        endMove()
    }

    /**
     * GLCanvas3D::on_mouse_wheel(): zooms around the view's centre, or with
     * "Zoom to mouse position" around the point between the fingers.
     */
    fun zoom(factor: Float, focusX: Float, focusY: Float) {
        if (!zoomToFingers) {
            camera.setZoom(camera.zoom * factor)
            invalidate()
            return
        }
        val scale = 1.0 / camera.zoom
        val displacement = camera.dirRight() * ((focusX - camera.viewportWidth / 2.0) * scale) -
            camera.dirUp() * ((focusY - camera.viewportHeight / 2.0) * scale)
        camera.translate(displacement)
        val before = camera.zoom
        camera.setZoom(camera.zoom * factor)
        camera.translate(-displacement / (camera.zoom / before))
        invalidate()
    }

    /** The canvas's "Overhangs" (GLCanvas3D::m_slope's global use), slope.normal_z; null while hidden. */
    private var overhangNormalZ: Float? = null

    /** GLCanvas3D::m_sequential_print_clearance, visible while it is set. */
    private var clearance: SceneClearance? = null

    /** print_sequence is ByObject: a gizmo's drag updates the clearance rather than showing the sinking contours. */
    var printsByObject = false

    /** GLCanvas3D::m_sidebar_field of the move, rotate and scale windows; null while no field of theirs is edited. */
    private var sidebarHint: SidebarHint? = null

    fun setSidebarHint(value: SidebarHint?) {
        if (sidebarHint == value) return
        sidebarHint = value
        invalidate()
    }

    /**
     * Selection::render_sidebar_hints(): about the centre of the selection's
     * box, or outside world coordinates of a single copy or volume, turned to
     * the reference system and about the centre of the box along its axes
     * (get_bounding_box_in_current_reference_system()), which a volume's own
     * system leaves at the world box's centre.
     */
    private fun sidebarHintFrame(): List<GizmoMesh> {
        val hint = sidebarHint ?: return emptyList()
        val volumes = selectedVolumes()
        val selected = objects.filter { (it.index in selectedIndexes || it.index == selectedIndex) && !it.overlay && (volumes == null || it.key in volumes) }
        if (selected.isEmpty()) return emptyList()
        var center = selected.map(SceneObject::bounds).reduce(Box3::merge).center()
        var orient = Affine3()
        val reference = hint.reference
        if (reference != null && groupIndexes() == null) {
            orient = Affine3(AssemblyTransforms.rotation(reference).columns.toDoubleArray())
            if (!hint.local) {
                val toReference = orient.inverse()
                center = orient.transformPoint(selected.map { it.mesh.bounds.transformed(toReference * it.world) }.reduce(Box3::merge).center())
            }
        }
        // requires_uniform_scale(): but for a single copy or volume, as the gizmo's own "Uniform scale".
        return sidebarHintMeshes(hint, center, orient, hint.uniformScale || groupIndexes() != null)
    }

    /** GLCanvas3D::m_sidebar_field of a height range. */
    private var layerRangeHint: LayerRangeHint? = null

    /** GLCanvas3D::m_layers_editing while it is on. */
    private var layerEditing: SceneLayerEditing? = null
    val isEditingLayers: Boolean get() = layerEditing != null

    /**
     * The point of the copy [copy] a ray through ([x], [y]) hits first, with
     * the normal there; without a point, find_closest() of EmbossJob.cpp:
     * the copy's model part whose outline on the screen (CameraUtils::create_hull2d())
     * has its centroid nearest the view's centre, hit through that centroid.
     */
    fun surfaceHit(copy: Int, x: Float?, y: Float?): Pair<Vec3, Vec3>? {
        val volumes = objects.filter { it.index == copy && !it.overlay }
        if (x != null && y != null) {
            val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return null
            return volumes.mapNotNull { it.raycastHit(ray) }.minByOrNull { (point, _) -> (point - ray.a).norm() }
        }
        val centerX = camera.viewportWidth / 2.0
        val centerY = camera.viewportHeight / 2.0
        var centerSqDistance = Double.MAX_VALUE
        var closest: Pair<SceneObject, Pair<Double, Double>>? = null
        for (volume in volumes.filterNot(SceneObject::modifier)) {
            val hull = convexHull(volume.worldPoints().mapNotNull(camera::project))
            val center = polygonCentroid(hull) ?: continue
            val dx = center.first - centerX
            val dy = center.second - centerY
            val biggerX = abs(dx) > abs(dy)
            if ((biggerX && dx * dx > centerSqDistance) || (!biggerX && dy * dy > centerSqDistance)) continue
            val distance = dx * dx + dy * dy
            if (centerSqDistance < distance) continue
            centerSqDistance = distance
            closest = volume to center
        }
        val (volume, center) = closest ?: return null
        val ray = camera.mouseRay(center.first, center.second) ?: return null
        return volume.raycastHit(ray)
    }

    /** CameraUtils::get_z0_position() of ([x], [y]), or of the view's centre. */
    fun bedPoint(x: Float?, y: Float?): Point2? {
        val ray = camera.mouseRay(x?.toDouble() ?: (camera.viewportWidth / 2.0), y?.toDouble() ?: (camera.viewportHeight / 2.0)) ?: return null
        val direction = ray.b - ray.a
        if (abs(direction.z) < EPSILON) return null
        val point = ray.intersectPlane(0.0)
        return Point2(point.x, point.y)
    }

    /** The variable layer height of [view] on the copies at [indexes], with its bar at [bar] in the view's pixels. */
    fun setLayerEditing(view: LayerEditingView?, indexes: Set<Int>, bar: Rect?) {
        val editing = view?.let { SceneLayerEditing(it, indexes, bar) }
        if (editing == layerEditing) return
        layerEditing = editing
        invalidate()
    }

    fun setClearance(value: PlateClearance?) {
        clearance = value?.let(::SceneClearance)
        invalidate()
    }

    /** The extruder's clearance heights of a plate printed by object, and the copies' outlines a drag shows. */
    private var sequentialPrint: ExtruderClearance? = null
    private var copyClearances: List<CopyClearance> = emptyList()

    /** GLCanvas3D::update_sequential_clearance()'s clearance while a finger drags copies; null otherwise. */
    private var liveClearance: SceneClearance? = null

    fun setSequentialPrint(clearance: ExtruderClearance?, copies: List<CopyClearance>) {
        if (sequentialPrint == clearance && copyClearances == copies) return
        sequentialPrint = clearance
        copyClearances = copies
        invalidate()
    }

    /**
     * GLCanvas3D::update_sequential_clearance() while a finger drags copies of
     * a plate printed by object: the copies' outlines where they stand now.
     */
    private fun updateSequentialClearance() {
        val heights = sequentialPrint ?: return
        val bed = bed ?: return
        val plate = currentPlateBox() ?: return
        // Outlines of copies the validation has not seen yet would stand on others.
        if (copyClearances.isEmpty() || copyClearances.size != copyOwners.size) return
        liveClearance = SceneClearance(SequentialClearances.of(copyClearances, copyOffsets(), plate, heights, bed.buildVolume.max.z))
    }

    /** Where every copy stands now: where the engine placed it, moved as far as a drag moved its volumes. */
    private fun copyOffsets(): Map<Int, Point2> {
        val offsets = HashMap<Int, Point2>()
        var index = 0
        for (plateObject in source.orEmpty()) {
            for (instance in plateObject.instances) {
                val copy = index++
                val start = loaded.firstOrNull { it.index == copy } ?: continue
                val now = plateObjects.firstOrNull { it.index == copy && it.key == start.key } ?: continue
                val shift = now.world.translation() - start.world.translation()
                val placement = instance.inspection.placement.columns
                offsets[copy] = Point2(placement[12] + shift.x, placement[13] + shift.y)
            }
        }
        return offsets
    }

    /** PartPlate::get_bed_type() of the current plate and _render_platelist()'s render_cali, for a Bambu Lab plate's pictures. */
    private var bedType: String? = null
    private var calibrationLogo = false

    fun setPlateLogo(type: String?, calibration: Boolean) {
        if (bedType == type && calibrationLogo == calibration) return
        bedType = type
        calibrationLogo = calibration
        invalidate()
    }

    /** GizmoObjectManipulation::get_coordinates_type() and GLGizmosManager::is_running(). */
    private var selectionCoordinates = CoordinateSystem.WORLD
    private var gizmoRunning = false
    private val meshExtents = MeshExtents()

    fun setSelectionBox(coordinates: CoordinateSystem, running: Boolean) {
        if (selectionCoordinates == coordinates && gizmoRunning == running) return
        selectionCoordinates = coordinates
        gizmoRunning = running
        invalidate()
    }

    /**
     * Every copy by its index: its object's index on the plate, the key of
     * the object's own mesh, which the scene draws in the object's coordinates,
     * and that mesh's transformation in the object (its first ModelVolume's).
     */
    private class CopyOwner(val objectIndex: Int, val ownKey: String, val ownVolume: Affine3)

    private var copyOwners: List<CopyOwner> = emptyList()

    /** ModelInstance's transformation of the copy at [index]: where its own mesh stands. */
    private fun instanceWorld(index: Int): Affine3? =
        copyOwners.getOrNull(index)?.let { owner -> objects.firstOrNull { it.index == index && it.key == owner.ownKey }?.world }

    /** GLVolume::world_matrix(): the object's own mesh goes by the object's own volume. */
    private fun volumeWorld(volume: SceneObject): Affine3 {
        val owner = copyOwners.getOrNull(volume.index)?.takeIf { it.ownKey == volume.key } ?: return volume.world
        return volume.world * owner.ownVolume
    }

    /**
     * Selection::render(): the box of each selected copy in the current
     * reference system (Selection::get_bounding_box_in_current_reference_system()),
     * which a whole copy takes in world or object coordinates. The desktop app
     * draws one box around the whole selection; a plate of a phone holds few
     * objects, so each selected one gets its brackets, around the copy and the
     * parts that belong to it together, several copies in world coordinates.
     * Then render_synchronized_volumes(): while volumes are selected alone,
     * the same volumes of the object's other copies, in yellow. None while a
     * tool runs (GLCanvas3D::_render_selection()).
     */
    private fun selectionBrackets(): List<SelectionBracket> {
        if (gizmoRunning || measure != null || brimEars != null || cut != null) return emptyList()
        val volumes = selectedVolumes()
        val copies = objects.filter { it.index in selectedIndexes && volumes?.contains(it.key) != false && !it.overlay }.groupBy(SceneObject::index)
        val brackets = ArrayList<SelectionBracket>()
        for ((index, group) in copies) {
            val first = group.first()
            val coordinates = when {
                copies.size > 1 -> CoordinateSystem.WORLD
                volumes == null && selectionCoordinates == CoordinateSystem.LOCAL -> CoordinateSystem.WORLD
                else -> selectionCoordinates
            }
            val reference = when (coordinates) {
                CoordinateSystem.WORLD -> null
                CoordinateSystem.INSTANCE -> instanceWorld(index) ?: first.world
                CoordinateSystem.LOCAL -> volumeWorld(first)
            }
            // Fix for non centered volume: a volume alone in its own coordinates is boxed about its origin.
            val centre = volumeWorld(first).translation().takeIf { coordinates == CoordinateSystem.LOCAL && group.size == 1 }
            val (box, transform) = SelectionBoxes.inReference(group, reference, meshExtents, centre)
            // ColorRGB::YELLOW() in the assembly view, WHITE() in the 3D view.
            brackets += SelectionBracket(box, transform, first.autoDrop, yellow = assembly != null)
            if (volumes == null) continue
            val owner = copyOwners.getOrNull(index) ?: continue
            for (volume in group) {
                // The same ModelVolume: a part by its mesh, the object's own mesh by each copy's.
                val own = volume.key == owner.ownKey
                for (other in objects) {
                    val otherOwner = copyOwners.getOrNull(other.index)
                    if (other.index == index || other.overlay || otherOwner == null || otherOwner.objectIndex != owner.objectIndex) continue
                    if (if (own) other.key != otherOwner.ownKey else other.key != volume.key) continue
                    brackets += when (selectionCoordinates) {
                        CoordinateSystem.WORLD -> SelectionBracket(meshExtents.of(other.mesh, other.world), Affine3(), first.autoDrop, yellow = true)
                        CoordinateSystem.LOCAL -> {
                            val world = volumeWorld(other)
                            SelectionBracket(meshExtents.of(other.mesh, world.inverse() * other.world), world, first.autoDrop, yellow = true)
                        }
                        CoordinateSystem.INSTANCE -> {
                            val instance = instanceWorld(other.index) ?: other.world
                            SelectionBracket(meshExtents.of(other.mesh, instance.inverse() * other.world), instance, first.autoDrop, yellow = true)
                        }
                    }
                }
            }
        }
        return brackets
    }

    fun setLayerRangeHint(value: LayerRangeHint?) {
        if (layerRangeHint == value) return
        layerRangeHint = value
        invalidate()
    }

    fun setOverhangs(normalZ: Float?) {
        if (overhangNormalZ == normalZ) return
        overhangNormalZ = normalZ
        invalidate()
    }

    /** The copies whose labels the view shows (GLCanvas3D::Labels), and where they stand. */
    private var labelled: Set<Int> = emptySet()
    private val labelPlacementsState = MutableStateFlow<List<LabelPlacement>>(emptyList())
    val labelPlacements: StateFlow<List<LabelPlacement>> = labelPlacementsState.asStateFlow()

    fun setLabelled(indexes: Set<Int>) {
        if (labelled == indexes) return
        labelled = indexes
        invalidate()
    }

    /**
     * GLCanvas3D::Labels::render(): every labelled copy's box, merged from its
     * volumes, labelled at its centre where that lies in the view; the
     * selected ones last, the others from the farthest to the nearest. OrcaSlicer
     * divides the perspective projection by 1000, the camera's usual distance,
     * rather than by each point's own depth; the view projects the centre.
     */
    private fun placeLabels() {
        if (labelled.isEmpty()) {
            if (labelPlacementsState.value.isNotEmpty()) labelPlacementsState.value = emptyList()
            return
        }
        val view = camera.viewMatrix
        labelPlacementsState.value = objects.filter { it.index in labelled }
            .groupBy(SceneObject::index)
            .map { (index, volumes) ->
                val center = volumes.map(SceneObject::bounds).reduce(Box3::merge).center()
                Triple(index, center, view.transformPoint(center).z)
            }
            .sortedWith(compareBy({ (index, _, _) -> index in selectedIndexes || index == selectedIndex }, { (_, _, eyeZ) -> eyeZ }))
            .mapNotNull { (index, center, _) ->
                val (x, y) = camera.project(center) ?: return@mapNotNull null
                if (x < 0.0 || camera.viewportWidth < x || y < 0.0 || camera.viewportHeight < y) return@mapNotNull null
                LabelPlacement(index, x.toFloat(), y.toFloat(), selected = index in selectedIndexes || index == selectedIndex)
            }
    }

    /** The View menu's projection, axes and grid, and Camera::m_prevent_auto_type. */
    private var options = PlateViewOptions()
    private var preventAutoType = false
    var onPerspectiveChange: (Boolean) -> Unit = {}

    fun setOptions(value: PlateViewOptions) {
        options = value
        // Plater::priv::apply_free_camera_correction(): the type of OrcaSlicer.conf.
        setType(value.perspective, fromConfig = true)
        invalidate()
    }

    /** Camera::set_type(): a type of its own keeps Auto Perspective from switching to perspective. */
    private fun setType(perspective: Boolean, fromConfig: Boolean = false) {
        if (camera.orthographic != perspective) return
        camera.orthographic = !perspective
        preventAutoType = true
        // m_update_config_on_type_change_enabled: OrcaSlicer.conf follows every change.
        if (!fromConfig) onPerspectiveChange(perspective)
    }

    /** Camera::auto_type(), with Auto Perspective on. */
    private fun autoType(perspective: Boolean) {
        if (!options.autoPerspective) return
        if (perspective) {
            if (!preventAutoType) {
                setType(true)
                preventAutoType = false
            }
        } else {
            setType(false)
            preventAutoType = false
        }
    }

    /** The camera's view rotation in the 3D navigator's space, as ImGuizmo::ViewManipulate() takes it. */
    private val navigatorViewState = MutableStateFlow(ViewNavigator.viewOf(camera.viewRotationRows()))
    val navigatorView: StateFlow<FloatArray> = navigatorViewState.asStateFlow()

    /**
     * GLCanvas3D::_render_3d_navigator() once the navigator changed the view:
     * the camera turns to [view]; dragging the cube turns it to perspective,
     * a click on the middle of a face ([clickedBox]) to orthographic and on
     * another box back to perspective (Camera::auto_type()).
     */
    fun turnFromNavigator(view: FloatArray, dragging: Boolean, clickedBox: Int) {
        camera.setRotation(ViewNavigator.rotationOf(view))
        when {
            dragging -> autoType(true)
            clickedBox >= 0 -> autoType(clickedBox !in ViewNavigator.FACE_BOXES)
        }
        invalidate()
    }

    /** apply_free_camera_correction(): the camera type follows OrcaSlicer.conf (setOptions()); a free camera stands up. */
    fun applyFreeCameraCorrection() {
        if (!freeCamera) return
        camera.recoverFromFreeCamera()
        invalidate()
    }

    /** GLCanvas3D::select_view() */
    fun selectView(view: CameraView) {
        camera.selectView(view)
        autoType(view.prefersPerspective)
        invalidate()
    }

    /** "Default View": the plate view, framing the plate (zoom_to_bed()). */
    fun defaultView() {
        selectView(CameraView.PLATE)
        zoomToBed()
    }

    /**
     * The canvas's zoom button: the plate view, framing the selection or, with
     * none, the plate, or the assembly view's volumes (zoom_to_volumes()).
     */
    fun zoomToFit() {
        selectView(CameraView.PLATE)
        val selection = selectionBox()
        when {
            // zoom_to_selection(): DefaultCameraZoomToBoxMarginFactor.
            selection != null -> {
                camera.zoomToBox(selection, ZOOM_TO_BOX_MARGIN_FACTOR)
                invalidate()
            }
            assembly != null -> {
                objectsBox()?.let { camera.zoomToBox(it, ZOOM_TO_BOX_MARGIN_FACTOR) }
                invalidate()
            }
            else -> zoomToBed()
        }
    }

    /** GLCanvas3D::zoom_to_selection(): DefaultCameraZoomToBoxMarginFactor about the selection, the view kept. */
    fun zoomToSelection() {
        val selection = selectionBox() ?: return
        camera.zoomToBox(selection, ZOOM_TO_BOX_MARGIN_FACTOR)
        invalidate()
    }

    /** PlateViewCamera.projectView(): the view frames the bed or every plate at its next frame. */
    fun requestProjectView(allPlates: Boolean) {
        projectViewOfPlates = allPlates
        invalidate()
    }

    /**
     * GLGizmosManager::get_assemble_view_clipping_plane(): the section's plane
     * with its normal turned, which hides what lies beyond it; none while the
     * section is at 0.
     */
    private fun assemblyClippingPlane(): FloatArray? {
        if (assembly == null) return null
        val (normal, offset) = sectionPlane ?: return null
        return floatArrayOf(-normal.x.toFloat(), -normal.y.toFloat(), -normal.z.toFloat(), offset.toFloat())
    }

    /**
     * _get_volumes_clipping_plane() without a tool's clipper: the canvas
     * section's plane turned, which hides the camera's side; the assembly
     * view's own while it shows.
     */
    private fun canvasClippingPlane(): FloatArray? {
        if (assembly != null) return assemblyClippingPlane()
        val plane = canvasSection?.plane ?: return null
        return floatArrayOf(-plane.normal.x.toFloat(), -plane.normal.y.toFloat(), -plane.normal.z.toFloat(), plane.offset.toFloat())
    }

    /**
     * GLGizmosManager::get_clipping_plane() has a value: the open tool keeps an
     * ObjectClipper (the painting tools but texture displacement, brim ears,
     * cut and mesh boolean), whose plane alone clips while it is open.
     */
    private fun toolOwnsClipper(): Boolean = paintSection != null || brimEars != null || cut != null || meshBoolean != null

    /** The cut faces drawn with the clipping: the tool's own, else the section view's. */
    private fun clippedCut(): FloatArray? =
        if (toolOwnsClipper()) paintSectionCut?.takeIf { paintingClippingPlane() != null }
        else if (assembly != null) sectionCut?.takeIf { assemblyClippingPlane() != null }
        else canvasSectionCut?.takeIf { canvasClippingPlane() != null }

    /**
     * Selection::get_bounding_box(): every volume of the selected copies, or
     * in the assembly view the selected volume alone (its frame and
     * "Assembly Info").
     */
    private fun selectionBox(): Box3? {
        val volumes = selectedVolumes()?.takeIf { assembly != null }
        return objects
            .filter { (it.index in selectedIndexes || it.index == selectedIndex) && (volumes == null || it.key in volumes) }
            .map(SceneObject::bounds)
            .reduceOrNull(Box3::merge)
    }

    /** Selection::get_bounding_box(): the volumes selected alone (Selection::Volume), else every volume of the selected copies. */
    private fun selectedVolumesBox(): Box3? {
        val volumes = selectedVolumes()
        return objects
            .filter { (it.index in selectedIndexes || it.index == selectedIndex) && (volumes == null || it.key in volumes) }
            .map(SceneObject::bounds)
            .reduceOrNull(Box3::merge)
    }

    /** GLCanvas3D::volumes_bounding_box(true): the volumes whose boxes overlap the current plate's in XY. */
    private fun currentPlateVolumesBox(): Box3? {
        val plate = currentPlateBox() ?: return objectsBox()
        return objects.map(SceneObject::bounds)
            .filter { it.max.x >= plate.min.x && it.min.x <= plate.max.x && it.max.y >= plate.min.y && it.min.y <= plate.max.y }
            .reduceOrNull(Box3::merge)
    }

    /** GLCanvas3D::zoom_to_bed(): the current plate's build volume at z = 0 (DefaultCameraZoomToBedMarginFactor). */
    fun zoomToBed() {
        camera.sceneBox = sceneBox()
        currentPlateBox()?.let { camera.zoomToBox(it, ZOOM_TO_BED_MARGIN_FACTOR) }
        invalidate()
    }

    /**
     * GLCanvas3D::on_mouse()'s double click on m_hover_volume_idxs: the volume
     * under the finger at ([x], [y]) goes to the page, which opens the text
     * or SVG tool on a text or an SVG. Not in the assembly view, whose canvas
     * has no such tools.
     */
    fun doubleTap(x: Float, y: Float) {
        if (assembly != null) return
        val ray = camera.mouseRay(x.toDouble(), y.toDouble()) ?: return
        val volume = objects
            .mapNotNull { sceneObject -> sceneObject.raycast(ray)?.let { sceneObject to it } }
            .minByOrNull { (_, hit) -> (hit - ray.a).norm() }
            ?.first ?: return
        if (volume.index == WIPE_TOWER_INDEX) return
        onDoubleTapVolume(volume.index, volume.paintedOn ?: volume.key)
    }

    /**
     * OrcaSlicer's plate view: from the front and above, framing the current
     * plate (GLCanvas3D::zoom_to_plate); the assembly view, which has no plate,
     * frames its volumes as its zoom button does with nothing selected.
     */
    fun resetView() {
        if (assembly != null) {
            camera.selectPlateView()
            objectsBox()?.let { camera.zoomToBox(it, ZOOM_TO_BOX_MARGIN_FACTOR) }
            invalidate()
            return
        }
        val bed = bed ?: return
        camera.selectPlateView()
        camera.sceneBox = sceneBox()
        currentPlateBox()?.let { camera.zoomToBox(it, ZOOM_TO_PLATE_MARGIN_FACTOR) }
        framedBed = bed
        invalidate()
    }

    /** The current plate at z = 0, which the view frames. */
    private fun currentPlateBox(): Box3? {
        val box = bed?.plateBox ?: return null
        val origin = plates.currentOrigin
        return Box3(box.min + origin, box.max + origin)
    }

    /** Every plate at z = 0 (PartPlateList::get_bounding_box()). */
    private fun allPlatesBox(): Box3? {
        val box = bed?.plateBox ?: return null
        return plates.origins.map { Box3(box.min + it, box.max + it) }.reduceOrNull(Box3::merge)
    }

    /** The grabber of the active gizmo nearest to the point, within [radius] pixels of it on the screen. */
    private fun grabberAt(x: Double, y: Double, radius: Double): Pair<SceneObject, Int>? {
        if (!editable) return null
        val target = selectedTarget() ?: return null
        val ends: (Int) -> Pair<Vec3, Vec3> = when (gizmo) {
            PlateGizmo.MOVE -> moveGizmo(target).let { move -> { axis -> move.grabberCenter(axis) to move.grabberTip(axis) } }
            PlateGizmo.ROTATE -> rotateGizmo(target)?.let { rotate -> { axis: Int -> rotate.grabberEnds(axis, 0.0) } } ?: return null
            PlateGizmo.SCALE -> scaleGizmo(target)?.let { scale -> { id: Int -> scale.grabberCenter(id).let { it to it } } } ?: return null
            PlateGizmo.LAY_ON_FACE, null -> return null
        }
        val grabbers = when (gizmo) {
            PlateGizmo.SCALE -> ScaleGizmo.grabbers(groupIndexes() != null && groupUniformScale)
            PlateGizmo.MOVE -> moveGizmo(target).axes
            else -> listOf(0, 1, 2)
        }
        return grabbers
            .mapNotNull { axis ->
                val (from, to) = ends(axis)
                val base = camera.project(from) ?: return@mapNotNull null
                val tip = camera.project(to) ?: return@mapNotNull null
                axis to distanceToSegment(x, y, base, tip)
            }
            .filter { (_, distance) -> distance <= radius }
            .minByOrNull { (_, distance) -> distance }
            ?.let { (axis, _) -> target to axis }
    }

    /** GLGizmoCut3D of the open cut, with its plane where the finger has it while it drags. */
    private fun cutGizmo(): CutGizmo? {
        val open = cut ?: return null
        val plane = (drag as? CutDrag)?.plane ?: CutPlanes.affine(open.plane)
        return CutGizmo(plane, open.radius, pixel())
    }

    /**
     * GLGizmoCut3D::on_mouse() for a left press: its grabbers first, nearest to
     * the finger within [radius] pixels, then the plane itself. Returns false
     * when the finger is on neither, so it turns the camera.
     */
    private fun pressCut(x: Double, y: Double, radius: Double): Boolean {
        val gizmo = cutGizmo() ?: return false
        val index = cutIndex ?: -1
        if (cut?.editingConnectors == true) {
            // The connectors' raycasters: the one nearest to the finger, within
            // its own radius on the screen or the finger's reach.
            val held = cut?.connectors.orEmpty().mapIndexedNotNull { connector, view ->
                val center = Vec3(view.position.x, view.position.y, view.position.z)
                val projected = camera.project(center) ?: return@mapIndexedNotNull null
                val rim = camera.project(center + gizmo.rotation.transformVector(Vec3.UNIT_X) * view.radius)
                val reach = rim?.let { hypot(it.first - projected.first, it.second - projected.second) } ?: 0.0
                val distance = hypot(projected.first - x, projected.second - y)
                if (distance <= maxOf(radius, reach)) connector to distance else null
            }.minByOrNull { it.second }?.first ?: return false
            drag = CutConnectorDrag(index, held, gizmo.plane)
            invalidate()
            return true
        }
        val open = cut ?: return false
        if (open.drawingLine) {
            // process_cut_line() for a press with Shift: the line starts under the finger.
            val ray = camera.mouseRay(x, y) ?: return false
            val direction = ray.unitVector()
            drag = CutLineDrag(index, gizmo.plane, ray.a + direction).also { it.direction = direction }
            onCutLine(CutLineEvent.Start)
            invalidate()
            return true
        }
        val dovetailGrabbers = if (open.dovetail) gizmo.dovetailGrabbers(open.grooveAngle).map { (grabber, point) -> grabber to listOf(point) } else emptyList()
        val grabber = (listOf(
            CutGrabber.Z to listOf(gizmo.sphereCenter()),
            CutGrabber.X to gizmo.coneCenters(CutGrabber.X),
            CutGrabber.Y to gizmo.coneCenters(CutGrabber.Y),
        ) + dovetailGrabbers).flatMap { (grabber, points) -> points.mapNotNull { point -> camera.project(point)?.let { grabber to (point to it) } } }
            .map { (grabber, projected) -> Triple(grabber, projected.first, hypot(projected.second.first - x, projected.second.second - y)) }
            .filter { it.third <= radius }
            .minByOrNull { it.third }
        if (grabber != null) {
            // on_mouse(): a move along the plane starts from the point of the plane under the finger.
            val start = if (grabber.first == CutGrabber.X_MOVE || grabber.first == CutGrabber.Y_MOVE) {
                camera.mouseRay(x, y)?.let(gizmo::planePoint) ?: grabber.second
            } else {
                grabber.second
            }
            drag = CutDrag(index, grabber.first, gizmo.plane, start)
            invalidate()
            return true
        }
        val ray = camera.mouseRay(x, y) ?: return false
        val hit = gizmo.planeHit(ray, open.dovetail, open.groovePlane?.value?.let(cutPartMeshes::get)?.cornerPositions()) ?: return false
        drag = CutDrag(index, CutGrabber.PLANE, gizmo.plane, hit)
        invalidate()
        return true
    }

    /**
     * on_dragging(): the sphere and the plane move the plane along its normal
     * (dragging_grabber_move()), X and Y turn it (dragging_grabber_rotation()).
     */
    private fun dragCut(drag: CutDrag, ray: Line3) {
        val open = cut ?: return
        val gizmo = CutGizmo(drag.startPlane, open.radius, pixel())
        drag.plane = when (drag.grabber) {
            CutGrabber.Z, CutGrabber.PLANE -> {
                // The point of the ray nearest to where the drag began, taken along the normal.
                val direction = ray.unitVector()
                val intersection = ray.a + direction * (drag.startPoint - ray.a).dot(direction)
                val projection = (intersection - drag.startPoint).dot(gizmo.normal)
                if (!projection.isFinite()) return
                drag.startPlane.withTranslation(gizmo.center + gizmo.normal * projection)
            }
            CutGrabber.X, CutGrabber.Y, CutGrabber.Z_ROTATION -> {
                val (rotation, angle) = gizmo.dragRotation(drag.grabber, gizmo.rotation, ray)
                drag.angle = angle
                rotation.withTranslation(gizmo.center)
            }
            CutGrabber.X_MOVE, CutGrabber.Y_MOVE -> {
                // dragging_grabber_move() along the plane's own X or Y axis.
                val axis = gizmo.rotation.transformVector(if (drag.grabber == CutGrabber.X_MOVE) Vec3.UNIT_X else Vec3(0.0, 1.0, 0.0)).normalized()
                val direction = ray.unitVector()
                val intersection = ray.a + direction * (drag.startPoint - ray.a).dot(direction)
                val projection = (intersection - drag.startPoint).dot(axis)
                if (!projection.isFinite()) return
                drag.startPlane.withTranslation(gizmo.center + axis * projection)
            }
        }
        drag.moved = true
        onCutPlane(drag.plane, false)
        invalidate()
    }

    /**
     * gizmo_event() for a click that did not move: in the connectors' window a
     * click on the section adds a connector there, elsewhere it unselects them.
     */
    fun tapCut(x: Float, y: Float) {
        if (cut?.editingConnectors != true) return
        val point = camera.mouseRay(x.toDouble(), y.toDouble())?.let(::cutPlaneHit)
        if (point != null && insideSection(point)) {
            onCutConnector(CutConnectorEvent.Add(Vector3(point.x, point.y, point.z)))
        } else {
            onCutConnector(CutConnectorEvent.Deselect)
        }
    }

    /** unproject_on_cut_plane(): where [ray] meets the cut plane. */
    private fun cutPlaneHit(ray: Line3): Vec3? {
        val gizmo = cutGizmo() ?: return null
        val direction = ray.b - ray.a
        val den = gizmo.normal.dot(direction)
        if (den == 0.0) return null
        val t = (gizmo.normal.dot(gizmo.center) - gizmo.normal.dot(ray.a)) / den
        return (ray.a + direction * t).takeIf(Vec3::isFinite)
    }

    /** is_looking_forward(): the camera looks against the normal of the cut plane. */
    private fun lookingForward(gizmo: CutGizmo) = camera.dirForward().dot(gizmo.normal) < 0.05

    /** unproject_on_cut_plane() with the contours respected: whether [point] of the plane lies in the section. */
    private fun insideSection(point: Vec3): Boolean {
        val triangles = cutSection ?: return false
        for (start in 0 until triangles.size / 9) {
            val base = start * 9
            val a = Vec3(triangles[base].toDouble(), triangles[base + 1].toDouble(), triangles[base + 2].toDouble())
            val b = Vec3(triangles[base + 3].toDouble(), triangles[base + 4].toDouble(), triangles[base + 5].toDouble())
            val c = Vec3(triangles[base + 6].toDouble(), triangles[base + 7].toDouble(), triangles[base + 8].toDouble())
            val normal = (b - a).cross(c - a)
            if (normal.norm() == 0.0) continue
            val inside = (b - a).cross(point - a).dot(normal) >= 0.0 &&
                (c - b).cross(point - b).dot(normal) >= 0.0 &&
                (a - c).cross(point - c).dot(normal) >= 0.0
            if (inside) return true
        }
        return false
    }

    /** OrcaSlicer's gizmo sizes are desktop pixels at the camera target. */
    private fun pixel() = density / camera.zoom

    private fun Vec3.toVector() = Vector3(x, y, z)

    private fun measureTouch(ray: Line3, select: Boolean): MeasureTouch {
        val origin = Vector3(ray.a.x, ray.a.y, ray.a.z)
        val direction = (ray.b - ray.a).let { Vector3(it.x, it.y, it.z) }
        return if (select) MeasureTouch.Select(origin, direction, measureRadius) else MeasureTouch.Explore(origin, direction, measureRadius)
    }

    /**
     * GLGizmoMove3D::on_render(): the box of the selection in the current
     * reference system (Selection::get_bounding_box_in_current_reference_system()),
     * the copy's rotation in object coordinates.
     */
    private fun moveGizmo(target: SceneObject): MoveGizmo {
        // A group moves in world coordinates on the box of all its copies.
        groupIndexes()?.let(::groupBox)?.let { return MoveGizmo(it, pixel()) }
        // The wipe tower on the box of its volumes, along X and Y alone (data_changed()).
        if (target.index == WIPE_TOWER_INDEX) {
            return MoveGizmo(wipeTower.map(SceneObject::bounds).reduceOrNull(Box3::merge) ?: target.bounds, pixel(), axes = listOf(0, 1))
        }
        val placement = moveFrame ?: return MoveGizmo(target.bounds, pixel())
        val rotation = Affine3(AssemblyTransforms.rotation(Transform3(placement.elements().toList())).columns.toDoubleArray())
        return MoveGizmo(target.mesh.bounds.transformed(rotation.inverse() * target.world), pixel(), rotation, placement)
    }

    /** The sphere the rotation gizmo turns [target] about: the copy's, or the selected volume's once the engine measured it. */
    private fun rotationSphere(target: SceneObject): Pair<Vec3, Double>? {
        groupIndexes()?.let { return groupSphere(it) }
        if (volumeMode() == null) return target.sphereCenter() to target.sphereRadius
        val sphere = volumeSphere ?: return null
        return Vec3(sphere.center.x, sphere.center.y, sphere.center.z) to sphere.radius
    }

    private fun rotateGizmo(target: SceneObject): RotateGizmo? = rotationSphere(target)?.let { (center, radius) -> RotateGizmo(center, radius, pixel()) }

    /**
     * Around the copy's box in the world, or in object coordinates along the
     * copy's axes (Selection::get_bounding_box_in_current_reference_system()
     * of ECoordinatesType::Instance), or the selected volume's box in its
     * reference system once the engine measured it, scaled as far as a drag
     * of it has gone.
     */
    private fun scaleGizmo(target: SceneObject): ScaleGizmo? {
        groupIndexes()?.let { indexes -> return groupBox(indexes)?.let { ScaleGizmo(it, pixel()) } }
        if (volumeMode() == null) {
            val rotation = instanceFrame() ?: return ScaleGizmo(target.bounds, pixel())
            return ScaleGizmo(target.mesh.bounds.transformed(rotation.inverse() * target.world), pixel(), rotation)
        }
        val held = drag as? ScaleGrabberDrag
        val volume = held?.volume ?: return volumeScaling(target)?.let { ScaleGizmo(it.box, pixel(), it.frame) }
        val origin = volume.frame.inverse().transformPoint(volume.origin)
        fun scaled(point: Vec3) = Vec3(
            origin.x + (point.x - origin.x) * held.scale.x,
            origin.y + (point.y - origin.y) * held.scale.y,
            origin.z + (point.z - origin.z) * held.scale.z,
        )
        return ScaleGizmo(Box3(scaled(volume.box.min), scaled(volume.box.max)), pixel(), volume.frame)
    }

    /** The rotation of the copy's placement in object coordinates, which its scale gizmo stands along; null in the world's. */
    private fun instanceFrame(): Affine3? =
        moveFrame?.let { Affine3(AssemblyTransforms.rotation(Transform3(it.elements().toList())).columns.toDoubleArray()) }

    /**
     * Selection::scale_and_translate() of a copy in object coordinates
     * (TransformationType::Instance): along its own axes, about the centre of
     * its box in the world (m_cache.dragging_center); null in the world's.
     */
    private fun instanceScaling(target: SceneObject): VolumeScaling? {
        val rotation = instanceFrame() ?: return null
        return VolumeScaling(rotation, target.bounds.center(), rotation, target.mesh.bounds.transformed(rotation.inverse() * target.world))
    }

    /** The selected volume's scaling as the window's coordinates have it, from the volume [target] as it stands. */
    private fun volumeScaling(target: SceneObject): VolumeScaling? {
        val scale = volumeScale ?: return null
        val reference = Affine3(scale.reference.columns.toDoubleArray())
        val frame = Affine3(AssemblyTransforms.rotation(scale.reference).columns.toDoubleArray())
        val center = frame.inverse().transformPoint(Vec3(scale.box.center.x, scale.box.center.y, scale.box.center.z))
        val half = Vec3(scale.box.size.x, scale.box.size.y, scale.box.size.z) * 0.5
        return VolumeScaling(reference.withTranslation(Vec3.ZERO), target.world.translation(), frame, Box3(center - half, center + half))
    }

    private fun select(index: Int?) {
        if (selectedIndex == index) return
        selectedIndex = index
        invalidate()
        onSelectObject(index)
    }

    fun startRectangle(x: Float, y: Float) {
        rectangleStart = Offset(x, y)
        rectangleState.value = Rect(rectangleStart, rectangleStart)
    }

    fun dragRectangle(x: Float, y: Float) {
        val start = rectangleStart
        rectangleState.value = Rect(minOf(start.x, x), minOf(start.y, y), maxOf(start.x, x), maxOf(start.y, y))
    }

    fun cancelRectangle() {
        rectangleState.value = null
    }

    /**
     * GLCanvas3D::_update_selection_from_hover() for the rectangle let go with
     * Ctrl held: the copies it covers join the selection, a copy by any of its
     * volumes but the modifiers (Selection::add() of the instance). The desktop
     * app reads what the rectangle covers from a picking pass, which sees only
     * what is in front; here a copy counts with a corner of its mesh inside the
     * rectangle, or under the rectangle's corners or centre in front of the rest.
     * With Shift alone ([replace]) the selection is cleared first.
     */
    fun finishRectangle(replace: Boolean = false) {
        val rect = rectangleState.value ?: return
        rectangleState.value = null
        if (replace) {
            selectedIndex = null
            onSelectObject(null)
        }
        val clip = Matrix4.multiply(camera.projectionMatrix, camera.viewMatrix.elements())
        val candidates = plateObjects.filter { !it.modifier && !it.overlay }
        val covered = HashSet<Int>()
        for (sceneObject in candidates) {
            if (sceneObject.index in covered) continue
            val inside = sceneObject.hasCornerInside(
                clip,
                camera.viewportWidth,
                camera.viewportHeight,
                rect.left.toDouble(),
                rect.top.toDouble(),
                rect.right.toDouble(),
                rect.bottom.toDouble(),
            )
            if (inside) covered += sceneObject.index
        }
        listOf(rect.topLeft, rect.topRight, rect.bottomLeft, rect.bottomRight, rect.center).forEach { point ->
            val ray = camera.mouseRay(point.x.toDouble(), point.y.toDouble()) ?: return@forEach
            candidates
                .mapNotNull { sceneObject -> sceneObject.raycast(ray)?.let { sceneObject to (it - ray.a).norm() } }
                .minByOrNull { it.second }
                ?.let { covered += it.first.index }
        }
        if (covered.isNotEmpty()) onAddObjects(covered)
    }

    /**
     * The moved volume replaces the one it was made from; the other volumes of
     * the same copy — the parts of the object — follow it through the same
     * transformation, as the desktop app moves a ModelObject with its volumes.
     * A volume moved [alone] takes the paint on it along.
     */
    private fun replaceObject(sceneObject: SceneObject, alone: Boolean = false) {
        if (sceneObject.index == WIPE_TOWER_INDEX) {
            // The tower moves whole, its stripes together.
            val previous = wipeTower.firstOrNull { it.key == sceneObject.key }
            val transform = previous?.let { sceneObject.world * it.world.inverse() }
            wipeTower = wipeTower.map { stripe ->
                when {
                    stripe.key == sceneObject.key -> sceneObject
                    transform == null -> stripe
                    else -> stripe.withWorld(transform * stripe.world)
                }
            }
        } else {
            // GLCanvas3D::on_mouse() of a drag: the copies leave the intersections behind.
            clearExclusionIntersections()
            val previous = plateObjects.firstOrNull { it.index == sceneObject.index && it.key == sceneObject.key }
            val transform = previous?.let { sceneObject.world * it.world.inverse() }
            plateObjects = plateObjects.map { volume ->
                when {
                    volume.index != sceneObject.index -> volume
                    volume.key == sceneObject.key -> sceneObject
                    transform == null -> volume
                    alone && volume.paintedOn != sceneObject.key -> volume
                    else -> volume.withWorld(transform * volume.world)
                }
            }
        }
        showObjects(plateObjects + wipeTower)
    }

    /** The dovetail's parts, or the pieces of a right click, stand in the object's place. */
    private var shownPreview = false

    /**
     * InstancesHider of GLGizmoBrimEars, GLGizmoMeshBoolean and the painting
     * tools: the copy the open tool works on, which the scene shows alone, the
     * wipe tower hidden too (toggle_model_objects_visibility()); null for none.
     */
    private fun hiderIndex(): Int? = brimEarsIndex ?: meshBooleanIndex ?: selectedIndex?.takeIf { painting }

    /** The copy InstancesHider showed alone the last time the scene was shown. */
    private var shownHider: Int? = null

    /** The scene anew once another tool hides the other copies, or none. */
    private fun showHiddenCopies() {
        if (hiderIndex() != shownHider) showObjects(plateObjects + wipeTower) else invalidate()
    }

    private fun showObjects(objects: List<SceneObject>) {
        val preview = cut?.previewParts.orEmpty().let { parts -> parts.isNotEmpty() && parts.all { it.mesh.value in cutPartMeshes } }
        shownPreview = cut?.previewParts.orEmpty().isNotEmpty()
        val measured = measure
        val hider = hiderIndex()
        shownHider = hider
        val shown = when {
            // toggle_selected_volume_visibility() leaves the wipe tower as it is.
            measured != null -> objects.filter { volume ->
                volume.index == WIPE_TOWER_INDEX ||
                    (volume.index in measuredIndexes && measured.volumes?.let { volumes -> volumes.any { it.value == volume.key } } != false)
            }
            // The volumes made for the other view wait for those of this one; the assembly view has no wipe tower.
            objectsInAssembly != (assembly != null) -> emptyList()
            hider != null -> objects.filter { it.index == hider }
            assembly != null -> objects.filter { it.index != WIPE_TOWER_INDEX }
            cut == null -> objects
            preview -> emptyList()
            else -> objects.filter { it.index == cutIndex }
        }
        this.objects = shown
        renderer.setObjects(shown)
        invalidate()
    }

    private fun invalidate() {
        // GLGizmoBase::INV_ZOOM, for what the gizmos size by it.
        if (camera.zoom > 0.0 && pixel() != reportedPixel) {
            reportedPixel = pixel()
            onPixelSize(reportedPixel)
        }
        // The group's sphere for the rotation window, found while nothing moves.
        if (drag == null) {
            val sphere = if (gizmo == PlateGizmo.ROTATE) groupIndexes()?.let(::groupSphere) else null
            if (sphere != reportedGroupSphere) {
                reportedGroupSphere = sphere
                onGroupSphere(sphere?.let { (center, radius) -> BoundingSphere(Vector3(center.x, center.y, center.z), radius) })
            }
        }
        val bed = bed
        // GLCanvas3D::render(): the zoom a project started or opened asked for, which frames the bed it has now.
        val projectView = projectViewOfPlates
        if (projectView != null && bed != null && camera.viewportWidth > 1 && assembly == null) {
            projectViewOfPlates = null
            framedBed = bed
            camera.selectView(CameraView.TOP_FRONT)
            autoType(CameraView.TOP_FRONT.prefersPerspective)
            camera.sceneBox = sceneBox()
            if (projectView) {
                allPlatesBox()?.let { camera.zoomToBox(it, ZOOM_TO_PLATE_MARGIN_FACTOR) }
            } else {
                currentPlateBox()?.let { camera.zoomToBox(it, ZOOM_TO_BED_MARGIN_FACTOR) }
            }
        }
        if (bed != null && framedBed !== bed && camera.viewportWidth > 1 && assembly == null) {
            if (!restoredView) {
                resetView()
                return
            }
            restoredView = false
            framedBed = bed
        }
        // Camera::requires_zoom_to_volumes: the assembly view first shows its volumes framed.
        if (zoomToVolumes && assembly != null && objectsInAssembly && camera.viewportWidth > 1) {
            zoomToVolumes = false
            objectsBox()?.let { camera.zoomToBox(it, ZOOM_TO_BOX_MARGIN_FACTOR) }
        }
        navigatorViewState.value = ViewNavigator.viewOf(camera.viewRotationRows())
        val box = sceneBox() ?: Box3(Vec3(-1.0, -1.0, -1.0), Vec3(1.0, 1.0, 1.0))
        camera.sceneBox = box
        camera.applyProjection(box)
        placeLabels()
        measureDimensionsState.value = measure?.let { open -> measureDimensions(open, camera::project, density, pixel()) }
        // CenterOfMass::render() and render_details().
        val drawnMasses = drawnCenterOfMass()
        val printing = gcodeCenterOfMass?.let { it.topLayer + 1 < it.layerCount } == true
        placeCenterOfMassDetails()
        renderer.setFrame(
            SceneFrame(
                view = camera.viewMatrix,
                projection = FloatArray(16) { camera.projectionMatrix[it].toFloat() },
                nearZ = camera.nearZ.toFloat(),
                farZ = camera.farZ.toFloat(),
                lookingDownward = camera.isLookingDownward(),
                background = background,
                dark = dark,
                pixelScale = density,
                selectedIndex = selectedIndex,
                selectedIndexes = selectedIndexes,
                selectedVolumes = selectedVolumes(),
                showAxes = options.axes,
                // GLCanvas3D::render(): no grid under the brim ears tool while the camera does not look down.
                showGridlines = options.gridlines && (brimEars == null || camera.isLookingDownward()),
                overhangNormalZ = overhangNormalZ,
                outline = options.outline,
                // _render_sequential_clearance(): not while a gizmo's grabber is dragged.
                clearance = (liveClearance ?: clearance).takeIf { drag !is MoveGrabberDrag && drag !is RotateGrabberDrag && drag !is ScaleGrabberDrag },
                layerRangeHint = layerRangeHint,
                realistic = options.realistic,
                // GLCanvas3D::_render_objects(): "phong" in the realistic view with Phong shading.
                phong = options.realistic && options.phong,
                // _render_shadows() is the 3D view's and the preview's, not the assembly view's (SceneFrame::assembly).
                shadows = options.shadows,
                // _is_ssao_enabled()
                ssao = options.realistic && options.ssao,
                ssaoSetting = options.ssao,
                // _render_gcode(): set_gloss() in the realistic view with "Glossy toolpaths".
                gloss = options.realistic && options.gloss,
                gizmo = gizmoFrame(),
                slopeNormalZ = slopeNormalZ,
                // apply_color_clip_plane_colors(): the dovetail cut shows no parts' colours on the object.
                colorClipColors = if (cut?.dovetail == true) listOf(CUT_PLANE_DEF_COLOR, CUT_PLANE_DEF_COLOR) else listOf(UPPER_PART, LOWER_PART),
                colorClipPlane = cutGizmo()?.let { gizmo ->
                    // update_clipper(): set_color_clip_plane(normal, normal . centre).
                    floatArrayOf(-gizmo.normal.x.toFloat(), -gizmo.normal.y.toFloat(), -gizmo.normal.z.toFloat(), gizmo.normal.dot(gizmo.center).toFloat())
                },
                clippingPlane = cutGizmo()?.takeIf { cut?.editingConnectors == true }?.let { gizmo ->
                    // set_behavior(true, ...): the object is clipped on the camera's side.
                    val normal = gizmo.clippingNormal(lookingForward(gizmo))
                    floatArrayOf(-normal.x.toFloat(), -normal.y.toFloat(), -normal.z.toFloat(), normal.dot(gizmo.center).toFloat())
                } ?: if (toolOwnsClipper()) paintingClippingPlane() else canvasClippingPlane(),
                clippedIndex = selectedIndex.takeIf { cut?.editingConnectors != true && toolOwnsClipper() && paintingClippingPlane() != null },
                layerEditing = layerEditing,
                selectionHidden = measure != null || brimEars != null,
                // GLGizmoMeshBoolean::on_render(): the source in white, the tool in Orca's green.
                framedVolumes = meshBoolean?.let { open ->
                    objects.filter { it.index == meshBooleanIndex && !it.overlay }.mapNotNull { volume ->
                        when (volume.key) {
                            open.source -> FramedVolume(volume.bounds, MESH_BOOLEAN_SOURCE)
                            open.tool -> FramedVolume(volume.bounds, MESH_BOOLEAN_TOOL)
                            else -> null
                        }
                    }
                }.orEmpty(),
                assembly = assembly != null,
                // GLCanvas3D::_render(): no bed and no plates under a painting tool.
                platesHidden = painting,
                section = clippedCut(),
                // set_show_sinking_contours(): not in the assembly view, nor while a tool hides the other copies (is_hiding_instances()).
                sinkingContours = assembly == null && !painting && cut == null && brimEars == null && meshBoolean == null,
                // GLCanvas3D::on_mouse(): the selection's contours over everything while a finger moves it (m_moving), or drags a
                // grabber of the move, rotate or scale gizmo on a plate printed by layer.
                forceSinkingContours = drag?.takeIf { it.moved }?.let { held ->
                    held is ObjectDrag || (!printsByObject && (held is MoveGrabberDrag || held is RotateGrabberDrag || held is ScaleGrabberDrag))
                } == true,
                sidebarHints = sidebarHintFrame(),
                selectionBrackets = selectionBrackets(),
                heightLimits = sequentialPrint,
                bedType = bedType,
                calibrationLogo = calibrationLogo,
                // _is_xray_view_active(): a painting tool and the variable layer height draw the objects themselves.
                xray = options.xray && !painting && layerEditing == null,
                // Preview fades the finished parts' markers under those of what is printed so far.
                centerOfMass = drawnMasses.flatMapIndexed { set, markers ->
                    val alpha = if (set == 0 && printing) 0.4f else 1f
                    markers.flatMapIndexed { kind, ofKind ->
                        ofKind.map { SceneMassMarker(it.center, CenterOfMassKind.entries[kind], CenterOfMass.MARKER_RADII[kind] * pixel(), alpha) }
                    }
                },
            ),
        )
        surface.requestRender()
        // _render_assemble_info(): the selection's size while the assembly view shows.
        val selection = assembly?.let { selectionBox()?.size()?.let { size -> Vector3(size.x, size.y, size.z) } }
        if (selection != assemblySelection) {
            assemblySelection = selection
            onAssemblySelection(selection)
        }
    }

    private fun gizmoFrame(): GizmoFrame? {
        measure?.let { open -> return measureFrame(open, pixel(), measureMeshes) }
        brimEars?.let { open -> return brimEarsFrame(open) }
        textureAdjust?.let { view -> return TextureAdjustGizmo.frame(view, textureAdjustDrag?.handle, density) }
        cutGizmo()?.let { gizmo ->
            val open = cut ?: return null
            val dragging = drag as? CutDrag
            return gizmo.frame(
                dragged = dragging?.grabber,
                angle = dragging?.angle ?: 0.0,
                dragStart = dragging?.startPlane?.withTranslation(Vec3.ZERO),
                canCut = open.canCut,
                contour = cutContour,
                section = cutSection,
                connectors = open.connectors,
                meshes = cutConnectorMeshes,
                editing = open.editingConnectors,
                lookingForward = lookingForward(gizmo),
                hovered = (drag as? CutConnectorDrag)?.connector,
                dovetail = open.takeIf { it.dovetail }?.let {
                    CutDovetail(
                        planeTriangles = it.groovePlane?.value?.let(cutPartMeshes::get)?.cornerPositions(),
                        grooveAngle = it.grooveAngle,
                    )
                },
                parts = open.previewParts.map { part -> part to cutPartMeshes[part.mesh.value] },
                // cut_line_processing() from the press on.
                line = (drag as? CutLineDrag)?.let { it.begin to it.end },
                pixelScale = density,
            )
        }
        // GLGizmoEmboss and GLGizmoSVG::on_render(): the ring, but while the text is dragged over its object.
        textDrag?.takeIf { drag !is TextDrag }?.let { text ->
            val turning = drag as? TextRotateDrag
            (turning?.ring ?: textRing(text))?.let { ring -> return ring.textFrame(turning != null, turning?.angle ?: (0.5 * PI), density) }
        }
        if (painting) return paintCursorFrame()
        val target = selectedTarget() ?: return null
        return when (gizmo) {
            PlateGizmo.MOVE -> moveGizmo(target).frame((drag as? MoveGrabberDrag)?.axis ?: hoveredGrabber, density)
            PlateGizmo.ROTATE -> {
                // The rings stay where the drag began while the object turns inside them.
                val rotating = drag as? RotateGrabberDrag
                val gizmo = rotating?.let { RotateGizmo(it.center, it.sphereRadius, pixel()) } ?: rotateGizmo(target) ?: return null
                gizmo.frame(rotating?.axis ?: hoveredGrabber, rotating?.angle ?: 0.0, density)
            }
            PlateGizmo.SCALE -> scaleGizmo(target)?.frame((drag as? ScaleGrabberDrag)?.id ?: hoveredGrabber, density, uniformOnly = groupIndexes() != null && groupUniformScale)
            PlateGizmo.LAY_ON_FACE -> layOnFace.frame(target.world, pressed = hoveredFace)
            null -> null
        }
    }

    private fun objectsBox(): Box3? = objects.map(SceneObject::bounds).reduceOrNull(Box3::merge)

    /**
     * GLCanvas3D::_max_bounding_box(): the objects, the bed and its model, and
     * with a gizmo, room for it around the selection.
     */
    private fun sceneBox(): Box3? {
        val gizmoBox = objects.firstOrNull { it.index == selectedIndex && (gizmo != null || cut != null) }?.bounds?.let { selection ->
            val extend = Vec3(1.0, 1.0, 1.0) * selection.maxSize()
            Box3(selection.center() - extend, selection.center() + extend)
        }
        val plateBoxes = bed?.extendedBox?.let { box -> plates.origins.map { Box3(box.min + it, box.max + it) } }.orEmpty()
        return (plateBoxes + listOfNotNull(objectsBox(), layerBox, gizmoBox)).reduceOrNull(Box3::merge)
    }

    private companion object {
        // GLCanvas3D.cpp
        const val TRACKBALL_SIZE = 0.8
        const val ZOOM_TO_PLATE_MARGIN_FACTOR = 1.25
        const val ZOOM_TO_BOX_MARGIN_FACTOR = 1.25
        const val ZOOM_TO_BED_MARGIN_FACTOR = 2.0
        // libslic3r.h and Model.hpp
        const val EPSILON = 1e-4
        // Camera::ZoomUnit, and the most notches update_zoom() takes at once.
        const val ZOOM_UNIT = 0.1
        const val MAX_ZOOM_NOTCHES = 4.0
        // GLCanvas3D::on_key(): Page Up and Page Down turn by a quarter of PI.
        const val KEY_ROTATION = 0.25 * PI
        const val Z_AXIS = 2
        // GLGizmoMeasure's m_sphere: smooth_sphere(16, 7.5f), in pixels.
        const val MEASURE_SPHERE_RADIUS = 7.5
        const val SINKING_Z_THRESHOLD = -0.001
        // GLGizmoCut.cpp: UPPER_PART_COLOR, LOWER_PART_COLOR and CUT_PLANE_DEF_COLOR.
        val UPPER_PART = floatArrayOf(0f, 1f, 1f, 1f)
        val LOWER_PART = floatArrayOf(1f, 0f, 1f, 1f)
        val CUT_PLANE_DEF_COLOR = floatArrayOf(0.9f, 0.9f, 0.9f, 0.5f)

        fun distanceToSegment(x: Double, y: Double, a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
            val dx = b.first - a.first
            val dy = b.second - a.second
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0 else (((x - a.first) * dx + (y - a.second) * dy) / lengthSquared).coerceIn(0.0, 1.0)
            return hypot(x - (a.first + t * dx), y - (a.second + t * dy))
        }
    }
}

/** A GLSurfaceView with OpenGL ES 3.0, a depth buffer, and [samples] of multisampling where available, drawn on demand. */
@SuppressLint("ViewConstructor")
internal class PlateSurfaceView(context: Context, samples: Int) : GLSurfaceView(context) {
    private val renderer = PlateRenderer(context.assets)
    val controller = PlateViewController(this, renderer)

    /** opengl_fps_cap: frames at most this often; 0 for no limit. */
    @Volatile
    var fpsCap = 0
    private val frameScheduled = AtomicBoolean(false)

    /**
     * GLCanvas3D::on_idle() with an FPS cap: a frame asked for sooner than the
     * cap allows after the last one started waits for the rest of the interval.
     */
    override fun requestRender() {
        val cap = fpsCap
        if (cap <= 0) return super.requestRender()
        val minFrameTime = 1_000_000_000L / cap
        val elapsed = System.nanoTime() - renderer.lastFrameStart
        if (elapsed >= minFrameTime) return super.requestRender()
        if (!frameScheduled.compareAndSet(false, true)) return
        val waitMs = maxOf(1L, ceil((minFrameTime - elapsed) / 1_000_000.0).toLong())
        postDelayed({
            frameScheduled.set(false)
            renderNow()
        }, waitMs)
    }

    private fun renderNow() = super.requestRender()

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(MultisampleConfigChooser(samples))
        holder.setFormat(PixelFormat.RGBA_8888)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_WHEN_DIRTY
    }

    override fun onSizeChanged(width: Int, height: Int, oldWidth: Int, oldHeight: Int) {
        super.onSizeChanged(width, height, oldWidth, oldHeight)
        controller.setViewport(width, height)
    }

    override fun onDetachedFromWindow() {
        // Waits for the GL thread to end, which destroys the context.
        super.onDetachedFromWindow()
        renderer.releaseLayers()
    }
}

/**
 * RGBA 8888 with a 24-bit depth buffer and [samples] of multisampling, as
 * OrcaSlicer's canvas asks for them; without multisampling where the device
 * cannot (OpenGLManager::can_multisample()).
 */
private class MultisampleConfigChooser(private val samples: Int) : GLSurfaceView.EGLConfigChooser {
    // OpenGLManager::create_wxglcanvas() asks for an 8-bit stencil.
    override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig =
        STENCILS.firstNotNullOfOrNull { stencil ->
            (if (samples > 0) choose(egl, display, samples, stencil) else null) ?: choose(egl, display, samples = 0, stencil)
        } ?: error("No OpenGL ES 3.0 configuration with a depth buffer")

    private fun choose(egl: EGL10, display: EGLDisplay, samples: Int, stencil: Int): EGLConfig? {
        val attributes = intArrayOf(
            EGL10.EGL_RED_SIZE, 8,
            EGL10.EGL_GREEN_SIZE, 8,
            EGL10.EGL_BLUE_SIZE, 8,
            EGL10.EGL_ALPHA_SIZE, 8,
            EGL10.EGL_DEPTH_SIZE, 24,
            EGL10.EGL_STENCIL_SIZE, stencil,
            EGL10.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL10.EGL_SAMPLE_BUFFERS, if (samples > 0) 1 else 0,
            EGL10.EGL_SAMPLES, samples,
            EGL10.EGL_NONE,
        )
        val count = IntArray(1)
        val configs = arrayOfNulls<EGLConfig>(1)
        return if (egl.eglChooseConfig(display, attributes, configs, 1, count) && count[0] > 0) configs[0] else null
    }

    private companion object {
        const val EGL_OPENGL_ES3_BIT = 0x40
        val STENCILS = listOf(8, 0)
    }
}

/**
 * A painting tool open on the object [mesh] names (GLGizmoPainterBase): what
 * it paints, and the angle from which the support tool highlights overhangs
 * (m_highlight_by_angle_threshold_deg).
 */
data class PaintingView(
    val mesh: ScenePath,
    val kind: PaintKind,
    val overhangAngle: Double = 0.0,
    /** "Vertical" (m_vertical_only): a stroke keeps to the screen column where it met the model. */
    val verticalOnly: Boolean = false,
    /** "Section view" of the painted copy; null for none. */
    val section: PaintSectionView? = null,
    /** "Horizontal" (m_horizontal_only): a stroke keeps to the screen row where it met the model. */
    val horizontalOnly: Boolean = false,
    /** The brush cursor drawn where a finger paints; null for a tool without one. */
    val cursor: PaintCursor? = null,
)

/**
 * A painting tool's or the brim ears tool's "Section view" (ObjectClipper):
 * how far its plane has gone through the copy, 0 to 1, 0 clipping nothing;
 * how many times "Reset direction" was pressed; the point the plane passes at
 * 0.5 and how far it goes either side ([center] and [radius]: the copy's
 * offset and the radius of its box); the cut the engine made, null for none;
 * and whether the plane is level, coming down from the top
 * (set_position_by_ratio()'s vertical_normal), rather than facing the camera.
 */
data class PaintSectionView(
    val position: Double,
    /** The canvas section's normal, null until the view aimed it. */
    val normal: Vector3?,
    val center: Vector3,
    val radius: Double,
    val cut: ScenePath?,
    val level: Boolean = false,
)

/**
 * The canvas section view (GLCanvas3D::SectionView) as the 3D view draws it:
 * [ratio] 0 to 1, [normal] null until the view aims it, [aims] counting "Set
 * viewing angle", whether it is the [assembly] view's own, [plane] where the
 * page placed it over the plate's objects (the assembly view places its own
 * over the spread volumes) and null while it clips nothing, and [cut] the
 * engine's cut faces of the objects.
 */
data class CanvasSectionView(
    val ratio: Double,
    val normal: Vector3?,
    val aims: Int,
    val assembly: Boolean = false,
    val plane: ClippingPlane? = null,
    val cut: ScenePath? = null,
)

/** Geometry::convex_hull() of points of the screen: Andrew's monotone chain, counterclockwise. */
internal fun convexHull(points: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
    val sorted = points.distinct().sortedWith(compareBy<Pair<Double, Double>>({ it.first }, { it.second }))
    if (sorted.size < 3) return sorted
    fun cross(o: Pair<Double, Double>, a: Pair<Double, Double>, b: Pair<Double, Double>) =
        (a.first - o.first) * (b.second - o.second) - (a.second - o.second) * (b.first - o.first)
    val lower = ArrayList<Pair<Double, Double>>()
    for (point in sorted) {
        while (lower.size >= 2 && cross(lower[lower.size - 2], lower[lower.size - 1], point) <= 0) lower.removeAt(lower.size - 1)
        lower.add(point)
    }
    val upper = ArrayList<Pair<Double, Double>>()
    for (point in sorted.asReversed()) {
        while (upper.size >= 2 && cross(upper[upper.size - 2], upper[upper.size - 1], point) <= 0) upper.removeAt(upper.size - 1)
        upper.add(point)
    }
    return lower.dropLast(1) + upper.dropLast(1)
}

/** Polygon::centroid(): the centre of the area of [polygon]; null for none. */
internal fun polygonCentroid(polygon: List<Pair<Double, Double>>): Pair<Double, Double>? {
    if (polygon.isEmpty()) return null
    var area = 0.0
    var x = 0.0
    var y = 0.0
    for (index in polygon.indices) {
        val (x0, y0) = polygon[index]
        val (x1, y1) = polygon[(index + 1) % polygon.size]
        val cross = x0 * y1 - x1 * y0
        area += cross
        x += (x0 + x1) * cross
        y += (y0 + y1) * cross
    }
    if (abs(area) < 1e-12) return polygon.first()
    return x / (3.0 * area) to y / (3.0 * area)
}

