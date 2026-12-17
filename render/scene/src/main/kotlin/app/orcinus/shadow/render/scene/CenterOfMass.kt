package app.orcinus.shadow.render.scene

import app.orcinus.shadow.core.model.CenterOfMassDetails
import app.orcinus.shadow.core.model.CenterOfMassKind
import app.orcinus.shadow.core.model.ColorRgba
import app.orcinus.shadow.core.model.GcodeCenterOfMass
import app.orcinus.shadow.core.model.MassSum
import app.orcinus.shadow.core.model.ObjectMass
import app.orcinus.shadow.core.model.SolidMass
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.render.scene.math.Affine3
import app.orcinus.shadow.render.scene.math.Box3
import app.orcinus.shadow.render.scene.math.Vec3
import kotlin.math.abs
import kotlin.math.hypot

/**
 * One copy's share of GLCanvas3D::CenterOfMass::model_markers(): the copy at
 * [index] of the scene, its object's own mesh ([objectKey]), whose volume
 * stands at the copy's transformation as it is now, also while a finger drags
 * it, the meshes of its model parts ([partKeys]), whose boxes the object's
 * size shows, what its object weighs in its own coordinates, and the plate it
 * stands on (PartPlateList::find_instance()), null for none.
 */
internal class SceneCopyMass(
    val index: Int,
    val objectKey: String,
    val partKeys: Set<String>,
    val mass: ObjectMass,
    val plate: Int?,
)

/** CenterOfMass::Marker: a marker's mass and the box of what it stands for, and of an object, whether it is an assembly. */
internal class CenterOfMassMarker(val sum: MassSum, val box: Box3?, val assembly: Boolean = false) {
    val center: Vec3 get() = Vec3(sum.moment.x / sum.mass, sum.moment.y / sum.mass, sum.moment.z / sum.mass)
}

/** CenterOfMass::Markers: the plates', each copy's, its supports' and each body of an assembly's, in [CenterOfMassKind]'s order. */
internal typealias CenterOfMassMarkers = List<List<CenterOfMassMarker>>

/**
 * The marker [index] of [kind] a click picked (CenterOfMass::Pick), with the
 * number of its kind then, in the [set] of the finished print (0) or, in the
 * preview, of what is printed up to the top layer shown (1).
 */
internal data class CenterOfMassPick(val set: Int, val kind: CenterOfMassKind, val index: Int, val count: Int)

/** What the view shows of a picked marker: its details and where its window stands, in pixels from the view's top left. */
internal data class CenterOfMassShown(val details: CenterOfMassDetails, val x: Float, val y: Float)

internal object CenterOfMass {
    /**
     * marker_radii: on screen, of the plates, the objects, the supports and
     * the bodies, each smaller than the one before, so that markers at one
     * place still show; in desktop pixels, which the view scales as the canvas
     * toolbar scales for the display (marker_scale()).
     */
    val MARKER_RADII = doubleArrayOf(9.0, 7.0, 6.0, 5.0)

    /** render(): the marker's two colours of alternating octants, by kind. */
    val COLORS = listOf(
        listOf(ColorRgba(0.1f, 0.1f, 0.1f, 1f), ColorRgba(1f, 1f, 1f, 1f)),
        listOf(ColorRgba(0x5A / 255f, 0x9B / 255f, 0xD4 / 255f, 1f), ColorRgba(1f, 1f, 1f, 1f)),
        listOf(ColorRgba(0f, 0.6f, 0f, 1f), ColorRgba(0.1f, 0.1f, 0.1f, 1f)),
        listOf(ColorRgba(0.7f, 0f, 0f, 1f), ColorRgba(1f, 1f, 0f, 1f)),
    )

    /** render(): the markers' emission. */
    const val EMISSION = 0.1f

    /**
     * model_markers(): a marker for every copy that weighs anything, and for
     * every plate a copy stands on, of what is on it; and for every body of a
     * copy of an assembly of several bodies. The copies stand as their
     * [volumes] stand now.
     */
    fun modelMarkers(copies: List<SceneCopyMass>, volumes: List<SceneObject>): CenterOfMassMarkers {
        val objects = ArrayList<CenterOfMassMarker>()
        val bodies = ArrayList<CenterOfMassMarker>()
        // One per plate, of the instances on it.
        val plates = sortedMapOf<Int, Pair<MassSum, Box3?>>()
        val byCopy = volumes.filterNot(SceneObject::overlay).groupBy(SceneObject::index)
        for (copy in copies) {
            val own = byCopy[copy.index].orEmpty()
            val instance = own.firstOrNull { it.key == copy.objectKey }?.world ?: continue
            // The box of its parts, which the object's size shows.
            // GLVolume::transformed_convex_hull_bounding_box() of each.
            val box = own.filter { it.key in copy.partKeys }.mapNotNull { it.worldPoints().takeIf(List<Vec3>::isNotEmpty)?.let(Box3::of) }.reduceOrNull(Box3::merge)
            var sum = MassSum()
            if (copy.mass.assembly) {
                val parts = copy.mass.solids.filter { it.mass > 0.0 }.map { body -> CenterOfMassMarker(body.sumIn(instance), body.boundingBox(instance)) }
                parts.forEach { sum += it.sum }
                if (parts.size > 1) bodies += parts
            } else {
                // The parts the object info's volume sums.
                copy.mass.solids.forEach { sum += it.sumIn(instance) }
            }
            if (sum.mass > 0.0) {
                copy.plate?.let { plate ->
                    val (plateSum, plateBox) = plates[plate] ?: (MassSum() to null)
                    plates[plate] = (plateSum + sum) to listOfNotNull(plateBox, box).reduceOrNull(Box3::merge)
                }
                objects += CenterOfMassMarker(sum, box, copy.mass.assembly)
            }
        }
        return listOf(plates.values.map { (sum, box) -> CenterOfMassMarker(sum, box) }, objects, emptyList(), bodies)
    }

    /**
     * render() in the preview: the markers of the finished print, and while the
     * top layer shown is not the last, of what is printed up to it, of the
     * plate, every object instance, its supports and every body.
     */
    fun gcodeMarkers(view: GcodeCenterOfMass): List<CenterOfMassMarkers> {
        val printing = view.topLayer + 1 < view.layerCount
        val sets = List(2) { List(CenterOfMassKind.entries.size) { ArrayList<CenterOfMassMarker>() } }
        for (mass in view.masses) {
            val min = mass.boxMin
            val max = mass.boxMax
            val box = if (min != null && max != null) Box3(Vec3(min.x, min.y, min.z), Vec3(max.x, max.y, max.z)) else null
            val total = mass.total()
            if (total.mass > 0.0) sets[0][mass.kind.ordinal] += CenterOfMassMarker(total, box, mass.assembly)
            if (printing && mass.printedUpToLayer.isNotEmpty()) {
                val sum = mass.printedUpToLayer[minOf(view.topLayer, mass.printedUpToLayer.size - 1).coerceAtLeast(0)]
                if (sum.mass > 0.0) sets[1][mass.kind.ordinal] += CenterOfMassMarker(sum, box, mass.assembly)
            }
        }
        return sets
    }

    /**
     * on_left_down(): the marker whose disc on the screen holds the point, in
     * the order they cover each other, what is printed so far over the
     * finished print, smaller kinds over larger ones; [project]
     * puts a point of the world on the screen and [radius] is a kind's radius in
     * the world. A finger, wider than a mouse pointer, takes a marker [slop]
     * pixels off its disc too when none holds the point.
     */
    fun pick(
        sets: List<CenterOfMassMarkers>,
        x: Double,
        y: Double,
        slop: Double,
        right: Vec3,
        radius: (CenterOfMassKind) -> Double,
        project: (Vec3) -> Pair<Double, Double>?,
    ): CenterOfMassPick? {
        for (reach in listOf(0.0, slop).distinct()) {
            for (set in sets.indices.reversed()) {
                for (kind in CenterOfMassKind.entries.reversed()) {
                    val ofKind = sets[set].getOrNull(kind.ordinal).orEmpty()
                    for ((index, marker) in ofKind.withIndex()) {
                        val center = marker.center
                        val screen = project(center) ?: continue
                        val end = project(center + right * radius(kind)) ?: continue
                        val disc = hypot(end.first - screen.first, end.second - screen.second)
                        if (hypot(screen.first - x, screen.second - y) <= disc + reach) return CenterOfMassPick(set, kind, index, ofKind.size)
                    }
                }
            }
        }
        return null
    }

    /**
     * render_details() of a marker: what its window shows; in the preview
     * ([gcode]), whether the marker is of the finished print or of what is
     * printed up to the top layer shown.
     */
    fun details(pick: CenterOfMassPick, marker: CenterOfMassMarker, gcode: GcodeCenterOfMass?) = CenterOfMassDetails(
        kind = pick.kind,
        assembly = marker.assembly,
        sum = marker.sum,
        boxMin = marker.box?.min?.let { Vector3(it.x, it.y, it.z) },
        boxMax = marker.box?.max?.let { Vector3(it.x, it.y, it.z) },
        preview = gcode != null,
        printedUpToLayer = gcode?.takeIf { pick.set == 1 }?.let { it.topLayer + 1 },
    )

    /**
     * render(): smooth_sphere(32, 1) split into its two sets of alternating
     * octants; a resolution divisible by 4 puts every triangle within one
     * octant. The corners keep the sphere's normals.
     */
    fun octants(): List<MeshData> {
        val sphere = smoothSphere(32, 1f)
        val corners = ArrayList<FloatArray>(sphere.cornerCount)
        val stride = MeshFiles.FLOATS_PER_CORNER
        val source = sphere.vertices.duplicate()
        repeat(sphere.cornerCount) { corner ->
            corners += FloatArray(stride).also { source.position(corner * stride); source.get(it) }
        }
        val split = listOf(ArrayList<FloatArray>(), ArrayList<FloatArray>())
        for (triangle in 0 until sphere.cornerCount / 3) {
            val three = (0 until 3).map { corners[triangle * 3 + it] }
            val cx = three.sumOf { it[0].toDouble() }
            val cy = three.sumOf { it[1].toDouble() }
            val cz = three.sumOf { it[2].toDouble() }
            split[if (cx * cy * cz > 0.0) 0 else 1] += three
        }
        return split.map { octant ->
            val vertices = nativeBuffer(octant.size * stride * Float.SIZE_BYTES).asFloatBuffer()
            octant.forEach(vertices::put)
            vertices.flip()
            MeshData(vertices, octant.size, sphere.bounds)
        }
    }
}

/** MassProperties::transformed() and mass_sum(): the sums the solid adds to a marker once [trafo] places it. */
internal fun SolidMass.sumIn(trafo: Affine3): MassSum {
    // Under an affine map, which scales mass and volume by its determinant.
    val l = Array(3) { row -> DoubleArray(3) { column -> trafo[row, column] } }
    val scale = abs(
        l[0][0] * (l[1][1] * l[2][2] - l[1][2] * l[2][1]) - l[0][1] * (l[1][0] * l[2][2] - l[1][2] * l[2][0]) +
            l[0][2] * (l[1][0] * l[2][1] - l[1][1] * l[2][0]),
    )
    val weight = mass * scale
    val placed = trafo.transformPoint(Vec3(center.x, center.y, center.z))
    val c = doubleArrayOf(placed.x, placed.y, placed.z)
    // linear * spread * linear^T, then the second moments about the origin, mass (spread + center center^T).
    val ls = Array(3) { row -> DoubleArray(3) { column -> (0 until 3).sumOf { k -> l[row][k] * spread[k * 3 + column] } } }
    val second = Array(3) { row ->
        DoubleArray(3) { column -> weight * ((0 until 3).sumOf { k -> ls[row][k] * l[column][k] } + c[row] * c[column]) }
    }
    return MassSum(
        mass = weight,
        volume = volume * scale,
        moment = Vector3(weight * placed.x, weight * placed.y, weight * placed.z),
        second = Vector3(second[0][0], second[1][1], second[2][2]),
        cross = Vector3(second[0][1], second[0][2], second[1][2]),
    )
}

/** SolidBody::bounding_box(): its box once transformed, tight for a transformation that rotates about z only. */
internal fun SolidMass.boundingBox(trafo: Affine3): Box3? =
    hull.flatMap { point -> listOf(zMin, zMax).map { z -> trafo.transformPoint(Vec3(point.x, point.y, z)) } }.takeIf { it.isNotEmpty() }?.let(Box3::of)
