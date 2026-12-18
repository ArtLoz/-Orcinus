// JNI bridge of :render:gcode: OrcaSlicer's libvgcode viewer, drawing the
// toolpaths the engine process wrote, in the plate view's OpenGL ES context.
//
// Data read from a toolpaths file and the viewer are separate handles: the
// data is read off the GL thread, and the viewer lives in the GL context it
// was initialised in, taking the data when it loads it. Changing what the
// viewer shows uploads textures, so those calls come from the GL thread too.

#include "toolpaths_file.hpp"
#include "toolpaths_obj.hpp"

#include "libvgcode/include/ColorRange.hpp"
#include "libvgcode/include/Viewer.hpp"

#include <android/log.h>
#include <jni.h>

#include <GLES3/gl3.h>

#include <algorithm>
#include <cstdint>
#include <array>
#include <cfloat>
#include <cmath>
#include <cstddef>
#include <exception>
#include <functional>
#include <memory>
#include <string>
#include <vector>

namespace {

constexpr const char* LOG_TAG = "OrcinusToolpaths";

// A file's content until the viewer takes the moves.
struct ToolpathsData {
    libvgcode::GCodeInputData input;
    orcinus::toolpaths::Statistics statistics;
    orcinus::toolpaths::Belt belt;
    std::vector<orcinus::toolpaths::Mass> masses;
};

// GCodeProcessorResult::ObjectMass::transform(): a mass into the model's frame by a
// belt print's G-code back-transform [m], column-major; mass and volume stay as
// printed, and the box is the moves' box under the transform's linear part
// (belt_box), moved by its translation.
void transform(orcinus::toolpaths::Mass& mass, const std::array<double, 16>& m)
{
    const auto linear = [&m](std::size_t row, std::size_t column) { return m[column * 4 + row]; };
    const std::array<double, 3> translation{m[12], m[13], m[14]};
    for (std::array<double, 11>& sum : mass.printed_up_to_layer) {
        const double weight = sum[0];
        // The sum of m x x^T, from the second moments and the cross ones (xy, xz, yz).
        const double second[3][3] = {{sum[5], sum[8], sum[9]}, {sum[8], sum[6], sum[10]}, {sum[9], sum[10], sum[7]}};
        std::array<double, 3> moment{};
        for (std::size_t row = 0; row < 3; ++row) {
            for (std::size_t k = 0; k < 3; ++k) {
                moment[row] += linear(row, k) * sum[2 + k];
            }
        }
        double sums[3][3] = {};
        for (std::size_t row = 0; row < 3; ++row) {
            for (std::size_t column = 0; column < 3; ++column) {
                double value = 0.0;
                for (std::size_t i = 0; i < 3; ++i) {
                    for (std::size_t j = 0; j < 3; ++j) {
                        value += linear(row, i) * second[i][j] * linear(column, j);
                    }
                }
                sums[row][column] = value + moment[row] * translation[column] + translation[row] * moment[column] +
                    weight * translation[row] * translation[column];
            }
        }
        for (std::size_t axis = 0; axis < 3; ++axis) {
            sum[2 + axis] = moment[axis] + weight * translation[axis];
            sum[5 + axis] = sums[axis][axis];
        }
        sum[8] = sums[0][1];
        sum[9] = sums[0][2];
        sum[10] = sums[1][2];
    }
    mass.box_defined = mass.belt_box_defined;
    mass.box = mass.belt_box;
    if (mass.box_defined) {
        for (std::size_t axis = 0; axis < 3; ++axis) {
            mass.box[axis] += translation[axis];
            mass.box[axis + 3] += translation[axis];
        }
    }
}

libvgcode::Viewer& viewer_of(jlong viewer)
{
    return *reinterpret_cast<libvgcode::Viewer*>(viewer);
}

std::string to_string(JNIEnv* env, jstring value)
{
    const char* chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

libvgcode::Mat4x4 to_matrix(JNIEnv* env, jfloatArray values)
{
    libvgcode::Mat4x4 matrix{};
    env->GetFloatArrayRegion(values, 0, static_cast<jsize>(matrix.size()), matrix.data());
    return matrix;
}

jint to_rgb(const libvgcode::Color& color)
{
    return (static_cast<jint>(color[0]) << 16) | (static_cast<jint>(color[1]) << 8) | static_cast<jint>(color[2]);
}

jintArray int_array(JNIEnv* env, const std::vector<jint>& values)
{
    jintArray array = env->NewIntArray(static_cast<jsize>(values.size()));
    env->SetIntArrayRegion(array, 0, static_cast<jsize>(values.size()), values.data());
    return array;
}

jfloatArray float_array(JNIEnv* env, const std::vector<jfloat>& values)
{
    jfloatArray array = env->NewFloatArray(static_cast<jsize>(values.size()));
    env->SetFloatArrayRegion(array, 0, static_cast<jsize>(values.size()), values.data());
    return array;
}

jdoubleArray double_array(JNIEnv* env, const std::vector<jdouble>& values)
{
    jdoubleArray array = env->NewDoubleArray(static_cast<jsize>(values.size()));
    env->SetDoubleArrayRegion(array, 0, static_cast<jsize>(values.size()), values.data());
    return array;
}

jbooleanArray boolean_array(JNIEnv* env, const std::vector<jboolean>& values)
{
    jbooleanArray array = env->NewBooleanArray(static_cast<jsize>(values.size()));
    env->SetBooleanArrayRegion(array, 0, static_cast<jsize>(values.size()), values.data());
    return array;
}

libvgcode::Vec3 to_vec3(JNIEnv* env, jfloatArray values)
{
    libvgcode::Vec3 vector{};
    env->GetFloatArrayRegion(values, 0, static_cast<jsize>(vector.size()), vector.data());
    return vector;
}

// boost::hash_combine(), which GCodeViewer::shadow_casters_signature() folds its values with.
template<typename T>
void hash_combine(std::size_t& seed, const T& value)
{
    seed ^= std::hash<T>{}(value) + 0x9e3779b9 + (seed << 6) + (seed >> 2);
}

// The view types whose legend is a colour range (GCodeViewer::render_legend()'s append_range()).
bool has_color_range(libvgcode::EViewType type)
{
    switch (type) {
    case libvgcode::EViewType::Speed:
    case libvgcode::EViewType::ActualSpeed:
    case libvgcode::EViewType::Height:
    case libvgcode::EViewType::Width:
    case libvgcode::EViewType::VolumetricFlowRate:
    case libvgcode::EViewType::ActualVolumetricFlowRate:
    case libvgcode::EViewType::LayerTimeLinear:
    case libvgcode::EViewType::LayerTimeLogarithmic:
    case libvgcode::EViewType::FanSpeed:
    case libvgcode::EViewType::Temperature:
    case libvgcode::EViewType::PressureAdvance:
    case libvgcode::EViewType::Acceleration:
    case libvgcode::EViewType::Jerk:
        return true;
    default:
        return false;
    }
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_read(JNIEnv* env, jobject, jstring path, jfloatArray bounds, jboolean designed)
{
    auto data = std::make_unique<ToolpathsData>();
    try {
        if (!orcinus::toolpaths::read_file(to_string(env, path), data->input, data->statistics, data->belt, data->masses)) {
            return 0;
        }
    } catch (const std::exception& error) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Unable to read toolpaths: %s", error.what());
        return 0;
    }
    // GCodeViewer::load_as_gcode(): the designed (upright) view of a belt G-code maps
    // every vertex's display position by the belt back-transform, as libvgcode::convert()
    // does with belt_xform; the raw view keeps the machine-frame positions.
    if (designed == JNI_TRUE && data->belt.designed) {
        const std::array<double, 16>& m = data->belt.transform;
        for (libvgcode::PathVertex& vertex : data->input.vertices) {
            const double x = vertex.position[0];
            const double y = vertex.position[1];
            const double z = vertex.position[2];
            for (std::size_t row = 0; row < 3; ++row) {
                vertex.position[row] = static_cast<float>(m[row] * x + m[4 + row] * y + m[8 + row] * z + m[12 + row]);
            }
        }
        // GCodeViewer::load(): the masses into the toolpaths' frame.
        for (orcinus::toolpaths::Mass& mass : data->masses) {
            transform(mass, m);
        }
    }
    // Every move but no-ops, as Viewer::get_bounding_box() takes them.
    std::array<float, 6> box{FLT_MAX, FLT_MAX, FLT_MAX, -FLT_MAX, -FLT_MAX, -FLT_MAX};
    for (const libvgcode::PathVertex& vertex : data->input.vertices) {
        if (vertex.type == libvgcode::EMoveType::Noop) {
            continue;
        }
        for (std::size_t axis = 0; axis < 3; ++axis) {
            box[axis] = std::min(box[axis], vertex.position[axis]);
            box[axis + 3] = std::max(box[axis + 3], vertex.position[axis]);
        }
    }
    if (box[0] > box[3]) {
        box.fill(0.0f);
    }
    env->SetFloatArrayRegion(bounds, 0, static_cast<jsize>(box.size()), box.data());
    return reinterpret_cast<jlong>(data.release());
}

JNIEXPORT jobject JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_statistics(JNIEnv* env, jobject, jlong data)
{
    const orcinus::toolpaths::Statistics& statistics = reinterpret_cast<ToolpathsData*>(data)->statistics;
    std::vector<jint> roles;
    std::vector<jdouble> role_filament;
    for (const auto& [role, used] : statistics.used_filament_per_role) {
        roles.push_back(role);
        role_filament.push_back(used[0]);
        role_filament.push_back(used[1]);
    }
    std::vector<jint> move_counts(statistics.move_counts.begin(), statistics.move_counts.end());
    std::vector<jfloat> move_times;
    for (const auto& times : statistics.move_times) {
        move_times.insert(move_times.end(), times.begin(), times.end());
    }
    std::vector<jfloat> move_distances(statistics.move_distances.begin(), statistics.move_distances.end());
    const std::vector<jdouble> filament{
        statistics.model_filament[0], statistics.model_filament[1],
        statistics.support_filament[0], statistics.support_filament[1],
        statistics.flushed_filament[0], statistics.flushed_filament[1],
        statistics.wipe_tower_filament[0], statistics.wipe_tower_filament[1],
    };

    std::vector<jint> extruders;
    std::vector<jint> extruder_listed;
    std::vector<jdouble> extruder_filament;
    for (std::size_t index = 0; index < statistics.filament_per_extruder.size(); ++index) {
        extruders.push_back(statistics.filament_per_extruder[index].first);
        extruder_listed.push_back(statistics.filament_listed[index]);
        const auto& values = statistics.filament_per_extruder[index].second;
        extruder_filament.insert(extruder_filament.end(), values.begin(), values.end());
    }

    const jclass type = env->FindClass("app/orcinus/shadow/render/gcode/NativeToolpathsStatistics");
    const jmethodID constructor = env->GetMethodID(type, "<init>", "([F[F[I[D[DDDDFIFIIF[I[F[F[I[I[D)V");
    return env->NewObject(
        type,
        constructor,
        float_array(env, {statistics.time[0], statistics.time[1]}),
        float_array(env, {statistics.prepare_time[0], statistics.prepare_time[1]}),
        int_array(env, roles),
        double_array(env, role_filament),
        double_array(env, filament),
        statistics.total_used_filament,
        statistics.total_weight,
        statistics.total_cost,
        statistics.total_travel_distance,
        static_cast<jint>(statistics.total_travel_moves),
        statistics.total_seam_distance,
        static_cast<jint>(statistics.total_filament_changes),
        static_cast<jint>(statistics.total_extruder_changes),
        statistics.total_tool_change_time,
        int_array(env, move_counts),
        float_array(env, move_times),
        float_array(env, move_distances),
        int_array(env, extruders),
        int_array(env, extruder_listed),
        double_array(env, extruder_filament)
    );
}

JNIEXPORT jobject JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_belt(JNIEnv* env, jobject, jlong data)
{
    // GCodeViewer::is_belt_view(): belt G-code with a tilt; null for any other.
    const orcinus::toolpaths::Belt& belt = reinterpret_cast<ToolpathsData*>(data)->belt;
    if (!belt.enabled || belt.angle <= 0.0f) {
        return nullptr;
    }
    const jclass type = env->FindClass("app/orcinus/shadow/render/gcode/NativeToolpathsBelt");
    const jmethodID constructor = env->GetMethodID(type, "<init>", "(FZ[F[F)V");
    return env->NewObject(
        type,
        constructor,
        belt.angle,
        belt.designed ? JNI_TRUE : JNI_FALSE,
        float_array(env, std::vector<float>(belt.nozzle_axis.begin(), belt.nozzle_axis.end())),
        float_array(env, belt.layer_zs)
    );
}

JNIEXPORT jobject JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_masses(JNIEnv* env, jobject, jlong data)
{
    // The masses of the center of mass markers; null for a file of none.
    const std::vector<orcinus::toolpaths::Mass>& masses = reinterpret_cast<ToolpathsData*>(data)->masses;
    if (masses.empty()) {
        return nullptr;
    }
    std::vector<jint> kinds;
    std::vector<jboolean> assembly;
    std::vector<jboolean> box_defined;
    std::vector<jdouble> boxes;
    std::vector<jint> layer_counts;
    std::vector<jdouble> sums;
    for (const orcinus::toolpaths::Mass& mass : masses) {
        kinds.push_back(mass.kind);
        assembly.push_back(mass.assembly ? JNI_TRUE : JNI_FALSE);
        box_defined.push_back(mass.box_defined ? JNI_TRUE : JNI_FALSE);
        boxes.insert(boxes.end(), mass.box.begin(), mass.box.end());
        layer_counts.push_back(static_cast<jint>(mass.printed_up_to_layer.size()));
        for (const std::array<double, 11>& sum : mass.printed_up_to_layer) {
            sums.insert(sums.end(), sum.begin(), sum.end());
        }
    }
    const jclass type = env->FindClass("app/orcinus/shadow/render/gcode/NativeToolpathsMasses");
    const jmethodID constructor = env->GetMethodID(type, "<init>", "([I[Z[Z[D[I[D)V");
    return env->NewObject(
        type,
        constructor,
        int_array(env, kinds),
        boolean_array(env, assembly),
        boolean_array(env, box_defined),
        double_array(env, boxes),
        int_array(env, layer_counts),
        double_array(env, sums)
    );
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_destroyData(JNIEnv*, jobject, jlong data)
{
    delete reinterpret_cast<ToolpathsData*>(data);
}

JNIEXPORT jlong JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_createViewer(JNIEnv*, jobject)
{
    try {
        // GCodeViewer::init(): the viewer for the current context, showing feature types.
        auto viewer = std::make_unique<libvgcode::Viewer>();
        viewer->init(reinterpret_cast<const char*>(glGetString(GL_VERSION)));
        viewer->set_view_type(libvgcode::EViewType::FeatureType);
        return reinterpret_cast<jlong>(viewer.release());
    } catch (const std::exception& error) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Unable to initialise the G-code viewer: %s", error.what());
        return 0;
    }
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_load(JNIEnv*, jobject, jlong viewer, jlong data)
{
    // GCodeViewer::load_as_gcode(): the moves slider steps through the top layer
    // only, as OrcaSlicer's seq_top_layer_only defaults to, and the viewer takes the moves.
    const std::unique_ptr<ToolpathsData> input(reinterpret_cast<ToolpathsData*>(data));
    try {
        if (!viewer_of(viewer).is_top_layer_only_view_range()) {
            viewer_of(viewer).toggle_top_layer_only_view_range();
        }
        viewer_of(viewer).reset_default_extrusion_roles_colors();
        viewer_of(viewer).load(std::move(input->input));
    } catch (const std::exception& error) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Unable to load toolpaths: %s", error.what());
    }
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_render(JNIEnv* env, jobject, jlong viewer, jfloatArray view, jfloatArray projection)
{
    // GCodeViewer::render(): depth tested, over the bed.
    glEnable(GL_DEPTH_TEST);
    try {
        viewer_of(viewer).render(to_matrix(env, view), to_matrix(env, projection));
    } catch (const std::exception& error) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Unable to draw toolpaths: %s", error.what());
    }
    glDisable(GL_DEPTH_TEST);
}

// GCodeViewer::render_translucent_toolpaths(): the toolpaths of the translucent
// filaments render() left out, drawn over the scene once everything opaque is.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_renderTranslucent(JNIEnv* env, jobject, jlong viewer, jfloatArray view, jfloatArray projection)
{
    glEnable(GL_DEPTH_TEST);
    try {
        viewer_of(viewer).render_translucent(to_matrix(env, view), to_matrix(env, projection));
    } catch (const std::exception& error) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Unable to draw translucent toolpaths: %s", error.what());
    }
    glDisable(GL_DEPTH_TEST);
}

// Viewer::has_translucent_toolpaths(): the last render() left out some toolpaths for renderTranslucent().
JNIEXPORT jboolean JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_hasTranslucent(JNIEnv*, jobject, jlong viewer)
{
    return viewer_of(viewer).has_translucent_toolpaths() ? JNI_TRUE : JNI_FALSE;
}

// GCodeViewer::load(): "preview_translucent_filaments", "preview_dim_previous_layers" and its brightness.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setDisplay(JNIEnv*, jobject, jlong viewer, jboolean translucent, jboolean dim, jfloat brightness)
{
    libvgcode::Viewer& shown = viewer_of(viewer);
    shown.set_translucent_filaments(translucent == JNI_TRUE);
    shown.set_dim_previous_layers(dim == JNI_TRUE);
    shown.set_dim_previous_layers_brightness(brightness);
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_destroyViewer(JNIEnv*, jobject, jlong viewer)
{
    delete reinterpret_cast<libvgcode::Viewer*>(viewer);
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setViewType(JNIEnv*, jobject, jlong viewer, jint type)
{
    if (type >= 0 && type < static_cast<jint>(libvgcode::EViewType::COUNT)) {
        viewer_of(viewer).set_view_type(static_cast<libvgcode::EViewType>(type));
    }
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setTimeMode(JNIEnv*, jobject, jlong viewer, jint mode)
{
    if (mode >= 0 && mode < static_cast<jint>(libvgcode::ETimeMode::COUNT)) {
        viewer_of(viewer).set_time_mode(static_cast<libvgcode::ETimeMode>(mode));
    }
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setLayersViewRange(JNIEnv*, jobject, jlong viewer, jint min, jint max)
{
    viewer_of(viewer).set_layers_view_range(static_cast<libvgcode::Interval::value_type>(min), static_cast<libvgcode::Interval::value_type>(max));
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setViewVisibleRange(JNIEnv*, jobject, jlong viewer, jint first, jint last)
{
    viewer_of(viewer).set_view_visible_range(static_cast<libvgcode::Interval::value_type>(first), static_cast<libvgcode::Interval::value_type>(last));
}

// At most [budget] of the segments shown are drawn, every n-th of them
// (Viewer::set_segments_stride()); 0 draws every one.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setSegmentBudget(JNIEnv*, jobject, jlong viewer, jint budget)
{
    libvgcode::Viewer& shown = viewer_of(viewer);
    const size_t count = shown.get_enabled_segments_count();
    const size_t stride = budget <= 0 ? 1 : std::max<size_t>(1, (count + static_cast<size_t>(budget) - 1) / static_cast<size_t>(budget));
    shown.set_segments_stride(static_cast<uint32_t>(stride));
}

// GCodeViewer::set_clipping_plane(): the section view's plane, as the shaders take it.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setClippingPlane(JNIEnv*, jobject, jlong viewer, jfloat a, jfloat b, jfloat c, jfloat d)
{
    viewer_of(viewer).set_clipping_plane({ a, b, c, d });
}

// GCodeViewer::load_as_gcode()'s m_paths_bounding_box: the box of the extrusions of the
// editor's roles, min x, y, z then max x, y, z into bounds; its minimum is above its maximum
// when there are none.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_pathsBoundingBox(JNIEnv* env, jobject, jlong viewer, jfloatArray bounds)
{
    const libvgcode::AABox box = viewer_of(viewer).get_extrusion_bounding_box({
        libvgcode::EGCodeExtrusionRole::Perimeter, libvgcode::EGCodeExtrusionRole::ExternalPerimeter, libvgcode::EGCodeExtrusionRole::OverhangPerimeter,
        libvgcode::EGCodeExtrusionRole::InternalInfill, libvgcode::EGCodeExtrusionRole::SolidInfill, libvgcode::EGCodeExtrusionRole::TopSolidInfill,
        libvgcode::EGCodeExtrusionRole::Ironing, libvgcode::EGCodeExtrusionRole::BridgeInfill, libvgcode::EGCodeExtrusionRole::GapFill,
        libvgcode::EGCodeExtrusionRole::Skirt, libvgcode::EGCodeExtrusionRole::SupportMaterial, libvgcode::EGCodeExtrusionRole::SupportMaterialInterface,
        libvgcode::EGCodeExtrusionRole::WipeTower,
        // ORCA
        libvgcode::EGCodeExtrusionRole::BottomSurface, libvgcode::EGCodeExtrusionRole::InternalBridgeInfill, libvgcode::EGCodeExtrusionRole::Brim,
        libvgcode::EGCodeExtrusionRole::SupportTransition, libvgcode::EGCodeExtrusionRole::Mixed
    });
    const std::array<float, 6> values{ box[0][0], box[0][1], box[0][2], box[1][0], box[1][1], box[1][2] };
    env->SetFloatArrayRegion(bounds, 0, static_cast<jsize>(values.size()), values.data());
}

// GCodeViewer::shadow_casters_signature(): changes whenever the toolpaths casting shadows do,
// with the paths' box and the section's plane, which the app keeps, and the segments' budget
// (setSegmentBudget()), every n-th of which cast too.
JNIEXPORT jlong JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_shadowCastersSignature(JNIEnv* env, jobject, jlong viewer, jfloatArray paths_bounds, jfloatArray clipping_plane, jint budget)
{
    const libvgcode::Viewer& source = viewer_of(viewer);
    std::size_t hash = source.get_vertices_count();
    const libvgcode::Interval& visible = source.get_view_visible_range();
    const libvgcode::Interval& layers = source.get_layers_view_range();
    for (std::size_t value : { std::size_t(visible[0]), std::size_t(visible[1]), std::size_t(layers[0]), std::size_t(layers[1]) })
        hash_combine(hash, value);
    std::array<float, 6> bounds{};
    env->GetFloatArrayRegion(paths_bounds, 0, static_cast<jsize>(bounds.size()), bounds.data());
    for (float value : bounds)
        hash_combine(hash, static_cast<double>(value));
    hash_combine(hash, source.is_top_layer_only_view_range());
    for (std::size_t i = 0; i < libvgcode::GCODE_EXTRUSION_ROLES_COUNT; ++i)
        hash_combine(hash, source.is_extrusion_role_visible(libvgcode::EGCodeExtrusionRole(i)));
    hash_combine(hash, source.is_option_visible(libvgcode::EOptionType::Travels));
    hash_combine(hash, source.is_option_visible(libvgcode::EOptionType::Wipes));
    std::array<float, 4> plane{};
    env->GetFloatArrayRegion(clipping_plane, 0, static_cast<jsize>(plane.size()), plane.data());
    for (float value : plane)
        hash_combine(hash, value);
    hash_combine(hash, static_cast<int>(budget));
    return static_cast<jlong>(hash);
}

// GCodeViewer::render_shadow_casters(): the toolpaths as the light sees them, depth only,
// into the shadow map the caller has bound, with its state.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_renderShadowCasters(JNIEnv* env, jobject, jlong viewer, jfloatArray view, jfloatArray projection, jfloatArray light_position)
{
    try {
        viewer_of(viewer).render_shadow_casters(to_matrix(env, view), to_matrix(env, projection), to_vec3(env, light_position));
    } catch (const std::exception& error) {
        __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, "Unable to draw the toolpaths' shadows: %s", error.what());
    }
}

// GCodeViewer::set_shadow_map(): the shadow map the toolpaths sample, in the given texture unit.
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setShadowMap(JNIEnv* env, jobject, jlong viewer, jint texture_unit, jfloatArray light_view_projection, jfloat intensity, jfloat texel_size)
{
    viewer_of(viewer).set_shadow_map(texture_unit, to_matrix(env, light_view_projection), intensity, texel_size);
}

// GCodeViewer::set_tone()
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setTone(JNIEnv*, jobject, jlong viewer, jfloat exposure, jfloat saturation)
{
    viewer_of(viewer).set_tone(exposure, saturation);
}

// GCodeViewer::set_light_top_dir()
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setLightTopDir(JNIEnv* env, jobject, jlong viewer, jfloatArray direction)
{
    viewer_of(viewer).set_light_top_dir(to_vec3(env, direction));
}

// GCodeViewer::set_gloss()
JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_setGloss(JNIEnv*, jobject, jlong viewer, jboolean gloss)
{
    viewer_of(viewer).set_gloss(gloss == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_toggleExtrusionRoleVisibility(JNIEnv*, jobject, jlong viewer, jint role)
{
    if (role >= 0 && role < static_cast<jint>(libvgcode::EGCodeExtrusionRole::COUNT)) {
        viewer_of(viewer).toggle_extrusion_role_visibility(static_cast<libvgcode::EGCodeExtrusionRole>(role));
    }
}

JNIEXPORT void JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_toggleOptionVisibility(JNIEnv*, jobject, jlong viewer, jint option)
{
    if (option >= 0 && option < static_cast<jint>(libvgcode::EOptionType::COUNT)) {
        viewer_of(viewer).toggle_option_visibility(static_cast<libvgcode::EOptionType>(option));
    }
}

JNIEXPORT jobject JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_snapshot(JNIEnv* env, jobject, jlong viewer)
{
    const libvgcode::Viewer& source = viewer_of(viewer);

    const std::vector<float> zs = source.get_layers_zs();
    const libvgcode::Interval& layers_range = source.get_layers_view_range();

    std::vector<jint> roles;
    std::vector<jint> role_colors;
    std::vector<jboolean> role_visible;
    std::vector<jfloat> role_times;
    for (const libvgcode::EGCodeExtrusionRole role : source.get_extrusion_roles()) {
        roles.push_back(static_cast<jint>(role));
        role_colors.push_back(to_rgb(source.get_extrusion_role_color(role)));
        role_visible.push_back(source.is_extrusion_role_visible(role) ? JNI_TRUE : JNI_FALSE);
        role_times.push_back(source.get_extrusion_role_estimated_time(role));
    }

    std::vector<jint> options;
    std::vector<jint> option_colors;
    std::vector<jboolean> option_visible;
    for (const libvgcode::EOptionType option : source.get_options()) {
        options.push_back(static_cast<jint>(option));
        option_colors.push_back(to_rgb(source.get_option_color(option)));
        option_visible.push_back(source.is_option_visible(option) ? JNI_TRUE : JNI_FALSE);
    }

    std::vector<jfloat> range_values;
    std::vector<jint> range_palette;
    if (has_color_range(source.get_view_type())) {
        const libvgcode::ColorRange& range = source.get_color_range(source.get_view_type());
        range_values = range.get_values();
        for (const libvgcode::Color& color : range.get_palette()) {
            range_palette.push_back(to_rgb(color));
        }
    }

    // GCodeViewer::update_moves_slider(): the moves of the enabled range, one per
    // G-code line, as vertex ids; G2 and G3 lines keep their last vertex.
    const libvgcode::Interval& enabled = source.get_view_enabled_range();
    const libvgcode::Interval& visible = source.get_view_visible_range();
    std::vector<jint> moves;
    std::vector<jint> move_lines;
    if (source.get_vertices_count() > 0 && enabled[1] >= enabled[0]) {
        std::uint32_t last_gcode_id = source.get_vertex_at(enabled[0]).gcode_id;
        for (std::size_t i = enabled[0]; i <= enabled[1]; ++i) {
            const std::uint32_t gcode_id = source.get_vertex_at(i).gcode_id;
            if (i > enabled[0] && last_gcode_id == gcode_id) {
                moves.back() = static_cast<jint>(i);
                continue;
            }
            last_gcode_id = gcode_id;
            moves.push_back(static_cast<jint>(i));
            move_lines.push_back(static_cast<jint>(gcode_id));
        }
    }

    std::vector<jint> tool_colors;
    // ARGB: the legend shows a translucent filament over a checkerboard (GCodeViewer::shown_filament_color()).
    for (const libvgcode::ColorWithAlpha& color : source.get_tool_colors()) {
        tool_colors.push_back(static_cast<jint>((static_cast<uint32_t>(color[3]) << 24) | static_cast<uint32_t>(to_rgb({color[0], color[1], color[2]}))));
    }
    std::vector<jint> used_extruders;
    for (const std::uint8_t extruder : source.get_used_extruders_ids()) {
        used_extruders.push_back(static_cast<jint>(extruder));
    }

    const jclass type = env->FindClass("app/orcinus/shadow/render/gcode/NativeToolpathsSnapshot");
    // GCodeViewer::render(): the G-code line of the current move, which the G-code window shows.
    const bool has_vertices = source.get_vertices_count() > 0;
    const jint current_line = has_vertices ? static_cast<jint>(source.get_current_vertex().gcode_id) : 0;
    // The tool marker stands at the current vertex once the visible range ends
    // before the full one (m_show_marker).
    std::vector<jfloat> marker;
    jboolean at_end = JNI_TRUE;
    std::vector<jfloat> values;
    std::vector<jint> kinds;
    if (has_vertices) {
        const libvgcode::PathVertex& current = source.get_current_vertex();
        marker = {current.position[0], current.position[1], current.position[2]};
        at_end = source.get_view_visible_range()[1] == source.get_view_full_range()[1] ? JNI_TRUE : JNI_FALSE;
        // Marker::render_position_window(): a seam's data may be arbitrary, so
        // outside the feature type view the last visible vertex before it speaks.
        libvgcode::PathVertex vertex = current;
        std::size_t vertex_id = source.get_current_vertex_id();
        if (source.get_view_type() != libvgcode::EViewType::FeatureType && vertex.type == libvgcode::EMoveType::Seam) {
            const libvgcode::Interval& visible_range = source.get_view_visible_range();
            if (visible_range[1] > 0) {
                vertex_id = static_cast<std::size_t>(visible_range[1]) - 1;
                vertex = source.get_vertex_at(vertex_id);
            }
        }
        values = {
            vertex.position[0], vertex.position[1], vertex.position[2], vertex.width, vertex.height, vertex.feedrate,
            vertex.acceleration, vertex.jerk, vertex.volumetric_rate(), vertex.fan_speed, vertex.temperature,
            vertex.pressure_advance, vertex.layer_duration, source.get_estimated_time_at(vertex_id),
            vertex.times[static_cast<std::size_t>(source.get_time_mode())],
        };
        kinds = {
            static_cast<jint>(vertex.type), static_cast<jint>(vertex.role), vertex.is_extrusion() ? 1 : 0,
            static_cast<jint>(vertex.layer_id), static_cast<jint>(vertex.extruder_id), static_cast<jint>(vertex.color_id),
        };
    }
    // GCodeViewer::update_sequential_view_current(): while the visible moves
    // end before the enabled ones, the actual speed along the current move's
    // G-code line, compressed as Orca compresses it, with the actual speed
    // range and its levels.
    std::vector<jfloat> speed_profile;
    std::vector<jfloat> speed_range;
    std::vector<jfloat> speed_levels;
    std::vector<jint> speed_level_colors;
    if (has_vertices && enabled[1] != source.get_view_visible_range()[1]) {
        const libvgcode::PathVertex& curr_vertex = source.get_current_vertex();
        if (curr_vertex.is_extrusion() || curr_vertex.is_travel() || curr_vertex.is_wipe() || curr_vertex.type == libvgcode::EMoveType::Seam) {
            const libvgcode::ColorRange& color_range = source.get_color_range(libvgcode::EViewType::ActualSpeed);
            const std::array<float, 2>& interval = color_range.get_range();
            const std::size_t vertices_count = source.get_vertices_count();
            // collect vertices sharing the same gcode_id
            const std::size_t curr_id = source.get_current_vertex_id();
            std::size_t start_id = curr_id;
            while (start_id > 0) {
                --start_id;
                if (curr_vertex.gcode_id != source.get_vertex_at(start_id).gcode_id) {
                    break;
                }
            }
            std::size_t end_id = curr_id;
            while (end_id < vertices_count - 1) {
                ++end_id;
                if (curr_vertex.gcode_id != source.get_vertex_at(end_id).gcode_id) {
                    break;
                }
            }
            if (end_id > 0 && source.get_vertex_at(end_id - 1).type == libvgcode::EMoveType::Seam) {
                --end_id;
            }
            struct Item {
                float pos;
                float speed;
                bool internal;
            };
            std::vector<Item> data;
            float total_len = 0.0f;
            for (std::size_t i = start_id; i < end_id; ++i) {
                const libvgcode::PathVertex& v = source.get_vertex_at(i);
                float len = 0.0f;
                if (i > start_id) {
                    const libvgcode::PathVertex& previous = source.get_vertex_at(i - 1);
                    const float dx = v.position[0] - previous.position[0];
                    const float dy = v.position[1] - previous.position[1];
                    const float dz = v.position[2] - previous.position[2];
                    len = std::sqrt(dx * dx + dy * dy + dz * dz);
                }
                total_len += len;
                if (i == start_id || len > 1e-4f) {
                    data.push_back({total_len, v.actual_feedrate, v.times[0] == 0.0f});
                }
            }
            for (const float value : color_range.get_values()) {
                speed_levels.push_back(value);
                speed_level_colors.push_back(to_rgb(color_range.get_color_at(value)));
            }
            // ORCA Compress consecutive duplicate speeds with 0.1 precision
            const auto same_speed = [](float a, float b) {
                return static_cast<int>(std::roundf(a * 10.0f)) == static_cast<int>(std::roundf(b * 10.0f));
            };
            std::vector<Item> compressed;
            if (!data.empty()) {
                compressed.push_back(data[0]);
                for (int i = 1; i < static_cast<int>(data.size()); ++i) {
                    const bool same_as_prev = same_speed(data[i].speed, data[i - 1].speed);
                    const bool same_as_next = (i + 1 < static_cast<int>(data.size())) && same_speed(data[i].speed, data[i + 1].speed);
                    if (!same_as_prev) {
                        if (!same_speed(compressed.back().speed, data[i - 1].speed)) {
                            compressed.push_back(data[i - 1]);
                        }
                        compressed.push_back(data[i]);
                    } else if (!same_as_next) {
                        compressed.push_back(data[i]);
                    }
                }
                if (compressed.back().pos != data.back().pos) {
                    compressed.push_back(data.back());
                }
            }
            for (const Item& item : compressed) {
                speed_profile.push_back(item.pos);
                speed_profile.push_back(item.speed);
                speed_profile.push_back(item.internal ? 1.0f : 0.0f);
            }
            speed_range = {interval[0], interval[1]};
        }
    }
    // GCodeViewer::can_export_toolpaths(): an extrusion among the visible moves.
    bool visible_extrusion = false;
    if (!zs.empty()) {
        const libvgcode::Interval& shown = source.get_view_visible_range();
        for (std::size_t i = shown[0]; i <= shown[1] && i < source.get_vertices_count(); ++i) {
            if (source.get_vertex_at(i).is_extrusion()) {
                visible_extrusion = true;
                break;
            }
        }
    }
    const jmethodID constructor = env->GetMethodID(type, "<init>", "(I[F[I[I[I[Z[F[I[I[ZFF[F[I[I[I[I[I[II[FZ[F[I[F[F[F[II[FZ)V");
    return env->NewObject(
        type,
        constructor,
        static_cast<jint>(source.get_view_type()),
        float_array(env, zs),
        int_array(env, {static_cast<jint>(layers_range[0]), static_cast<jint>(layers_range[1])}),
        int_array(env, roles),
        int_array(env, role_colors),
        boolean_array(env, role_visible),
        float_array(env, role_times),
        int_array(env, options),
        int_array(env, option_colors),
        boolean_array(env, option_visible),
        source.get_travels_estimated_time(),
        source.get_estimated_time(),
        float_array(env, range_values),
        int_array(env, range_palette),
        int_array(env, {static_cast<jint>(visible[0]), static_cast<jint>(visible[1])}),
        int_array(env, moves),
        int_array(env, move_lines),
        int_array(env, tool_colors),
        int_array(env, used_extruders),
        current_line,
        float_array(env, marker),
        at_end,
        float_array(env, values),
        int_array(env, kinds),
        float_array(env, speed_profile),
        float_array(env, speed_range),
        float_array(env, speed_levels),
        int_array(env, speed_level_colors),
        static_cast<jint>(source.get_time_mode()),
        float_array(env, source.get_layers_estimated_times()),
        visible_extrusion ? JNI_TRUE : JNI_FALSE
    );
}

// GCodeViewer::export_toolpaths_to_obj(): what the viewer shows, written to
// path, and its colours to the materials file beside it.
JNIEXPORT jboolean JNICALL
Java_app_orcinus_shadow_render_gcode_NativeToolpaths_exportToObj(JNIEnv* env, jobject, jlong viewer, jstring path)
{
    orcinus::toolpaths::ToolpathsObjExporter exporter(viewer_of(viewer));
    return exporter.export_to(to_string(env, path)) ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"
