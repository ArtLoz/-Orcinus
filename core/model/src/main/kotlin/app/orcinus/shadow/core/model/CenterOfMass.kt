package app.orcinus.shadow.core.model

/**
 * A solid the center of mass markers weigh: MassProperties (TriangleMesh.hpp)
 * weighed with its filament's density, mass in mg and volume in mm³, the
 * center, and the [spread] row by row, the mean over the mass of
 * (x - center)(x - center)^T. A connected body of an assembly (SolidBody of
 * ConnectedBodies.hpp) also has its outline seen from above as a convex
 * [hull] and the height it spans, from [zMin] to [zMax], which box it
 * (SolidBody::bounding_box()); a part's mesh has neither.
 */
data class SolidMass(
    val mass: Double,
    val volume: Double,
    val center: Vector3,
    val spread: List<Double>,
    val hull: List<Point2> = emptyList(),
    val zMin: Double = 0.0,
    val zMax: Double = 0.0,
)

/**
 * GLCanvas3D::CenterOfMass::model_markers() of an object in its own
 * coordinates: whether it is an [assembly] (several model parts, or one with
 * negative volumes) and its [solids], its one part's mesh or the bodies of an
 * assembly that weigh anything, which a copy's markers carry by its
 * transformation.
 */
data class ObjectMass(val assembly: Boolean, val solids: List<SolidMass>)

/**
 * GCodeProcessorResult::ObjectMass::Sum: the mass in mg and volume in mm³ a
 * marker stands for, the sum of m x, and of m x², m y², m z² ([second]) and
 * of m x y, m x z, m y z ([cross]).
 */
data class MassSum(
    val mass: Double = 0.0,
    val volume: Double = 0.0,
    val moment: Vector3 = Vector3(0.0, 0.0, 0.0),
    val second: Vector3 = Vector3(0.0, 0.0, 0.0),
    val cross: Vector3 = Vector3(0.0, 0.0, 0.0),
) {
    /** Sum::add() */
    operator fun plus(other: MassSum) = MassSum(
        mass + other.mass,
        volume + other.volume,
        Vector3(moment.x + other.moment.x, moment.y + other.moment.y, moment.z + other.moment.z),
        Vector3(second.x + other.second.x, second.y + other.second.y, second.z + other.second.z),
        Vector3(cross.x + other.cross.x, cross.y + other.cross.y, cross.z + other.cross.z),
    )

    /** Marker::center() */
    val center: Vector3 get() = Vector3(moment.x / mass, moment.y / mass, moment.z / mass)

    /**
     * render_details(): the moments of inertia about the axes through the
     * center, from how far the mass spreads along the two others.
     */
    fun inertia(): Vector3 {
        val c = center
        val sx = (second.x / mass - c.x * c.x).coerceAtLeast(0.0)
        val sy = (second.y / mass - c.y * c.y).coerceAtLeast(0.0)
        val sz = (second.z / mass - c.z * c.z).coerceAtLeast(0.0)
        return Vector3(mass * (sy + sz), mass * (sx + sz), mass * (sx + sy))
    }
}

/** CenterOfMass::MarkerKind, in its order: what a marker stands for. */
enum class CenterOfMassKind { PLATE, OBJECT, SUPPORT, BODY }

/**
 * What CenterOfMass::render_details() shows of the marker a click picked:
 * its [kind], whether an object's is of an [assembly], its [sum], and the
 * box of what it stands for, null for none; in the [preview], whether it is
 * of the finished print or of what is printed up to a layer
 * ([printedUpToLayer], counted from 1).
 */
data class CenterOfMassDetails(
    val kind: CenterOfMassKind,
    val assembly: Boolean,
    val sum: MassSum,
    val boxMin: Vector3?,
    val boxMax: Vector3?,
    val preview: Boolean = false,
    val printedUpToLayer: Int? = null,
)

/**
 * The canvas's center of mass markers while "Center of mass" shows them
 * (GLCanvas3D::CenterOfMass): what every object weighs, by its mesh, and the
 * plate every copy stands on (PartPlateList::find_instance()), by the copy.
 */
data class CenterOfMassView(val objects: Map<ScenePath, ObjectMass>, val plates: Map<PlateInstanceId, Int>)

/**
 * GCodeProcessorResult::ObjectMass of the G-code the preview shows: what is
 * printed up to each layer id, from the first, of the plate, an object
 * instance, its supports or a connected body of an assembly, the box it
 * fills, null for none, and of an object whether it is an assembly.
 */
data class PrintedMass(
    val kind: CenterOfMassKind,
    val printedUpToLayer: List<MassSum>,
    val boxMin: Vector3?,
    val boxMax: Vector3?,
    val assembly: Boolean = false,
) {
    /** ObjectMass::total(): the finished print's. */
    fun total(): MassSum = printedUpToLayer.lastOrNull() ?: MassSum()
}

/**
 * The preview's center of mass markers (CenterOfMass::render() of the
 * preview): the G-code's [masses], the top layer the slider shows
 * (GCodeViewer::get_layers_z_range()[1]) and how many layers there are.
 */
data class GcodeCenterOfMass(val masses: List<PrintedMass>, val topLayer: Int, val layerCount: Int)
