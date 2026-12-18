package app.orcinus.shadow.render.scene

import app.orcinus.shadow.core.model.Vector3

/**
 * Something the plate view draws in its OpenGL ES context after the bed, as
 * OrcaSlicer's preview draws the G-code toolpaths (GLCanvas3D::_render_gcode()).
 *
 * The view owns a layer it is given: [onContextCreated], [draw] and [release]
 * come from its GL thread, or from the main thread once that thread has ended,
 * and a layer the view no longer shows is released. A released layer may be
 * drawn again, when the view comes back, and then prepares itself anew.
 */
interface PlateLayer {
    /** The space the layer draws in, so the camera's clipping planes keep it. */
    val bounds: LayerBounds

    /** A new GL context: what the layer made in an earlier one is gone. The view has made nothing in it yet. */
    fun onContextCreated()

    /**
     * Readies the frame drawn with the camera's column-major view and
     * projection matrices, before the view asks anything else of it, so the
     * shadow casters ([shadowCasters], [drawShadowCasters]) are the toolpaths
     * [draw] then draws. A layer [draw] finds unprepared prepares itself.
     */
    fun prepare(view: FloatArray, projection: FloatArray) {}

    /** Draws with the camera's column-major view and projection matrices. */
    fun draw(view: FloatArray, projection: FloatArray)

    /**
     * Whether the last [draw] left something see-through out, which
     * [drawTranslucent] draws over the finished scene, as GLCanvas3D draws
     * the toolpaths of translucent filaments after the SSAO pass
     * (_render_gcode_translucent()).
     */
    fun hasTranslucent(): Boolean = false

    /** Draws what [draw] left out, over the scene and in its depth. */
    fun drawTranslucent(view: FloatArray, projection: FloatArray) {}

    /**
     * GLCanvas3D::_render_shadows() of the preview: what the layer casts into
     * the realistic view's shadow map; null while it has nothing to draw
     * (GCodeViewer::has_data()), which leaves the shadows to the plate's objects.
     */
    fun shadowCasters(): LayerShadowCasters? = null

    /**
     * GCodeViewer::render_shadow_casters(): the depth of what the layer casts,
     * seen from the light with its column-major view and projection matrices
     * and from [lightPosition] (x, y, z), into the shadow map the view has bound.
     */
    fun drawShadowCasters(lightView: FloatArray, lightProjection: FloatArray, lightPosition: FloatArray) {}

    /**
     * GCodeViewer::set_shadow_map(): the shadow map [draw] and [drawTranslucent]
     * read in [textureUnit], with the light's column-major view-projection
     * matrix and the size of a texel; an [intensity] of 0 reads none.
     */
    fun setShadowMap(textureUnit: Int, lightViewProjection: FloatArray, intensity: Float, texelSize: Float) {}

    /** GCodeViewer::set_tone(): the exposure and saturation of what [draw] shades; 1 and 1 change nothing. */
    fun setTone(exposure: Float, saturation: Float) {}

    /** GCodeViewer::set_light_top_dir(): the direction to the top light in eye space, x, y, z. */
    fun setLightTopDir(direction: FloatArray) {}

    /** GCodeViewer::set_gloss(): whether what [draw] shades catches an untinted highlight. */
    fun setGloss(gloss: Boolean) {}

    /** Frees what the layer holds. */
    fun release()

    /** [listener] asks the view to draw again after the layer changed; it may be called from any thread. */
    fun setOnChanged(listener: (() -> Unit)?) {}

    /**
     * A finger or a mouse button holds the view ([held]), or no longer does:
     * a layer that draws in part while the view moves draws whole once it is
     * let go. Called on the main thread.
     */
    fun setHeld(held: Boolean) {}
}

/** An axis-aligned box in world coordinates, in millimetres. */
data class LayerBounds(val min: Vector3, val max: Vector3)

/**
 * What a [PlateLayer] casts into the realistic view's shadow map, for
 * GLCanvas3D::_render_shadows() to fit the map to.
 */
class LayerShadowCasters(
    /**
     * GCodeViewer::get_paths_bounding_box(): the box of the extrusions, its
     * minimum above its maximum when there are none.
     */
    val pathsBounds: LayerBounds,
    /** GCodeViewer::get_layers_zs(): the Z of every layer. */
    val layerZs: FloatArray,
    /** get_layers_z_range(): the lowest and highest layer shown. */
    val layersRange: IntArray,
    /** GCodeViewer::shadow_casters_signature(): changes whenever the casters do. */
    val signature: Long,
    /** GCodeViewer::is_belt_view(): the layers are tilted and their Zs are print Zs, which bound none of the toolpaths. */
    val beltView: Boolean = false,
)
