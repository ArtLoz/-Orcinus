package app.orcinus.shadow.render.scene

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.orcinus.shadow.core.model.BedLogoKind
import app.orcinus.shadow.core.model.BuildVolumeFit
import app.orcinus.shadow.core.model.BuildVolumeShape
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.ExclusionVolume
import app.orcinus.shadow.core.model.ImexVizTheme
import app.orcinus.shadow.core.model.ImexZoneKind
import app.orcinus.shadow.core.model.ObjectPart
import app.orcinus.shadow.core.model.PaintedMesh
import app.orcinus.shadow.core.model.PlateCircle
import app.orcinus.shadow.core.model.PlateDescription
import app.orcinus.shadow.core.model.PlateInstance
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.Point2
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.WipeTower
import app.orcinus.shadow.render.scene.gl.GlVertexArray
import app.orcinus.shadow.render.scene.math.Affine3
import app.orcinus.shadow.render.scene.math.Box3
import app.orcinus.shadow.render.scene.math.Line3
import app.orcinus.shadow.render.scene.math.Matrix4
import app.orcinus.shadow.render.scene.math.Vec3
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.ConcurrentHashMap

// Heights OrcaSlicer draws the plate at, keeping its layers apart
// (src/slic3r/GUI/PartPlate.cpp and 3DBed.cpp).
/**
 * The scene index of the wipe tower, which is no object of the plate: the view
 * reports it as the selection when the tower is picked.
 */
const val WIPE_TOWER_INDEX = -1

/** Orca: the tower's preview is drawn half transparent (load_wipe_tower_preview). */
private const val WIPE_TOWER_ALPHA = 0.66f

/** GLCanvas3D::reload_scene(): the belt purge prism's alpha. */
private const val BELT_PURGE_TOWER_ALPHA = 0.66f

/** The colour of a stripe whose filament the plate does not list. */
private val WIPE_TOWER_FALLBACK = ColorRgba(1f, 1f, 1f)

/** load_wipe_tower_preview(): a tower this shallow is not drawn, and a flat one is given a sliver of height. */
private const val WIPE_TOWER_MIN_DEPTH = 0.01
private const val WIPE_TOWER_MIN_HEIGHT = 0.1

/** The triangles of a box over the eight corners boxPositions() writes, wound outwards. */
private val BOX_TRIANGLES = intArrayOf(
    0, 2, 1, 0, 3, 2,
    4, 5, 6, 4, 6, 7,
    0, 1, 5, 0, 5, 4,
    1, 2, 6, 1, 6, 5,
    2, 3, 7, 2, 7, 6,
    3, 0, 4, 3, 4, 7,
)

internal const val GROUND_Z = -0.03f
internal const val GROUND_Z_GRIDLINE = -0.26f
internal const val LOGO_Z = GROUND_Z + 0.02f
internal const val BED_MODEL_Z = -0.41f + GROUND_Z

internal class TextureImage(val width: Int, val height: Int, val rgba: ByteBuffer)

/**
 * A picture of a Bambu Lab plate (PartPlateList::BedTextureInfo::TexturePart):
 * what it shows, the plate type of a plate type's picture, its image and its
 * rectangle as triangles at the logo height (TexturePart::update_buffer()):
 * x, y, z, u, v per vertex.
 */
internal class SceneBedLogo(val kind: BedLogoKind, val bedType: String, val image: TextureImage, val triangles: FloatBuffer)

/**
 * A zone PartPlate::calc_imex_zones() lays on a plate in [mode]: its kind and
 * its triangles at the plate's ground, x, y, z per vertex, as
 * init_model_from_poly() builds them.
 */
internal class SceneImexZone(val mode: String, val kind: ImexZoneKind, val triangles: FloatBuffer)

/**
 * PartPlate::update_exclusion_volume_preview_models() of a plate at its
 * origin: the floors of the collision volumes from the bed
 * (m_exclusion_volume_floor_triangles, a little over the plate), the ribbons
 * of those above it (m_exclusion_volume_border_triangles, a little higher),
 * every owned volume's border with its extruder
 * (m_extruder_exclusion_volume_borders, higher still), as triangles, x, y, z
 * per vertex; and the [volumes], whose prisms rise to the height a plate needs.
 */
internal class SceneExclusionVolumes(
    val floor: FloatBuffer,
    val ribbons: FloatBuffer,
    val owners: List<Pair<Int, FloatBuffer>>,
    val volumes: List<ExclusionVolume>,
)

/** The plate, loaded from the engine's description and files, ready for the GPU. */
internal class SceneBed(
    /** Printable area triangles at the logo height: x, y, z, u, v per vertex, as init_model_from_poly() maps the texture. */
    val plateTriangles: FloatBuffer,
    /** x, y, z per vertex. */
    val excludeTriangles: FloatBuffer,
    val thinGridLines: FloatBuffer,
    val boldGridLines: FloatBuffer,
    val model: MeshData?,
    val texture: TextureImage?,
    /** Printable area with the printable height: BuildVolume::bounding_volume(). */
    val buildVolume: Box3,
    /** BuildVolume::type(), and the circle of a circular bed. */
    val shape: BuildVolumeShape = BuildVolumeShape.RECTANGLE,
    val circle: PlateCircle? = null,
    /** PartPlate::m_shape of the first plate: the printable area's contour, which the height limits stand on. */
    val printableArea: List<Point2> = emptyList(),
    /** Bed3D::render_default(): no bed model, so the printable area is drawn grey under the current plate. */
    val defaultBed: Boolean = false,
    /** The pictures of a Bambu Lab plate (PartPlate::render_logo()), which take the [texture]'s place. */
    val logos: List<SceneBedLogo> = emptyList(),
    /** The IDEX/IQEX zones of every mode a plate can print in, and the theme they are drawn in (imex_viz_theme). */
    val imexZones: List<SceneImexZone> = emptyList(),
    val imexTheme: ImexVizTheme = ImexVizTheme.STANDARD,
    /** The printer's toolhead collision volumes, which every plate shows; null for none. */
    val exclusionVolumes: SceneExclusionVolumes? = null,
    /** Bed3D::render_gravity_arrow(): the way the layers lean on a tilted plate; null for a level one. */
    val gravityUp: Vec3? = null,
) {
    /** Bed3D::update_model_offset(): the model's origin at the plate centre, below the texture. */
    val modelOffset = Vec3(buildVolume.center().x, buildVolume.center().y, BED_MODEL_Z.toDouble())

    /** The plate at z = 0, which the plate view frames (GLCanvas3D::zoom_to_plate). */
    val plateBox = Box3(Vec3(buildVolume.min.x, buildVolume.min.y, 0.0), Vec3(buildVolume.max.x, buildVolume.max.y, 0.0))

    /** Bed3D::Axes: the stem length, a tenth of the build volume's largest size. */
    val axisLength = 0.1 * buildVolume.maxSize()

    /** Bed3D's extended bounding box: the plate, its model and the end of the axes (calc_extended_bounding_box()). */
    val extendedBox = (
        model?.bounds?.let { bounds ->
            plateBox.merge(Box3(bounds.min + modelOffset, bounds.max + modelOffset))
        } ?: plateBox
        ).merge(Vec3(axisLength, axisLength, GROUND_Z + axisLength).let { Box3(it, it) })
}

internal class SceneObject(
    /** Position of the object in the list the view was given. */
    val index: Int,
    /** The mesh file, which identifies the object's geometry. */
    val key: String,
    val mesh: MeshData,
    val world: Affine3,
    val color: ColorRgba,
    /** Centre of the engine's bounding sphere in object coordinates, so it follows the object. */
    private val sphereCenter: Vec3,
    val sphereRadius: Double,
    /** ModelInstance::auto_drop: a manipulation rests the object on the plate. */
    val autoDrop: Boolean = true,
    /** ModelInstance::printable: an object that is not printed is drawn in OrcaSlicer's unprintable colour. */
    val printable: Boolean = true,
    /** GLVolume::is_transparent(): drawn after the opaque volumes, blended (GLVolumeCollection::render). */
    val transparent: Boolean = false,
    /**
     * The triangles painted with a filament, which lie on the object's own
     * surface: they are drawn with a depth bias so the paint wins over it.
     */
    val overlay: Boolean = false,
    /** GLGizmoSimplify's "Show wireframe": the edges of its triangles are drawn over it. */
    val wireframe: Boolean = false,
    /** GLVolume::partly_inside: the copy lies across the current plate's boundary. */
    val partlyInside: Boolean = false,
    /**
     * Drawn as an open painting tool draws the object it paints
     * (GLGizmoPainterBase::render_triangles): in its own colours, not the
     * selection's, with the overhangs the support tool highlights.
     */
    val paintedByTool: Boolean = false,
    /** GLVolume::is_modifier: a part that is not a model part (a modifier, a negative volume, a support blocker or enforcer). */
    val modifier: Boolean = false,
    /**
     * In the assembly view, how far the volume moves in the world for every
     * unit the explosion ratio grows (GLVolume::world_matrix()'s offsets).
     */
    val explosion: Vec3 = Vec3.ZERO,
    /** GLVolume::visible off: the assembly view's "Hide" draws the volume in MODEL_HIDDEN_COL. */
    val hidden: Boolean = false,
    /** Of painted triangles ([overlay]): the key of the volume whose surface they lie on, which they move with. */
    val paintedOn: String? = null,
) {
    val bounds = mesh.bounds.transformed(world)

    fun withWorld(world: Affine3) = SceneObject(
        index, key, mesh, world, color, sphereCenter, sphereRadius, autoDrop, printable, transparent, overlay, wireframe, partlyInside, paintedByTool, modifier,
        explosion, hidden, paintedOn,
    )

    fun withWireframe(wireframe: Boolean) = SceneObject(
        index, key, mesh, world, color, sphereCenter, sphereRadius, autoDrop, printable, transparent, overlay, wireframe, partlyInside, paintedByTool, modifier,
        explosion, hidden, paintedOn,
    )

    /**
     * GLCanvas3D::reload_scene()'s auto-generated belt purge prism
     * (belt_purge_tower_object): a real sliced object, drawn semi-transparent
     * in its filament's colour (force_transparent) so it reads as a purge tower
     * rather than a solid part.
     */
    fun asBeltPurgeTower() = SceneObject(
        index, key, mesh, world, color.copy(alpha = BELT_PURGE_TOWER_ALPHA), sphereCenter, sphereRadius, autoDrop, printable, true, overlay, wireframe,
        partlyInside, paintedByTool, modifier, explosion, hidden, paintedOn,
    )

    /** The object as the painting tool draws it, in [color]. */
    fun paintedByTool(color: ColorRgba) = SceneObject(
        index, key, mesh, world, color, sphereCenter, sphereRadius, autoDrop, printable, transparent, overlay, wireframe, partlyInside, true, modifier,
        explosion, hidden, paintedOn,
    )

    /**
     * The volume as the assembly view draws it: at [world] with an explosion
     * ratio of 1, spread by [explosion], and never across a plate's boundary.
     * "Hide" makes it [hidden], or [faint] where paint covers it, whose
     * colours GLVolume::render() keeps at the hidden alpha.
     */
    fun inAssembly(world: Affine3, explosion: Vec3, hidden: Boolean, faint: Boolean) = SceneObject(
        index, key, mesh, world, if (faint) color.copy(alpha = VolumeColors.HIDDEN.alpha) else color, sphereCenter, sphereRadius, autoDrop, printable,
        transparent || hidden || faint, overlay, wireframe, false, paintedByTool, modifier, explosion, hidden, paintedOn,
    )

    /** GLVolume::world_matrix() once the explosion ratio grew by [ratio]. */
    fun exploded(ratio: Double): SceneObject =
        if (ratio == 0.0 || explosion.isZero()) this else withWorld(world.withTranslation(world.translation() + explosion * ratio))

    /** The bounding sphere's centre in world coordinates. */
    fun sphereCenter(): Vec3 = world.transformPoint(sphereCenter)

    /** ModelObject::get_instance_min_z(): the lowest point of the mesh in world coordinates. */
    fun minZ(): Double {
        val row = world.linearRow(2)
        val offset = world.translation().z
        var lowest = Double.MAX_VALUE
        mesh.forEachOuterPoint { x, y, z ->
            val height = row.x * x + row.y * y + row.z * z + offset
            if (height < lowest) lowest = height
        }
        return lowest
    }

    /**
     * The nearest point where [ray] enters the mesh, in world coordinates,
     * as the scene raycaster finds the volume under the mouse.
     */
    /**
     * Whether a corner of the mesh, through [clip] (the camera's projection
     * times its view), falls inside [left]..[right] by [top]..[bottom] of a
     * viewport [width] by [height] pixels, counted from the top left.
     */
    fun hasCornerInside(clip: DoubleArray, width: Int, height: Int, left: Double, top: Double, right: Double, bottom: Double): Boolean {
        val m = Matrix4.multiply(clip, world.elements())
        mesh.forEachCorner { _, cornerX, cornerY, cornerZ ->
            val x = cornerX.toDouble()
            val y = cornerY.toDouble()
            val z = cornerZ.toDouble()
            val w = m[3] * x + m[7] * y + m[11] * z + m[15]
            if (w > 0.0) {
                val screenX = ((m[0] * x + m[4] * y + m[8] * z + m[12]) / w + 1.0) * 0.5 * width
                val screenY = height - ((m[1] * x + m[5] * y + m[9] * z + m[13]) / w + 1.0) * 0.5 * height
                if (screenX in left..right && screenY in top..bottom) return true
            }
        }
        return false
    }

    fun raycast(ray: Line3): Vec3? {
        val toObject = world.inverse()
        val origin = toObject.transformPoint(ray.a)
        val direction = toObject.transformPoint(ray.b) - origin
        val (nearest, _) = firstHit(origin, direction) ?: return null
        return world.transformPoint(origin + direction * nearest)
    }

    /**
     * The nearest triangle the ray from [origin] along [direction] enters ahead
     * of it, in the mesh's coordinates: the parameter along [direction] and the
     * triangle, the first of the triangles as near.
     */
    private fun firstHit(origin: Vec3, direction: Vec3): Pair<Double, Int>? {
        mesh.tree?.let { return it.firstHit(origin, direction) }
        var nearest = Double.MAX_VALUE
        var nearestTriangle = -1
        val vertices = mesh.vertices
        val stride = MeshFiles.FLOATS_PER_CORNER
        for (corner in 0 until mesh.cornerCount step 3) {
            val t = rayTriangle(
                origin,
                direction,
                vertexAt(vertices, corner * stride),
                vertexAt(vertices, (corner + 1) * stride),
                vertexAt(vertices, (corner + 2) * stride),
            ) ?: continue
            if (t < nearest) {
                nearest = t
                nearestTriangle = corner / 3
            }
        }
        return if (nearestTriangle < 0) null else nearest to nearestTriangle
    }

    /**
     * MeshRaycaster::unproject_on_mesh(): the nearest point where [ray] meets
     * the mesh above the bed (with [sinkingLimit]) and not [clipped], in world
     * coordinates; none when an odd number of such hits is left, the nearest
     * then being from inside the mesh. Hits as near as AABBMesh's are one.
     */
    fun unproject(ray: Line3, sinkingLimit: Boolean, clipped: (Vec3) -> Boolean): Vec3? {
        val toObject = world.inverse()
        val origin = toObject.transformPoint(ray.a)
        val direction = toObject.transformPoint(ray.b) - origin
        val hits = ArrayList<Double>()
        val tree = mesh.tree
        if (tree != null) {
            tree.allHits(origin, direction).toCollection(hits)
        } else {
            val vertices = mesh.vertices
            val stride = MeshFiles.FLOATS_PER_CORNER
            for (corner in 0 until mesh.cornerCount step 3) {
                rayTriangle(
                    origin,
                    direction,
                    vertexAt(vertices, corner * stride),
                    vertexAt(vertices, (corner + 1) * stride),
                    vertexAt(vertices, (corner + 2) * stride),
                )?.let(hits::add)
            }
        }
        hits.sort()
        val distinct = hits.filterIndexed { index, t -> index == 0 || t - hits[index - 1] >= HIT_EPSILON }
        val points = distinct.map { world.transformPoint(origin + direction * it) }
        val first = points.indexOfFirst { point -> (!sinkingLimit || point.z >= SINKING_Z_THRESHOLD) && !clipped(point) }
        if (first < 0 || (points.size - first) % 2 != 0) return null
        return points[first]
    }

    /**
     * The nearest point where [ray] enters the mesh and the normal of the
     * triangle there, in world coordinates (RaycastManager's hit, whose normal
     * is that of the triangle transformed into the world).
     */
    fun raycastHit(ray: Line3): Pair<Vec3, Vec3>? {
        val toObject = world.inverse()
        val origin = toObject.transformPoint(ray.a)
        val direction = toObject.transformPoint(ray.b) - origin
        val (nearest, triangle) = firstHit(origin, direction) ?: return null
        val stride = MeshFiles.FLOATS_PER_CORNER
        val v0 = vertexAt(mesh.vertices, triangle * 3 * stride)
        val v1 = vertexAt(mesh.vertices, (triangle * 3 + 1) * stride)
        val v2 = vertexAt(mesh.vertices, (triangle * 3 + 2) * stride)
        // NOTE: Anisotropic scale of transformation cause change of normal
        val w0 = world.transformPoint(v0)
        val normal = (world.transformPoint(v1) - w0).cross(world.transformPoint(v2) - w0).normalized()
        return world.transformPoint(origin + direction * nearest) to normal
    }

    /** The points of the mesh's convex hull in world coordinates, which CameraUtils::create_hull2d() projects. */
    fun worldPoints(): List<Vec3> {
        val points = ArrayList<Vec3>()
        mesh.forEachOuterPoint { x, y, z -> points += world.transformPoint(Vec3(x.toDouble(), y.toDouble(), z.toDouble())) }
        return points
    }

    private fun vertexAt(vertices: FloatBuffer, offset: Int) =
        Vec3(vertices.get(offset).toDouble(), vertices.get(offset + 1).toDouble(), vertices.get(offset + 2).toDouble())
}

/** Moller-Trumbore: the parameter along [direction] where the ray from [origin] enters the triangle, or null. */
internal fun rayTriangle(origin: Vec3, direction: Vec3, v0: Vec3, v1: Vec3, v2: Vec3): Double? {
    val e1 = v1 - v0
    val e2 = v2 - v0
    val p = direction.cross(e2)
    val determinant = e1.dot(p)
    if (determinant > -RAY_EPSILON && determinant < RAY_EPSILON) return null
    val inverse = 1.0 / determinant
    val t0 = origin - v0
    val u = t0.dot(p) * inverse
    if (u < 0.0 || u > 1.0) return null
    val q = t0.cross(e1)
    val v = direction.dot(q) * inverse
    if (v < 0.0 || u + v > 1.0) return null
    val t = e2.dot(q) * inverse
    return if (t > 0.0) t else null
}

private const val RAY_EPSILON = 1e-12

/** How OrcaSlicer colours a volume for rendering (3DScene.cpp). */
internal object VolumeColors {
    private const val FULLY_TRANSPARENT_MATERIAL_THRESHOLD = 0.1f
    private const val FULL_BLACK_THRESHOLD = 0.2f

    /** GLVolume::MODEL_HIDDEN_COL, which the assembly view's "Hide" draws a volume in. */
    val HIDDEN = ColorRgba(0f, 0f, 0f, 0.3f)

    /** GLVolume::UNPRINTABLE_COLOR, which an object that is not printed is drawn in. */
    private val UNPRINTABLE = ColorRgba(0f, 0f, 0f, 0.5f)

    /** The colours of the parts of an object (GLVolume of 3DScene.cpp). */
    private val MODEL_MODIFIER = ColorRgba(1f, 1f, 0f, 0.6f)
    private val MODEL_NEGATIVE = ColorRgba(0.3f, 0.3f, 0.3f, 0.4f)
    private val SUPPORT_ENFORCER = ColorRgba(0.3f, 0.3f, 1f, 0.4f)
    private val SUPPORT_BLOCKER = ColorRgba(1f, 0.3f, 0.3f, 0.4f)

    // Precise Seam modifier colors. Center, Left and Right are deliberately close shades of one orange:
    // all three are strong modifiers, and distinct hues per mode would turn the scene into a rainbow.
    // The object list icons tell the modes apart.
    private val PRECISE_SEAM_CENTER = ColorRgba(1.0f, 0.627f, 0.082f, 0.6f) // FFA015 - orange
    private val PRECISE_SEAM_LEFT = ColorRgba(1.0f, 0.753f, 0.0f, 0.6f) // FFC000 - golden
    private val PRECISE_SEAM_RIGHT = ColorRgba(1.0f, 0.514f, 0.0f, 0.6f) // FF8300 - dark orange
    private val PRECISE_SEAM_ENFORCED = ColorRgba(0.412f, 0.820f, 0.412f, 0.6f) // 69D169 - green
    private val PRECISE_SEAM_NEUTRAL = ColorRgba(0.655f, 0.655f, 0.655f, 0.6f) // A7A7A7 - gray
    private val PRECISE_SEAM_BLOCKED = ColorRgba(0.820f, 0.412f, 0.412f, 0.6f) // D16969 - red

    /** color_from_model_volume(): a part prints in the filament's colour, the others in their own. */
    fun of(type: VolumeType, color: ColorRgba): ColorRgba = when (type) {
        VolumeType.PART -> color
        VolumeType.NEGATIVE -> MODEL_NEGATIVE
        VolumeType.MODIFIER -> MODEL_MODIFIER
        VolumeType.SUPPORT_BLOCKER -> SUPPORT_BLOCKER
        VolumeType.SUPPORT_ENFORCER -> SUPPORT_ENFORCER
        VolumeType.PRECISE_SEAM_CENTER -> PRECISE_SEAM_CENTER
        VolumeType.PRECISE_SEAM_LEFT -> PRECISE_SEAM_LEFT
        VolumeType.PRECISE_SEAM_RIGHT -> PRECISE_SEAM_RIGHT
        VolumeType.PRECISE_SEAM_ENFORCED -> PRECISE_SEAM_ENFORCED
        VolumeType.PRECISE_SEAM_NEUTRAL -> PRECISE_SEAM_NEUTRAL
        VolumeType.PRECISE_SEAM_BLOCKED -> PRECISE_SEAM_BLOCKED
    }

    /** GLVolume::set_render_color(): the filament colour, brightened when selected. */
    fun render(color: ColorRgba, selected: Boolean, printable: Boolean = true): ColorRgba {
        if (!printable) {
            return if (selected) brighten(UNPRINTABLE) else UNPRINTABLE
        }
        val base = adjustForRendering(color)
        return if (selected) brighten(base) else base
    }

    /**
     * adjust_color_for_rendering(): a clear colour keeps its hue, at the least
     * opacity that still shows it; black is lifted so that the shading shows,
     * the more the more translucent, as a dark translucent surface shows
     * nothing through itself.
     */
    fun adjustForRendering(color: ColorRgba): ColorRgba {
        val alpha = maxOf(color.alpha, FULLY_TRANSPARENT_MATERIAL_THRESHOLD)
        if (color.red < FULL_BLACK_THRESHOLD && color.green < FULL_BLACK_THRESHOLD && color.blue < FULL_BLACK_THRESHOLD) {
            val grey = FULL_BLACK_THRESHOLD + 0.3f * (1f - alpha)
            return ColorRgba(grey, grey, grey, alpha)
        }
        return ColorRgba(color.red, color.green, color.blue, alpha)
    }

    /**
     * GLVolumeCollection::render()'s translucent_filament: a visible model
     * part whose filament colour is partly transparent, which the transparent
     * pass draws as its print would show, in premultiplied colour.
     */
    fun translucentFilament(sceneObject: SceneObject): Boolean =
        !sceneObject.hidden && !sceneObject.modifier && !sceneObject.overlay && sceneObject.color.alpha < 1f

    /** GLVolume::brighten_color(): lightness raised by 0.25 in HSL. */
    fun brighten(color: ColorRgba): ColorRgba {
        val r = color.red
        val g = color.green
        val b = color.blue
        val max = maxOf(r, g, b)
        val min = minOf(r, g, b)
        val lightness = (max + min) / 2f
        var hue = 0f
        var saturation = 0f
        if (max != min) {
            val delta = max - min
            saturation = if (lightness > 0.5f) delta / (2f - max - min) else delta / (max + min)
            hue = when (max) {
                r -> (g - b) / delta + (if (g < b) 6f else 0f)
                g -> (b - r) / delta + 2f
                else -> (r - g) / delta + 4f
            } / 6f
        }
        val l = minOf(lightness + 0.25f, 1f)
        if (saturation == 0f) return ColorRgba(l, l, l, color.alpha)
        val q = if (l < 0.5f) l * (1f + saturation) else l + saturation - l * saturation
        val p = 2f * l - q
        return ColorRgba(hueToRgb(p, q, hue + 1f / 3f), hueToRgb(p, q, hue), hueToRgb(p, q, hue - 1f / 3f), color.alpha)
    }

    private fun hueToRgb(p: Float, q: Float, hue: Float): Float {
        var t = hue
        if (t < 0f) t += 1f
        if (t > 1f) t -= 1f
        return when {
            t < 1f / 6f -> p + (q - p) * 6f * t
            t < 1f / 2f -> q
            t < 2f / 3f -> p + (q - p) * (2f / 3f - t) * 6f
            else -> p
        }
    }
}

/**
 * Meshes already read, by file: moving an object changes its placement, not
 * its mesh. With [hulls], large meshes come with their convex hulls, which the
 * plate view measures them with.
 */
internal class MeshCache(private val hulls: Boolean = false) {
    private val meshes = ConcurrentHashMap<String, MeshData>()

    /** The realistic view's smooth normals; another value reads every mesh again. */
    @Volatile
    var smoothNormals = false
        set(value) {
            if (field != value) meshes.clear()
            field = value
        }

    operator fun get(path: String): MeshData = meshes.getOrPut(path) { MeshFiles.read(File(path), smoothNormals, hulls) }

    /** Forgets the meshes of objects no longer in the scene. */
    fun retain(paths: Set<String>) {
        meshes.keys.retainAll(paths)
    }
}

/** Reads what the engine wrote for the 3D view. Runs off the main thread. */
internal object SceneLoader {
    fun loadBed(plate: PlateDescription, smoothNormals: Boolean = false): SceneBed {
        val geometry = plate.geometry
        // A picture two plate types share is read once.
        val logoImages = HashMap<String, TextureImage?>()
        return SceneBed(
            plateTriangles = texturedTriangles(geometry.plateTriangles),
            excludeTriangles = flatPoints(geometry.excludeTriangles, GROUND_Z),
            thinGridLines = flatPoints(geometry.thinGridLines, GROUND_Z_GRIDLINE),
            boldGridLines = flatPoints(geometry.boldGridLines, GROUND_Z_GRIDLINE),
            model = geometry.bedModel?.let { MeshFiles.read(File(it.value), smoothNormals) },
            texture = geometry.bedTexture?.let { decodeTexture(File(it.value)) },
            buildVolume = Box3.of(geometry.printableArea.map { Vec3(it.x, it.y, 0.0) })
                .let { Box3(it.min, Vec3(it.max.x, it.max.y, geometry.printableHeight)) },
            shape = geometry.buildVolumeShape,
            circle = geometry.circle,
            printableArea = geometry.printableArea,
            defaultBed = geometry.defaultBed,
            logos = geometry.bedLogos.mapNotNull { logo ->
                // TexturePart::update_buffer(): the rectangle, mapped as init_model_from_poly() maps it.
                val corners = listOf(
                    Point2(logo.x, logo.y),
                    Point2(logo.x + logo.width, logo.y),
                    Point2(logo.x + logo.width, logo.y + logo.height),
                    Point2(logo.x, logo.y + logo.height),
                )
                val triangles = listOf(corners[0], corners[1], corners[2], corners[0], corners[2], corners[3])
                logoImages.getOrPut(logo.texture.value) { decodeTexture(File(logo.texture.value)) }
                    ?.let { SceneBedLogo(logo.kind, logo.bedType, it, texturedTriangles(triangles)) }
            },
            imexZones = geometry.imexZones.map { zone -> SceneImexZone(zone.mode, zone.kind, flatPoints(zone.triangles, GROUND_Z)) },
            imexTheme = geometry.imexTheme,
            exclusionVolumes = geometry.exclusionVolumes.takeIf { it.isNotEmpty() }?.let { volumes ->
                SceneExclusionVolumes(
                    // init_model_from_polygons() of the floor regions at GROUND_Z + 0.01, the
                    // border regions at GROUND_Z + 0.018, and the nozzles' borders at GROUND_Z + 0.026.
                    floor = flatPoints(volumes.filter(ExclusionVolume::floor).flatMap(ExclusionVolume::cap), GROUND_Z + 0.01f),
                    ribbons = flatPoints(volumes.flatMap(ExclusionVolume::ribbon), GROUND_Z + 0.018f),
                    owners = volumes.filter { it.ownerBorder.isNotEmpty() }.map { it.extruder to flatPoints(it.ownerBorder, GROUND_Z + 0.026f) },
                    volumes = volumes,
                )
            },
            gravityUp = geometry.gravityUp?.let { Vec3(it.x, it.y, it.z) },
        )
    }

    /**
     * One copy of an object as the scene draws it: the object's mesh with the
     * copy's transformation, which every copy of an object shares
     * (ModelObject::instances).
     */
    /** One part of an object as the scene draws it: its mesh, inside the copy. */
    fun loadPart(index: Int, part: ObjectPart, instance: PlateInstance, color: ColorRgba, meshes: MeshCache): SceneObject {
        val world = Affine3(instance.inspection.placement.columns.toDoubleArray()) * Affine3(part.placement.columns.toDoubleArray())
        val mesh = meshes[part.mesh.value]
        return SceneObject(
            index = index,
            key = part.mesh.value,
            mesh = mesh,
            world = world,
            color = VolumeColors.of(part.type, color),
            sphereCenter = mesh.bounds.center(),
            sphereRadius = 0.5 * mesh.bounds.maxSize(),
            autoDrop = instance.autoDrop,
            printable = instance.printable,
            partlyInside = instance.inspection.fit == BuildVolumeFit.PARTLY_OUTSIDE,
            modifier = part.type != VolumeType.PART,
        )
    }

    fun loadObject(index: Int, plateObject: PlateObject, instance: PlateInstance, color: ColorRgba, meshes: MeshCache): SceneObject {
        val inspection = instance.inspection
        val world = Affine3(inspection.placement.columns.toDoubleArray())
        val sphere = inspection.boundingSphere
        return SceneObject(
            index = index,
            key = inspection.mesh.value,
            mesh = meshes[inspection.mesh.value],
            world = world,
            color = color,
            sphereCenter = world.inverse().transformPoint(Vec3(sphere.center.x, sphere.center.y, sphere.center.z)),
            sphereRadius = sphere.radius,
            autoDrop = instance.autoDrop,
            printable = instance.printable,
            partlyInside = inspection.fit == BuildVolumeFit.PARTLY_OUTSIDE,
        )
    }

    /**
     * The triangles of an object painted with one filament
     * (GLGizmoMmuSegmentation): the engine writes them as a mesh of their own,
     * which the view draws over the object in that filament's colour.
     */
    fun loadPaintedMesh(
        index: Int,
        painted: PaintedMesh,
        instance: PlateInstance,
        color: ColorRgba,
        meshes: MeshCache,
        /** The part the triangles lie on; null for the object's own mesh. */
        part: ObjectPart? = null,
    ): SceneObject {
        val placement = Affine3(instance.inspection.placement.columns.toDoubleArray())
        val world = part?.let { placement * Affine3(it.placement.columns.toDoubleArray()) } ?: placement
        val mesh = meshes[painted.mesh.value]
        return SceneObject(
            index = index,
            key = painted.mesh.value,
            mesh = mesh,
            world = world,
            color = color,
            sphereCenter = mesh.bounds.center(),
            sphereRadius = 0.5 * mesh.bounds.maxSize(),
            autoDrop = instance.autoDrop,
            printable = instance.printable,
            overlay = true,
            partlyInside = instance.inspection.fit == BuildVolumeFit.PARTLY_OUTSIDE,
            paintedOn = part?.mesh?.value ?: instance.inspection.mesh.value,
        )
    }

    /**
     * GLVolumeCollection::load_wipe_tower_preview(): the tower is a box as wide
     * and deep as the engine reports, standing on the plate at its front left
     * corner, turned by wipe_tower_rotation_angle and drawn half transparent.
     * The desktop app stripes it with the colour of every filament printed on
     * the plate; one volume takes the colour of the first, since the scene
     * moves a volume as a whole.
     */
    /**
     * The wipe tower's volumes, which move together. GLVolumeCollection::
     * load_wipe_tower_preview(): before the plate is sliced, a box as deep as
     * the tower in a stripe per filament the plate prints with, front to
     * back, each in its filament's colour (the first's for a filament without
     * one); load_real_wipe_tower_preview(): once it is sliced, the tower the
     * slice built, with its ribs and brim, in the first filament's colour.
     */
    fun loadWipeTower(
        tower: WipeTower,
        colors: List<ColorRgba>,
        built: ScenePath? = null,
        origin: Point2 = Point2(0.0, 0.0),
        smoothNormals: Boolean = false,
    ): List<SceneObject> {
        if (built == null && tower.depth < WIPE_TOWER_MIN_DEPTH) return emptyList()
        val height = if (tower.height == 0.0) WIPE_TOWER_MIN_HEIGHT else tower.height
        val world = Affine3.assemble(
            Vec3(tower.x + origin.x, tower.y + origin.y, 0.0),
            Vec3(0.0, 0.0, Math.toRadians(tower.rotation)),
            Vec3(1.0, 1.0, 1.0),
        )
        val colorOf = { filament: Int -> colors.getOrNull(filament - 1) ?: colors.firstOrNull() ?: WIPE_TOWER_FALLBACK }
        val volume = { key: String, mesh: MeshData, color: ColorRgba ->
            SceneObject(
                index = WIPE_TOWER_INDEX,
                key = key,
                mesh = mesh,
                world = world,
                color = color.copy(alpha = WIPE_TOWER_ALPHA),
                sphereCenter = mesh.bounds.center(),
                sphereRadius = 0.5 * mesh.bounds.maxSize(),
                transparent = true,
            )
        }
        built?.let { runCatching { MeshFiles.read(File(it.value), smoothNormals) }.getOrNull() }?.let { mesh ->
            return listOf(volume(built.value, mesh, colorOf(tower.filaments.firstOrNull() ?: 1)))
        }
        val stripes = tower.filaments.size
        return tower.filaments.mapIndexed { stripe, filament ->
            val depth = tower.depth / stripes
            val mesh = MeshFiles.fromIndexed(boxPositions(tower.width, depth, height, front = tower.depth * stripe / stripes), BOX_TRIANGLES, smoothNormals)
            volume("wipe-tower:${tower.width}:${tower.depth}:$height:$stripe/$stripes", mesh, colorOf(filament))
        }
    }

    /** make_cube(): a box standing at the origin, or moved back by [front]. */
    private fun boxPositions(width: Double, depth: Double, height: Double, front: Double = 0.0): FloatArray {
        val x = width.toFloat()
        val y0 = front.toFloat()
        val y1 = (front + depth).toFloat()
        val z = height.toFloat()
        return floatArrayOf(
            0f, y0, 0f, x, y0, 0f, x, y1, 0f, 0f, y1, 0f,
            0f, y0, z, x, y0, z, x, y1, z, 0f, y1, z,
        )
    }

    private fun flatPoints(points: List<Point2>, z: Float): FloatBuffer =
        GlVertexArray.floatBuffer(FloatArray(points.size * 3) { index ->
            val point = points[index / 3]
            when (index % 3) {
                0 -> point.x.toFloat()
                1 -> point.y.toFloat()
                else -> z
            }
        })

    /**
     * init_model_from_poly() in 3DBed.cpp: texture coordinates span the
     * triangles' bounding box, with v running downwards so the texture's top
     * row lies at the back of the plate.
     */
    private fun texturedTriangles(points: List<Point2>): FloatBuffer {
        if (points.isEmpty()) return GlVertexArray.floatBuffer(FloatArray(0))
        val minX = points.minOf { it.x }
        val minY = points.minOf { it.y }
        val sizeX = points.maxOf { it.x } - minX
        val sizeY = points.maxOf { it.y } - minY
        if (sizeX <= 0.0 || sizeY <= 0.0) return GlVertexArray.floatBuffer(FloatArray(0))
        return GlVertexArray.floatBuffer(FloatArray(points.size * 5) { index ->
            val point = points[index / 5]
            when (index % 5) {
                0 -> point.x.toFloat()
                1 -> point.y.toFloat()
                2 -> LOGO_Z
                3 -> ((point.x - minX) / sizeX).toFloat()
                else -> (-(point.y - minY) / sizeY).toFloat()
            }
        })
    }

    /** Decodes without premultiplying: OrcaSlicer's printbed shader blends straight alpha. */
    private fun decodeTexture(file: File): TextureImage? {
        val options = BitmapFactory.Options().apply {
            inPremultiplied = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = BitmapFactory.decodeFile(file.absolutePath, options) ?: return null
        return try {
            val rgba = ByteBuffer.allocateDirect(bitmap.byteCount).order(ByteOrder.nativeOrder())
            bitmap.copyPixelsToBuffer(rgba)
            rgba.flip()
            TextureImage(bitmap.width, bitmap.height, rgba)
        } finally {
            bitmap.recycle()
        }
    }
}

/** Model.hpp: a volume this far below the plate counts as sinking. */
private const val SINKING_Z_THRESHOLD = -0.001

/** AABBMesh::query_ray_hits(): hits closer than this along the ray are the same. */
private const val HIT_EPSILON = 1e-9
