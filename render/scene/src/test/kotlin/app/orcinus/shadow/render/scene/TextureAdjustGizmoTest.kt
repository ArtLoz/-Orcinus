package app.orcinus.shadow.render.scene

import app.orcinus.shadow.core.model.Transform3
import app.orcinus.shadow.core.model.Vector3
import app.orcinus.shadow.render.scene.math.Line3
import app.orcinus.shadow.render.scene.math.Vec3
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TextureAdjustGizmoTest {
    // The top of a 20 mm cube centred on its own origin, lifted as adjust_plane_point() lifts it; an
    // upward face's box axes are +x and -y, the copy standing at (100, 100, 10).
    private val view = TextureAdjustView(
        world = Transform3(listOf(1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 100.0, 100.0, 10.0, 1.0)),
        plane = Vector3(0.0, 0.0, 10.5),
        u = Vector3(1.0, 0.0, 0.0),
        v = Vector3(0.0, -1.0, 0.0),
        normal = Vector3(0.0, 0.0, 1.0),
        handleHalf = 2.4,
        tileSize = 10.0,
        rotation = 30.0,
        offsetU = 0.1,
        offsetV = -0.2,
        aspect = 2.0,
    )

    /** A ray straight down onto the copy's local point (x, y). */
    private fun down(x: Double, y: Double) = Line3(Vec3(100.0 + x, 100.0 + y, 100.0), Vec3(100.0 + x, 100.0 + y, -100.0))

    @Test
    fun theHandleFollowsTheFingerOneToOne() {
        val start = down(1.0, 2.0)
        val planar = TextureAdjustGizmo.planarAt(view, start)!!
        val drag = TextureAdjustDrag(TextureAdjustHandle.PAN, view.offsetU, view.offsetV, planar, TextureAdjustTouch(view.offsetU, view.offsetV, view.tileSize, view.rotation, false))
        val before = TextureAdjustGizmo.handleCenter(view)
        val (u, v) = TextureAdjustGizmo.offsetFor(view, drag, TextureAdjustGizmo.planarAt(view, down(4.0, -1.5))!!)
        val after = TextureAdjustGizmo.handleCenter(view, u, v)
        // adjust_handle_center() inverts on_mouse_adjust_texture()'s offset: the handle moves with the finger.
        assertClose(3.0, after.x - before.x)
        assertClose(-3.5, after.y - before.y)
        assertClose(0.0, after.z - before.z)
    }

    @Test
    fun anArrowKeepsTheDragToItsAxis() {
        val planar = TextureAdjustGizmo.planarAt(view, down(0.0, 0.0))!!
        val drag = TextureAdjustDrag(TextureAdjustHandle.AXIS_U, view.offsetU, view.offsetV, planar, TextureAdjustTouch(view.offsetU, view.offsetV, view.tileSize, view.rotation, false))
        val (u, v) = TextureAdjustGizmo.offsetFor(view, drag, TextureAdjustGizmo.planarAt(view, down(2.0, 5.0))!!)
        val moved = TextureAdjustGizmo.handleCenter(view, u, v) - TextureAdjustGizmo.handleCenter(view)
        assertClose(2.0, moved.x)
        assertClose(0.0, moved.y)
    }

    @Test
    fun withNoOffsetTheHandleSitsOnTheAnchor() {
        val centre = TextureAdjustGizmo.handleCenter(view, 0.0, 0.0)
        assertClose(0.0, centre.x)
        assertClose(0.0, centre.y)
        assertClose(10.5, centre.z)
    }

    @Test
    fun aPinchScalesTheTileAndATwistTurnsItWithinTheSlidersRanges() {
        val touch = TextureAdjustTouch(0.0, 0.0, 10.0, 30.0, false)
        val pinched = TextureAdjustGizmo.pinched(touch, 2.0, Math.toRadians(40.0))
        assertClose(20.0, pinched.tileSize)
        assertClose(350.0, pinched.rotation)
        assertEquals(200.0, TextureAdjustGizmo.pinched(touch, 100.0, 0.0).tileSize)
        assertEquals(0.2, TextureAdjustGizmo.pinched(touch, 0.001, 0.0).tileSize)
    }

    private fun assertClose(expected: Double, actual: Double) = assertTrue(abs(expected - actual) < 1e-9, "expected $expected, was $actual")
}
