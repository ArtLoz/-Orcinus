#pragma once

#include <array>
#include <cstdint>
#include <functional>
#include <limits>
#include <map>
#include <optional>
#include <string>
#include <utility>
#include <vector>

namespace Slic3r {
class ModelVolume;
}

namespace orcinus::orca {

// Stable boundary between the JNI bridge and OrcaSlicer. Orca types must not
// cross it.

std::string engine_version();

struct EngineDirectories {
    // Orca data directory, as the desktop app keeps it: OrcaSlicer.conf with the
    // installed printers and filaments and the selected presets, and system/
    // with the vendor bundles installed from the resources.
    std::string data_dir;
    // Orca resources directory with info/, flush/, and profiles/, every vendor
    // bundle the app ships.
    std::string resources_dir;
    std::string temporary_dir;
};

struct EngineInitialization {
    bool ready{false};
    std::string message;
};

// Loads the app configuration and the installed presets once per process,
// installing vendor bundles from the resources as the desktop app's updater
// does at start-up. Later calls return the first result.
EngineInitialization initialize(const EngineDirectories& directories);

// GUI_App::on_init_inner()'s m_config_corrupted: OrcaSlicer.conf could not be
// parsed at start-up and was made anew with the defaults. True once, as the
// desktop app says so once.
bool take_config_corrupted();

struct ProfileSelection {
    std::string printer;
    // The first filament, which a plate with one filament prints with.
    std::string filament;
    std::string process;
    // PresetBundle::filament_presets: every filament of the plate, in the order
    // the sidebar lists them. Empty means the one of `filament` alone.
    std::vector<std::string> filaments;
};

enum class SliceStatus : std::int64_t {
    success = 0,
    cancelled = 1,
    busy = 2,
    output_write_failed = 3,
    slicing_failed = 4,
    profile_not_found = 5,
    model_read_failed = 6,
    engine_not_ready = 7,
    invalid_print = 8,
    // Slic3r::SlicingError: the slice stopped at what it cannot print, which
    // the notification center shows; the other failures are critical errors
    // (SlicingProcessCompletedEvent::critical_error()).
    slicing_error = 9,
};

// What a print used of one of the plate's filaments, as
// GCodeViewer::render_all_plates_stats() turns the volumes per extruder of
// PrintEstimatedStatistics into filament: metres and grams for the objects,
// their support, the flushing and the wipe tower.
struct FilamentUsage {
    // From 1.
    int filament{1};
    std::array<double, 2> model{0.0, 0.0};
    std::array<double, 2> support{0.0, 0.0};
    std::array<double, 2> flushed{0.0, 0.0};
    std::array<double, 2> wipe_tower{0.0, 0.0};
};

// A text of the desktop app. msgid, with its gettext context when it has one,
// is translated as _() translates it (with msgid_plural, as _L_PLURAL() does
// for count), then its placeholders (%s, %d, %.3f, %1%) are filled with args,
// translated first when translate_args is set. Texts the desktop app shows
// untranslated are not in the catalogue.
struct UiText {
    std::string context;
    std::string msgid;
    std::string msgid_plural;
    std::int64_t count{0};
    std::vector<std::string> args;
    bool translate_args{false};
};

// The level of a notification of a sliced plate: NotificationManager's
// SlicingWarning, SlicingSeriousWarning and SlicingError.
enum class SliceNoticeLevel : std::int64_t {
    warning = 0,
    serious_warning = 1,
    error = 2,
};

// A notification of a sliced plate, as Plater::priv::on_slicing_update() and
// GLCanvas3D::_update_slice_error_status() push them: its text, and the object
// of the plate (and its copy) its "Jump to" selects, -1 for none.
struct SliceNotice {
    SliceNoticeLevel level{SliceNoticeLevel::warning};
    std::vector<UiText> text;
    std::int32_t object_index{-1};
    std::int32_t instance_index{-1};
    // A warning of a step of the print (Plater::priv::add_warning()), which
    // warnings_dialog() lists once an export or an upload begins.
    bool step_warning{false};
};

// CustomGCode::Type of CustomGCode.hpp: what a code on a layer does.
enum class LayerGcodeType : std::int64_t {
    color_change = 0,
    pause_print = 1,
    tool_change = 2,
    template_gcode = 3,
    custom = 4,
};

// CustomGCode::Item: a code the print runs where the layer at print_z starts,
// as the layer slider of the preview puts it there. extruder is the filament
// a tool change switches to, color its colour, extra the G-code of a custom one.
struct LayerGcode {
    double print_z{0.0};
    LayerGcodeType type{LayerGcodeType::custom};
    int extruder{1};
    std::string color;
    std::string extra;
};

struct SliceResult {
    SliceStatus status{SliceStatus::slicing_failed};
    std::string message;
    std::int64_t layer_count{0};
    std::int64_t estimated_print_time_seconds{0};
    // PrintEstimatedStatistics::modes of the stealth mode, which the preview
    // shows instead while its time mode is the stealth one; 0 for a printer without it.
    std::int64_t stealth_print_time_seconds{0};
    std::int64_t filament_micrometers{0};
    // PrintStatistics::total_cost.
    double total_cost{0.0};
    // The filaments the plate prints with (PartPlate::get_extruders(true)) and
    // what the print used of each.
    std::vector<FilamentUsage> filaments;
    // The toolpaths file was written for the G-code viewer.
    bool toolpaths_written{false};
    // The mesh of the wipe tower the slice built was written for the 3D view.
    bool wipe_tower_written{false};
    // The slice info was written for the 3MF files of the plate (slice_info.hpp).
    bool slice_info_written{false};
    // What the layer slider's menu offers for this print (IMSlider::SetDrawMode,
    // SetModeAndOnlyExtruder): nothing but "Jump to Layer" for a print by
    // object, a filament change while the objects print with one filament and
    // the print is no spiral vase, a template when the printer has one.
    bool sequential{false};
    bool can_change_filament{true};
    bool has_template{false};
    // The name Plater::export_gcode() and Plater::send_gcode() offer the
    // G-code under: Print::output_filename() of the process's filename_format,
    // its accented latin letters folded (fold_utf8_to_ascii). Empty, with
    // output_name_error, when the template could not be processed.
    std::string output_name;
    std::string output_name_error;
    // The warnings of the print's steps and of its objects' steps, then the
    // G-code's own: paths beyond the plate or the printable height, conflicts
    // of paths, filaments the plate's surface does not take.
    std::vector<SliceNotice> notices;
    // PartPlate::is_slice_result_ready_for_print(): the G-code may be printed,
    // sent and exported (no filament the plate's surface does not take, and
    // nothing beyond what an extruder reaches).
    bool print_ready{true};
    // The process names post-processing scripts (post_process), which the
    // desktop app runs on the exported G-code and the app cannot run.
    bool post_process_skipped{false};
    // GLVolumeCollection::check_wipe_tower_outside_state() of the tower the
    // slice built: it reaches beyond the plate (EWarning::PrimeTowerOutside).
    bool prime_tower_outside{false};
    // IMSlider::SetModeAndOnlyExtruder(): the print is a spiral vase, a change
    // of which clears the slider's codes (IMSlider::SetTicksValues()).
    bool spiral_vase{false};
    // The print_z of the last layer, past which Preview::check_layers_slider_values()
    // drops the slider's codes.
    double top_z{0.0};
    // gcode_add_line_number: BackgroundSlicingProcess::export_gcode() numbers
    // the lines of the exported file (gcode_add_line_number()).
    bool add_line_number{false};
    // Plater::_calib_pa_pattern_gen_gcode(): the plate's codes once the PA
    // pattern's took them (pattern_gcodes_set), which the project keeps.
    bool pattern_gcodes_set{false};
    std::vector<LayerGcode> plate_gcodes;
    // Plater::priv::on_process_completed() of a SliceStatus::slicing_error:
    // the plate's objects (by index) the errors were thrown for, which
    // push_slicing_error_notification()'s "Jump to" names and selects.
    std::vector<std::int32_t> error_objects;
};

// What Print::output_filename() names the G-code after: the project's name once
// the project has a file (Plater::priv::get_project_filename()), or else the
// first printed object's name or file (PrintBase::update_object_placeholders());
// the plate's name (PartPlate::set_plate_name()) and the project's model name
// (ModelInfo::model_name).
struct OutputNaming {
    std::string filename_base;
    std::string plate_name;
    std::string model_name;
};

// A thumbnail of the plate the app rendered for the G-code, as the desktop app
// renders it when the G-code is exported (GLCanvas3D::render_thumbnail): width x
// height RGBA pixels in a file, the bottom row first, as glReadPixels() reads them.
struct ThumbnailImage {
    std::int32_t width{0};
    std::int32_t height{0};
    std::string path;
};

// Receives Orca's slicing status: percent in [0, 100] and its status text.
using ProgressCallback = std::function<void(int percent, const std::string& message)>;

// Where the user put one copy of an object (ModelInstance): its transformation,
// column-major 4 x 4, ModelInstance::auto_drop, which lets it stay above the
// plate when off, and ModelInstance::printable, which the object list's check
// box switches.
struct ObjectPlacement {
    std::vector<double> matrix;
    bool auto_drop{true};
    bool printable{true};
    // ModelInstance::m_assemble_transformation, where the copy stands in the
    // assembly view, column-major 4 x 4; empty while it has none
    // (is_assemble_initialized()). And m_offset_to_assembly, x, y and z;
    // empty for none.
    std::vector<double> assemble_matrix;
    std::vector<double> offset_to_assembly;
};

// The settings an object or the plate overrides the process preset with, as the
// desktop app keeps them in a ModelConfig: the keys the user set, with their
// values as OrcaSlicer writes them into a project.
struct ModelSettings {
    std::vector<std::string> keys;
    std::vector<std::string> values;
};

// ModelVolumeType of Model.hpp: what a part of an object is for.
enum class VolumeType : std::int64_t {
    // MODEL_PART: printed with the object.
    part = 0,
    // NEGATIVE_VOLUME: taken out of the object.
    negative = 1,
    // PARAMETER_MODIFIER: the settings of the object apply to it alone.
    modifier = 2,
    // SUPPORT_BLOCKER and SUPPORT_ENFORCER.
    support_blocker = 3,
    support_enforcer = 4,
    // The Precise Seam modifiers (PRECISE_SEAM_CENTER to PRECISE_SEAM_NEUTRAL),
    // which decide where the seam goes on the outer walls they intersect: the
    // strong ones (centre, left, right), then the weak ones.
    precise_seam_center = 5,
    precise_seam_left = 6,
    precise_seam_right = 7,
    precise_seam_enforced = 8,
    precise_seam_blocked = 9,
    precise_seam_neutral = 10,
};

// ModelVolume::CutInfo: what a cut made of a volume — a connector of
// connector_type (CutConnectorType) with its tolerances, or not — and which
// part it came from.
struct VolumeCutInfo {
    bool from_upper{true};
    bool connector{false};
    bool processed{true};
    int connector_type{0};
    double radius_tolerance{0.0};
    double height_tolerance{0.0};
};

// ModelVolume::source of a volume read from a file: the object and the volume
// it was there (-1 for none), and where the centre of its mesh stood in the
// file (mesh_offset), by which a volume loaded or replaced from a file keeps
// its place (ObjectList::load_modifier(), replace_volume_with_stl()).
struct VolumeOrigin {
    int object_idx{-1};
    int volume_idx{-1};
    std::array<double, 3> mesh_offset{0.0, 0.0, 0.0};
};

// TriangleMeshStats of a volume's mesh as the object list reports it: its open
// edges, and what the repair of the file fixed as the mesh was read
// (RepairedMeshErrors: TriangleMesh::from_stl(), a project's mesh_stat). The
// repaired errors come back with the volume, as the mesh the engine reads
// again from the app's file no longer knows them; the open edges it counts.
struct MeshErrors {
    std::int64_t open_edges{0};
    int edges_fixed{0};
    int degenerate_facets{0};
    int facets_removed{0};
    int facets_reversed{0};
    int backwards_edges{0};
};

// CutObjectBase (ModelObject::cut_id): the cut an object is a part of; the
// objects of one cut share id, which 0 leaves invalid (not a part of a cut).
struct ObjectCutId {
    std::uint64_t id{0};
    std::uint64_t check_sum{1};
    std::uint64_t connectors_cnt{0};
};

// What a volume was embossed from: ModelVolume::is_text() or is_svg().
enum class EmbossKind : std::int64_t {
    none = 0,
    text = 1,
    svg = 2,
};

// A part of an object (ModelVolume): one of the shapes the desktop app
// generates (ObjectList::load_generic_subobject), or a volume a model file
// brought (Plater::priv::load_files), with its transformation in the object's
// coordinates and the settings it overrides.
struct ObjectPart {
    // "Cube", "Cylinder", "Sphere", "Slab", "Cone", "Disc" or "Torus", as
    // create_mesh() of GUI_ObjectList.cpp names them; empty for a part read
    // from model_path.
    std::string shape;
    // The dimensions of the generated shape in primitive_size_fields() order
    // (PrimitiveSizeDialog); empty for its default size.
    std::vector<double> size;
    // The mesh of a part a model file brought, in its own coordinates, as
    // import_model() wrote it; empty for a generated shape.
    std::string model_path;
    // ModelVolume::name, which the object list shows.
    std::string name;
    VolumeType type{VolumeType::part};
    // Column-major 4 x 4, in the object's coordinates.
    std::vector<double> matrix;
    // The settings of the part (ModelVolume::config).
    ModelSettings settings;
    // The file holding the facets painted on the part, of every kind the
    // painting tools paint (PaintKind), as begin_painting() and end_painting()
    // hand them over; empty for a part painted with nothing.
    std::string painted;
    // ModelVolume::source: the units the mesh was converted from, which the
    // object menu can restore.
    bool from_inches{false};
    bool from_meters{false};
    // ModelVolume::source.input_file: the file the volume was read from, which
    // "Replace all with 3D files" looks for by name; empty for a generated shape.
    std::string input_file;
    VolumeOrigin origin;
    VolumeCutInfo cut_info;
    // The file holding the text or the SVG the part was embossed from
    // (ModelVolume::text_configuration and emboss_shape), as write_objects()
    // wrote it; empty for a part of neither.
    std::string emboss;
    MeshErrors mesh_errors;
};

// A height range of an object (one entry of ModelObject::layer_config_ranges):
// the slab between two heights in the object's coordinates, with the settings
// the desktop app slices it with — at least its own layer height.
struct LayerRange {
    double bottom{0.0};
    double top{0.0};
    ModelSettings settings;
};

// An object on the plate: the file its own mesh is loaded from, empty for the
// built-in 20 mm calibration cube, the parts it has, and where its copies stand
// (ModelObject::instances). Without an instance the object is placed as the
// desktop app places an object added to the plate that holds the objects
// before it.
struct PlateObject {
    std::string model_path;
    // ModelObject::name and the name of its own mesh (its first ModelVolume);
    // empty keeps the names the model file gives them.
    std::string name;
    std::string volume_name;
    // The transformation of the object's own mesh in the object (the matrix of
    // its first ModelVolume), column-major 4 x 4, for an object a model file
    // brought: its parts stand in the same frame, which import_model() gave it.
    // Empty centres the mesh around the origin, as for an STL file or the cube.
    std::vector<double> matrix;
    std::vector<ObjectPart> parts;
    std::vector<ObjectPlacement> instances;
    // The settings of the object (ModelObject::config), which the process
    // preset is sliced with for it and which its copies share.
    ModelSettings settings;
    // The height ranges of the object, in their order from the bed up.
    std::vector<LayerRange> layer_ranges;
    // ModelObject::layer_height_profile: the variable layer height, z and
    // layer height pairs from the bed up; empty for none.
    std::vector<double> layer_height_profile;
    // ModelObject::brim_points: x, y and z in the object's coordinates and
    // head_front_radius of every brim ear; empty for none.
    std::vector<double> brim_points;
    // The file holding the facets painted on the object's own mesh, of every
    // kind (PaintKind): ModelVolume's mmu_segmentation_facets,
    // supported_facets, seam_facets and fuzzy_skin_facets. The painting of a
    // detailed model runs to megabytes, which only a file carries between the
    // app and the engine's process.
    std::string painted;
    // The settings of the object's own mesh (the config of its first
    // ModelVolume), which the object list edits once the object has parts.
    ModelSettings volume_settings;
    // ModelVolume::source of its own mesh, as ObjectPart::from_inches, input_file and origin.
    bool volume_from_inches{false};
    bool volume_from_meters{false};
    std::string volume_input_file;
    VolumeOrigin volume_origin;
    MeshErrors volume_mesh_errors;
    // ModelObject::origin_translation: how far the object was moved to be
    // centred as it was loaded, which places the volumes later loaded into it
    // (ObjectList::load_modifier()) and the STL it exports; a project does not
    // keep it.
    std::array<double, 3> origin_translation{0.0, 0.0, 0.0};
    // The cut the object is a part of, and what the cut made of its own mesh.
    ObjectCutId cut_id;
    VolumeCutInfo volume_cut_info;
    // The text or the SVG its own mesh was embossed from, as ObjectPart::emboss.
    std::string volume_emboss;
};

// Slices the objects of the plate and writes G-code to output_path only after
// a complete export. Placements are the instances as inspect_model() and
// place_model() report them and the user may have changed them; objects
// entirely off the plate are not printed. Unless toolpaths_path is empty, the
// G-code's toolpaths are written there for libvgcode as well
// (toolpaths_file.hpp in :render:gcode).
// CalibMode of calib.hpp: the calibration a plate prints, in its order.
enum class CalibrationMode : std::int64_t {
    none = 0,
    pa_line,
    pa_pattern,
    pa_tower,
    auto_pa_line,
    flow_rate,
    temp_tower,
    vol_speed_tower,
    vfa_tower,
    retraction_tower,
    input_shaping_freq,
    input_shaping_damp,
    cornering,
};

// Calib_Params of calib.hpp: the calibration and its figures, which the
// dialogs of the Calibration menu set and G-code generation reads from the
// print of the plate (Print::set_calib_params).
struct CalibrationParams {
    CalibrationMode mode{CalibrationMode::none};
    int extruder_id{0};
    double start{0.0};
    double end{0.0};
    double step{0.0};
    bool print_numbers{false};
    double freq_start_x{0.0};
    double freq_end_x{0.0};
    double freq_start_y{0.0};
    double freq_end_y{0.0};
    int test_model{0};
    std::string shaper_type;
    std::vector<double> accelerations;
    std::vector<double> speeds;
    // The VFA tower's layer height, 0 for half the nozzle.
    double vfa_layer_height{0.0};
    // Whether the temperature and VFA towers scale to the nozzle; otherwise
    // the 0.4 mm reference model prints as it is.
    bool nozzle_based_resize{true};
};

SliceResult slice(
    const std::string& job_id,
    const std::vector<PlateObject>& objects,
    const std::string& output_path,
    const std::string& toolpaths_path,
    const ProfileSelection& profiles,
    // The settings of the plate, which the print is sliced with
    // (BackgroundSlicingProcess::apply of the desktop app).
    const ModelSettings& plate_settings,
    const ProgressCallback& on_progress,
    // Where the wipe tower the slice built is written, as the desktop app
    // draws it on the plate once the plate is sliced
    // (GLVolumeCollection::load_real_wipe_tower_preview); empty writes none.
    const std::string& wipe_tower_mesh_path = {},
    // The thumbnails the G-code is exported with (the ThumbnailsGeneratorCallback
    // of BackgroundSlicingProcess); a size the app rendered none of is left out.
    const std::vector<ThumbnailImage>& thumbnails = {},
    // The codes on the layers (Model::plates_custom_gcodes); none leaves the plate without.
    const std::vector<LayerGcode>& layer_gcodes = {},
    // The calibration the plate prints (Print::set_calib_params); none by default.
    const CalibrationParams& calibration = {},
    // Model::calib_pa_pattern: the PA pattern whose G-code the plate's handles
    // print (Plater::_calib_pa_pattern_gen_gcode), which takes the place of
    // the layer codes; none by default.
    const CalibrationParams& pa_pattern = {},
    // Where what the plate keeps of its slice for the 3MF files of the
    // project and its sliced plates is written (slice_info.hpp); empty writes none.
    const std::string& slice_info_path = {},
    // What the G-code's name is made of (SliceResult::output_name).
    const OutputNaming& naming = {}
);

// Returns true only when job_id is the active job and cancellation was requested.
bool cancel(const std::string& job_id);

// PartPlateList::select_plate(): the plate the next requests are for, at
// index among count plates. It stands where PartPlateList::compute_origin()
// puts it for the printer of a request, and its build volume is the printable
// area moved there: objects are judged by it
// (Plater::priv::update_print_volume_state), new ones placed on it, and
// slice() prints it with the plate's origin, from which the G-code counts
// (Print::set_plate_origin).
void select_plate(int index, int count);

// Mesh files written by describe_plate() and inspect_model(), little-endian:
//   char[4]   "OMSH"
//   uint32    format version, 1
//   uint32    vertex count V
//   uint32    triangle count T
//   float32   V x 3 vertex positions, millimetres
//   uint32    T x 3 vertex indices, counter-clockwise seen from outside
inline constexpr char mesh_file_magic[4] = {'O', 'M', 'S', 'H'};
inline constexpr std::uint32_t mesh_file_version = 1;

enum class SceneStatus : std::int64_t {
    success = 0,
    engine_not_ready = 1,
    profile_not_found = 2,
    model_read_failed = 3,
    write_failed = 4,
};

// The thumbnails the G-code of the selected printer holds: the sizes of its
// "thumbnails" setting, in order (GCodeThumbnails::make_and_check_thumbnail_list).
// None for a Bambu Lab printer, whose G-code holds its configuration instead.
// The app renders them before it slices with profiles.
struct ThumbnailSizes {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // Width and height of each thumbnail, one after another.
    std::vector<std::int32_t> sizes;
};

ThumbnailSizes thumbnail_sizes(const ProfileSelection& profiles);

// GUI_App::load_language() with Slic3r::I18N::set_translate_callback():
// libslic3r's own messages, such as the ones of Print::validate() and of the
// G-code export, in the app's language. [po] is the text of the language's
// gettext catalogue; an empty one, as for English, leaves them as they are.
void set_translations(const std::string& po);

// GLVolumeCollection::get_selection_support_normal_z(): the slope.normal_z the
// canvas highlights overhangs from while "Overhangs" is on, worked out from the
// edited process preset and the full configuration of the selected presets.
// NaN when the presets cannot be selected.
double overhang_normal_z(const ProfileSelection& profiles);

// GLCanvas3D::CenterOfMass::model_markers(): what the canvas's center of mass
// markers weigh, for every object in its own coordinates (the transformations
// of its volumes applied, not of its copies), which the scene carries to every
// copy by the copy's transformation as it stands, also while a finger drags it.
// A solid is a MassProperties (TriangleMesh.hpp) weighed with its filament's
// density (filament_density of the filament presets, DEFAULT_FILAMENT_DENSITY
// for none): mass in mg, volume in mm³, the center, and the spread, the mean
// over the mass of (x - center)(x - center)^T. An object of one model part and
// no negative volume counts its part's mesh (its_mass_properties()); an
// assembly, of several model parts or with negative volumes, its connected
// bodies (solid_bodies() of ConnectedBodies.hpp, 500 slabs), each with the
// outline seen from above as a convex hull and the height it spans, by which
// SolidBody::bounding_box() boxes a body of a copy.
struct ObjectMasses {
    // False when the objects or the presets cannot be read.
    bool read{false};
    // Per object, in their order: whether it is an assembly, and its solid count.
    std::vector<std::int32_t> assembly;
    std::vector<std::int32_t> solid_counts;
    // Per solid, one object's after another: mass, volume, center x, y, z and
    // the spread row by row, 14 values each.
    std::vector<double> solids;
    // Per solid: its hull's point count (none for a part's mesh), its points
    // x, y one after another, and z_min, z_max.
    std::vector<std::int32_t> hull_counts;
    std::vector<double> hulls;
    std::vector<double> z_ranges;
};

ObjectMasses describe_object_masses(const std::vector<PlateObject>& objects, const ProfileSelection& profiles);

// What a picture PartPlate::render_logo() lays on a Bambu Lab plate shows.
enum class BedLogoKind : std::int32_t {
    // A part of the plate type's picture (PartPlateList::bed_texture_info).
    bed_type = 0,
    // An extruder's own area on a plate of two extruders (extruder_only_area_info).
    extruder_area = 1,
    // The calibration lines (cali_texture_info), which the 3D view alone shows.
    calibration = 2,
};

// The plate of the selected printer as desktop OrcaSlicer draws it (Bed3D and
// PartPlate), in millimetres on the plate plane. Files are written into the
// output directory given to describe_plate().
struct PlateDescription {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // printable_area, counter-clockwise: x0, y0, x1, y1, ...
    std::vector<double> printable_area;
    double printable_height{0.0};
    // Triangulated printable area and excluded area: x, y per vertex.
    std::vector<float> plate_triangles;
    std::vector<float> exclude_triangles;
    // Grid lines clipped to the plate, x1, y1, x2, y2 per line. The thin set
    // includes the plate contour; the bold set is every fifth line.
    std::vector<float> thin_grid_lines;
    std::vector<float> bold_grid_lines;
    // Mesh file of the printer's bed model; empty when the printer has none.
    std::string bed_model_mesh;
    // RGBA PNG of the bed texture; empty when the printer has none.
    std::string bed_texture;
    // Colour of the first filament, "#RRGGBB" as in its profile.
    std::string filament_colour;
    // BuildVolume::type() of the printable area (BuildVolume_Type): 0 a
    // rectangle, 1 a circle, 2 a convex and 3 any other shape; and
    // BuildVolume::circle() of a circular one, its centre and radius.
    int build_volume_type{0};
    double circle_center_x{0.0};
    double circle_center_y{0.0};
    double circle_radius{0.0};
    // Mesh file of the printer's hotend, the preview's tool marker
    // (GCodeViewer::init()); empty when it cannot be read.
    std::string hotend_model_mesh;
    // Bed3D::render_custom() of a bed no system profile has a model of
    // (Bed3D::Type::Custom) and without a model of its own: render_default()
    // draws the printable area grey under the current plate.
    bool default_bed{false};
    // PartPlateList::render_bedtype_logo, set for a Bambu Lab printer
    // (Tab::select_preset()): the current plate shows the pictures of its
    // plate type, and of the calibration lines and the extruders' own areas,
    // instead of the bed texture, which is then left empty.
    bool bed_type_logo{false};
    // The pictures PartPlate::render_logo() lays on the current plate: what
    // each shows (BedLogoKind), the plate type a part of a plate type's
    // picture is of (curr_bed_type's value; empty for the others), its
    // rectangle from the plate's origin (x, y, width, height in millimetres)
    // and its RGBA PNG.
    std::vector<std::int32_t> logo_kinds;
    std::vector<std::string> logo_bed_types;
    std::vector<double> logo_rects;
    std::vector<std::string> logo_textures;
    // PartPlate::calc_imex_zones() of an IDEX/IQEX printer (is_imex): for every
    // mode a plate can be set to but Primary (imex_plate_mode_choices()), the
    // zones compute_imex_zone_layout() lays on a plate in that mode, each
    // clipped to the printable area and triangulated as init_model_from_poly()
    // fills it: the mode's name, the zone's kind (ImexZoneKind), its corner
    // count, and x, y of every corner. A plate draws the zones of the mode it
    // prints in (PartPlate::get_effective_imex_mode()); none for another printer.
    std::vector<std::string> imex_zone_modes;
    std::vector<std::int32_t> imex_zone_kinds;
    std::vector<std::int32_t> imex_zone_counts;
    std::vector<float> imex_zone_triangles;
    // imex_viz_theme (ImexVizTheme), whose colours render_imex_zones() draws them in.
    std::int32_t imex_viz_theme{0};
    // GCodeViewer::resolve_imex_marker_plan() of every mode a plate can be set
    // to but Primary whose plan has a secondary carriage, on this printable
    // area at its origin: the mode's name, the primary's physical head, the
    // primary's box offsets and the box (pri_box_offset_x, pri_box_offset_y,
    // box_wx, box_wy), and its carriage count. Every carriage
    // (ImexMarkerPlan::Carriage) then has its physical head and mirror_x,
    // mirror_y (1 or 0), x_term, y_term, box_offset_x, box_offset_y. The preview
    // places a secondary marker at term - pos on a mirrored axis and pos + term
    // on a tracked one; a mirrored term is for this plate at the origin, so
    // twice another plate's origin is added to it there.
    std::vector<std::string> imex_marker_modes;
    std::vector<std::int32_t> imex_marker_primary_heads;
    std::vector<float> imex_marker_boxes;
    std::vector<std::int32_t> imex_marker_counts;
    std::vector<std::int32_t> imex_marker_heads;
    std::vector<float> imex_marker_carriages;
    // PartPlate::calc_imex_ghosts() of every mode a plate can be set to but
    // Primary: for each secondary head that gets a ghost, the mode's name, the
    // physical head and imex_head_transform() of it (16 values, column-major)
    // on this printable area at its origin. A copy's ghost stands at that
    // transform times the copy's own (update_imex_ghost_transforms()), the
    // transform moved to the plate the copy stands on.
    std::vector<std::string> imex_ghost_modes;
    std::vector<std::int32_t> imex_ghost_heads;
    std::vector<double> imex_ghost_transforms;
    // PartPlate::update_exclusion_volume_preview_models() of the printer's
    // toolhead collision volumes (bed_exclude_volumes, extruder_bed_exclude_volumes)
    // on a plate at the origin, one entry per collision region the preview
    // draws (every extruder's but in the Shared mode, the first's alone): the
    // extruder it belongs to; its z range, from 0 when it has none; and four
    // corner counts with their corners (x, y) one after another in
    // exclusion_volume_points: the footprint's outline (counter-clockwise),
    // its triangles (the floor of a volume from the bed, the prism's cap),
    // the 1.6 mm border ribbon of a volume above the bed, and the 0.55 mm
    // border in its extruder's colour while the nozzles own their volumes
    // (show_nozzle_ownership); none for a printer without collision volumes.
    std::vector<std::int32_t> exclusion_volume_extruders;
    std::vector<double> exclusion_volume_ranges;
    std::vector<std::int32_t> exclusion_volume_counts;
    std::vector<float> exclusion_volume_points;
    // ... and the colour of every extruder's border, r, g, b, a each:
    // preview_colors of the project's filament map, decoded, or the fallback.
    std::vector<float> exclusion_extruder_colors;
    // PartPlate::belt_open_y(): a belt printer with belt_printer_infinite_y, whose
    // plates are open along Y for the containment tests (the drawn plate keeps its shape).
    bool belt_open_y{false};
    // Bed3D::render_gravity_arrow(): build_plate_tilt_up_direction(), the way the
    // layers lean on a tilted plate, x, y, z; empty for a plate that is not tilted.
    std::vector<double> gravity_up;
};

// What a zone of PartPlate::render_imex_zones() is: a secondary tool's copy
// or mirror zone, a carriage collision strip inside the primary zone, or the
// advisory band of imex_carriage_margin inside a strip.
enum class ImexZoneKind : std::int32_t {
    copy = 0,
    mirror = 1,
    collision = 2,
    margin = 3,
};

PlateDescription describe_plate(const ProfileSelection& profiles, const std::string& output_dir);

// Where an object stands relative to the build volume
// (ModelInstanceEPrintVolumeState).
enum class VolumeState : std::int64_t {
    // Inside the build volume, thus printable.
    inside = 0,
    // Across the plate boundary or above the build height: slicing is blocked.
    partly_outside = 1,
    // Entirely off the plate: not printed.
    outside = 2,
};

struct ModelInspection {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    std::int64_t facet_count{0};
    // ModelObject::get_object_stl_stats().open_edges: the edges of the
    // object's meshes that bound one triangle only.
    std::int64_t open_edges{0};
    // ... and its volume: the model parts' meshes scaled by the first copy,
    // whatever copy this is, as Plater::show_object_info() shows it.
    double volume{0.0};
    // Size of the placed object's bounding box, in millimetres.
    double size_x{0.0};
    double size_y{0.0};
    double size_z{0.0};
    // Centre of that bounding box, which scaling keeps in place (Selection's dragging centre).
    std::array<double, 3> box_center{};
    // World transformation of the object's instance, column-major 4 x 4.
    std::array<double, 16> instance_matrix{};
    VolumeState volume_state{VolumeState::inside};
    // The smallest sphere around the placed object (Selection::get_bounding_sphere),
    // which the rotation gizmo turns about.
    std::array<double, 3> sphere_center{};
    double sphere_radius{0.0};
    // The instance rotation in degrees, as the rotation window shows it
    // (Transformation::get_rotation_by_quaternion).
    std::array<double, 3> rotation_degrees{};
    // Size of the object's bounding box without the instance scaling
    // (Selection::get_full_unscaled_instance_bounding_box), which scale ratios refer to.
    std::array<double, 3> unscaled_size{};
    // Size of its volumes in its own coordinates
    // (Selection::get_full_unscaled_instance_local_bounding_box), which the
    // scale ratios in "Object coordinates" refer to.
    std::array<double, 3> local_size{};
};

// How the desktop app commits a manipulation of an object.
enum class Manipulation : std::int64_t {
    // GLCanvas3D::do_move(): an object above the plate drops onto it.
    move = 0,
    // GLCanvas3D::do_rotate(): an object that was not sunk into the plate rests on it.
    rotate = 1,
    // GLCanvas3D::do_scale(): as do_rotate().
    scale = 2,
    // GizmoObjectManipulation::reset_rotation_value(false): no rotation, same
    // offset and scale; then do_rotate().
    reset_rotation = 3,
    // GLGizmoFlatten: the face with face_normal turns down (Selection::flattening_rotate)
    // and the object rests on the plate.
    lay_on_face = 4,
    // ObjectList::toggle_auto_drop() turning auto drop on: ModelObject::ensure_on_bed().
    ensure_on_bed = 5,
    // GLCanvas3D::mirror_selection(): the copy mirrored along an axis about the
    // centre of its bounding box, then do_mirror(), which rests it on the plate as do_rotate().
    mirror_x = 6,
    mirror_y = 7,
    mirror_z = 8,
    // Selection::center(): the copy moved over the centre of the plate, then do_move().
    center = 9,
    // Selection::drop(): the copy moved down or up until it touches the plate,
    // whether it drops by itself or not.
    drop = 10,
    // Plater::changed_object() in the 3D view after a volume went:
    // ModelObject::ensure_on_bed(true), which leaves a sunk object sunk.
    object_changed = 11,
};

// How the desktop app's jobs place several objects of the plate at once.
enum class PlateManipulation : std::int64_t {
    // OrientJob from the toolbar: the selected objects, or every object when
    // none is selected, turn for the least support area and rest on the plate.
    auto_orient = 0,
    // ArrangeJob from the arrange options (prepare_all): every object arranged
    // on the plate with the arrange settings.
    arrange = 1,
    // Plater::on_config_change() for another printer: the objects stay where
    // they are, and whether they fit is judged against its build volume.
    update_print_volume_state = 2,
    // ArrangeJob from a menu (prepare_partplate): the copies on the plate or
    // over its edge arranged with the arrange settings; the ones off it stay.
    arrange_plate = 3,
    // FillBedJob with instances ("Fill bed with instances"): copies of the
    // selected object added while the free area of the plate holds more,
    // then the plate arranged as arrange_plate arranges it.
    fill_bed = 4,
};

// GLCanvas3D::ArrangeSettings for FFF printers, as the arrange options window sets them.
struct ArrangeSettings {
    // Spacing between objects in millimetres; 0 means auto spacing.
    double distance{0.0};
    bool enable_rotation{false};
    bool allow_multi_materials_on_same_plate{true};
    bool align_to_y_axis{false};
    // "Avoid extrusion calibration region", which a Bambu Lab printer that
    // scans its first layer keeps free (PartPlateList::preprocess_nonprefered_areas()).
    bool avoid_extrusion_cali_region{true};
};

// The jobs place_objects() runs (ArrangeJob, OrientJob and FillBedJob); a
// fill_bed job goes on as an arrange job, as FillBedJob::finalize() starts one.
enum class PlateJob : std::int32_t {
    arrange = 0,
    orient = 1,
    fill_bed = 2,
};

// Job::Ctl::update_status() of the running job: its percent and the name of
// the object it got to, empty at its start. Called on any thread.
using PlateJobProgressFn = std::function<void(PlateJob job, int percent, const std::string& name)>;

// A face the object can lie on, as GLGizmoFlatten offers it: a flat region of
// the convex hull, shrunk and rounded for display.
struct FlatteningPlane {
    // Outward normal in object coordinates.
    std::array<double, 3> normal{};
    // A convex polygon in object coordinates, x, y, z per point, counter-clockwise seen from outside.
    std::vector<float> vertices;
};

struct FlatteningPlanes {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // Largest first, at most 254 (GLGizmoFlatten::update_planes).
    std::vector<FlatteningPlane> planes;
};

// The faces the object can lie on with the instance transformation placement;
// its instances are not used. Every part printed with it counts, as
// GLGizmoFlatten::update_planes() takes the convex hull of the object's parts.
FlatteningPlanes describe_flattening_planes(const PlateObject& object, const ProfileSelection& profiles, const std::vector<double>& placement);

// Selection::get_bounding_sphere() and get_bounding_box_in_reference_system()
// of the volume at volume_index of object selected alone (Selection::Volume),
// its instance standing at placement.
struct VolumeDescription {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // The smallest sphere around the volume's convex hull in the world, which
    // the rotation gizmo turns it about.
    std::array<double, 3> sphere_center{};
    double sphere_radius{0.0};
    // Its box in ECoordinatesType World, Instance and Local, in that order:
    // the size along the axes of the reference system, and the centre in the
    // world.
    std::array<std::array<double, 3>, 3> box_sizes{};
    std::array<std::array<double, 3>, 3> box_centers{};
    // Plater::show_object_info() of the volume: its mesh's volume scaled by
    // its world transformation, its triangles and its open edges.
    double mesh_volume{0.0};
    std::int64_t facet_count{0};
    std::int64_t open_edges{0};
};

VolumeDescription describe_volume(
    const PlateObject& object,
    const ProfileSelection& profiles,
    const std::vector<double>& placement,
    std::size_t volume_index
);

// Loads an STL file, or the built-in 20 mm calibration cube when model_path is
// empty, places it as the desktop app places an object added to the plate that
// holds plate (Plater::priv::load_model_objects), and writes its mesh in object
// coordinates to mesh_path. Models read stay loaded while their objects are
// on the plate, so placing and slicing an object does not read its file again.
ModelInspection inspect_model(
    const std::string& model_path,
    const ProfileSelection& profiles,
    const std::string& mesh_path,
    const std::vector<PlateObject>& plate
);

// Commits a manipulation of the object, which stood at previous_placement, to
// the instance transformation placement (both column-major 4 x 4), as the
// desktop app does; the object's instances are not used. With auto_drop off
// (ModelInstance::auto_drop) the object is never moved onto the plate. Its
// parts count, as the desktop app drops and rests a ModelObject with all of
// its volumes. Reports the placed object without writing its mesh.
ModelInspection place_model(
    const PlateObject& object,
    const ProfileSelection& profiles,
    const std::vector<double>& previous_placement,
    const std::vector<double>& placement,
    bool auto_drop,
    Manipulation manipulation,
    const std::array<double, 3>& face_normal
);

// place_instance(): the manipulated copy as placed, and the other copies of
// its object that followed it (Selection::synchronize_unselected_instances()),
// each with its index among the object's copies.
struct InstancePlacement {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    ModelInspection inspection;
    std::vector<std::int32_t> synchronized_indexes;
    std::vector<ModelInspection> synchronized;
};

// place_model() of the copy at index instance of object, whose other copies
// stand where object.instances says. As the desktop canvas synchronizes the
// copies of an object (Selection::synchronize_unselected_instances()), a
// scale, a mirror, a tilt out of the plate's plane, laying on a face and a
// reset of the rotation also change the other copies, which keep their own
// rotation about Z; a copy that does not drop by itself also takes the
// manipulated one's height. Each copy that followed is committed by the rule
// of the manipulation (do_move() or do_rotate()).
InstancePlacement place_instance(
    const PlateObject& object,
    std::size_t instance,
    const ProfileSelection& profiles,
    const std::vector<double>& previous_placement,
    const std::vector<double>& placement,
    bool auto_drop,
    Manipulation manipulation,
    const std::array<double, 3>& face_normal
);

// The copies of one object as placed, in the object's order.
struct PlateObjectInspection {
    std::vector<ModelInspection> instances;
};

struct PlateInspection {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // Every object of the plate as placed, in the plate's order.
    std::vector<PlateObjectInspection> objects;
    // The number of plates afterwards: arranging every plate adds plates for
    // what the others do not hold.
    int plate_count{1};
    // After arranging, PartPlateList::rebuild_plates_after_arrangement()'s
    // order of the objects, by their first copy's arrange_order: the plate's
    // indexes in their new order; empty when the order stays.
    std::vector<int> object_order;
    // The job was cancelled and changed nothing (its finalize() ignores what it found); objects is empty.
    bool canceled{false};
    // ArrangeJob::check_unprintable(): the names of the objects with no area,
    // "Object %s has zero size and can't be arranged.", one notification each.
    std::vector<std::string> zero_size_objects;
};

// ObjectList::load_generic_subobject(): a shape added to the object as a part,
// a negative volume, a modifier, or a support blocker or enforcer. The shape
// takes shape_size, its dimensions in primitive_size_fields() order as
// PrimitiveSizeDialog asks for them, or else the size the desktop app gives it
// (a tenth of the largest side of the bed, a slab from the object's bounding
// box); it is placed beside the object as the desktop app places it, and its
// mesh is written to mesh_path for the 3D view.
ModelInspection add_object_part(
    const PlateObject& object,
    const std::string& shape,
    VolumeType type,
    const ProfileSelection& profiles,
    const std::string& mesh_path,
    const std::vector<double>& shape_size = {}
);

// Commits a manipulation of the objects of plate as the desktop app's job does.
// selected marks the objects auto orient turns, one flag per object, and the
// object fill_bed adds copies of; selected_instance is its selected copy, or -1
// when the whole object is selected. locked_plates marks the plates locked
// (PartPlate::is_locked), whose copies arranging and orienting leave alone.
// An object has as many copies afterwards as the result describes. The job
// tells progress what it got to; job numbers it for cancel_placement(), 0
// for one that cannot be cancelled.
PlateInspection place_objects(
    const std::vector<PlateObject>& plate,
    const std::vector<bool>& selected,
    const ProfileSelection& profiles,
    PlateManipulation manipulation,
    const ArrangeSettings& arrange_settings,
    int selected_instance = -1,
    const std::vector<bool>& locked_plates = {},
    // The settings of every plate (PartPlate's config), whose wipe_tower_x and
    // wipe_tower_y place the wipe towers arranging keeps clear of; none for no towers.
    const std::vector<ModelSettings>& plate_settings = {},
    const PlateJobProgressFn& progress = nullptr,
    std::int64_t job = 0
);

// Worker::cancel() of the job place_objects() runs as job, from any thread,
// before it starts too: it stops at its next Ctl::was_canceled() and answers
// canceled, or goes on in the phase that no longer can be (the arrangement
// after a bed fill keeps the copies the fill added).
void cancel_placement(std::int64_t job);

// The wipe tower of the plate, which the desktop app draws as a volume of its
// own (GLVolumeCollection::load_wipe_tower_preview): a box striped with the
// colours of the filaments printed on the plate. It stands where wipe_tower_x
// and wipe_tower_y of the project put it — the app keeps them among the
// settings of the plate — and its size follows the process preset and the
// objects on the plate (PartPlate::estimate_wipe_tower_size).
struct WipeTowerState {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // Whether the plate prints one at all: the process preset enables the prime
    // tower and the plate prints with more than one filament.
    bool shown{false};
    // Its front left corner on the plate (wipe_tower_x, wipe_tower_y).
    double x{0.0};
    double y{0.0};
    double width{0.0};
    double depth{0.0};
    // The tallest object of the plate, which the tower is printed up to.
    double height{0.0};
    // wipe_tower_rotation_angle, in degrees.
    double rotation{0.0};
    // prime_tower_brim_width, with a negative (automatic) width resolved.
    double brim_width{0.0};
    // The filaments printed on the plate (PartPlate::get_extruders), 1-based
    // and in order: the desktop app stripes the tower with their colours.
    std::vector<int> filaments;
    // What the object menu's Flush Options take from the edited process preset
    // (MenuFactory::append_menu_items_flush_options): enable_prime_tower, and
    // flush_into_infill, flush_into_objects and flush_into_support, which an
    // object follows unless it sets them itself. Described whether or not the
    // tower is shown.
    bool prime_tower{false};
    bool flush_into_infill{false};
    bool flush_into_objects{false};
    bool flush_into_support{false};
};

// Describes the wipe tower of the plate. Without wipe_tower_x and wipe_tower_y
// among the plate's settings it stands where the desktop app puts it first
// (PartPlateList::set_default_wipe_tower_pos_for_plate), so the answer also
// tells the app the position to keep.
WipeTowerState describe_wipe_tower(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const ModelSettings& plate_settings
);

// A message of Print::validate() (StringObjectException): its text, the copy
// it is about and the setting to look at.
struct ValidationMessage {
    // Empty for none.
    std::string text;
    // The object by its index on the plate, -1 for none; the copy of it, -1
    // for the object as a whole.
    std::int32_t object{-1};
    std::int32_t instance{-1};
    // opt_key: the setting the message is about; empty for none.
    std::string option;
};

// Plater::priv::update_background_process(): after every change the desktop
// app applies the plate to its print and validates it. The error blocks
// slicing and shows with the warnings as notifications; while it does, the
// sequential printing's clearance outlines (and the height limits of the
// copies printed before the last) show on the plate. Validation also numbers
// the copies in their print order (ModelInstance::arrange_order), which the
// labels show as "Sequence#" while the plate prints by object or in the
// object list's order.
struct PlateValidation {
    // False when the plate cannot be read.
    bool read{false};
    ValidationMessage error;
    // process_validation_warnings(): every warning, none empty.
    std::vector<ValidationMessage> warnings;
    // The outlines, each its point count, then x and y of every point in mm.
    std::vector<std::int32_t> clearance_counts;
    std::vector<double> clearance;
    // SequentialPrintClearance::set_polygons(): the outlines' union as
    // triangles, x and y of every corner; and the height limits as
    // triangles at their heights, x, y and z of every corner.
    std::vector<double> clearance_fill;
    std::vector<double> height_fill;
    // One number per copy of the plate, object by object, -1 for a copy that
    // is not printed; empty when the plate prints otherwise.
    std::vector<std::int32_t> sequence;
    // GCodeViewer::load_shells(): the objects the print holds (Print::objects()),
    // by their index on the plate, and the height each stands at above the
    // plate (SlicingParameters::object_print_z_min, which a raft raises).
    std::vector<std::int32_t> print_objects;
    std::vector<double> print_z_min;
    // GLCanvas3D::reload_scene()'s checks of the plate's filaments: the kind
    // of each warning the 3D editor shows (PlateNoticeKind) and its text.
    std::vector<std::int32_t> notice_kinds;
    std::vector<std::string> notice_texts;
    // GLCanvas3D::update_sequential_clearance() while the plate prints by
    // object, for every copy of every object passed, object by object: the
    // outline of its object at the first copy (m_hull_2d_cache), turned as
    // far as the copy is turned against that first copy, about the copy's
    // offset; each one's point count, then x and y of every point in mm; and
    // the copy's top (ModelObject::get_instance_max_z()). Empty while the
    // plate prints by layer.
    std::vector<std::int32_t> copy_hull_counts;
    std::vector<double> copy_hulls;
    std::vector<double> copy_tops;
    // PartPlate::has_imex_multimaterial_conflict(): the plate prints in a
    // parallel IDEX/IQEX mode with filaments Print::validate() refuses there,
    // which the warning badge on the plate's mode icon shows.
    bool imex_conflict{false};
    // PartPlate::max_broad_phase_intersecting_object_height() of every plate,
    // by its index: the top of the tallest printable copy on it whose outline
    // meets a footprint of the bed's excluded regions, up to which the
    // preview's prisms of its collision volumes rise (0 for none).
    std::vector<double> exclusion_heights;
    // PartPlate::m_exclusion_volume_intersection_triangles of every plate:
    // the parts of the copies inside an excluded region that applies to them
    // (ModelInstance::intersects_bed_exclude_region()), as triangles, x, y and
    // z of every corner in the scene's coordinates.
    std::vector<float> exclusion_intersections;
    // GLVolumeCollection::check_outside_state() on a printer with one
    // extruder: the copies of the current plate inside the build volume that
    // meet a collision volume, which turns them Colliding as a copy across the
    // plate's boundary is; their object's index and the copy's.
    std::vector<std::int32_t> exclusion_colliding_objects;
    std::vector<std::int32_t> exclusion_colliding_instances;
    // The colour of every extruder's collision volume border on the current
    // plate (PartPlate::update_exclusion_volume_preview_models()'s
    // preview_colors of its filament map), r, g, b, a each.
    std::vector<float> exclusion_extruder_colors;
};

// What a warning of the plate's filaments is about: EWarning::MixUsePLAAndPETG,
// MixtureFilamentIncompatible, NozzleFilamentIncompatible and FlushingVolumeZero.
enum class PlateNoticeKind : std::int32_t {
    mix_pla_petg = 0,
    mixture_incompatible = 1,
    nozzle_incompatible = 2,
    flushing_volume_zero = 3,
};

PlateValidation validate_plate(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const ModelSettings& plate_settings
);

// Plater.cpp's collect_imex_warnings() for the plates at [plates], by index
// among the plate_settings.size() plates of the project, whose objects stand
// in [objects]: before the slice button slices (on_action_slice_plate,
// on_action_slice_all), a plate in a parallel IDEX/IQEX mode warns of the
// bed temperatures and filament types of its tools that do not go together.
// One list per plate asked for, translated; empty for none.
std::vector<std::vector<std::string>> imex_pre_slice_warnings(
    const std::vector<PlateObject>& objects,
    const ProfileSelection& profiles,
    const std::vector<ModelSettings>& plate_settings,
    const std::vector<int>& plates
);

// The flushing volumes of the plate (WipingDialog): how much filament is
// pushed into the wipe tower when the print changes from one filament to
// another. OrcaSlicer keeps a matrix per nozzle in the project, one row per
// filament printed from, and works the volumes out from the filament colours
// when the project carries none.
struct FlushVolumes {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // How many filaments the plate has, which is the matrix's side.
    int filaments{0};
    // How many nozzles the printer has: the project keeps a matrix per nozzle.
    int nozzles{1};
    // nozzles * filaments * filaments, row by row: from the filament of the row
    // to the one of the column.
    std::vector<double> matrix;
    // The volumes OrcaSlicer works out from the colours, in the same shape.
    std::vector<double> automatic;
    // flush_multiplier, one per nozzle.
    std::vector<double> multipliers;
    // is_flush_config_modified(): the project's volumes are not the ones
    // OrcaSlicer would work out on its own, which its sidebar marks.
    bool modified{false};
};

// Describes the flushing volumes of the plate. flush_volumes_matrix and
// flush_multiplier among the plate's settings are the project's own; without
// them the answer holds the calculated volumes, which the app then keeps.
FlushVolumes describe_flush_volumes(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const ModelSettings& plate_settings
);

// What changed about the filaments of the plate, after which the desktop app
// works its flushing volumes out again (Sidebar::auto_calc_flushing_volumes).
enum class FlushVolumesChange : std::int64_t {
    // Sidebar::add_custom_filament(): the filament at index was added.
    filament_added = 0,
    // Sidebar::delete_filament(): the filament at index was taken out.
    filament_removed = 1,
    // on_filament_color_changed(): the colour of the filament at index changed.
    color_changed = 2,
    // on_select_preset() of a filament combo box: the filament at index prints with another preset.
    filament_changed = 3,
    // on_select_preset() of the printer combo box: another printer was selected.
    printer_changed = 4,
    // Tab::on_value_change() of long_retractions_when_cut or filament_long_retractions_when_cut.
    long_retraction_changed = 5,
};

// The project's flushing volumes after change, as the desktop app keeps them:
// the matrix brought to the filaments of the selection
// (PresetBundle::update_multi_material_filament_presets), then the volumes from
// and to the changed filament — or every filament — worked out from the
// colours again where the desktop app does it, following its "Auto flush
// after changing..." preference (auto_calculate_flush). updated tells whether
// the project's matrix or multipliers differ from the ones the plate held.
struct FlushVolumesUpdate {
    FlushVolumes volumes;
    bool updated{false};
};

FlushVolumesUpdate update_flush_volumes(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const ModelSettings& plate_settings,
    FlushVolumesChange change,
    std::int64_t index
);

// Applies the painted facets of the file at path to a volume of a loaded
// model, as a project does.
bool apply_painted_facets(Slic3r::ModelVolume& volume, const std::string& path);

// Writes the painted facets of a volume to path as the app keeps them, and
// returns the path; empty for a volume painted with nothing.
std::string painted_facets_of(const Slic3r::ModelVolume& volume, const std::string& path);

// PainterGizmoType of GLGizmoPainterBase.hpp: what a painting tool paints on
// a volume, each kind into facets of its own.
enum class PaintKind : std::int64_t {
    // GLGizmoFdmSupports: supported_facets, where supports are enforced or blocked.
    supports = 0,
    // GLGizmoSeam: seam_facets, where the seam is enforced or blocked.
    seam = 1,
    // GLGizmoMmuSegmentation: mmu_segmentation_facets, painted with the filaments of the plate.
    color = 2,
    // GLGizmoFuzzySkin: fuzzy_skin_facets, where the walls get fuzzy skin.
    fuzzy_skin = 3,
    // GLGizmoTextureDisplacement: texture_displacement_facet(slot), where a
    // texture layer displaces the surface; PaintPlacement::texture_slot says
    // which layer's.
    texture_displacement = 4,
};

// Which tool the finger paints with (GLGizmoPainterBase's ToolType and CursorType).
enum class PaintTool : std::int64_t {
    // A round brush that follows the finger and paints the facets within a
    // sphere around it (CursorType::SPHERE).
    brush = 0,
    // Smart fill: the facets that lie flat enough against the touched one.
    fill = 1,
    // Bucket fill: the whole surface up to its sharp edges.
    bucket = 2,
    // A round brush that paints what the camera sees under it, through the
    // model (CursorType::CIRCLE).
    circle = 3,
    // The gap fill (ToolType::GAP_FILL), which paints no strokes: set_gap_fill()
    // and fill_gaps() work it.
    gap_fill = 4,
    // Triangles (the brush with CursorType::POINTER): the one triangle of the
    // painting under the finger, as the painting split it.
    triangle = 5,
    // Height range (CursorType::HEIGHT_RANGE): every facet of the object from
    // the height the finger meets it at up PaintStroke::cursor_height.
    height_range = 6,
};

// One touch of the finger on a model being painted.
struct PaintStroke {
    // The finger's ray in world coordinates, as the 3D view casts it.
    double origin[3]{0.0, 0.0, 0.0};
    double direction[3]{0.0, 0.0, 0.0};
    // The rays of the finger's path on the screen back to where its last
    // touch was, that one last, an origin and a direction each, six numbers
    // apart (get_projected_mouse_positions()'s mouse positions after the first).
    std::vector<double> path;
    // The state to paint (EnforcerBlockerType): the filament, 1-based, for
    // colour; ENFORCER (1) or BLOCKER (2) for supports and the seam;
    // FUZZY_SKIN (1) for fuzzy skin. NONE (0) takes the paint off again.
    int state{0};
    // The brush's radius in millimetres (GLGizmoPainterBase::m_cursor_radius).
    double radius{2.0};
    // The height range's height in millimetres (m_cursor_height).
    double cursor_height{0.2};
    PaintTool tool{PaintTool::brush};
    // The angle the fills keep to (m_smart_fill_angle), in degrees.
    double angle{30.0};
    // "On highlighted overhangs only": the facets overhanging more than this
    // angle below the horizontal are the only ones painted
    // (m_highlight_by_angle_threshold_deg), in degrees; 0 paints anywhere.
    double overhang_angle{0.0};
    // The first touch of a stroke: the tool keeps the painting as it was, which
    // Undo returns to, once the stroke meets the model (the gizmo takes its
    // snapshot as the mouse button goes down on the object).
    bool starts{false};
    // The tool's "Section view" (ObjectClipper::get_clipping_plane()): its
    // normal and offset in world coordinates. The finger meets the model on
    // the near side alone and paints nothing beyond it; the offset of
    // ClippingPlane::ClipsNothing() clips nothing.
    double clipping_plane[4]{0.0, 0.0, 1.0, std::numeric_limits<double>::max()};
    // MeshRaycaster::unproject_on_mesh()'s sinking_limit: the finger passes by
    // the model under the plate, except in the assembly view.
    bool sinking_limit{true};
};

// What a painting session answers with: the triangles painted in each state,
// written as meshes for the 3D view, and, when the session is closed, the
// painted facets for the app to keep with the object.
struct PaintingState {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // Whether the stroke met the model at all.
    bool hit{false};
    // The states the model is painted with (PaintStroke::state), the mesh of
    // each, and the volume it lies on (ModelObject::volumes: the object's own
    // mesh, 0, in the object's coordinates; a part in its own); none while
    // nothing is painted.
    std::vector<int> states;
    std::vector<std::string> meshes;
    std::vector<int> volumes;
    // When the session closes, the file of the painted facets of the object's
    // own mesh and of each part, of every kind, as the app keeps them: the one
    // the session opened with while the volume's painting did not change.
    std::string facets;
    std::vector<std::string> part_facets;
    // Whether a stroke can be undone or redone inside the tool, which keeps a
    // stack of its own while it is open (the gizmo's UndoRedo::Stack).
    bool can_undo{false};
    bool can_redo{false};
};

// The copy a painting tool paints and where it stands (GLGizmoPainterBase's
// trafo matrices): in the 3D view, or in the assembly view at its assemble
// transformation, spread by the explosion ratio.
struct PaintPlacement {
    int instance{0};
    bool assembly_view{false};
    double explosion_ratio{1.0};
    // The texture displacement layer whose paint mask PaintKind::texture_displacement
    // paints (TextureDisplacementLayer::slot), 0 to TEXTURE_DISPLACEMENT_MAX_LAYERS - 1.
    int texture_slot{0};
};

// Opens a painting session of a kind for the object, which paints every model
// part of it with the facets it is already painted with (PlateObject::painted
// and ObjectPart::painted), as GLGizmoPainterBase keeps a selector per model
// part. The engine keeps the session until end_painting(), as the desktop
// gizmo keeps its selectors while it is open.
PaintingState begin_painting(
    const PlateObject& object,
    PaintKind kind,
    const ProfileSelection& profiles,
    // Where the meshes of the painted triangles are written,
    // "<prefix>-<volume>-<state>-<n>.mesh", named anew each time so the view
    // reads them again, and the painted facets of a volume once the session
    // closes, "<prefix>-<volume>.painted".
    const std::string& mesh_prefix,
    const PaintPlacement& placement = PaintPlacement()
);

PaintingState paint(const PaintStroke& stroke, const std::string& mesh_prefix);

// GLGizmoFuzzySkin's warning: fuzzy skin is "Disabled" for the object, by its
// own settings or else by the process preset, so the fuzzy skin painted on it
// does not take effect.
bool fuzzy_skin_disabled(const PlateObject& object, const ProfileSelection& profiles);

// The painting before the last stroke, or after the stroke undone last, as the
// gizmo's Undo and Redo bring it back.
PaintingState undo_painting(const std::string& mesh_prefix);
PaintingState redo_painting(const std::string& mesh_prefix);

// "Erase all": the painting of the session's kind is taken off the volume
// (TriangleSelector::reset()), which Undo brings back.
PaintingState clear_painting(const std::string& mesh_prefix);

// GLGizmoMmuSegmentation::remap_filament_assignments() of the painting: the
// facets of every model part painted with filament i + 1 take filament
// remap[i] + 1 (TriangleSelector::remap_triangle_state()), which Undo brings
// back; a remap that changes nothing leaves the painting as it is.
PaintingState remap_painting(const std::vector<int>& remap, const std::string& mesh_prefix);

// The gap fill tool (TriangleSelectorPatch::set_filter_state() and
// gap_area): while it is chosen, with a gap area of 0 or more in square
// millimetres, the meshes show the painting as the gap fill would leave it,
// every patch smaller than the area in the state around it; a negative area
// leaves the tool, and the meshes show the painting as it is.
PaintingState set_gap_fill(double gap_area, const std::string& mesh_prefix);

// "Perform" of the gap fill (TriangleSelectorPatch::update_selector_triangles):
// the patches smaller than the gap area take the state around them, which Undo
// brings back.
PaintingState fill_gaps(const std::string& mesh_prefix);

// Closes the session and reports the painted facets of every kind, the
// session's kind as it was painted.
PaintingState end_painting();

// The colours the 3D view draws on a painted object while no painting tool is
// open (GLVolume's mmu_segmentation_facets): the triangles of every filament
// of each model part, written as the tools write them, with their states and
// volumes; none for an object painted with no colour.
PaintingState painted_colors(const PlateObject& object, const ProfileSelection& profiles, const std::string& mesh_prefix);

// ModelVolume::update_extruder_count_when_delete_filament() and
// update_extruder_count() of the colours painted on the object's volumes
// (FacetsAnnotation::set_enforcer_block_type_limit()): with deleted_filament
// (from 1) the facets of that filament take replace_filament (from 1, 0 for
// none) and the facets of every filament after it the one before; then the
// facets beyond filament_count lose their colour. The other kinds of paint
// stay. The painting of the object's own mesh (facets) and of each part
// (part_facets) is written to files named after output_prefix; a volume
// painted with no colour keeps the file it had.
PaintingState renumber_painted_filaments(
    const PlateObject& object,
    int filament_count,
    int deleted_filament,
    int replace_filament,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// Sidebar::add_custom_filament() with mixed filaments: a physical filament goes
// in before them, and the paint of the filaments from first_filament (from 1)
// on moves up one, as their slots do (TriangleSelector::shift_states_above()).
PaintingState shift_painted_filaments(
    const PlateObject& object,
    int first_filament,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// What the desktop app's settings tabs edit (Preset::Type): the presets, and
// the settings an object or the plate overrides them with.
enum class PresetKind : std::int64_t {
    print = 0,
    filament = 1,
    printer = 2,
    // TabPrintObject: the process settings of one object (Preset::TYPE_MODEL).
    object = 3,
    // TabPrintPlate: the settings of the plate (Preset::TYPE_PLATE).
    plate = 4,
    // TabPrintPart: the settings of one part of an object.
    part = 5,
    // TabPrintLayer: the settings of one height range of an object.
    layer = 6,
};

// The sections of a preset combo box of the desktop app.
enum class PresetGroup : std::int64_t {
    // "User presets"
    user = 0,
    // "Bundle presets": presets of a subscribed preset bundle.
    bundle = 1,
    // "System presets"
    system = 2,
    // "Project-inside presets": the presets an opened project brought.
    project = 3,
    // "Unsupported presets": presets incompatible with the printer, shown
    // (and not selectable) with the Preferences' "Show unsupported presets".
    unsupported = 4,
};

// An entry of a preset combo box of the desktop app's sidebar, in the combo
// box's order.
struct PresetItem {
    // What choosing the entry selects: the preset name, or for a system printer
    // its printer model, which the printer combo box lists once.
    std::string name;
    // The text the combo box shows.
    std::string label;
    PresetGroup group{PresetGroup::system};
    // The submenu: the filament vendor of a system filament, the bundle of a
    // bundle preset, the grouping of user filaments the Preferences choose.
    std::string subgroup;
    // The submenu is one of OrcaSlicer's msgids ("Custom", "Unspecified",
    // "Project", "Unsupported"), which the app translates.
    bool subgroup_msgid{false};
    bool selected{false};
    // PresetComboBox::get_bmp(preset): the square of a filament's
    // default_filament_colour before the entry, the edited preset's for the
    // selected one; empty when the preset has no valid colour.
    std::string color;
};

// A value the edited preset changed, as UnsavedChangesDialog lists it: where
// its setting sits in the tab, and the value before and after the change.
struct PresetChange {
    // The option's id, as the tab's lines name it ("retraction_length#0").
    std::string id;
    // The page of the tab (Tab::translate_category), and the option group.
    std::vector<UiText> category;
    std::vector<UiText> group;
    std::vector<UiText> label;
    std::vector<UiText> old_value;
    std::vector<UiText> new_value;
};

// A point of a mixed filament's gradient curve (GradientAnchor of
// FilamentMixer.hpp): x the height from 0 to 1, y the first component's share,
// between 0.1 and 0.9, and the tangents a user bent it to, NaN for the ones the
// curve derives.
struct GradientPoint {
    double x{0.0};
    double y{0.0};
    double m_in{std::numeric_limits<double>::quiet_NaN()};
    double m_out{std::numeric_limits<double>::quiet_NaN()};
};

// MixedFilamentResult of the desktop's MixedFilamentDialog: two or three
// physical filaments printed in alternating sublayers.
struct MixedFilament {
    // The physical filaments, numbered from 1; 0 for a component not chosen.
    std::vector<int> components;
    // The share of each, in percent, summing to 100.
    std::vector<int> ratios;
    // A blend that changes with the height (two components only).
    bool gradient{false};
    // 0: from the first component's 90 % at the bottom to 10 % at the top; 1: the other way.
    int gradient_direction{0};
    // The gradient runs over each part's own height rather than the plate's.
    bool per_part_gradient{false};
    // The custom curve of the first component's share over the height; empty for
    // the straight line gradient_direction gives.
    std::vector<GradientPoint> gradient_curve;
};

// A mixed filament of the plate, as Sidebar::update_mixed_filament_list() shows it.
struct MixedFilamentSlot {
    // The slot among all filaments, from 0; mixed slots follow the physical ones.
    std::size_t slot{0};
    MixedFilament mix;
    // check_mixed_filament_integrity() or check_mixed_filament_type_consistency()
    // found a component deleted or of another type than the others.
    bool broken{false};
    // mixed_gradient_ramp(): the colours of a gradient from the bottom up; empty
    // when the slot prints one blend.
    std::vector<std::string> ramp;
};

// A blend the dialog's "Mixing Recommendations" offer
// (MixedFilamentDialog::rebuild_recommendation_items()).
struct MixedFilamentRecommendation {
    std::vector<int> components;
    std::vector<int> ratios;
    std::string color;
    // The tooltip: the components' names joined by " + ".
    std::string names;
};

// What MixedFilamentDialog shows for a mix as it is edited.
struct MixedFilamentPreview {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // The blended colour, "#RRGGBB", and for a gradient of two components its
    // ramp from the bottom up (the "Effect Preview").
    std::string color;
    std::vector<std::string> ramp;
    // update_ok_button_state(): OK waits for every component to be chosen, and
    // for them all to be of one type. With several types, the components by
    // type, which the warning lists as "Slot 1, 2 (PLA); Slot 3 (PETG)".
    bool has_unselected{false};
    std::vector<std::string> mismatched_types;
    std::vector<std::vector<int>> mismatched_slots;
    std::vector<MixedFilamentRecommendation> recommendations;
};

// An ExtruderGroup of the sidebar's printer section (Plater.cpp), as
// Sidebar::update_presets() fills it for the selected printer: the left and
// right cards of a Bambu Lab printer with two extruders, or the card of
// another printer, which reads its nozzle out and chooses its flow.
struct ExtruderCard {
    // The extruder its combo boxes edit; -1 for the card of a printer that is
    // not a dual one (single_extruder), whose flow is extruder 0's
    // (TabPrinter::set_extruder_volume_type()).
    int extruder{-1};
    // Its title, an msgid: DevPrinterConfigUtil::get_toolhead_display_name()
    // of the printer type for a dual card ("Left Nozzle", "Main Nozzle"),
    // "Nozzle" for the other one.
    std::string title;
    // combo_diameter, which only the dual cards show: the printer variants of
    // the printer model with the extruder's own nozzle, and the one it selects
    // (update_extruder_diameter); empty for the other card.
    std::vector<std::string> diameters;
    std::string diameter;
    // combo_flow (update_extruder_variant): the nozzle volume types the
    // extruder offers, NozzleVolumeType values with their labels (msgids), the
    // one project_config's nozzle_volume_type selects, and whether the card
    // shows the combo (the printer has flow variants).
    std::vector<int> flow_types;
    std::vector<std::string> flow_labels;
    int flow_type{-1};
    bool flow_shown{false};
    // AMSCountPopupWindow::UpdateAMSCount(): the AMS of four slots and of one
    // slot set for a dual card's extruder (PresetBundle::extruder_ams_counts).
    int ams4{0};
    int ams1{0};
};

struct PresetState {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // GUI_App::config_wizard_startup() would run the Setup Wizard: the app had
    // no configuration yet, or only default printers are installed.
    bool setup_required{false};
    // The selected printer, first filament, and process presets.
    ProfileSelection selection;
    // project_config's filament_colour: the colour of every filament, "#RRGGBB".
    std::vector<std::string> filament_colors;
    // project_config's filament_multi_colour and filament_colour_type as they
    // are: the colours of every filament, space separated, and whether they
    // fade ("0") or stand apart, which the sidebar's swatches draw
    // (get_extruder_color_icons()) and its colour picker opens with
    // (filament_color_picker_value() of PresetComboBoxes.cpp).
    std::vector<std::string> filament_multi_colors;
    std::vector<std::string> filament_colour_types;
    // filament_type of every filament's preset ("PLA", "PETG" ...), which the
    // send dialog of a printer with material boxes matches its slots by.
    std::vector<std::string> filament_types;
    // DynamicPrintConfig::get_filament_type()'s displayed type of every
    // filament's preset ("Sup.PLA" for a support PLA), which the assembly
    // view's filament buttons show.
    std::vector<std::string> filament_display_types;
    // PresetBundle::num_physical_filaments(): the slots of real filaments,
    // which come first; the mixed filaments after them (filament_is_mixed).
    std::size_t physical_filaments{0};
    std::vector<MixedFilamentSlot> mixed_filaments;
    // PlaterPresetComboBox::update() for printers and the first filament.
    std::vector<PresetItem> printers;
    std::vector<PresetItem> filaments;
    // TabPresetComboBox::update() of the process tab.
    std::vector<PresetItem> processes;
    // TabPresetComboBox::update() of the printer and filament tabs: every
    // visible preset by its own name, without the sidebar's printer models.
    std::vector<PresetItem> tab_printers;
    std::vector<PresetItem> tab_filaments;
    // Sidebar::update_presets(): the nozzle diameters of the selected printer
    // model and the one of the selected printer, "0.4".
    std::vector<std::string> nozzle_diameters;
    std::string nozzle_diameter;
    // Tab::may_discard_current_dirty_preset(): nothing was selected, because
    // the edited preset of changed_kind, changed_preset, has the unsaved
    // changes below. The app asks the user and selects again with the answers
    // to this question and the ones before it.
    bool asks_unsaved_changes{false};
    PresetKind changed_kind{PresetKind::print};
    std::string changed_preset;
    std::vector<PresetChange> unsaved_changes;
    // The changes can be moved to the preset that is selected (the dialog's
    // Transfer button, which a printer and a filament of another type lack).
    bool can_transfer{false};
    // The changes are a dependent preset's, which a printer of other extruder
    // variants does not take whole: the ids of the changes its Transfer leaves
    // behind, the values of the extruder variants. It warns "Use Modified
    // Value" when one of them is ticked (Tab::may_discard_current_dirty_preset()
    // with no_transfer_variant).
    std::vector<std::string> transfer_dropped;
    // The dialog's Cancel goes on with the selection, as the changed preset
    // depends on the selected one and suits the new one; it keeps its changes.
    bool cancel_selects{false};
    // The name its Save button suggests (SavePresetDialog::Item::Item()), and
    // whether the preset is saved under its own name without asking one
    // (UnsavedChangesDialog::save(): Preset::can_overwrite()).
    std::string save_name;
    bool save_name_copy_suffix{false};
    bool save_can_overwrite{false};
    // The plate types the selected printer model supports, curr_bed_type's
    // values with their labels, as the sidebar's plate type combo box and
    // PlateSettingsDialog list them (every type for a printer without a
    // system model).
    std::vector<std::string> bed_type_values;
    std::vector<std::string> bed_type_labels;
    // The plate type of the project (project_config's curr_bed_type value),
    // whether the sidebar chooses it (a Bambu Lab printer, or one that
    // supports several plate types), and whether PlateSettingsDialog chooses
    // a plate's own (a Bambu Lab printer).
    std::string bed_type;
    bool bed_type_selectable{false};
    bool plate_bed_type_selectable{false};
    // Sidebar::should_show_SEMM_buttons(): one extruder printing several
    // materials, or a Bambu Lab printer, which adds filaments, and with
    // several takes them away, merges them and edits their flushing volumes.
    bool multi_material_buttons{false};
    // Sidebar::update_presets(): the printer is an i3 (printer_structure),
    // whose arrangement aligns to the Y axis.
    bool i3_structure{false};
    // GUI_App::global_print_sequence() is by object, which picks the arrange
    // settings of sequential printing (GLCanvas3D::get_arrange_settings()).
    bool sequential_print{false};
    // The printer's min_layer_height of each extruder, which get_min_layer_height()
    // of the object list reads for its height ranges.
    std::vector<double> min_layer_heights;
    // Sidebar::update_printer_thumbnail(): the cover of the printer's model,
    // <resources>/profiles/<vendor>/<model>_cover.png; empty for the
    // placeholder of a model without one.
    std::string printer_cover;
    // Sidebar::update_presets(): label_nozzle_type, the nozzle type of the
    // first extruder ("Hardened Steel", "Stainless Steel", "Tungsten Carbide",
    // "Brass"), "-" for another.
    std::string nozzle_type;
    // PresetBundle::get_printer_extruder_count(), which hides the sidebar's
    // nozzle combo box from two extruders on (Sidebar::priv::layout_printer()).
    int extruder_count{1};
    // pellet_modded_printer: the sidebar's filament section is titled "Pellets".
    bool pellet_printer{false};
    // An IDEX/IQEX printer (is_imex): the modes a plate can be set to, in the
    // order the plate's mode icon cycles them (imex_plate_mode_choices(),
    // Primary first), and the icon each shows (ImexModeKind of IMEXHelpers.hpp,
    // PartPlate::render()'s PLATE_IMEX_MODE_ID icon); empty for another printer.
    std::vector<std::string> imex_modes;
    std::vector<std::int32_t> imex_mode_kinds;
    // imex_parallel_mode of the edited process preset, which a plate on Primary
    // prints in (PartPlate::get_effective_imex_mode()).
    std::string imex_process_mode;
    // An IDEX/IQEX printer's effective_physical_extruder_map(PresetBundle): the
    // physical head of every nozzle slot, which the ghosts and the preview's
    // carriages resolve a head's filament with (resolve_filament_for_head())
    // and the ghost's filament picker lists the slots of a head from; empty
    // for another printer.
    std::vector<std::int32_t> imex_physical_extruder_map;
    // Sidebar::priv::layout_printer() and Sidebar::update_presets(): the left
    // and right cards of a Bambu Lab printer with two extruders (extruder 0
    // left), or the one card of another printer when it has flow variants;
    // none otherwise.
    std::vector<ExtruderCard> extruder_cards;
};

// The preset combo boxes for the selection the app configuration remembers.
PresetState describe_presets();

// combo_flow of an extruder card (ExtruderGroup::create_nozzle_row()): the
// extruder, -1 for the card of a printer that is not a dual one, takes the
// nozzle volume type (NozzleVolumeType), which the app configuration
// remembers for the printer (TabPrinter::set_extruder_volume_type()).
PresetState select_nozzle_volume_type(int extruder, int volume_type);

// AMSCountPopupWindow::SetAMSCount(): the AMS of four slots and of one slot
// installed on the extruder of a dual card, which the filament grouping plans
// with (PresetBundle::extruder_ams_counts).
PresetState set_extruder_ams_count(int extruder, int ams4, int ams1);

// Plater::priv::on_select_bed_type(): the project prints on the plate type of
// value, one of curr_bed_type's, which the app configuration remembers for the
// selected printer.
PresetState select_bed_type(const std::string& value);


// What a preset choice selects.
enum class PresetChoice : std::int64_t {
    // A printer preset by name (Tab::select_preset): the process and filament
    // the printer last used, or compatible ones, are selected with it.
    printer = 0,
    // A system printer model of the printer combo box: its preset with the
    // selected printer's nozzle, or another one (PresetBundle::get_similar_printer_preset).
    printer_model = 1,
    // A nozzle diameter of the selected printer model (Sidebar::priv::switch_diameter).
    nozzle_diameter = 2,
    // A filament preset by name, as the filament tab selects it (Tab::select_preset):
    // the slot being edited takes it, or the only one (Sidebar::update_presets()).
    filament = 3,
    // A process preset by name; the filament changes when it is not compatible with it.
    process = 4,
    // The preset of the only filament, chosen in the combo box of its slot:
    // the slot takes the preset's colour (PresetComboBox::update_ams_color()),
    // then the filament tab selects it (Plater::priv::on_select_preset()).
    slot_filament = 5,
    // The edit button of a filament slot, by its index (Sidebar::edit_filament(),
    // PlaterPresetComboBox::switch_to_tab()): the filament tab selects the
    // slot's preset and edits that slot (Sidebar's editing_filament).
    edit_filament = 6,
    // The diameters the left and right cards of a Bambu Lab printer with two
    // extruders show, separated by commas (Sidebar::priv::switch_diameter(false)):
    // equal ones select the printer of that variant, as nozzle_diameter does;
    // different ones go into the edited printer's nozzle_diameter, which the
    // preset then has as an unsaved change.
    extruder_diameters = 7,
};

// What happens to the unsaved changes of the edited preset when another one is
// selected (UnsavedChangesDialog's buttons).
enum class PresetChangeAction : std::int64_t {
    // Ask: a dirty preset selects nothing and reports its changes.
    ask = 0,
    // The changed values move to the preset that is selected (Tab::cache_config_diff).
    transfer = 1,
    // The changes are lost with the preset they were made in.
    discard = 2,
    // The dialog was closed (wxID_CANCEL): the selection stops, unless the
    // question was about a dependent preset the new one keeps.
    cancel = 3,
};

// An answer of UnsavedChangesDialog: its button, and the changes whose box
// was left unticked (UnsavedChangesDialog::m_option_checks), by the ids of
// PresetChange. A Transfer moves only the ticked ones
// (get_selected_options()); none unticked moves every change.
struct PresetChangeAnswer {
    PresetChangeAction action{PresetChangeAction::ask};
    std::vector<std::string> unselected;
};

// The changes UnsavedChangesDialog of a project left unticked, by the kind of
// their preset (get_unselected_options(type)).
using UnselectedOptions = std::map<PresetKind, std::vector<std::string>>;

// Selects a preset as the desktop app's sidebar does and remembers the
// selection in the app configuration (PresetBundle::export_selections).
// Tab::select_preset() asks about the unsaved changes of the edited preset,
// then about the ones of the presets that depend on it: answers holds what
// the user answered so far, in that order. The changes are kept, moved, or
// lost once every question is answered; saving them is a request of the
// settings tab, after which the preset is not asked about any more.
PresetState select_preset(PresetChoice choice, const std::string& value, const std::vector<PresetChangeAnswer>& answers);
// The answers with every change ticked.
PresetState select_preset(PresetChoice choice, const std::string& value, const std::vector<PresetChangeAction>& answers);
// The selection with the answer to its first question, or none.
PresetState select_preset(PresetChoice choice, const std::string& value, PresetChangeAction action = PresetChangeAction::ask);

// A preset a settings tab edits with unsaved changes
// (Tab::current_preset_is_dirty), as UnsavedChangesDialog lists it when a
// project is created or another one is loaded.
struct DirtyPreset {
    PresetKind kind{PresetKind::print};
    // The edited preset's name.
    std::string name;
    // Preset::can_overwrite(): its changes are saved into it; a system,
    // default or external preset is saved under a name SavePresetDialog asks.
    bool can_overwrite{false};
    std::string save_name;
    bool save_name_copy_suffix{false};
    std::vector<PresetChange> changes;
};

struct DirtyPresets {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<DirtyPreset> presets;
};

// GUI_App::has_current_preset_changes(): the presets of the process, filament
// and printer tabs that have unsaved changes, in that order.
DirtyPresets dirty_presets();

// reset_modifications() of GUI_App::check_and_keep_current_preset_changes():
// every tab's preset loses its unsaved changes.
PresetState discard_preset_changes();

// Plater::priv::reset() for a new project: the presets the project before
// brought go (PresetBundle::reset_project_embedded_presets). With kept, the
// Transfer of GUI_App::check_and_keep_current_preset_changes(): every preset
// with unsaved changes first keeps those whose box was ticked
// (Tab::cache_config_diff(get_selected_options(type))), all but kept's, and
// the presets left selected take them (apply_keeped_preset_modifications()).
PresetState reset_project_presets(const UnselectedOptions* kept = nullptr);

// GUI_App::update_saved_preset_from_current_preset(), when a project is saved
// or a new one starts: the edited presets are what the project has.
void update_saved_presets();

// A colour of Bambu Lab's filament catalogue, filaments_color_codes.json
// (FilamentColorCode of EncodedFilament.hpp).
struct FilamentColorCode {
    // fila_color_code, e.g. "10300".
    std::string code;
    // FilamentColor::m_colors as "#RRGGBBAA", in the order its set keeps them
    // (by hue, saturation, value and alpha).
    std::vector<std::string> colors;
    // FilamentColor::ColorType: 0 one colour, 1 several, 2 a gradient.
    int type{0};
    // fila_color_name: each language code ("en", "de", ...) beside the name in it.
    std::vector<std::string> name_languages;
    std::vector<std::string> names;
};

// What PlaterPresetComboBox's clr_picker hands FilamentPickerDialog for the
// filament of a sidebar slot.
struct FilamentColorCodes {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // fila_type: the combo box's value without the modified mark.
    std::string filament_type;
    // is_official: it starts with "Bambu", and the dialog is offered.
    bool official{false};
    // get_cur_color_info(): the slot's colours, as FilamentColorCode::colors, and type.
    std::vector<std::string> current_colors;
    int current_type{0};
    // FilamentColorCodes::GetFilamentColor2CodeMap() of the preset's filament
    // id (FilamentColorCodeQuery::GetFilaInfoMap()), in the map's order; none
    // when the catalogue has no colours for it (IsDataLoaded() is false).
    std::vector<FilamentColorCode> codes;
    // GetColorCode() of the slot's colours: their entry of codes, or -1.
    std::int64_t current_code{-1};
};

// The colours FilamentPickerDialog offers for the filament at filament_index.
FilamentColorCodes filament_color_codes(std::int64_t filament_index);

// Sidebar::add_custom_filament(): another filament joins the plate, up to
// MAXIMUM_EXTRUDER_NUMBER, with color ("#RRGGBB"), or without one the next
// colour of OrcaSlicer's palette (Plater::get_next_color_for_filament()),
// which goes round over the app's run.
PresetState add_filament(const std::string& color = {}, const std::string& preset_name = {});

// Sidebar::delete_filament(): the filament at index leaves the plate; the first
// one cannot, as the desktop app keeps at least one. A mixed filament leaves the
// same way, and the mixes lose a physical filament that leaves.
PresetState remove_filament(std::int64_t index);

// Sidebar::add_mixed_filament() after the dialog's OK: the mix joins the plate as
// the last slot, coloured with its blend; at least two physical filaments.
PresetState add_mixed_filament(const MixedFilament& mix);

// Sidebar::edit_mixed_filament() after the dialog's OK: the mixed slot takes the
// mix and its blend.
PresetState edit_mixed_filament(std::int64_t slot, const MixedFilament& mix);

// The dialog's preview, OK state and recommendations for the mix.
MixedFilamentPreview preview_mixed_filament(const MixedFilament& mix);

// DecomposeMode of OrcaSlicer 2.5's ColorDecomposeDialog
// (ColorDecomposeRecipeMode): a mix of the project's own filaments, or of the
// standard CMYW or RYBW base colours.
enum class ColorDecomposeMode : std::int64_t {
    material_list = 0,
    cmyw = 1,
    rybw = 2,
};

// DecomposeBaseColor
enum class DecomposeBaseColor : std::int64_t {
    none = 0,
    cyan = 1,
    magenta = 2,
    yellow = 3,
    white = 4,
    red = 5,
    green = 6,
    blue = 7,
};

// DecomposeComponent: its colour ("#RRGGBB"), its share in percent, the
// physical filament it is (numbered from 1 among the physical filaments, -1
// for a standard base colour) and that base colour.
struct DecomposeComponent {
    std::string color;
    int ratio{50};
    int filament{-1};
    DecomposeBaseColor base{DecomposeBaseColor::none};
};

// DecomposeMissingComponent: a standard base colour the project has no
// filament of, which Sidebar::decompose_filament_color() adds as a physical
// filament: the component it becomes, its official colour, the preset it takes
// (find_decompose_standard_preset_name(), empty for the default one), and the
// colour and basic type ("PLA Basic") the question names it by.
struct DecomposeMissingComponent {
    std::size_t component{0};
    std::string color;
    std::string preset;
    DecomposeBaseColor base{DecomposeBaseColor::none};
    std::string basic_type;
};

// ColorDecomposeResult of a mode, and what the sidebar's OK makes of it:
// new_physical is count_decompose_new_physical_filaments(), the filament limit
// warning's count; mixable says whether prepare_decompose_mixed_result() makes
// a mix of it, whose components are numbered from 1 among all filaments, 0 for
// each one of missing.
struct ColorDecomposeResult {
    ColorDecomposeMode mode{ColorDecomposeMode::material_list};
    std::string matched_color;
    std::vector<DecomposeComponent> components;
    std::size_t new_physical{0};
    bool mixable{false};
    MixedFilament mix;
    std::vector<DecomposeMissingComponent> missing;
};

// What ColorDecomposeDialog shows for a target colour: the physical filaments
// (Sidebar::collect_physical_filament_info()) with the types the dialog goes
// by (filament_type_for_color_decompose()) and whether their preset is an
// official Bambu Lab basic one; the source filament among them, -1 for none;
// the number of filaments of the plate; the preferred type the results were
// computed for; and the result of each mode (compute_decomposition()), in
// ColorDecomposeMode's order.
struct ColorDecomposition {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::string target;
    std::vector<std::string> colors;
    std::vector<std::string> names;
    std::vector<std::string> types;
    std::vector<bool> official;
    int source{-1};
    std::size_t filament_count{0};
    std::string preferred_type;
    std::vector<ColorDecomposeResult> results;
};

// ColorDecomposeDialog of the filament at slot (Sidebar::decompose_filament_color()),
// or of target with no source filament (slot -1, TextureImportDialog's
// "Decompose Color"); target, when given, stands for the slot's colour. An
// empty preferred_type is the one the dialog opens with.
ColorDecomposition decompose_color(std::int64_t slot, const std::string& target, const std::string& preferred_type);

// lookup_standard_recipe() of a colour for "PLA Basic", which
// TextureImportDialog::apply_auto_standard_mix() makes a mix of: the colour the
// recipe gives, and its base colours with their shares; invalid without one.
struct StandardRecipe {
    bool valid{false};
    std::string matched_color;
    std::vector<std::string> colors;
    std::vector<int> ratios;
};

// The recipe of each of colors in mode (cmyw or rybw).
std::vector<StandardRecipe> standard_recipes(const std::vector<std::string>& colors, ColorDecomposeMode mode);

// The preset of the filament at index (PlaterPresetComboBox of that slot,
// Plater::priv::on_select_preset()): the slot takes the preset's colour
// (update_ams_color()); with several filaments the slot takes the preset
// alone, and the only one goes through the filament tab, which asks about its
// unsaved changes.
PresetState select_filament(std::int64_t index, const std::string& name, PresetChangeAction action = PresetChangeAction::ask);

// PlaterPresetComboBox::sync_colour_config() after the colour picker's OK: the
// filament's colours ("#RRGGBB", or "#RRGGBBAA" with transparency) as
// filament_multi_colour keeps them, the first one as its filament_colour, and
// whether they fade (filament_colour_type "0") or stand apart ("1").
PresetState set_filament_color(std::int64_t index, const std::vector<std::string>& colors, bool gradient);

// ParamsDialog closing (Sidebar::finish_param_edit()): the filament tab edits
// no slot any more.
void finish_filament_edit();

// Tab::validate_filament_temperature_pairs() of the edited filament preset,
// which Orca runs before its save dialog and as the material settings close:
// the preset's name and its "Temperature Safety Check" message in the engine's
// language, or nothing when the preset has no unsaved changes, every pair of
// first-layer and other-layer temperatures is within its limit, or the user
// asked not to be warned about the preset again while the app runs.
std::vector<std::string> filament_temperature_warning();

// "Don't warn again for this preset" of the Temperature Safety Check, for the
// app's run (s_filament_temp_pair_warning_suppressed_for_session).
void suppress_filament_temperature_warning(const std::string& preset);

// A printer model of the Setup Wizard's printer page.
struct SetupPrinterModel {
    std::string vendor;
    std::string model;
    std::string name;
    std::vector<std::string> nozzle_diameters;
    // Filament presets the wizard selects with the model (default_materials).
    std::vector<std::string> default_materials;
    // The cover image file.
    std::string cover;
    // The nozzle diameters the app configuration has installed.
    std::vector<std::string> installed_nozzles;
};

struct SetupPrinters {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<SetupPrinterModel> models;
};

// Every printer model of the vendor bundles, as GuideFrame::LoadProfileData() lists them.
SetupPrinters describe_setup_printers();

// A filament preset of the Setup Wizard's filament page.
struct SetupFilament {
    std::string name;
    std::string vendor;
    std::string type;
    // Indices of the requested printer models the filament is compatible with,
    // with any of their nozzle diameters; empty for a filament the wizard
    // offers for every printer.
    std::vector<std::int32_t> models;
    // Installed, or a default material of a requested model (save_userguide_models).
    bool selected{false};
};

struct SetupFilaments {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<SetupFilament> filaments;
};

// The filaments of the Setup Wizard's filament page for the printer models
// (model ids) chosen on its printer page.
SetupFilaments describe_setup_filaments(const std::vector<std::string>& models);

// The Setup Wizard's Finish (GuideFrame::SaveProfile() and apply_config()):
// installs the printer models (model ids), each with all its nozzle diameters,
// and the filaments in place of the installed ones, selects the first printer
// the wizard added (PresetBundle::apply_vendor_config), and saves the configuration.
// With keep_changes, the changes unselected left unticked stay behind.
PresetState apply_setup(const std::vector<std::string>& models, const std::vector<std::string>& filaments, bool keep_changes = false,
                        const UnselectedOptions& unselected = {});

// GuideFrame::apply_config()'s check_unsaved_preset_changes: the wizard
// installs other printers or filaments than the app configuration has, after
// which the presets' unsaved changes are asked about. With keep_changes,
// apply_setup() moves them into the presets the wizard leaves selected
// (cache_config_diff() and apply_keeped_preset_modifications()).
bool setup_changes_installation(const std::vector<std::string>& models, const std::vector<std::string>& filaments);

// GuideFrame::run() when the wizard closes while only default printers are
// installed: OrcaSlicer's default printer and filament. Saves the configuration,
// so the wizard is not required again.
PresetState apply_default_setup();

// OrcaSlicer's PresetUpdater for the system profiles of a vendor. The app asks
// the server and downloads the bundle the answer names; the engine tells what
// to ask, keeps the bundle in its cache (data_dir/ota/profiles) and installs
// from there the bundles newer than the installed ones.

// PresetUpdater::sync() at start-up and check_vendor_update() when another
// printer is selected: the vendor of the edited printer preset, empty for a
// printer of the user's own, and the address its check asks
// (AppConfig::profile_update_url() with the vendor and OrcaSlicer's version).
// enabled is false in stealth mode, always until the Setup Wizard finished,
// and without "Update built-in presets automatically." (sync_system_preset);
// the url is empty then, and for a vendor asked about before while the app
// runs (checked_vendors).
struct ProfileUpdateRequest {
    bool enabled{false};
    std::string vendor;
    std::string url;
};

// startup also removes the downloads a check left behind (prune_tmps()).
ProfileUpdateRequest profile_update_request(bool startup);

// sync_vendor_config() with the server's answer to the check of vendor: its
// HTTP status (0 for no answer), its body, and the error that came instead of
// a success. The address of the newer bundle the answer names, with the
// vendor's cache cleared and the file of the cache the bundle is downloaded
// into; both empty when the answer names none.
struct ProfileDownload {
    std::string url;
    std::string path;
};
ProfileDownload profile_update_answer(const std::string& vendor, int http_status, const std::string& body, const std::string& error);

// extract_file(): the bundle downloaded for vendor unpacked into the cache and
// the download removed; false when it could not be unpacked.
bool cache_profile_update(const std::string& vendor);

// A bundle of the cache newer than the installed one (PresetUpdater's Update
// of a vendor's json file): the vendor, the version the cache has
// (Semver::to_string()), the changelog kept beside it, and whether it installs
// without asking (force_update).
struct ProfileUpdate {
    std::string vendor;
    std::string version;
    std::string changelog;
    bool forced{false};
};

// get_config_updates(): the bundles of the cache newer than the installed ones.
std::vector<ProfileUpdate> profile_updates();

// perform_updates() of get_config_updates(): the vendors' json files and
// folders copied from the cache over the installed ones. False when a copy
// failed.
bool perform_profile_updates();

// reload_configs_update_gui() after its question about unsaved changes: the
// presets loaded again with the installed bundles
// (load_presets(EnableSilentDisableSystem)) and every tab with them
// (load_current_presets()).
PresetState reload_system_presets();

// OrcaSlicer's Troubleshoot Center (TroubleshootDialog): its Profiles section.

// create_item_loaded_profiles()'s grid, Active / System + User of the
// printers, filaments and processes, and GetProfilesOverview(), the JSON its
// "Export..." writes; the JSON is empty while the engine is not ready.
// system_cleaned: "Clean system profiles cache" was confirmed, and the
// engine's next start removes the folder.
struct ProfilesOverview {
    std::string json;
    std::int32_t printers_active{0};
    std::int32_t printers_system{0};
    std::int32_t printers_user{0};
    std::int32_t filaments_active{0};
    std::int32_t filaments_system{0};
    std::int32_t filaments_user{0};
    std::int32_t processes_active{0};
    std::int32_t processes_system{0};
    std::int32_t processes_user{0};
    bool system_cleaned{false};
};

ProfilesOverview profiles_overview();

// RebuildSystemProfiles(): the desktop app removes the system folder of the
// data directory and starts again, which installs the bundles of the
// resources anew. The engine keeps the presets it loaded from the folder
// until it starts again, so the folder goes at that start; false when that
// could not be arranged.
bool clean_system_profiles();

// initialize() before it installs the bundles: the system folder of data_dir
// removed when clean_system_profiles() asked for it.
void remove_cleaned_system_profiles(const std::string& data_dir);


// Which settings the tabs show (ConfigOptionMode). The app configuration keeps
// "user_mode"; with "developer_mode" the tabs show develop settings too.
enum class SettingsMode : std::int64_t {
    simple = 0,
    advanced = 1,
    expert = 2,
    develop = 3,
};

// A setting as PrintConfigDef defines it (ConfigOptionDef). Texts are the
// untranslated msgids of the desktop app.
struct SettingDefinition {
    std::string key;
    // ConfigOptionType
    std::int64_t type{0};
    std::string label;
    std::string full_label;
    std::string category;
    std::string tooltip;
    // A unit, usually.
    std::string sidetext;
    // ConfigOptionMode
    std::int64_t mode{0};
    // ConfigOptionDef::GUIType
    std::int64_t gui_type{0};
    std::string gui_flags;
    std::vector<std::string> enum_values;
    std::vector<std::string> enum_labels;
    // -FLT_MAX and FLT_MAX when unbounded.
    double min{0.0};
    double max{0.0};
    bool nullable{false};
    bool readonly{false};
    bool multiline{false};
    bool full_width{false};
    bool is_code{false};
    std::int32_t height{-1};
};

struct SettingDefinitions {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<SettingDefinition> settings;
};

// Every setting of a kind of preset (Preset::print_options(),
// filament_options(), printer_options()), and the settings a tab defines
// itself, such as the extruder count of the printer tab.
SettingDefinitions describe_setting_definitions(PresetKind kind);

// What a line shows in place of the fields of its options
// (Tab::create_line_with_widget).
enum class SettingWidget : std::int64_t {
    none = 0,
    // TabPrinter::create_bed_shape_widget(): the shape of the printable area.
    bed_shape = 1,
    // Tab::compatible_widget_create(): the presets the edited preset is for.
    compatible_printers = 2,
    compatible_prints = 3,
    // RammingDialog for filament_ramming_parameters.
    ramming = 4,
    // TabPrinter's "Pre-slice warnings" check box: the app configuration's
    // imex_pre_slice_warnings, which a setting of no preset keeps.
    imex_pre_slice_warnings = 5,
    // TabPrinter's "Modes" line (IMEXModesCtrl): the table of IDEX/IQEX modes,
    // its rows the values of imex_mode_names, imex_mode_active_tools and
    // imex_mode_gcodes, the line's options; set_imex_modes() writes them.
    imex_modes = 6,
};

// An option a line of a settings tab shows (Option of OptionsGroup.hpp).
struct SettingsLineOption {
    // The option's id: its key, and for one value of a vector setting the
    // index the line shows ("retraction_length#0").
    std::string id;
    std::string key;
    // -1 for a setting the line shows whole.
    std::int32_t index{-1};
    // The definition's label, or the one the tab gave the option.
    std::string label;
    bool full_width{false};
    bool is_code{false};
    bool multiline{false};
    // In lines of text; -1 for the default.
    std::int32_t height{-1};
    // The field offers EditGCodeDialog (OptionsGroup::build_field(): a custom
    // G-code of a group the tab gave edit_custom_gcode).
    bool edit_custom_gcode{false};
};

// A line of an option group (Line of OptionsGroup.hpp).
struct SettingsLine {
    // The label of the line; for a line of one option its label
    // (create_single_option_line).
    std::string label;
    std::string tooltip;
    // Line::label_path: the page of OrcaSlicer's wiki the label links to
    // (OptionsGroup::get_url()), "" for none.
    std::string label_path;
    // append_separator(): a line without options.
    bool separator{false};
    SettingWidget widget{SettingWidget::none};
    // A filament override (TabFilament::add_filament_overrides_page): the check
    // box before the label switches the override on.
    bool has_override{false};
    std::vector<SettingsLineOption> options;
};

struct SettingsGroup {
    std::string title;
    // An icon of resources/images.
    std::string icon;
    std::vector<SettingsLine> lines;
};

struct SettingsPage {
    // The page's name, which requests name it by.
    std::string title;
    // What the tab shows for it (Tab::translate_category).
    std::vector<UiText> label;
    std::string icon;
    std::vector<SettingsGroup> groups;
    // Tab::update_changed_tree_ui(): the page's name takes the colour of a
    // modified value, as a setting on it differs from the saved preset, or
    // on the tab of an object, a part, a height range or the plate, as the
    // page overrides one.
    bool modified{false};
};

// How a message box of the desktop app looks.
enum class DialogIcon : std::int64_t {
    info = 0,
    warning = 1,
    error = 2,
    question = 3,
};

// A message box the desktop app shows while it applies a change.
struct SettingsDialog {
    // The check that shows it; an answer to a question names it.
    std::string id;
    DialogIcon icon{DialogIcon::warning};
    // The caption's parts; none for the app's own caption.
    std::vector<UiText> title;
    // The parts of the message, in order.
    std::vector<UiText> text;
    // Yes and No; otherwise the box only informs.
    bool question{false};
    // Labels of the Yes and No buttons when the box has its own.
    UiText yes;
    UiText no;
    // RichMessageDialog::ShowCheckBox(): the label of the check box under the
    // question, none without one, and whether it starts checked. Its state
    // answers under the question's id followed by CHECKBOX_ANSWER.
    UiText checkbox;
    bool checked{false};
};

inline constexpr const char* CHECKBOX_ANSWER = "#checked";

// A setting of the edited preset as its field shows it (Tab::update_changed_ui,
// ConfigManipulation's toggles).
struct SettingState {
    // The option's id, as the lines of the pages name it.
    std::string id;
    std::string key;
    // The field's text (ConfigOptionsGroup::get_config_value): "0.2", "15%",
    // "1" or "0" for a check box, the enum key ("grid") for a combo box.
    std::string value;
    // Differs from the saved preset.
    bool modified{false};
    // Equals the preset the edited one inherits from.
    bool system{false};
    // toggle_field
    bool enabled{true};
    // toggle_line
    bool visible{true};
    // Why the field is disabled or its line hidden, as the tooltip tells
    // (OptionStateRegistry); empty msgid when the tab gave no reason.
    UiText disabled_reason;
    // The tab sets the entries of the combo box (TabPrint::toggle_options, the
    // filament lists): their values and labels, which replace the definition's.
    bool has_choices{false};
    std::vector<std::string> choice_values;
    std::vector<std::string> choice_labels;
    // A filament override that is not set: the field shows the value of the
    // printer or process preset, which the line's check box switches to the
    // filament's (TabFilament::update_filament_overrides_page).
    bool nullable{false};
    bool is_nil{false};
    // The objects the list has selected disagree on the value, so the field
    // shows none (TabPrintModel::m_null_keys); a change applies to all of them.
    bool mixed{false};
    // Whether that check box can be used at all.
    bool override_enabled{true};
    // The names a setting of several values holds: the presets of
    // compatible_printers and compatible_prints, which their widget edits, and
    // the rows of the IDEX/IQEX modes table (imex_mode_names,
    // imex_mode_active_tools, imex_mode_gcodes).
    std::vector<std::string> list_values;
    // Those of the modes table in the selected preset as it was saved
    // (m_presets->get_selected_preset().config), which IMEXModesCtrl's reset of
    // a row goes back to (set_parent_config_lookup()).
    std::vector<std::string> saved_list_values;
};

// The edited preset of a kind as its settings tab shows it.
struct PresetSettings {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    PresetKind kind{PresetKind::print};
    // The selected preset.
    std::string preset;
    // Preset::label(): the name or the alias, after the "* " of a modified preset.
    std::string label;
    bool dirty{false};
    // Tab::saved_preset_is_dirty(): the edited preset changed since the project
    // was last saved or started (GUI_App::has_unsaved_preset_changes(), which
    // puts the star on the project's name).
    bool saved_dirty{false};
    bool is_default{false};
    bool is_system{false};
    // The edited preset inherits from another one (get_selected_preset_parent()).
    bool has_parent{false};
    // Tab::delete_preset() is offered: a user preset.
    bool can_delete{false};
    SettingsMode mode{SettingsMode::simple};
    // The pages the tab lays out for the edited preset; the printer tab builds
    // them from its configuration (TabPrinter::build_unregular_pages).
    std::vector<SettingsPage> pages;
    // The page whose fields the tab toggled (Tab::activate_selected_page).
    std::string active_page;
    // Tab::m_variant_combo: the extruder variants the filament tab can show
    // ("drive: nozzle"), and the one it shows. The desktop switch appears only
    // with more than one variant (m_variant_combo->Enable(options.size() > 1)).
    std::vector<std::string> variants;
    int variant{0};
    // Tab::m_extruder_sync, the copy button beside the switch, which shows with
    // it: whether it is enabled (Tab::extruder_sync_enabled()).
    bool extruder_sync{false};
    std::vector<SettingState> settings;
    // The name SavePresetDialog suggests: the preset's name, followed by " - "
    // and the translation of "Copy" (context "PresetName") when copy_suffix is set.
    std::string save_name;
    bool save_name_copy_suffix{false};
    // Message boxes the change showed, in order; they informed only.
    std::vector<SettingsDialog> notices;
    // A question the change asks before it applies anything: the change is
    // requested again with the answer. When loading the selection into the tab
    // asks it, describe_settings() is requested with the answer instead.
    bool has_question{false};
    SettingsDialog question;
    bool question_loads_selection{false};
    // The settings of the objects or of the plate the tab edits, after the
    // change, in the order the request carried them: the app keeps them with
    // the objects and sends them back with every request, since the engine
    // holds no plate of its own.
    bool has_model_settings{false};
    std::vector<ModelSettings> model_settings;
};

// Answers to the questions a change asked, by dialog id: true for Yes.
using DialogAnswers = std::vector<std::pair<std::string, bool>>;

// StepMeshDialog's answer for a STEP file: the deflections it is meshed with
// and whether its compounds and compsolids split into objects; chosen is false
// until the dialog was answered. The dialog's OK writes them into the app
// configuration itself (through set_app_config_value()).
// GLGizmoTextureDisplacement's settings of one texture layer
// (TextureDisplacementLayer): the slot whose paint mask it displaces (the
// stack folds the layers in slot order), its name, and how its height map is
// mapped and how far it moves the surface. projection, tile_method and blend
// are TextureProjectionMethod, TextureTileMethod and TextureBlendMode.
struct TextureLayerSettings {
    int slot{-1};
    std::string name;
    double depth{0.4};
    double tile_size{12.5};
    double rotation{0.0};
    double midlevel{0.0};
    double smoothing{0.0};
    bool edge_fade{false};
    double edge_fade_amount{0.5};
    bool invert{false};
    bool tile{true};
    int tile_method{0};
    int projection{0};
    int blend{0};
    // view_project_projective: placed by the projection frame; set false it
    // goes back to the axes (the frame's "Clear").
    bool view_projective{false};
    // color_enabled: the layer prints the painted area in its image's colours
    // ("Colors").
    bool color{false};
    // offset: where the texture lies, in uv, as "Adjust placement" drags it.
    double offset_u{0.0};
    double offset_v{0.0};
};

// TextureDisplacementOptions of the stack, as the panel shows and edits
// them: Pro mode's "Result" (displace_border, the smoothing and its strength,
// passes and outer ring), which pipeline bakes (pipeline_v2), and where the
// panel was left (panel_mode 0 Standard or 1 Pro, active_slot).
struct TextureStackOptions {
    bool displace_border{true};
    bool smooth_enabled{false};
    double smooth_strength{0.3};
    int smooth_iterations{2};
    bool smooth_skip_border{true};
    bool pipeline_v2{true};
    int panel_mode{0};
    int active_slot{0};
    // The colours of the colouring layers: "Mix filaments" (color_mix_enabled),
    // "Mixed colors" (color_mix_count) and "Denoise" (color_despeckle).
    bool color_mix{true};
    int color_mix_count{8};
    int color_despeckle{2};
};

// A texture layer as the tool shows it: its settings, its height map written
// as a PNG file, whether some model part is painted with it, and whether its
// image has colours (height_texture_has_color()).
struct TextureLayerState {
    TextureLayerSettings settings;
    std::string image;
    bool painted{false};
    bool has_color{false};
    // "Adjust placement"'s anchor in the first model part's own coordinates
    // (update_adjust_anchor()): the plane a drag is measured against
    // (adjust_plane_point()), the patch's u and v axes (adjust_tangent_basis())
    // and its normal, three values each; empty when nothing is painted.
    std::vector<double> anchor;
    // layer_texture_aspect(): the image's width over its height.
    double aspect{1.0};
};

// The texture displacement of an object (GLGizmoTextureDisplacement): the
// layer stack of its first model part, in slot order; the default pipeline's
// resolution (v2_refine_mm, 0 for automatic) and triangle budget
// (v2_max_triangles_k, -1 for automatic) with what recommend_v2_resolution()
// suggests; and the triangles of the painted parts (or of every part while
// nothing is painted). After an edit, facets and part_facets are the painted
// files of the object's own mesh and of each part, as PaintingState's.
// options are the stack's own; mean_edge_mm is the mean edge length of the
// first model part's mesh, which Pro mode's Remesh and Subdivide start from;
// painted_area_mm2 is painted_area_mm2() of that part, the area its
// refinement covers; has_model_uv tells whether it carries a UV channel of
// its own (Model UV). notices are what the edit told (show_error()).
struct TextureDisplacementState {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<TextureLayerState> layers;
    double refine_mm{0.0};
    int budget_k{-1};
    double recommended_refine_mm{0.0};
    int recommended_budget_k{0};
    int base_triangles{0};
    std::string facets;
    std::vector<std::string> part_facets;
    TextureStackOptions options;
    double mean_edge_mm{0.0};
    double painted_area_mm2{0.0};
    bool has_model_uv{false};
    std::vector<SettingsDialog> notices;
    // any_layer_colors(): some layer colours what it paints.
    bool colors{false};
    // The colour card's "%1% printable colors %2%" (cached_palette()) and the
    // most "Mixed colors" there are slots for.
    int printable_colors{0};
    int color_filaments{0};
    int max_mixes{1};
    // The volume of the first model part (ModelObject::volumes), and the half
    // size of "Adjust placement"'s panel there (bbox_size * 0.04 + 1).
    int owner_volume{0};
    double handle_half{1.0};
};

// What an edit of the layer stack does, as the gizmo's controls do it:
// add_texture_layer() with the texture at the path (the library's first
// without one), remove_texture_layer() of the slot, swap_layer_slots() of
// slot and other_slot (Move up / Move down), set_layer_texture() of the slot,
// the settings of a layer, the default pipeline's resolution and budget, the
// stack's options (store_panel_state() and Pro mode's "Result"; Standard
// pins apply_standard_mode_presets()), select_whole_model() into the slot,
// the view projection of the slot's layer (project_view) or
// commit_image_adjust() of its image.
enum class TextureLayerEditKind : std::int64_t {
    add = 0,
    remove = 1,
    swap = 2,
    set_texture = 3,
    set_settings = 4,
    set_quality = 5,
    set_options = 6,
    select_whole_model = 7,
    project_view = 8,
    adjust_image = 9,
    // move_texture_layer(): the layer at slot dragged to the place other_slot
    // names in the stack's order, those between shifting over by one.
    move = 10,
    // One of the UV editor's commands (TextureUvEdit) on the layer at slot.
    uv = 11,
};

// The UV editor's commands on an Unwrap (LSCM) layer (UVEditorCanvas::Command
// and GLGizmoTextureDisplacement's run_uv_command(), on_island_edited(),
// on_uv_vertex_edited(), toggle_seam_at() and mark_seam_path()).
enum class TextureUvCommand : std::int64_t {
    // Command::Unwrap: the painted area unwrapped anew, laid out as a
    // connected net when the layer connects its islands.
    unwrap = 0,
    // on_island_edited() of a finished gesture: a move (offset alone) moves
    // the selection with the islands joined to it, a turn or a scale the
    // island alone, about its own centre.
    move_islands = 1,
    // on_uv_vertex_edited(): unwrapped vertices moved to new raw uvs.
    edit_vertices = 2,
    average_scale = 3,
    cut = 4,
    join = 5,
    unjoin = 6,
    // Command::SetSeamAngle and SetConnectIslands, the value taken from value.
    seam_angle = 7,
    connect_islands = 8,
    clear_seams = 9,
    clear_uv_edits = 10,
    // toggle_seam_at() and mark_seam_path() under a finger's ray.
    toggle_seam = 11,
    seam_path = 12,
};

// What a UV editor command works with: the island (selected_island()) and
// the selection (selected_islands()); a gesture's offset in unwrap
// millimetres, turn in degrees and scale factor; the unwrapped vertices
// moved and their raw uvs, two each; the command's value; and the finger's
// ray in world coordinates (origin, then direction) on the copy at
// TextureLayerEdit::instance, with the seam path's start vertex.
struct TextureUvEdit {
    TextureUvCommand command{TextureUvCommand::unwrap};
    int island{-1};
    std::vector<int> selection;
    double offset_u{0.0};
    double offset_v{0.0};
    double rotation{0.0};
    double scale{1.0};
    std::vector<int> vertices;
    std::vector<double> vertex_uvs;
    double value{0.0};
    std::vector<double> ray;
    int anchor{-1};
};

// TextureAdjustments of the image-adjustment panel: brightness and contrast
// in [-1, 1], sharpness and blur in [0, 1], hue_deg in [-180, 180].
struct TextureImageAdjust {
    double brightness{0.0};
    double contrast{0.0};
    double sharpness{0.0};
    double blur{0.0};
    double hue_deg{0.0};
};

// What a project_view edit captures: the camera's view and projection
// matrices (column-major) and its viewport (x, y, width, height in pixels),
// as the 3D view drew its last frame; with frame, the projection frame's
// rectangle (x, y, width, height) in the viewport's pixels from its top left.
// capture takes the view's axes (capture_view_projection()), visible_only
// paints the visible faces (select_visible_faces()), and frame is
// apply_projection_frame(). The edit's settings, when their slot is the
// layer's, are applied first (choosing "From view" captures the view).
struct TextureViewProjection {
    std::vector<double> view;
    std::vector<double> projection;
    std::vector<double> viewport;
    std::vector<double> frame_rect;
    bool capture{false};
    bool visible_only{false};
    bool frame{false};
};

struct TextureLayerEdit {
    TextureLayerEditKind kind{TextureLayerEditKind::add};
    int slot{-1};
    int other_slot{-1};
    std::string texture;
    TextureLayerSettings settings;
    double refine_mm{0.0};
    int budget_k{-1};
    TextureStackOptions options;
    TextureViewProjection view;
    TextureImageAdjust adjust;
    // The copy whose placement the camera looks at (project_view), or the
    // finger's ray picks on (uv).
    int instance{0};
    TextureUvEdit uv;
};

// The texture displacement of the object, its layers' images written into
// files whose names start with output_prefix.
TextureDisplacementState texture_displacement_state(const PlateObject& object, const ProfileSelection& profiles, const std::string& output_prefix);

// The edit applied to the object's stack: the state after it, with the
// object's painted files written anew.
TextureDisplacementState edit_texture_displacement(
    const PlateObject& object,
    const TextureLayerEdit& edit,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// What the tool runs in the background (GLGizmoTextureDisplacement's jobs):
// the bake (and the "Normal" view of it), Pro mode's Remesh (remesh_model()),
// uniform Subdivide (subdivide_model()), adaptive Subdivide
// (subdivide_model_adaptive()) and "Smooth baked mesh now" (smooth_model()),
// or the image-adjustment panel's preview of its image. The values are the
// panel's m_remesh_* and m_subdivide_* (subdiv_budget_k: m_subdivide_budget_k,
// thousands of triangles the refinement may add). adjust_slot, when not -1,
// is the layer the image-adjustment panel shows adjust on (preview_adjust).
// The View row's "Fast", "Checker" and "Distortion" (rebuild_shaded_preview_mesh()
// and rebuild_uvcheck_mesh()) of the layer at slot, and the UV editor's pane
// (update_uv_editor() and push_uv_pane_state()) are views of it too.
enum class TextureJobKind : std::int64_t {
    bake = 0,
    remesh = 1,
    subdivide = 2,
    subdivide_adaptive = 3,
    smooth = 4,
    adjust_image = 5,
    fast = 6,
    checker = 7,
    distortion = 8,
    uv_editor = 9,
};

struct TextureJob {
    TextureJobKind kind{TextureJobKind::bake};
    double remesh_edge_mm{0.0};
    double remesh_sharp_deg{0.0};
    int subdivide_count{1};
    double subdiv_target_mm{0.0};
    double subdiv_detail_mm{0.0};
    double subdiv_min_edge_mm{0.0};
    double subdiv_border_mm{0.0};
    bool subdiv_feature{false};
    int subdiv_budget_k{750};
    int adjust_slot{-1};
    TextureImageAdjust adjust;
    // m_subdivide_color_mm: the edge where two colours meet (0 ignores colour).
    double subdiv_color_mm{0.0};
    // The bake's "Normal" view with a layer's settings as a slider shows them
    // before they are kept ("Auto"), when layer.slot is a layer's; and with
    // the stack's options and the quality so, when has_options and
    // has_quality.
    TextureLayerSettings layer;
    bool has_options{false};
    TextureStackOptions options;
    bool has_quality{false};
    double refine_mm{0.0};
    int budget_k{-1};
    // The layer a view or the UV editor shows. The UV editor's pane is open
    // (uv_pane: its unwrap is kept up to date with the layer's UV edits) or
    // only its seams are drawn; the pane already has the islands of
    // uv_generation; uv_ray (origin, then direction, world) picks the mesh
    // vertex under a finger on the copy at uv_instance; uv_anchor is the
    // seam path's start vertex, whose edges are drawn.
    int slot{-1};
    bool uv_pane{false};
    std::int64_t uv_generation{0};
    std::vector<double> uv_ray;
    int uv_instance{0};
    int uv_anchor{-1};
};

// The gizmo's "Normal" view: every painted model part displaced as Bake
// would displace it (build_texture_displacement()), written as a mesh file
// in the part's coordinates, with its volume (ModelObject::volumes).
// progress is told the percentage done; cancel stops it (cancelled). A
// subdivide or subdivide_adaptive job is rebuild_subdivide_preview(): the
// first model part subdivided as Subdivide would, its triangles counted; an
// adjust_image job writes adjust_slot's image adjusted, at the panel's
// preview size, as the PNG image. A fast, checker or distortion job writes
// the view's mesh of the first model part (a texture view file, see
// write_texture_view()) with its volume, none while the layer has no paint;
// a uv_editor job writes the pane (a UV editor file, see
// write_uv_editor()) and the layer's height map as the PNG image.
struct TextureDisplacementPreview {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    bool cancelled{false};
    std::vector<std::string> meshes;
    std::vector<int> volumes;
    int triangles{-1};
    std::string image;
    // group_preview_by_color(): the triangles of each displaced part a colour
    // of the palette prints in, a mesh file each with its volume and its
    // colour ("#RRGGBB").
    std::vector<std::string> color_meshes;
    std::vector<int> color_volumes;
    std::vector<std::string> color_values;
};

TextureDisplacementPreview preview_texture_displacement(
    const PlateObject& object,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<void(int)>& progress = nullptr,
    const std::function<bool()>& cancel = nullptr,
    const TextureJob& job = {}
);

struct ImportedModels;

// GLGizmoTextureDisplacement::bake() and TextureDisplacementBakeJob: every
// painted model part of the object at object_index displaced into real
// geometry, its other painting carried over onto the new triangles and the
// baked layers' paint taken off, the object resting on the bed; written as
// import_model() writes objects. A bake that moves nothing changes nothing
// (notices say why), and a cancelled one is cancelled. The triangle budget's
// notice tells when it limited the detail. Another job than the bake runs
// that job instead (queue_prepare() and TextureDisplacementPrepareJob, or
// subdivide_model() and smooth_model()), which replaces the parts' meshes
// keeping their paint; one with nothing to do changes nothing and says why.
ImportedModels bake_texture_displacement(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::function<void(int)>& progress = nullptr,
    const std::function<bool()>& cancel = nullptr,
    const TextureJob& job = {}
);

// The preview or bake that runs stops at its next check. It returns at once.
void cancel_texture_displacement();

// TextureLibrary: the textures shipped in resources/textures/displacement,
// then the user's own in <data_dir>/textures/displacement, each by name.
struct TextureLibraryEntry {
    std::string name;
    std::string path;
    bool user{false};
};

std::vector<TextureLibraryEntry> texture_library();

// import_texture_to_library(): the image at source (PNG, JPG or BMP) saved
// into the user's folder under name as a PNG the bake reads, grey for a grey
// image; error says why it failed.
TextureLibraryEntry import_texture_to_library(const std::string& source, const std::string& name, std::string& error);

// remove_user_texture(): one of the user's own textures deleted.
bool remove_user_texture(const std::string& path, std::string& error);

// TextureFilamentKind of TextureImportDialog: a filament of the project, or
// one the dialog adds when it is confirmed.
enum class TextureFilamentKind : std::int64_t {
    existing_physical = 0,
    existing_mixed = 1,
    new_physical = 2,
    new_mixed = 3,
};

// TextureFilamentEntry: a filament TextureImportDialog can map a colour to.
// project_index is its place among the project's filaments, -1 for a new
// one; color is "#RRGGBB"; name is the preset's label (Preset::label(false))
// or "Filament %d"; type its filament_type; preset_name the preset a new
// physical filament takes. A mixed one names its components (1-based) and
// their ratios in percent.
struct TextureFilamentEntry {
    TextureFilamentKind kind{TextureFilamentKind::existing_physical};
    int project_index{-1};
    std::string color;
    std::string name;
    std::string type;
    std::string preset_name;
    std::vector<int> mixed_components;
    std::vector<int> mixed_ratios;
};

// What TextureImportDialog opens on (Plater::priv::run_textured_mesh_import_dialog()):
// the project's filaments, the preset a new physical filament takes
// (resolve_default_virtual_filament_preset_name()), and the textured mesh in
// its own colours for the "Original" view: original_mesh is a mesh file and
// original_colors its colours file (see write_face_colors()). A mesh with
// textures and no colours of its own shows them (set_texture_render_data()):
// original_texture is then a texture file with its images and the texture and
// UVs of every face (see write_original_texture()), empty otherwise.
struct TextureImportQuestion {
    std::vector<TextureFilamentEntry> filaments;
    std::string default_preset;
    std::string original_mesh;
    std::string original_colors;
    std::string original_texture;
};

// TextureImportDialog's parameters for a computation (start_computation()):
// the number of colours, 0 for "Auto"; the smooth level, 0 to 10; and the
// answer to the mesh repair question.
enum class TextureMeshRepair : std::int64_t {
    ask = 0,
    import_without_repair = 1,
    repair_and_import = 2,
};

struct TexturePaintingRequest {
    int color_count{0};
    int smooth{5};
    TextureMeshRepair repair{TextureMeshRepair::ask};
};

// The computation's result: ok when it painted the mesh; repair_required when
// it stopped to ask whether the mesh is repaired first
// (EVT_TEXTURE_MESH_REPAIR_DECISION); cancelled when the user cancelled it.
// cluster_colors are the colours of the painting (PaintedMesh::cluster_colors,
// "#RRGGBB"); painted_mesh is the painted mesh's file and painted_colors its
// colours file, whose palette is cluster_colors.
struct TexturePainting {
    bool ok{false};
    bool repair_required{false};
    bool cancelled{false};
    std::vector<std::string> cluster_colors;
    std::string painted_mesh;
    std::string painted_colors;
};

// TextureImportDialog's answer for a file with a texture. confirmed: OK, which
// paints the objects with the last computation, each colour of it
// (cluster_colors) with the filament cluster_filaments gives (from 0, among
// the project's filaments once the dialog's new ones were added; -1 for none).
// skipped: "Skip Matching", which imports the geometry alone. failed: the
// first computation failed, which imports the geometry alone with a warning.
enum class TextureImportAnswer : std::int64_t {
    none = 0,
    confirmed = 1,
    skipped = 2,
    failed = 3,
};

struct TextureImportChoice {
    TextureImportAnswer answer{TextureImportAnswer::none};
    std::vector<int> cluster_filaments;
};

// TextureImportDialog::start_computation(): the textured mesh of the file at
// path that waits for the dialog painted as request asks, the painting kept
// for the dialog's answer. The meshes are written into files whose names
// start with output_prefix. progress is told the percentage done; cancel is
// asked whether to stop. A path that waits for no dialog fails.
TexturePainting texture_painting(
    const std::string& path,
    const TexturePaintingRequest& request,
    const std::string& output_prefix,
    const std::function<void(int)>& progress = nullptr,
    const std::function<bool()>& cancel = nullptr
);

// The computation that runs stops at its next check. It returns at once.
void cancel_texture_painting();

// The textured meshes and paintings kept for the dialog are let go, as the
// load that asked ended.
void release_textures();

struct StepMeshChoice {
    bool chosen{false};
    double linear_deflection{0.003};
    double angle_deflection{0.5};
    bool split_compound{false};
};

// StepMeshDialog::update_mesh_number_text(): the triangles of the STEP file
// that waits for the dialog at these deflections (Step::get_triangle_num); 0
// when the count was stopped or path is not the file that waits.
std::int64_t step_triangle_count(const std::string& path, double linear_deflection, double angle_deflection);

// StepMeshDialog::stop_task(): a count that runs stops at once.
void stop_step_triangle_count();

// The file kept for the dialog is let go (its Cancel).
void release_step_file();

// A volume of an object a model file brought, other than its own mesh.
struct ImportedPart {
    // ModelVolume::name.
    std::string name;
    VolumeType type{VolumeType::part};
    // Its mesh in its own coordinates, written by import_model(); the 3D view
    // draws it with matrix, and slicing reads it as ObjectPart::model_path.
    std::string model_path;
    // Its transformation in the object, column-major 4 x 4.
    std::vector<double> matrix;
    // The settings the file gave the volume (ModelVolume::config), such as its
    // extruder.
    ModelSettings settings;
    // Its painted facets, as ObjectPart::painted.
    std::string painted;
    // ModelVolume::is_splittable(): the mesh has more than one shell.
    bool splittable{false};
    bool from_inches{false};
    bool from_meters{false};
    // ModelVolume::source.input_file
    std::string input_file;
    VolumeOrigin origin;
    VolumeCutInfo cut_info;
    // The text or the SVG the volume was embossed from, as ObjectPart::emboss,
    // and which of them it is.
    std::string emboss;
    EmbossKind emboss_kind{EmbossKind::none};
    MeshErrors mesh_errors;
};

// An object a model file brought, placed on the plate.
struct ImportedObject {
    // ModelObject::name: the name the file gave it, or the file's name.
    std::string name;
    // Its own mesh (its first volume) in its own coordinates, which the object
    // is loaded from (PlateObject::model_path).
    std::string model_path;
    // PlateObject::matrix: that mesh's transformation in the object.
    std::vector<double> matrix;
    // Its other volumes, which print with it or change it.
    std::vector<ImportedPart> parts;
    // The settings the file gave the object (ModelObject::config).
    ModelSettings settings;
    // ModelVolume::name and ModelVolume::config of its own mesh.
    std::string volume_name;
    ModelSettings volume_settings;
    // The painted facets of its own mesh, whether it can be split, and the
    // units it was converted from.
    std::string painted;
    bool volume_splittable{false};
    bool volume_from_inches{false};
    bool volume_from_meters{false};
    std::string volume_input_file;
    VolumeOrigin volume_origin;
    MeshErrors volume_mesh_errors;
    // ModelObject::origin_translation, as PlateObject::origin_translation.
    std::array<double, 3> origin_translation{0.0, 0.0, 0.0};
    // ModelObject::layer_config_ranges
    std::vector<LayerRange> layer_ranges;
    // ModelObject::layer_height_profile
    std::vector<double> layer_height_profile;
    // ModelObject::brim_points, as PlateObject::brim_points.
    std::vector<double> brim_points;
    // The object's own mesh in object coordinates for the 3D view, as
    // inspect_model() writes it.
    std::string mesh_path;
    // Every instance as it stands, as inspect_model() describes one: a single
    // one for an object the file did not place, and the file's for one it did.
    std::vector<ModelInspection> instances;
    // ModelInstance::auto_drop and printable of every instance.
    std::vector<bool> auto_drops;
    std::vector<bool> printables;
    // Every instance's place in the assembly and offset to it, as
    // ObjectPlacement::assemble_matrix and offset_to_assembly.
    std::vector<std::vector<double>> assemble_matrices;
    std::vector<std::vector<double>> offsets_to_assembly;
    // ModelObject::cut_id, and the cut info of its own mesh.
    ObjectCutId cut_id;
    VolumeCutInfo volume_cut_info;
    // The name of the file the object came from (ModelObject::input_file),
    // when a load reads several files.
    std::string input_file;
    // The text or the SVG its own mesh was embossed from, as ImportedPart::emboss.
    std::string volume_emboss;
    EmbossKind volume_emboss_kind{EmbossKind::none};
};

// A plate of a project (PartPlate, PlateData of bbs_3mf.hpp): its name,
// whether it is locked, its own settings (PartPlate::config) with the
// project's values the app keeps with each plate (its wipe_tower_x and
// wipe_tower_y by the plate's index, and the project's flush_volumes_matrix
// and flush_multiplier), the codes on its layers (Model::plates_custom_gcodes)
// and, to save it, its picture.
struct ProjectPlate {
    std::string name;
    bool locked{false};
    ModelSettings settings;
    std::vector<LayerGcode> layer_gcodes;
    ThumbnailImage thumbnail;
    // export_3mf()'s other pictures of the plate: without light, from the top
    // and its pick picture, whose colours are its copies' loaded_id.
    ThumbnailImage no_light_thumbnail;
    ThumbnailImage top_thumbnail;
    ThumbnailImage pick_thumbnail;
    // While the plate's slice result is valid: what the plate keeps of its
    // slice (slice_info.hpp) and its G-code.
    std::string slice_info_path;
    std::string gcode_path;
};

// The plates whose G-code a project's 3MF file carries (Plater::export_gcode_3mf()):
// none for "Save project", the current plate's for "Export plate sliced file",
// every sliced plate's for "Export all plate sliced file".
enum class SlicedPlates : std::int64_t {
    none = 0,
    current = 1,
    all = 2,
    // Plater::export_core_3mf(): the project without some of the 3MF
    // extensions (the production extension's split model and shared meshes),
    // silently (SaveStrategy::Silence).
    generic = 3,
    // Plater::send_gcode(): the current plate's G-code for a printer that takes
    // a .gcode.3mf (use_3mf), without the model and the auxiliary files.
    upload = 4,
    // ...and every sliced plate's, for "Print all" (send_gcode(PLATE_ALL_IDX)).
    upload_all = 5,
};

struct ImportedModels {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // Message boxes the load showed; they informed only.
    std::vector<SettingsDialog> notices;
    // A question the load asks before anything is added: the import is
    // requested again with the answer.
    bool has_question{false};
    SettingsDialog question;
    // A STEP file waits for StepMeshDialog, which opens with these values: the
    // load is requested again with the user's StepMeshChoice.
    bool step_mesh{false};
    double step_linear_deflection{0};
    double step_angle_deflection{0};
    bool step_split_compound{false};
    // The STEP file that waits, by its place among the files of the load.
    int step_file{0};
    // A file with a texture or colours waits for TextureImportDialog, which
    // opens on texture_question: the load is requested again with the user's
    // TextureImportChoice.
    bool texture{false};
    TextureImportQuestion texture_question;
    // The file that waits, by its place among the files of the load.
    int texture_file{0};
    // load_files()'s is_user_cancel: the user cancelled the load in its
    // progress dialog. Nothing was added, and no error tells of it.
    bool cancelled{false};
    std::vector<ImportedObject> objects;
    // load_files() of several files the user wants as separate objects that
    // keep their places: they load as one object, which split_object() then
    // splits into objects.
    bool split_to_objects{false};
    // edit_object(): the edited object left the plate and the objects join the
    // end of its list (load_model_objects), instead of taking its place.
    bool appended{false};
    // paste_volumes(): the first pasted volume of the object, which the object
    // list selects; -1 for none.
    int selected_volume{-1};
    // reload_volumes(): the files or names of the volumes the file had nothing
    // for (Plater::priv::reload_from_disk()'s fail_list).
    std::vector<std::string> failed;
    // import_model() of a 3MF file opened as a project with its settings
    // (Plater::load_project): its plates, at least one, as
    // PartPlateList::load_from_3mf_structure() makes them, without pictures.
    // The presets of the project are selected.
    bool project{false};
    std::vector<ProjectPlate> plates;
    // The folder where the load kept the project's information and auxiliary
    // files besides its objects (keep_project_info), which save_project()
    // writes into the project again.
    std::string project_info;
    // The load changed the presets: a project's were selected, or filaments
    // joined the plate for the extruders of a 3MF file's objects.
    bool presets_changed{false};
    // prepare_calibration(): the calibration the plate's print is told, as the
    // test set it (calib_max_vol_speed() turns volumes into speeds); none for
    // any other load.
    CalibrationParams calibration;
    // prepare_calibration(): the plates its objects stand on, which the PA
    // pattern's handles may fill beyond the first; 0 for any other load.
    int plate_count{0};
    // prepare_calibration(): the codes the test puts on the current plate's layers
    // (Model::plates_custom_gcodes), as the belt temperature provini do; none for
    // any other load.
    std::vector<LayerGcode> layer_gcodes;
    // TextureDisplacementBakeJob's ensure_mixed_filament(): the mixes its colours
    // print in that the plate has no slot for yet, which join it, in order,
    // after its last filament before the object takes the paint naming them.
    std::vector<MixedFilament> mixed_filaments;
};

// What saving a project came to.
struct ProjectSave {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
};

// Plater::calib_temp() and the other calibrations of the Calibration menu once
// the new project for them stands: the calibration's model from OrcaSlicer's
// resources, cut, scaled and set up as the calibration sets it, placed on the
// empty plate, and the values of the selected presets the calibration prints
// with, which stay modified as the desktop app leaves them. The objects are
// written as import_model() writes them, and the presets are changed.
ImportedModels prepare_calibration(const CalibrationParams& params, const ProfileSelection& profiles, const std::string& output_prefix);

// What the dialogs of Input Shaping and Cornering read of the edited preset of
// the printer the profiles select.
struct CalibrationPrinter {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // gcode_flavor, as the configuration writes it ("klipper", "marlin2",
    // "reprapfirmware" and the others).
    std::string gcode_flavor;
    // Plater::has_junction_deviation(): Marlin 2 with a maximum junction
    // deviation above 0, which the cornering test changes instead of the jerk.
    bool junction_deviation{false};
    // get_shaper_type_values() of calib_dlg.cpp: the input shapers the
    // firmware knows but Disable, as input_shaping_type writes them.
    std::vector<std::string> shaper_types;
    // is_belt_printer_selected() of calib_dlg.cpp: the PA dialog keeps to the PA
    // Tower and the temperature dialog shows its "Test model" picker.
    bool belt_printer{false};
    // belt_calib_rotation_params() of Plater.cpp: a belt printer that slices
    // tilted, which calib_pa() refuses PA Line and PA Pattern on.
    bool belt_tilted{false};
    // The start and end temperatures of every belt provini tower OrcaSlicer's
    // resources hold (belt_temp_tower_asset()), in pairs, which calib_temp()
    // refuses another range of before the project is replaced.
    std::vector<int> belt_temp_towers;
};

CalibrationPrinter describe_calibration_printer(const ProfileSelection& profiles);

// Plater::calib_flowrate() once the new project for it stands: the objects of
// the test's 3MF file (the YOLO tests when linear, the first or the finer
// second pass by pass) scaled to ten layers and set up with the top surface
// pattern (an InfillPattern of the configuration, "archimedeanchords" or
// "monotonic") and each with the flow ratio its name tells, and the values of
// the selected presets changed as the desktop app changes them. No
// calibration is told the plate's print.
ImportedModels prepare_flow_rate_calibration(
    bool linear,
    int pass,
    const std::string& top_surface_pattern,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// Plater::export_3mf() for "Save project" (SplitModel | ShareMesh): the
// objects of every plate with their parts, settings, paint and copies, the
// codes on the layers of each plate (Model::plates_custom_gcodes), the
// configuration of the presets profiles names with the project's values the
// plates keep (every plate's wipe tower position, the flushing volumes of the
// first), the presets the project brought, and the plates
// (PartPlateList::store_to_3mf_structure): each with its name, lock, own
// settings, the copies standing on it and its pictures, which the app
// rendered at 512 x 512 as the desktop app renders them (THUMBNAIL_SIZE_3MF),
// and the first layer of the current plate once it is sliced
// (generate_first_layer_bbox()); no picture is written for an empty path.
// With sliced, Plater::export_gcode_3mf() (Silence | SplitModel | WithGcode |
// SkipModel): the G-code and slice info of the current plate or of every
// sliced plate besides. The copies go by their loaded_id (UseLoadedId), as
// load_plate() numbers them.
ProjectSave save_project(
    const std::string& path,
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const std::vector<ProjectPlate>& plates,
    // What import_model() kept of the project the plate was opened from
    // (ImportedModels::project_info); empty for a plate that was not.
    const std::string& project_info = {},
    // PartPlateList::get_curr_plate_index()
    int current_plate = 0,
    SlicedPlates sliced = SlicedPlates::none
);

// How a 3MF file loads (LoadType of Plater.cpp): its objects alone ("Import
// geometry only"), or as a project with its settings and presets ("Open as
// project"). Files of other types load their objects alone.
enum class ModelLoad : std::int64_t {
    geometry = 0,
    project = 1,
};

// ProgressDialog::Update() of Plater::priv::load_files(): the load's percent
// in [0, 100] and the name of the file it reads ("Loading file: %s"). It
// answers false once the user pressed Cancel.
using LoadProgressFn = std::function<bool(int percent, const std::string& file_name)>;

// What the object menu changes the mesh of an object with.
enum class ObjectEdit : std::int64_t {
    // Plater::priv::split_object(): every shell, or every part, an object of its own.
    split_to_objects = 0,
    // ObjectList::split(): every shell of a volume a part of its own.
    split_to_parts = 1,
    // ObjectList::fix_through_cgal(): the meshes repaired by CGAL.
    fix = 2,
    // Plater::convert_unit()
    convert_from_inches = 3,
    restore_to_inches = 4,
    convert_from_meters = 5,
    restore_to_meters = 6,
    // ObjectList::smooth_mesh() ("Subdivision mesh"): four triangles for every
    // one of the meshes.
    smooth_mesh = 7,
    // ObjectList::boolean() ("Mesh boolean"): the meshes of the object and of
    // its copies as one, its negative volumes taken out, a new object in its place.
    mesh_boolean = 8,
    // GLGizmoCut3D::perform_cut() with a plane: the parts ObjectCut keeps join
    // the end of the list, as objects of their own or as the parts of one.
    cut = 9,
    // ObjectList::del_subobject_from_object() of a volume: the object keeps
    // its other volumes, the first of them in the volume's place.
    delete_volume = 10,
    // ObjectList::merge(true) ("Assemble"): the objects become the parts of
    // one object (edit_objects() alone).
    assemble = 11,
    // Plater::priv::split_object(obj_idx, false) of load_files(): as
    // split_to_objects, the new objects keeping their heights without Auto-Drop.
    split_to_objects_keeping_z = 12,
};

// A connector of the cut (CutConnector of Model.hpp) as the gizmo places it on
// the plane; its type, style and shape are CutConnectorType, CutConnectorStyle
// and CutConnectorShape.
struct CutConnectorData {
    // Where it stands on the plane, in world coordinates.
    double position[3]{0.0, 0.0, 0.0};
    double radius{1.25};
    double height{3.0};
    double radius_tolerance{0.0};
    double height_tolerance{0.1};
    // Its turn about the plane's normal, in radians.
    double z_angle{0.0};
    int type{0};
    int style{0};
    int shape{3};
};

// Cut::Groove of the dovetail cut, in millimetres and radians, with how many
// grooves there are and the gap between them (m_groove_count, m_groove_gap).
struct CutGroove {
    double depth{0.0};
    double width{0.0};
    double flaps_angle{0.0};
    double angle{0.0};
    double depth_tolerance{0.1};
    double width_tolerance{0.1};
    int count{1};
    double gap{10.0};
};

// The cut gizmo's plane and "After cut" of its window (GLGizmoCut3D).
struct ObjectCut {
    // The copy of the object the plane cuts (the selection's instance).
    int instance{0};
    // The plane in world coordinates, column by column: its centre
    // (m_plane_center) and its rotation (m_rotation_m). Its normal is the
    // rotated Z axis, and the upper part lies on that side.
    std::vector<double> plane;
    bool keep_upper{true};
    bool keep_lower{true};
    // "Cut to parts": both halves stay one object, as its parts.
    bool keep_as_parts{false};
    bool place_on_cut_upper{true};
    bool place_on_cut_lower{false};
    bool flip_upper{false};
    bool flip_lower{false};
    // The connectors the cut makes (ModelObject::cut_connectors), with the
    // proportions of the snaps (m_snap_space_proportion and
    // m_snap_bulge_proportion) and the name their volumes take, "<name>-<n>".
    std::vector<CutConnectorData> connectors;
    double snap_space{0.3};
    double snap_bulge{0.15};
    std::string connector_name{"Connector"};
    // CutMode::cutTongueAndGroove: the plane carries grooves; m_radius, the
    // radius of the copy's bounding box, sizes them.
    bool dovetail{false};
    CutGroove groove;
    double radius{0.0};
    // A planar cut by the pieces a right click turned over (PartSelection):
    // the plane the object was split into its pieces at, which the plane may
    // have been flipped from since, and whether each piece goes to the upper
    // part; none cuts the halves as they fall.
    std::vector<double> parts_plane;
    std::vector<int> parts;
};

// The object menu's commands that change the meshes of the object at index
// object of plate, or of its volume at index volume (-1 for the whole object):
// its objects afterwards, written as import_model() writes them. With no
// objects the command changed nothing, and its notices say why.
ImportedModels edit_object(
    const std::vector<PlateObject>& plate,
    std::size_t object,
    ObjectEdit edit,
    int volume,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const DialogAnswers& answers,
    // What ObjectEdit::cut cuts with.
    const ObjectCut& cut = {}
);

// The commands of the multi-selection menu over the objects at objects of
// plate, selected whole, as one change: fix (ObjectList::fix_through_cgal():
// each repaired in turn, then one notification naming the repaired and the
// failed; the objects come back in their order), the conversions of units
// (Plater::convert_unit(): each converted, the new objects appended in place
// of them) and assemble (ObjectList::merge(true): one object of their volumes
// appended in place of them).
ImportedModels edit_objects(
    const std::vector<PlateObject>& plate,
    const std::vector<std::size_t>& objects,
    ObjectEdit edit,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const DialogAnswers& answers,
    // The volumes of the one object the edit takes, as the menu of several
    // volumes of an object edits them (fix and conversions); none for whole objects.
    const std::vector<int>& volumes = {}
);

// GLGizmoCut3D::bounding_box() of the copy the cut gizmo opened on: its solid
// parts in the world, whose centre the plane starts at.
struct CutObject {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    double min[3]{0.0, 0.0, 0.0};
    double max[3]{0.0, 0.0, 0.0};
};

// Opens the cut gizmo on the copy at instance of the object: the engine keeps
// the object until end_cut(), as the gizmo's clippers keep its meshes.
CutObject begin_cut(const PlateObject& object, int instance, const ProfileSelection& profiles);

// ModelObjectsClipper::render_cut() of the assembly view: the sections of
// every volume of every object with the "Section View" plane (its normal and
// offset), each object at its first copy's assemble transformation spread by
// the explosion ratio, written as one mesh in world coordinates; [mesh] is
// empty while the plane meets nothing.
struct AssemblySection {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    std::string mesh;
};

// ObjectClipper::render_cut() of a painting tool's "Section view": the
// sections of every volume of object, standing at the instance transformation
// placement, with the plane (its normal and offset), kept above the plate,
// written as one mesh in world coordinates; [mesh] is empty while the plane
// meets nothing.
AssemblySection painting_section(
    const PlateObject& object,
    const ProfileSelection& profiles,
    const std::vector<double>& placement,
    const std::vector<double>& plane,
    const std::string& mesh_path
);

AssemblySection assembly_section(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const std::vector<double>& plane,
    double explosion_ratio,
    const std::string& mesh_path
);

// GLCanvas3D::_render_section_view_caps() of the canvas's section view: the
// sections of every model part of every copy of every object of plate with
// the plane (its normal and offset), kept above the plate, written as one mesh
// in world coordinates; [mesh] is empty while the plane meets nothing.
AssemblySection section_view_cut(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const std::vector<double>& plane,
    const std::string& mesh_path
);

// What the cut gizmo shows of a plane (ObjectCut::plane).
struct CutPlane {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // transformed_bounding_box(): the solid parts in the plane's frame, its
    // centre at the origin; "Build Volume" gives its size.
    double min[3]{0.0, 0.0, 0.0};
    double max[3]{0.0, 0.0, 0.0};
    // ObjectClipper::has_valid_contour(): the plane goes through the object.
    bool valid_contour{false};
    // The outline of the section the clippers draw (MeshClipper's contour),
    // as a mesh for the 3D view named "<prefix>-<n>.mesh"; empty for none.
    std::string contour;
    // The section itself (MeshClipper's filled cut), "<prefix>-<n>-section.mesh",
    // which tells a click on the plane inside the section from one outside it
    // (unproject_on_cut_plane()); empty for none.
    std::string section;
    // check_and_update_connectors_state(): the connectors that cannot be cut
    // with, how many lie out of the section and out of the object, and
    // whether some overlap.
    std::vector<int> invalid_connectors;
    int outside_cut_contour{0};
    int outside_bounding_box{0};
    bool overlap{false};
    // The shape of every connector (get_connector_mesh()), a mesh of unit size
    // for the 3D view, "<prefix>-connector-<shape>.mesh".
    std::vector<std::string> connector_meshes;
    // The dovetail cut: the plane with its grooves (its_make_groove_plane()) in
    // the plane's frame, "<prefix>-<n>-groove.mesh", and has_valid_groove().
    std::string groove_plane;
    bool valid_groove{true};
    // The parts the dovetail cut makes (PartSelection of process_contours()),
    // in world coordinates, which the 3D view shows in the object's place.
    struct PreviewPart {
        std::string mesh;
        bool upper{true};
        bool modifier{false};
    };
    std::vector<PreviewPart> preview_parts;
};

CutPlane describe_cut_plane(
    const std::vector<double>& plane,
    const std::vector<CutConnectorData>& connectors,
    double snap_space,
    double snap_bulge,
    // The dovetail cut and its grooves; its parts are worked out while
    // preview asks for them (not while the plane or the grooves change).
    bool dovetail,
    const CutGroove& groove,
    bool preview,
    const std::string& mesh_prefix,
    // The pieces of a right click (select_cut_part()) as they go now: the
    // section leaves out the contours they join over, and the connectors on
    // those contours are out of the cut contour.
    const std::vector<double>& parts_plane = {},
    const std::vector<int>& parts = {}
);

// GLGizmoCut3D::PartSelection: the object cut by a plane and split into its
// pieces, in world coordinates, each going to the upper part (selected) or
// the lower one.
struct CutParts {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    std::vector<CutPlane::PreviewPart> parts;
};

// A right click of the cut gizmo (process_contours() and
// PartSelection::toggle_selection()): the pieces of the object split at
// parts_plane, which the engine keeps until another plane or end_cut(), as
// selected sets them (as they fall from the plane where it does not fit),
// with the piece the ray from origin along direction meets first turned over.
// The pieces' meshes are named after mesh_prefix.
CutParts select_cut_part(
    const std::vector<double>& parts_plane,
    const std::vector<int>& selected,
    const double origin[3],
    const double direction[3],
    const std::string& mesh_prefix
);

// Closes the cut gizmo, which lets its object go.
void end_cut();

// LayerHeightEditActionType of Slicing.hpp: what a press on the variable layer
// height bar does to the band of layers around it.
enum class LayerHeightEdit : std::int64_t {
    increase = 0,
    decrease = 1,
    reduce = 2,
    smooth = 3,
};

// GLCanvas3D::LayersEditing of an object: its layer height profile, the
// layers the profile makes (generate_object_layers(), the bottom and top of
// every layer from the bed up), the object's height (m_object_max_z), the
// slicing parameters the bar and the colours of the layers scale with, and
// whether the profile is the plain one Reset has nothing to undo
// (check_object_layers_fixed()). A failure has its status and message.
struct LayerEditing {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<double> profile;
    std::vector<double> layers;
    double object_max_z{0};
    double layer_height{0};
    double min_layer_height{0};
    double max_layer_height{0};
    double object_print_z_height{0};
    bool fixed{true};
};

// The variable layer height of the object at object_index of plate, as the
// desktop app's 3D view opens it on the selected object: the engine keeps the
// object, the slicing parameters of the presets of profiles, with the
// shrinkage compensation of the plate's print, and the profile being edited,
// from the object's own (ModelObject::layer_height_profile) or the plain one
// of its height ranges, until end_layer_editing().
LayerEditing begin_layer_editing(
    const std::vector<PlateObject>& plate,
    int object_index,
    const ProfileSelection& profiles,
    const ModelSettings& plate_settings
);

// LayersEditing::adjust_layer_height_profile(): a press on the bar at z of
// the object, the band band_width around it changed by strength.
LayerEditing edit_layer_heights(LayerHeightEdit action, double z, double strength, double band_width);

// LayersEditing::adaptive_layer_height_profile(): the profile the object's
// shape asks for at quality (0 for the fastest, 1 for the finest).
LayerEditing adaptive_layer_heights(double quality);

// LayersEditing::smooth_layer_height_profile() with HeightProfileSmoothingParams.
LayerEditing smooth_layer_heights(int radius, bool keep_min);

// LayersEditing::reset_layer_height_profile(): the plain profile again.
LayerEditing reset_layer_heights();

// LayersEditing::accept_changes(): the profile edited on the bar becomes the object's.
LayerEditing accept_layer_heights();

// The variable layer height closes, and the engine forgets the object.
void end_layer_editing();

// A feature the measuring tool shows (Measure::SurfaceFeature in world
// coordinates): its type (SurfaceFeatureType's value: 1 a point, 2 an edge,
// 4 a circle, 8 a plane; 0 none), its points (a point's position; an edge's
// ends and, for an edge of a polygon, the polygon's centre; a circle's
// centre and normal; a plane's normal and a point of it), a circle's radius
// or a plane's index, and a plane's triangles in world coordinates, nine
// floats each, for the canvas to draw it.
struct MeasureFeature {
    int type{0};
    std::vector<double> pt1;
    std::vector<double> pt2;
    std::vector<double> pt3;
    double value{0.0};
    std::vector<float> plane_triangles;
};

// A selection of the measuring tool (GLGizmoMeasure::SelectedFeatures::Item):
// the feature selected, the one it is the centre or a point of ([source]),
// whether it is a centre, and the object and volume it is of.
struct MeasureItem {
    bool selected{false};
    bool is_center{false};
    MeasureFeature source;
    MeasureFeature feature;
    int object_index{-1};
    int volume_index{-1};
};

// A ray of the finger into the measured copies (world coordinates), whether
// it selects points (the desktop app's Shift), whether only planes are
// features (the face-to-face assembly), how far around a centre the finger
// takes its sphere, in millimetres, and the tool it is for: the measuring
// tool (0), or the assembly tool face to face (1) or point to point (2)
// (EMeasureMode::ONLY_ASSEMBLY and AssemblyMode), which take only the
// features they assemble.
struct MeasureRay {
    std::vector<double> origin;
    std::vector<double> direction;
    bool point_selection{false};
    bool only_select_plane{false};
    double sphere_radius{1.0};
    int assembly_mode{0};
};

// What the measuring tool shows: the feature under the finger and, in point
// selection, the point on it; the selection's sphere the finger is on (1 or
// 2, 0 for none); the two selections; what they measure
// (Measure::get_measurement(): the angle with its centre, edges and radius,
// the distances with their ends, the distance along the axes); what can
// assemble them (Measure::get_assembly_action(), can_set_xyz_distance());
// the volumes the selections are on and whether one object has both
// (is_two_volume_in_same_model_object()); and whether the second selection
// just became the first (m_show_reset_first_tip).
struct MeasureState {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    MeasureFeature hovered;
    std::vector<double> hovered_point;
    int hovered_sphere{0};
    MeasureItem first;
    MeasureItem second;
    bool has_angle{false};
    double angle{0.0};
    std::vector<double> angle_center;
    std::vector<double> angle_edge_1;
    std::vector<double> angle_edge_2;
    double angle_radius{0.0};
    bool angle_coplanar{false};
    bool has_infinite{false};
    double infinite{0.0};
    std::vector<double> infinite_from;
    std::vector<double> infinite_to;
    bool has_strict{false};
    double strict{0.0};
    std::vector<double> strict_from;
    std::vector<double> strict_to;
    std::vector<double> distance_xyz;
    bool can_set_xyz_distance{false};
    bool can_set_to_parallel{false};
    bool can_set_to_center_coincidence{false};
    bool can_set_feature_1_reverse_rotation{false};
    bool can_set_feature_2_reverse_rotation{false};
    bool can_around_center_of_faces{false};
    bool has_parallel_distance{false};
    double parallel_distance{0.0};
    int hit_volumes{0};
    bool same_object{false};
    bool show_reset_first_tip{false};
    // hover_measure() tells only what is under the finger, without the
    // selections and their measurement; a plane's triangles come only when it
    // is another plane than the one hover_measure() told last.
    bool hover_only{false};
    bool hovered_unchanged{false};
    // m_selected_wrong_feature_waring_tip: the assembly tool was given a
    // feature its mode does not assemble.
    bool wrong_feature_tip{false};
};

// GLGizmoMeasure opens on the volumes of the plate the selection has
// (triples of an object's, a copy's and a volume's index, the volume -1 for
// all of the copy's): a Measure::Measuring of each, made when first hit,
// until end_measure(). In the assembly view the copies stand at their
// assemble transformations and have their model parts alone, and the
// assembly tool's edits move them there.
MeasureState begin_measure(const std::vector<PlateObject>& plate, const std::vector<int>& selection, const ProfileSelection& profiles, bool assembly_view = false);

// on_render(): the feature under the finger, or the sphere it is on.
MeasureState hover_measure(const MeasureRay& ray);

// on_mouse() for a left press: the feature or centre under the finger is
// selected, or deselected, as the tool's two selections take it.
MeasureState select_measure(const MeasureRay& ray);

// reset_feature1() (1), reset_feature2() (2) and reset_all_feature() (0).
MeasureState reset_measure(int selection);

// What an edit of the measuring and assembly tools leaves: the tool's state
// with its selections following the volumes, and the objects that changed
// written as edit_object() writes them, with their indexes on the plate.
struct MeasureEdit {
    MeasureState measure;
    ImportedModels edit;
    std::vector<int> object_indexes;
};

// The dimensioning's "Edit to scale" ("Scale all"): the selection scaled by
// ratio (Selection::scale() World, Relative, Joint, then do_scale()).
MeasureEdit scale_measure(const std::vector<PlateObject>& plate, double ratio, const ProfileSelection& profiles, const std::string& output_prefix);

// What the assembly tool does to the volume of the second selection (or of
// the first, for reverse_rotation of feature 1), its object's copy or, when
// one object has both selections, the volume itself:
enum class AssemblyAction : std::int64_t {
    // set_distance(): moved by values (x, y, z in the world), then do_move().
    distance = 0,
    // "Parallel" (set_to_parallel()): its face turned to face the first, then do_rotate().
    parallel = 1,
    // "Flip by Face 2" (set_to_reverse_rotation()): turned half round an axis
    // in the face of selection values[0] (0 or 1) through its centre.
    reverse_rotation = 2,
    // "Rotate around center" (set_to_around_center_of_faces()): turned by
    // values[0] degrees about the second face's normal through its centre.
    around_center = 3,
    // "Center coincidence" (set_to_center_coincidence()): turned to face the
    // first face, then moved so the faces' centres meet.
    center_coincidence = 4,
    // "Parallel distance" (set_parallel_distance()): moved so the second face
    // stands values[0] from the first along its normal.
    parallel_distance = 5,
};

MeasureEdit assemble_measure(
    const std::vector<PlateObject>& plate,
    AssemblyAction action,
    const std::vector<double>& values,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

void end_measure();

// GLGizmoBrimEars opens on the copy instance of the object at index: the
// first layer of its model parts less its negative volumes
// (first_layer_slicer()), the detection radius the window allows
// (get_detection_radius_max()), the radius of a new ear
// (get_brim_default_radius()), and whether the object's brim is "painted"
// (the window warns that the ears take no effect otherwise); until
// end_brim_ears().
struct BrimEars {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    double detection_radius_max{100.0};
    double default_head_radius{0.0};
    bool painted{false};
};

BrimEars begin_brim_ears(const std::vector<PlateObject>& plate, int index, int instance, const ProfileSelection& profiles);

// unproject_on_mesh2(): where a ray (world coordinates) hits the copy's model
// parts, in the object's coordinates, and where an ear placed there stands,
// on the plate under the point. The tool's "Section view" (the normal and the
// offset of ObjectClipper's plane; ClippingPlane::ClipsNothing() for none)
// lets the ray pass by what it clips.
struct BrimEarHit {
    bool hit{false};
    std::vector<double> position;
    std::vector<double> ear;
};

BrimEarHit hit_brim_ears(const std::vector<double>& origin, const std::vector<double>& direction, const std::vector<double>& clipping_plane);

// auto_generate(): points (x, y, z and the radius of each, in the object's
// coordinates) with ears added along the corners of the first layer sharper
// than max_angle, its outline simplified within detection_radius, of
// head_radius; a point there already is is left out.
std::vector<double> generate_brim_ears(const std::vector<double>& points, double max_angle, double detection_radius, double head_radius);

// find_single(): the indexes of the ears among points that touch neither
// the first layer nor an ear that does.
std::vector<int> check_brim_ears(const std::vector<double>& points);

void end_brim_ears();

// A face of a font file, as the font list of the text tool shows it: the
// names of its naming table (the typographic family and subfamily, or the
// legacy ones), its weight (OS/2 usWeightClass) and whether it is italic.
struct FontFace {
    std::string path;
    // The face in a collection (.ttc), FontProp::collection_number.
    int index{0};
    std::string family;
    std::string subfamily;
    int weight{400};
    bool italic{false};
    // FontFile::Info::ascent in font units, which the advanced options scale their ranges by.
    int ascent{0};
};

// The faces of the font files at paths, which the desktop app enumerates
// through wxFontEnumerator and the phone through its system fonts; a file
// stb_truetype cannot read has none.
std::vector<FontFace> describe_fonts(const std::vector<std::string>& paths);

// StyleManager::Style: the style of an embossed text (EmbossStyle with its
// FontProp) with how deep it is embossed and onto what (EmbossProjection),
// and its turn about the surface's normal and distance from the surface.
// The font is a file (EmbossStyle::Type::file_path); the unset values of
// FontProp stay unset, as a 3MF file stores them.
struct TextStyle {
    std::string name;
    std::string font_path;
    // FontProp
    double size_in_mm{10.0};
    bool per_glyph{false};
    // FontProp::HorizontalAlign (left, center, right) and VerticalAlign (top, center, bottom).
    int horizontal_align{1};
    int vertical_align{1};
    std::optional<int> char_gap;
    std::optional<int> line_gap;
    std::optional<double> boldness;
    std::optional<double> skew;
    std::optional<int> collection_number;
    // FontProp::family, face_name, style and weight, by which another computer
    // finds the font; empty for none.
    std::string family;
    std::string face_name;
    std::string style;
    std::string weight;
    // EmbossProjection
    double depth{1.0};
    bool use_surface{false};
    // StyleManager::Style::angle (counterclockwise, in radians) and distance (mm).
    std::optional<double> angle;
    std::optional<double> distance;
};

// Where GLGizmoEmboss::create_volume() and GLGizmoSVG::create_volume() put a
// new text or SVG: on the copy at instance_index of the object at
// object_index, onto its surface where the ray from the screen hit it
// (position and normal, in world coordinates), or beside the copy without a
// hit; for object_index -1, as an object of its own standing at bed_point,
// or at the middle of the plate when that is off it or empty.
struct EmbossPlacement {
    int object_index{-1};
    int instance_index{0};
    std::vector<double> position;
    std::vector<double> normal;
    std::vector<double> bed_point;
};

// What a text or SVG volume is, as its tool's window shows it
// (GLGizmoEmboss::set_volume_by_selection(), GLGizmoSVG::set_volume_by_selection()).
struct EmbossVolume {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    EmbossKind kind{EmbossKind::none};
    // TextConfiguration::text, and the style it was embossed with, angle and
    // distance measured from where the volume stands (calc_angle(), calc_distance()).
    std::string text;
    TextStyle style;
    // The SVG: the name of its file (EmbossShape::SvgFile::path, or its path in
    // the 3MF file), whether that file is still there to reload, and the size
    // of the shape in millimetres.
    std::string svg_name;
    bool svg_reloadable{false};
    double width{0.0};
    double height{0.0};
    VolumeType type{VolumeType::part};
    // ModelVolume::is_the_only_one_part()
    bool only_part{false};
    // GLGizmoEmboss::calculate_scale(): the scale of the volume's height and
    // depth in the world, 1 for none.
    double scale_height{1.0};
    double scale_depth{1.0};
    // GLGizmoSVG::calculate_scale(): the scale of the volume's width in the world, 1 for none.
    double scale_width{1.0};
    // EmbossShape::fix_3mf_tr, column-major: what a 3MF file baked into the
    // volume's transformation, which the tool's turns leave out; empty for none.
    std::vector<double> fix;
};

// GLGizmoEmboss::create_volume() with the jobs it starts
// (CreateVolumeJob, CreateSurfaceVolumeJob, CreateObjectJob): text embossed in
// style as a volume of type at placement; its object is written as
// import_model() writes objects, with ImportedModels::selected_volume the new
// volume, or a new object with appended set.
ImportedModels create_text(
    const std::vector<PlateObject>& plate,
    const EmbossPlacement& placement,
    VolumeType type,
    const std::string& text,
    const TextStyle& style,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// GLGizmoEmboss::process() (UpdateJob, UpdateSurfaceVolumeJob): the text
// volume at volume_index of the object at object_index embossed anew from text
// in style, its glyphs placed along the object's surface when per glyph, and
// projected onto the object when using the surface; matrix, when given,
// places the volume first (column-major 4 x 4, in the object). The object is
// written as import_model() writes objects.
ImportedModels update_text(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const std::string& text,
    const TextStyle& style,
    const std::vector<double>& matrix,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// GLGizmoSVG::create_volume(): the SVG file at svg_path embossed 10 mm deep
// as a volume of type at placement, as create_text() places a text.
ImportedModels create_svg(
    const std::vector<PlateObject>& plate,
    const EmbossPlacement& placement,
    VolumeType type,
    const std::string& svg_path,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// GLGizmoSVG::process(): the SVG volume at volume_index of the object at
// object_index embossed anew depth deep, onto the object when use_surface,
// from the file at svg_path when not empty (Change file and Reload); matrix,
// when given, places it first. The object is written as import_model() writes objects.
ImportedModels update_svg(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    double depth,
    bool use_surface,
    const std::string& svg_path,
    const std::vector<double>& matrix,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// What the text or SVG volume at volume_index of the object at object_index is.
EmbossVolume describe_emboss(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const ProfileSelection& profiles
);

// How GLGizmoEmboss turns and moves a text (SurfaceDrag.cpp): about its own
// Z axis by rotate, counterclockwise in radians (do_local_z_rotate()), along
// it by move millimetres (do_local_z_move()), and towards the camera when
// camera_position is given (face_selected_volume_to_camera()), which looks
// along camera_forward, in perspective or not, keeping the text's up when
// keep_up is set.
struct EmbossTransform {
    double rotate{0.0};
    double move{0.0};
    std::vector<double> camera_position;
    std::vector<double> camera_forward;
    bool perspective{true};
    bool keep_up{false};
    // GLGizmoSVG::draw_size(): the SVG's width and height scaled by these
    // ratios (Selection::scale()); empty for none.
    std::vector<double> scale;
    // GLGizmoSVG::draw_mirroring(): mirrored along X (0) or Y (1); -1 for none.
    int mirror{-1};
};

// The text at volume_index of the object at object_index, seen on its copy at
// instance_index, turned and moved as transform says; then embossed anew from
// text and style when re_emboss is set, or when it uses the surface or is
// placed per glyph (volume_transformation_changed()).
ImportedModels transform_emboss(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t instance_index,
    std::size_t volume_index,
    const EmbossTransform& transform,
    const std::string& text,
    const TextStyle& style,
    bool re_emboss,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// A warning about the shapes of an SVG (create_shape_warnings() of
// GLGizmoSVG.cpp): its message, whose last placeholder lists what is
// unsupported, joined by ", ", for a fill or a stroke.
struct SvgWarning {
    UiText text;
    std::vector<UiText> unsupported;
};

// GLGizmoSVG::draw_preview() and draw_filename() of an SVG volume: its shape
// drawn as init_texture() draws it, max_size_px on its longer side, into a
// PNG of width x height, the path of its file (EmbossShape::SvgFile::path,
// empty once forgotten), the warnings about its shapes, and the count of the
// points of its shapes (draw_size()'s tooltip).
struct SvgPreview {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::string svg_path;
    int width{0};
    int height{0};
    std::vector<SvgWarning> warnings;
    std::int64_t points{0};
};

SvgPreview preview_svg(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const std::string& png_path,
    int max_size_px,
    const ProfileSelection& profiles
);

// The file menu of the SVG window (draw_filename()): "Forget the file path",
// "Bake" (the volume is no longer an SVG) and "Save as" (the SVG written to
// path, which it is then reloaded from).
enum class SvgFileEdit : std::int64_t { forget_path = 0, bake = 1, save_as = 2 };

ImportedModels edit_svg_file(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    SvgFileEdit edit,
    const std::string& path,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// The text tool's styles as the app configuration keeps them (StyleManager):
// the sections font:1, font:2, ... with a style each, its font named by the
// file's path, the phone's own kind of font description as each desktop
// system has its own; and the index of the active style (active_font of the
// section font, read as load_style_index() reads it), -1 for none.
struct TextStyles {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<TextStyle> styles;
    std::int64_t active{-1};
};

// load_styles() and load_style_index() of EmbossStyleManager.cpp.
TextStyles load_text_styles();

// draw_style_rename_popup(): the texts of the object at object_index whose
// style is named old_name take new_name; the object is written anew only
// when one did, and the result has no object otherwise.
ImportedModels rename_text_style(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    const std::string& old_name,
    const std::string& new_name,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// store_styles() and store_style_index() of EmbossStyleManager.cpp, then
// AppConfig::save(): the styles in their order, the sections after them
// emptied, and active as the active style's index.
TextStyles store_text_styles(const std::vector<TextStyle>& styles, std::int64_t active);

// ObjectList::set_volume_type() of one volume: the volume at volume_index of
// the object at object_index of plate takes type, and the object's volumes are
// sorted by type (ModelObject::sort_volumes); selected_volume is where the
// volume went. The last solid part of an object keeps its type, and the
// notices say so; a volume of that type already changes nothing.
ImportedModels set_volume_type(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    VolumeType type,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// GLGizmoSimplify::Configuration: how far a mesh is decimated, to a number of
// triangles (use_count) or as far as a collapsed edge keeps within max_error.
// A negative wanted_count takes decimate_ratio percent of the triangles away
// (Configuration::fix_count_by_ratio()), as the gizmo does when it opens.
struct SimplifyConfig {
    bool use_count{false};
    std::int64_t wanted_count{-1};
    float decimate_ratio{50.f};
    float max_error{1.0f};
};

struct SimplifiedVolume {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // The triangles of the decimated mesh, and of the volume's own.
    std::int64_t triangle_count{0};
    std::int64_t original_count{0};
};

// GLGizmoSimplify::process(): the mesh of the volume at volume_index of the
// object at object_index of plate decimated by its_quadric_edge_collapse(),
// written to path for the 3D view as the volume is drawn: the object's own
// mesh in the object's coordinates, a part's in its own.
SimplifiedVolume simplify_volume(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const SimplifyConfig& config,
    const ProfileSelection& profiles,
    const std::string& path
);

// GLGizmoSimplify::apply_simplify(): the volume takes its decimated mesh, its
// painting kept or cleared as the preference "Keep painted feature after mesh
// change" says, and the object rests on the plate; it is written as
// import_model() writes objects.
ImportedModels apply_simplify(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const SimplifyConfig& config,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// Where copy_objects() puts the copies it makes.
enum class CopyPlacement : std::int64_t {
    // Selection::copy_to_clipboard() and ObjectList::instances_to_separated_object():
    // every copy stands where its source stands.
    keep = 0,
    // Selection::paste_objects_from_clipboard(), count times as the clone
    // dialog pastes: each copy goes into the empty cell of the plate nearest to
    // its source, several sources keep their layout, and a copy above the
    // plate drops onto it (Plater::changed_objects).
    paste = 1,
};

// New objects copied from sources, which are objects as the plate describes
// them with only the copies taken, onto the plate that holds plate; written as
// import_model() writes objects, count rounds of them in order.
ImportedModels copy_objects(
    const std::vector<PlateObject>& plate,
    const std::vector<PlateObject>& sources,
    int count,
    CopyPlacement placement,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// The file formats "Export as one STL" and "Export as one DRC" write.
enum class MeshFormat : std::int64_t {
    stl = 0,
    drc = 1,
};

struct MeshExport {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // The notification OrcaSlicer shows when the negative volumes could not
    // be taken out of the mesh, which then holds its positive parts alone.
    std::string warning;
    // export_meshes() with multi: every file written, and the object it is named after.
    std::vector<std::string> paths;
    std::vector<std::string> names;
};

// Plater::export_stl(false, true) for the object at object_index of plate,
// which the selection holds whole: its positive volumes less its negative
// ones, every copy of it where it stands (a lone copy at its origin), written
// to path as binary STL or as Draco with the app configuration's drc_bits.
MeshExport export_object_mesh(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    MeshFormat format,
    const ProfileSelection& profiles,
    const std::string& path
);

// Plater::export_stl(false, selection_only, multi_stls) for the copies of
// the selection, each an object of plate and a copy of it, or for every
// object of plate when copies is empty (the File menu's "Export all
// objects"). Without multi, their meshes merged where they stand into one
// file at path; with multi, a file per copy (per object without a
// selection), moved back by the object's origin_translation, at path + "-" +
// its number + the format's extension, named after the object in names.
MeshExport export_meshes(
    const std::vector<PlateObject>& plate,
    const std::vector<std::pair<std::int32_t, std::int32_t>>& copies,
    bool multi,
    MeshFormat format,
    const ProfileSelection& profiles,
    const std::string& path
);

// Plater::priv::replace_volume_with_stl(): the volume at volume_index of the
// object at object_index of plate takes the mesh of the file at source_path,
// with the old volume's transformation, settings, type, units and painting;
// the object rests on the plate unless it was sunk, and takes the volume's
// name when it has no other. The object is written as import_model() writes
// objects; a file of more than one volume changes nothing, and the notices say so.
ImportedModels replace_volume(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const std::string& source_path,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const StepMeshChoice& step_mesh = {}
);

// ObjectList::load_modifier() of one file: the file at source_path joins the
// object at object_index of plate as one volume of type, the meshes of its
// objects merged (Model::mesh()), named name (the file's name), with the
// object's filament when it is a part and 0 otherwise. It keeps the place it
// had in its file beside the object's own mesh (source.mesh_offset). A STEP
// file is meshed as StepMeshDialog says, and waits for it with step_mesh not
// chosen. A file that cannot be read adds nothing, and the notices carry
// Orca's error. The object is written as import_model() writes objects, its
// volumes sorted (reorder_volumes_and_get_selection()), resting on the plate
// (Plater::changed_object()); selected_volume is the new volume.
ImportedModels load_volume(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    const std::string& source_path,
    const std::string& name,
    VolumeType type,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const StepMeshChoice& step_mesh = {}
);

// GLCanvas3D::do_move(), do_rotate() and do_scale() of a volume
// (Selection::Volume): the volume at volume_index of the object at
// object_index takes matrix (column-major 4 x 4, in the object's coordinates),
// as a gizmo or a window left it; then every copy of the object with auto
// drop on drops onto the plate when it floats above it (a move), or rests on
// it unless it was sunk before (a rotation or a scale). The object is written
// as import_model() writes objects; selected_volume is the volume. In the
// assembly view (in_assembly) nothing rises or drops: do_move() and
// do_rotate() of CanvasAssembleView leave the copies where they stand.
ImportedModels place_volume(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t volume_index,
    const std::vector<double>& matrix,
    Manipulation manipulation,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    bool in_assembly = false
);

// GLGizmoMeshBoolean's operations, as MeshBooleanOperation lists them.
enum class MeshBooleanOperation : std::int64_t {
    union_ = 0,
    difference = 1,
    intersection = 2,
};

// GLGizmoMeshBoolean::on_render_input_window() and generate_new_volume(): the
// volumes source and tool of the object at object_index, each in the
// object's coordinates, are joined ("UNION"), the tool is taken from the
// source ("A_NOT_B") or they are intersected ("INTERSECTION") by mcut. The
// result becomes a volume in the source's place, named after it with
// " - union", " - difference" or " - intersection", with its settings, type,
// material and offset, and with keep_painting the painting of both volumes
// (of the source for a difference). A union always deletes the tool, the
// others with delete_input, as ObjectList::del_subobject_from_object() does:
// not the last solid part, which the notices say, nor a solid part or a
// negative volume of a part of a cut. The object is written as import_model()
// writes objects: the object after the operation and, when the tool went,
// after that too, the desktop's two Undo steps; its volumes are sorted at the
// end, and selected_volume is the new one. An empty result writes nothing.
ImportedModels mesh_boolean(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    int source,
    int tool,
    MeshBooleanOperation operation,
    bool delete_input,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// ObjectList::OnDrop() of a volume: the volume from (ModelObject::volumes)
// of the object at object_index takes the place of the volume to, the
// volumes between moving by one, and the object lands on the bed as
// changed_object() lets it (sinking allowed). The object is written anew as
// import_model() writes objects, and selected_volume is the moved one. The
// app checks first that the volumes may change places (ObjectList::can_drop()).
ImportedModels move_volume(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    int from,
    int to,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// Plater::priv::reload_from_disk() of one file: the file at source_path
// takes the place of the volumes at volume_indices of the object at
// object_index whose file (source.input_file) or name is the file's name.
// The volume the file holds where the old one was in it (source.object_idx
// and volume_idx, of a file of the same name), or else the first of the old
// one's name, or a STEP file's object of that name whole, keeps the old
// volume's settings, type, transformation, source offset and units, and with
// keep_painting its painting; the object rests on the plate unless it was
// sunk, its volumes sorted as order_volumes says. failed names the volumes
// the file has nothing for. A file that cannot be read fails the call. The
// object is written as import_model() writes objects when a volume changed.
ImportedModels reload_volumes(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    const std::vector<int>& volume_indices,
    const std::string& source_path,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// ObjectList::load_shape_object() and load_mesh_object(): a shape of
// create_mesh() ("Cube", "Cylinder", "Sphere", "Cone", "Disc" or "Torus"), of
// size, its dimensions in primitive_size_fields() order, or else a tenth of the
// largest side of the bed, its overhangs turned towards the part cooling fan
// (but for the cube), joins the plate as an object named name, printing with
// filament 1, in the empty cell nearest to the centre of the plate. It is
// written as import_model() writes objects.
ImportedModels add_primitive(
    const std::vector<PlateObject>& plate,
    const std::string& shape,
    const std::string& name,
    const ProfileSelection& profiles,
    const std::string& output_prefix,
    const std::vector<double>& size = {}
);

// Plater::priv::ensure_belt_purge_tower() (GUI::ensure_belt_purge_tower() of
// BeltPurgeTower.cpp), which update_background_process() runs on every change:
// the auto-generated belt purge prisms of a belt printer, one per plate whose
// parts print with more than one filament, kept in sync with the presets, the
// plate's settings and the plates' contents. signatures holds the inputs each
// plate's prism was last made from (BeltPurgeSignature, 16 values per plate:
// valid, filament count and the 14 keys), as the last call answered them; the
// prism of a plate whose inputs did not change is left where it stands.
struct BeltPurgeTowers {
    SceneStatus status{SceneStatus::model_read_failed};
    std::string message;
    // The prisms deleted, by their indices in the plate (highest first); the
    // prisms made (added.objects, written as import_model() writes objects)
    // join the end of the plate's list after them.
    std::vector<std::int32_t> removed;
    ImportedModels added;
    std::vector<std::int64_t> signatures;
};

BeltPurgeTowers ensure_belt_purge_tower(
    const std::vector<PlateObject>& plate,
    const ProfileSelection& profiles,
    const ModelSettings& plate_settings,
    const std::vector<std::int64_t>& signatures,
    const std::string& output_prefix
);

// Selection::paste_volumes_from_clipboard(): the volumes at the indices
// volumes of source, the object the clipboard copied them from, join the
// object at object_index of plate. Over its copy instance they keep their place
// when both came from the same file and turn alike (same_input_file tells the
// first), and otherwise stand together beside its right front corner. The
// object's volumes are sorted by type as the object list sorts them, and it
// rests on the plate (Plater::changed_object). The object is written as
// import_model() writes objects.
ImportedModels paste_volumes(
    const std::vector<PlateObject>& plate,
    std::size_t object_index,
    std::size_t instance,
    const PlateObject& source,
    const std::vector<int>& volumes,
    bool same_input_file,
    const ProfileSelection& profiles,
    const std::string& output_prefix
);

// Plater::priv::load_files() for a model file: STL, OBJ, AMF, 3MF, STEP, SVG,
// DRC or OLTP, read with libslic3r's reader of its type; a 3MF file loads as
// load asks, a project onto an empty plate. As the desktop app does, the
// load renames nameless objects after the file, turns them by the printer's
// preferred orientation, drops objects without volume, offers to scale a model
// that looks like metres or inches, and to load objects stacked at several
// heights as one object with parts; then every object is placed as an object
// added to the plate that holds plate and the objects before it
// (load_model_objects). Every object's own mesh, the mesh of each of its other
// volumes and its mesh for the 3D view are written as mesh files whose names
// start with output_prefix.
ImportedModels import_model(
    const std::string& source_path,
    const ProfileSelection& profiles,
    const std::vector<PlateObject>& plate,
    const std::string& output_prefix,
    const DialogAnswers& answers,
    ModelLoad load = ModelLoad::geometry,
    // load is the user's answer to ProjectDropDialog, which the app
    // configuration remembers (import_project_action).
    bool chosen = false,
    const StepMeshChoice& step_mesh = {},
    const TextureImportChoice& texture = {}
);

// Plater::priv::load_files() for several model files at once, none of them a
// 3MF file: every file is read with its own questions, told apart by the
// file's place after the first ("model_in_meters@1"); a file that cannot be
// read shows its error and the others load. Their objects join the plate
// together; with ask_multi (Plater::add_file() of several model files) the
// user is asked whether they make one object of several parts and whether
// they drop onto the plate. step_meshes holds StepMeshDialog's answer for
// each file; a STEP file without one stops the load (step_file). textures
// holds TextureImportDialog's answer for each file; a file with a texture or
// colours without one stops the load (texture_file), and only when it loads
// alone, as the desktop app asks only then. progress is told of the load
// as load_files()'s ProgressDialog is; when it answers false, the load stops
// and adds nothing (cancelled).
ImportedModels import_models(
    const std::vector<std::string>& source_paths,
    const ProfileSelection& profiles,
    const std::vector<PlateObject>& plate,
    const std::string& output_prefix,
    const DialogAnswers& answers,
    ModelLoad load,
    bool chosen,
    const std::vector<StepMeshChoice>& step_meshes,
    bool ask_multi,
    const std::vector<TextureImportChoice>& textures = {},
    const LoadProgressFn& progress = nullptr
);

// What a request of the settings of an object or of the plate carries, since
// the engine keeps no plate of its own: the overrides of the object or plate
// the tab edits, and the ones of the plate, which the settings of an object
// follow (curr_bed_type, print_sequence, spiral_mode). The requests of a preset
// tab carry nothing.
struct ModelSettingsRequest {
    // One per object the list has selected, in the plate's order; the settings
    // of the plate are a single entry.
    std::vector<ModelSettings> settings;
    ModelSettings plate;
    // The settings a part sits on: the ones of the object it belongs to
    // (TabPrintPart::m_parent_tab).
    ModelSettings parent;
};

// The edited preset of a kind, with page shown (Tab::activate_selected_page;
// the page the tab shows already when page is empty). Loading another selection
// into the tab may ask questions, as Tab::load_current_preset() does. For
// PresetKind::object and plate the settings of the object are described
// instead (TabPrintObject, TabPrintPlate), and the result carries them back.
PresetSettings describe_settings(PresetKind kind, const std::string& page, const DialogAnswers& answers, const ModelSettingsRequest& model = {});

// A field of the tab changed to text (Field::get_value(), change_opt_value,
// Tab::on_value_change, Tab::update): the edited preset gets the value and the
// corrections the desktop app makes. id is the option's, as the pages name it.
// On the settings of an object the value becomes an override of it.
PresetSettings change_setting(PresetKind kind, const std::string& page, const std::string& id, const std::string& text, const DialogAnswers& answers,
                              const ModelSettingsRequest& model = {});

// ObjectList::paste_settings_into_list() for one item of the object list: the
// settings of an object, a part or a height range (target) once the settings
// copied from an item of the same kind are pasted into them. The clipboard
// holds what ObjectList::copy_settings_to_clipboard() takes: the settings of
// the item's object with the item's own over them. A part or a range (part)
// sits on its object (object): it keeps only what differs from the object and
// the edited process preset, and takes none of the object's own options. Every
// item keeps the filament it prints with.
struct PastedSettings {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    ModelSettings settings;
};

PastedSettings paste_model_settings(const ModelSettings& clipboard, const ModelSettings& target, bool part, const ModelSettings& object);

// ObjectList::get_default_layer_config(): the settings a new height range of
// the object with the settings object starts with: the layer height of the
// object, or of the edited process preset, and the object's filament.
PastedSettings default_layer_config(const ModelSettings& object);

// The undo buttons: the settings, or every modified setting when ids is
// empty, back to the saved preset (OptionsGroup::back_to_initial_value,
// Tab::on_roll_back_value). On the settings of an object the overrides are
// removed, so the values of the process preset apply again.
PresetSettings reset_settings(PresetKind kind, const std::string& page, const std::vector<std::string>& ids, const DialogAnswers& answers,
                              const ModelSettingsRequest& model = {});

// The check box of a filament override (TabFilament::add_filament_overrides_page):
// switched on, the setting takes the value of the printer or process preset it
// overrides; switched off, the filament leaves it to them.
PresetSettings set_setting_override(PresetKind kind, const std::string& page, const std::string& id, bool enabled, const DialogAnswers& answers);

// The presets a preset is compatible with (Tab::compatible_widget_create):
// their names, or none for every preset. key is "compatible_printers" or
// "compatible_prints".
PresetSettings set_compatible_presets(PresetKind kind, const std::string& page, const std::string& key, const std::vector<std::string>& presets,
                                      const DialogAnswers& answers);

// RammingDialog closed with OK (the "Set ..." button of the filament tab):
// load_key_value("filament_ramming_parameters", dlg.get_parameters()) and
// update_changed_ui(). parameters is what the dialog wrote,
// "<width %> <spacing %> <speeds...>| <time> <speed> ...".
PresetSettings set_ramming_parameters(PresetKind kind, const std::string& page, const std::string& parameters, const DialogAnswers& answers);

// IMEXModesCtrl::on_change of TabPrinter's "Modes" line: the editor's table
// (IMEXModesCtrl::get_mode_data(), one entry per row of each) becomes
// imex_mode_names, imex_mode_active_tools and imex_mode_gcodes of the edited
// printer, then update_dirty() and on_value_change("imex_mode_names").
PresetSettings set_imex_modes(PresetKind kind, const std::string& page, const std::vector<std::string>& names, const std::vector<std::string>& tools,
                              const std::vector<std::string>& gcodes, const DialogAnswers& answers);

// The names the list of compatible presets offers, in the order of the collection.
struct PresetNames {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<std::string> names;
};

PresetNames compatible_preset_choices(PresetKind kind, const std::string& key);

// The printer's host as the edited printer preset holds it, which the
// sidebar's Connection button edits (PhysicalPrinterDialog, whose m_config is
// that preset's configuration), sending G-code goes to
// (Plater::send_gcode_legacy()) and the Device tab shows the page of.
struct PrinterConnection {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // host_type, print_host, print_host_webui, printhost_apikey and the rest of
    // the host's settings of the edited printer preset.
    ModelSettings settings;
    // The name the dialog offers to save the preset under: "Untitled" for the
    // default preset, the name of a system preset with " - Copy" after it
    // (save_name_copy_suffix), which the app translates, or the user preset's own.
    std::string save_name;
    bool save_name_copy_suffix{false};
    // Sidebar::update_all_preset_comboboxes(): the page the Device tab loads,
    // PrintHost::get_print_host_webui() or, without a host, OrcaSlicer's page
    // that asks for one, and the API key the page's requests carry.
    std::string webui;
    std::string api_key;
    // PresetBundle::use_bbl_device_tab(): a BambuLab printer, whose Device tab
    // is BambuLab's own monitor instead of a page.
    bool bbl_device_tab{false};
    // Preset::get_printer_type(): the model_id of the vendor's printer model,
    // which ElegooPrintHostSendDialog offers its print options by.
    std::string printer_type;
    // use_3mf: the printer takes the sliced plate as a .gcode.3mf
    // (Plater::send_gcode_legacy()).
    bool use_3mf{false};
};

PrinterConnection printer_connection();

// PhysicalPrinterDialog::OnOK(): the host's settings on the edited printer
// preset, which is then saved as name (Tab::save_preset() with the dialog's
// name) and selected.
PresetSettings save_printer_connection(const ModelSettings& settings, const std::string& name);

// The presets a configuration file brought in, or the files an export wrote
// (MainFrame::load_config_file and export_config).
struct ConfigTransfer {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // The files that were written, or the presets that were imported.
    std::vector<std::string> names;
    // ConfigsOverwriteConfirmDialog: a preset of this name is already there and
    // the import has not been told what to do with it. The app asks the user
    // and imports again with the answer.
    std::string overwrite_preset;
};

// What the user answers about a preset the import would replace, in the order
// of the dialog's buttons (No, Yes, No to All, Yes to All).
enum class ConfigOverwriteAnswer : std::int64_t {
    no = 0,
    yes = 1,
    no_to_all = 2,
    yes_to_all = 3,
};

// PresetBundle::import_presets(): the user presets of the files, which are
// OrcaSlicer's .json, .zip, .orca_printer, .orca_bundle and .orca_filament.
// Only non-system presets compatible with the installed printers arrive.
//
// A preset that is already there is replaced only once the user says so:
// answers holds what was said about each preset by name, and an import that
// meets a preset it has no answer for stops and asks (overwrite_preset). The
// answers of the presets that were already there when the first import ran are
// the ones it asks for, so an import that runs again asks nothing new.
ConfigTransfer import_presets(const std::vector<std::string>& paths, const std::map<std::string, ConfigOverwriteAnswer>& answers = {});

// ExportConfigsDialog: what the dialog writes (the radio buttons it opens with).
enum class ConfigExportKind : std::int64_t {
    // "Printer config bundle(.orca_printer)": a printer with its filament and
    // process presets, one file per printer.
    printer_bundle = 0,
    // "Filament bundle(.orca_filament)": every preset of a filament name.
    filament_bundle = 1,
    // "Printer presets(.zip)"
    printer_presets = 2,
    // "Filament presets(.zip)"
    filament_presets = 3,
    // "Process presets(.zip)"
    process_presets = 4,
};

// A check box of the dialog: a printer preset for the printer exports, or the
// name a filament's presets share for the filament ones.
struct ConfigExportEntry {
    std::string name;
    // How many presets the entry carries, which the app shows beside its name.
    std::int64_t count{0};
};

// ExportConfigsDialog::data_init() and select_curr_radiobox(): what the dialog
// offers for an export kind.
struct ConfigExportOptions {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<ConfigExportEntry> entries;
    // The line the dialog shows under the list (m_serial_text).
    std::string note;
};

ConfigExportOptions config_export_options(ConfigExportKind kind);

// The dialog's OK: the entries chosen by name are written into directory, and
// the files it wrote come back. A printer preset is written without the address
// and the credentials of its physical printer (earse_preset_fields_for_safe).
ConfigTransfer export_configs(ConfigExportKind kind, const std::vector<std::string>& names, const std::string& directory);

// BundleType of PresetBundle.hpp: how a preset bundle came, as
// PresetBundleDialog::ListBundles() names it ("Default", "Local", "Subscribed").
enum class PresetBundleType : std::int64_t {
    default_type = 0,
    local = 1,
    subscribed = 2,
};

// A row of PresetBundleDialog's top list (BundleMetadata): the bundle's name,
// type and version, whether OrcaCloud has an update of it or refuses it, and
// the names of its presets, which its bottom list shows.
struct PresetBundleEntry {
    std::string id;
    std::string name;
    PresetBundleType type{PresetBundleType::default_type};
    std::string version;
    std::vector<std::string> printers;
    std::vector<std::string> filaments;
    std::vector<std::string> processes;
    bool update_available{false};
    bool unauthorized{false};
};

struct PresetBundles {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<PresetBundleEntry> bundles;
};

// RefreshBundleMap() and ListBundles(): the preset bundles the user has.
PresetBundles preset_bundles();

// The context menu's "Delete bundle" (DeleteBundleById()): the bundle and its
// folder go, and the presets load anew as the dialog's folder watcher loads
// them (OnFSWatch()); the bundles left come back. "Failed to remove bundle."
// for a bundle there is not.
PresetBundles delete_preset_bundle(const std::string& id);

// CreateFilamentPresetDialog: a preset the dialog offers to make the filament
// from, with the printer it would be made for (its check box).
struct FilamentPresetChoice {
    std::string printer;
    std::string preset;
};

// What the dialog offers: the vendors and the types it lists, the filaments of
// the chosen type, and the presets of the chosen filament.
struct CreateFilamentOptions {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // The vendor combo box (filament_vendors), and the type one
    // (the types the installed filaments are of).
    std::vector<std::string> vendors;
    std::vector<std::string> types;
    // "Create Based on Current Filament": the filaments of the chosen type by
    // the name their presets share, and the presets of the chosen one.
    std::vector<std::string> base_filaments;
    std::vector<FilamentPresetChoice> presets;
    // "Copy Current Filament Preset": every preset of the chosen type.
    std::vector<FilamentPresetChoice> copy_presets;
};

// The lists the dialog shows for the chosen type and filament; both may be
// empty, as the dialog opens with nothing chosen.
CreateFilamentOptions create_filament_options(const std::string& type, const std::string& base_filament);

// What the dialog's Create button was filled in with.
struct CreateFilamentRequest {
    // The vendor from the list, or the one the user wrote ("Can not find vendor").
    std::string vendor;
    bool custom_vendor{false};
    std::string type;
    std::string serial;
    // The presets the check boxes have chosen, of either radio button.
    std::vector<FilamentPresetChoice> presets;
};

// The Create button: the filament is cloned for every chosen preset
// (PresetCollection::clone_presets_for_filament). A question stops it until
// the app answers, as a settings request does.
struct PresetCreation {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    bool has_question{false};
    SettingsDialog question;
    // The name of the filament that was created ("<vendor> <type> <serial>").
    std::string name;
};

PresetCreation create_filament(const CreateFilamentRequest& request, const DialogAnswers& answers);

// What CreatePrinterPresetDialog's two pages are filled in with.
struct CreatePrinterRequest {
    // Create Type: "Create Printer", or "Create Nozzle for Existing Printer".
    bool create_nozzle{false};
    // The printer of "Create Printer": its vendor and model as chosen, or as
    // typed ("Can't find my printer model").
    bool custom_printer{false};
    std::string vendor;
    std::string model;
    // The printer of "Create Nozzle for Existing Printer": the printer_model of
    // an installed printer (m_select_printer).
    std::string existing_printer;
    // The nozzle chosen from the list ("0.4"), and the one typed instead
    // ("Can't find my nozzle diameter").
    std::string nozzle;
    bool custom_nozzle{false};
    std::string custom_nozzle_diameter;
    // The printable space, its origin, and the height (0 for a field that holds
    // no number), with the bed's model and texture files.
    double size_x{0.0};
    double size_y{0.0};
    double origin_x{0.0};
    double origin_y{0.0};
    double max_print_height{0.0};
    std::string custom_texture;
    std::string custom_model;
    // The second page: the vendor and the printer preset it is made from, the
    // Presets choice ("Create from Template", or "Create Based on Current
    // Printer"), and the filament and process presets checked.
    std::string preset_vendor;
    std::string printer_preset;
    bool from_template{true};
    std::vector<std::string> filament_presets;
    std::vector<std::string> process_presets;
};

// What the pages offer for what they are filled in with: the vendors and
// models of the first page and its nozzles, or the installed printers a nozzle
// is made for; the vendors whose profiles the app has and their printer
// presets, nearest the chosen nozzle first; and the filament and process
// presets that come with the chosen one.
struct CreatePrinterOptions {
    SceneStatus status{SceneStatus::engine_not_ready};
    // The dialog's message when the chosen printer preset cannot be read.
    std::string message;
    std::vector<std::string> vendors;
    std::vector<std::string> models;
    std::vector<std::string> nozzle_diameters;
    std::vector<std::string> existing_printers;
    std::vector<std::string> preset_vendors;
    // "<model> @ <nozzle> nozzle"
    std::vector<std::string> printer_presets;
    std::vector<std::string> filament_presets;
    std::vector<std::string> process_presets;
    // data_init(): a printer of several nozzles is not made from the templates.
    bool template_allowed{true};
};

CreatePrinterOptions create_printer_options(const CreatePrinterRequest& request);

// The first page's OK (validate_input_valid()): success when the second page
// follows. A printer that is a system preset already is offered to switch to;
// when the user agrees, it is selected and its name comes back.
PresetCreation check_printer_page(const CreatePrinterRequest& request, const DialogAnswers& answers);

// The second page's Create.
PresetCreation create_printer(const CreatePrinterRequest& request, const DialogAnswers& answers);

// GuideFrame::update_custom_filaments(): a filament of the user's own, which
// the app lists to edit (EditFilamentPresetDialog).
struct CustomFilament {
    // The filament id its presets share, which the edit dialog is opened with.
    std::string id;
    // The name the presets share ("Creality PLA Orcinus").
    std::string name;
};

struct CustomFilaments {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<CustomFilament> filaments;
};

CustomFilaments custom_filaments();

// EditFilamentPresetDialog: what it shows for a filament of the user's own —
// the vendor, the type and the serial its name carries, and its presets by the
// printer each of them is for (get_same_filament_id_presets).
struct FilamentPresetList {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::string name;
    std::string vendor;
    std::string type;
    std::string serial;
    std::vector<FilamentPresetChoice> presets;
};

FilamentPresetList filament_presets(const std::string& filament_id);

// The Delete button of one of its rows (EditFilamentPresetDialog::delete_preset):
// the preset is deleted once the user has answered, and the filaments select
// another one. A preset other presets inherit from cannot be deleted.
PresetCreation delete_filament_preset(const std::string& preset_name, const DialogAnswers& answers);

// Its "Delete" button (EditFilamentPresetDialog::create_dialog_buttons()): every
// preset of the filament goes once the user has answered, the presets that
// inherit first, and the filaments select another one.
PresetCreation delete_filament(const std::string& filament_id, const DialogAnswers& answers);

// CreatePresetForPrinterDialog, which its "+ Add Preset" opens: every printer
// that inherits from no other one, each with the filament presets of the
// filament's type it is compatible with (get_visible_printer_and_compatible_filament_presets()),
// in printer order, and what the filament is.
FilamentPresetList filament_preset_sources(const std::string& filament_id);

// Its OK: a preset of the filament for printer, copied from preset
// (clone_presets_for_filament()), once the user has answered whether one that
// is there already is written again.
PresetCreation add_filament_preset(const std::string& filament_id, const std::string& printer, const std::string& preset,
                                   const DialogAnswers& answers);

// The presets one side of DiffPresetDialog selects in its combo boxes. An empty
// name is the preset the app has selected, which the dialog opens with.
struct ComparedPresets {
    std::string printer;
    std::string print;
    std::string filament;
};

// A row of DiffPresetDialog: the combo boxes of one preset kind, and what the
// presets they select differ in, described the way the unsaved changes of a
// tab are.
struct PresetKindComparison {
    PresetKind kind{PresetKind::printer};
    // PresetComboBox::update() of either side, and the preset it selects.
    std::vector<PresetItem> left_presets;
    std::vector<PresetItem> right_presets;
    std::string left;
    std::string right;
    // Why the presets were not compared, which the dialog's bottom line says
    // ("One of the presets does not exist"); empty when they were.
    std::string problem;
    // The settings the presets differ in; none shows the "equal" icon.
    std::vector<PresetChange> changes;
    // enable_transfer(): the preset the app edits of this kind, and whether it
    // has unsaved changes, which only a transfer into it keeps.
    std::string edited;
    bool edited_dirty{false};
};

struct PresetComparison {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // The printer, filament and process rows, in the dialog's order.
    std::vector<PresetKindComparison> kinds;
};

// DiffPresetDialog::show() and update_tree() for every preset kind at once, as
// ParamsPanel's compare button opens it. Each side is a copy of the app's
// presets (update_bundles_from_app), in which the printer and the process it
// selects make the lists of the presets compatible with them
// (update_compatibility). show_all lists the incompatible process and filament
// presets too ("Show all presets (including incompatible)").
PresetComparison compare_presets(const ComparedPresets& left, const ComparedPresets& right, bool show_all);

// Tab::transfer_options() for DiffPresetDialog's Transfer: the values options
// hold in the preset from move into the preset to, which the app selects and
// edits with them as unsaved changes. options are the ids the dialog lists
// ("retraction_length#0"); "extruders_count" moves the extruder count.
PresetState transfer_preset_options(PresetKind kind, const std::string& from, const std::string& to, const std::vector<std::string>& options);

// One setting the search can find (Search::Option): where it sits, which is
// what OptionsSearcher matches a query against. The texts are untranslated, as
// every text that crosses the boundary is; the app matches the query against
// the translated ones, since it holds the catalogue.
struct SearchOption {
    // The tab the setting is on, and the setting itself.
    PresetKind kind{PresetKind::print};
    std::string key;
    // The id of its field, which the tab shows the setting under.
    std::string id;
    // The page and the group of the tab it sits in.
    std::vector<UiText> page;
    std::vector<UiText> group;
    std::vector<UiText> label;
    // The settings mode the setting belongs to (ConfigOptionDef::mode).
    SettingsMode mode{SettingsMode::simple};
    // Search::Option::tooltip and wiki_path, which the Speed Dial's footer
    // shows: ConfigOptionDef::tooltip, and the label_path of the line.
    std::vector<UiText> tooltip;
    std::string label_path;
};

struct SearchCatalog {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<SearchOption> options;
};

// Search::OptionsSearcher::append_options(): every setting the process,
// filament and printer tabs show, with the page and group it sits in.
SearchCatalog search_catalog();

// ParamType of EditGCodeDialog.hpp: how a placeholder is written into G-code.
enum class GcodePlaceholderType : std::int64_t {
    // A group of placeholders.
    undef = 0,
    // "key"
    scalar = 1,
    // "key[]", with the index to fill in.
    vector = 2,
    // "key[current_extruder]"
    filament_vector = 3,
};

// A node of EditGCodeDialog's list of placeholders (ParamsNode): a group, a
// subgroup, or a placeholder, in the order the dialog appends them.
struct GcodePlaceholder {
    // The group the node is in, as an index of the list; -1 for a group.
    std::int32_t parent{-1};
    GcodePlaceholderType type{GcodePlaceholderType::undef};
    // The name of a group or subgroup.
    std::vector<UiText> label;
    // The setting a placeholder stands for, and the text the list shows for it,
    // which the dialog writes into the G-code.
    std::string key;
    std::string text;
    // An icon of resources/images.
    std::string icon;
    // The dialog opens with the group expanded ("Specific for %1%").
    bool expanded{false};
};

struct GcodePlaceholders {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // Tab::get_custom_gcode(): the G-code the dialog opens with.
    std::string value;
    std::vector<GcodePlaceholder> placeholders;
};

// EditGCodeDialog::init_params_list() for the custom G-code key of the tab of
// kind: the slicing state, the universal placeholders, the ones specific to
// the G-code, and the settings of the presets by the pages of their tabs.
GcodePlaceholders describe_gcode_placeholders(PresetKind kind, const std::string& key);

// EditGCodeDialog::selection_changed(): what the dialog says about a placeholder.
struct GcodePlaceholderInfo {
    // The label of its definition, full label first when it has both; empty
    // when it has neither, and the dialog shows the key itself.
    std::vector<UiText> label;
    // The type of its value ("float", "integer[]"), which the dialog does not translate.
    std::string type;
    // The tooltip of its definition.
    std::vector<UiText> description;
    // No definition was found ("Undef optptr").
    bool undefined{false};
};

// presets: the placeholder is one of the "Presets" group, whose definitions
// win over the placeholders of the same name.
GcodePlaceholderInfo describe_gcode_placeholder(const std::string& key, bool presets);

// Tab::edit_custom_gcode() once EditGCodeDialog is closed with OK: the edited
// G-code goes into the preset (Tab::set_custom_gcode), without the checks a
// change of the field makes.
PresetSettings edit_custom_gcode(PresetKind kind, const std::string& page, const std::string& key, const std::string& value,
                                 const DialogAnswers& answers);

// BedShape::PageType of BedShapeDialog.cpp: the shape of the printable area.
enum class BedShapeKind : std::int64_t {
    rectangle = 0,
    circle = 1,
    custom = 2,
};

// The printable area of the edited printer as its dialog shows it
// (BedShape::get_page_type and apply_optgroup_values). The rectangle values are
// the bounding box of the area and the distance of its origin from the front
// left corner, as the desktop app computes them for every shape but a circle.
struct BedShapeState {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    BedShapeKind kind{BedShapeKind::rectangle};
    double size_x{0.0};
    double size_y{0.0};
    double origin_x{0.0};
    double origin_y{0.0};
    double diameter{0.0};
    // bed_custom_texture and bed_custom_model of the printer preset.
    std::string texture;
    std::string model;
    // The points of the area, x and y per point, which a custom shape is drawn from.
    std::vector<double> points;
};

BedShapeState describe_bed_shape();

// BedShapePanel::update_shape() and TabPrinter::create_bed_shape_widget(): the
// points the dialog builds are written into the edited printer preset, with the
// texture and the model beside them. A custom shape is custom_points, x and y
// per point (BedShapePanel::m_loaded_shape); the other shapes ignore them.
PresetSettings set_bed_shape(
    BedShapeKind kind,
    double size_x,
    double size_y,
    double origin_x,
    double origin_y,
    double diameter,
    const std::vector<double>& custom_points,
    const std::string& texture,
    const std::string& model,
    const DialogAnswers& answers
);

// BedShapePanel::load_stl(): the horizontal projection of the STL file at
// path, counter-clockwise, as a custom shape's points; message is Orca's
// error ("Invalid file format.", "Error! Invalid model", "The selected file
// contains no geometry.", or several disjoint areas) when it gives none.
BedShapeState load_bed_shape(const std::string& path);

// Bed_2D::repaint(): the grid the dialog draws over the shape (points, x and
// y per point): its step in millimetres, then the thin lines and the bold
// ones, each a count of polylines followed by every polyline as its count of
// points and their x and y.
std::vector<double> bed_preview_grid(const std::vector<double>& points);

// GUI_App::save_mode(), then the tab of kind with the saved mode.
PresetSettings set_settings_mode(PresetKind kind, SettingsMode mode, const ModelSettingsRequest& model = {});

// Tab::m_variant_combo: the tab shows the values of another extruder variant
// (Tab::update_extruder_variants, switch_excluder).
PresetSettings set_settings_variant(PresetKind kind, const std::string& page, int variant, const DialogAnswers& answers,
                                    const ModelSettingsRequest& model = {});

// One value of the table of UnsavedChangesDialog::update_list(SyncExtruderParams):
// an option of the copy in the column of an extruder (or of a nozzle variant).
struct ExtruderSyncCell {
    // The position of the option's value in the column, -1 for a column
    // without one, e.g. an extruder without its nozzle variant.
    int index{-1};
    // A target whose value differs from the source's: its box, ticked at
    // first, copies the source's value there.
    bool copies{false};
    // get_string_value() of the value there; empty for a column without one.
    std::vector<UiText> value;
};

// A row of that table: an option, where it sits in the tab, and its values.
struct ExtruderSyncRow {
    std::string key;
    std::vector<UiText> category;
    std::vector<UiText> group;
    std::vector<UiText> label;
    // One per column.
    std::vector<ExtruderSyncCell> cells;
};

// Tab::sync_excluder() up to its dialog (UnsavedChangesDialog with
// SyncExtruderParams): the modified values of the switch's selection on the
// page the tab shows, which can be copied to the extruders that take them, or
// on the filament tab to the filament's other nozzle variants.
struct ExtruderSync {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    // The source and targets, in extruder (or nozzle variant) order, as the
    // switch names them; fewer than two: nothing to copy between, and the
    // button does nothing.
    std::vector<std::string> columns;
    // The source's column.
    int source{0};
    // The dialog's caption ("Modify parameters of %s") and its question.
    std::vector<UiText> title;
    std::vector<UiText> header;
    // In the order of the tab; none: "No modifications need to be copied."
    std::vector<ExtruderSyncRow> rows;
};

ExtruderSync extruder_sync(PresetKind kind, const std::string& page);

// A ticked box of that dialog (UnsavedChangesDialog::get_sync_selection()):
// the option, and the position of its value in the target's column.
struct ExtruderCopy {
    std::string key;
    int index{0};
};

// The dialog's Yes: the ticked values take the source's (Tab::sync_excluder()).
PresetSettings sync_extruders(PresetKind kind, const std::string& page, const std::vector<ExtruderCopy>& copies, const DialogAnswers& answers);

// get_formatted_tooltip_text(): the tooltip of a setting's field, with the
// value of the parent preset and the range.
std::vector<UiText> setting_tooltip(PresetKind kind, const std::string& id);

// SavePresetDialog::Item::update(): whether a name can be saved as.
enum class PresetNameCheck : std::int64_t {
    valid = 0,
    // The preset exists and would be overwritten.
    warning = 1,
    invalid = 2,
};

struct PresetNameValidation {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    PresetNameCheck check{PresetNameCheck::invalid};
    std::vector<UiText> info;
    // SavePresetDialog's "User Preset" / "Preset Inside Project": a preset of
    // that name decides it (and the choice is disabled); otherwise it opens on
    // where the edited preset is.
    bool existing{false};
    bool existing_in_project{false};
    bool edited_in_project{false};
};

PresetNameValidation check_preset_name(PresetKind kind, const std::string& name);

// SavePresetDialog's OK and Tab::save_preset(): the edited preset is saved as
// name, replacing a user preset of that name, and becomes the selection. A new
// preset goes into the project with save_to_project ("Preset Inside
// Project"), and loses its parent with detach ("Detach from parent"). The
// Save of UnsavedChangesDialog first reverts the changes left unticked
// there, unselected (get_unselected_options()), to the saved values.
PresetSettings save_preset(PresetKind kind, const std::string& name, bool detach = false, bool save_to_project = false,
                           const std::vector<std::string>& unselected = {});

// Tab::delete_preset() for the selected user preset, which asks first; another
// preset is selected.
PresetSettings delete_preset(PresetKind kind, const DialogAnswers& answers);

// PreferencesDialog: values of the app configuration's "app" section, in the
// order of the keys, as AppConfig::get() gives them (its defaults for keys
// never set, empty for keys without one).
struct AppConfigValues {
    SceneStatus status{SceneStatus::engine_not_ready};
    std::string message;
    std::vector<std::string> values;
};

AppConfigValues app_config_values(const std::vector<std::string>& keys, const std::string& section = "app");

// An item of PreferencesDialog: AppConfig::set() and save(), which reports the
// value the key has after it. A new log level applies at once.
AppConfigValues set_app_config_value(const std::string& key, const std::string& value, const std::string& section = "app");

// MainFrame's recent projects as OrcaSlicer.conf keeps them
// (AppConfig::get_recent_projects()), the most recent first.
AppConfigValues recent_projects();

// AppConfig::set_recent_projects() and save(): what the list holds afterwards.
AppConfigValues set_recent_projects(const std::vector<std::string>& projects);

// What a G-code file holds for the preview, as GCodeProcessor::process_file()
// reads it (gcode_files.cpp).
struct GcodeLoad {
    SliceStatus status{SliceStatus::slicing_failed};
    std::string message;
    // get_gcode_layers_zs() is not empty: the file holds G-code the preview shows.
    bool valid{false};
    std::int64_t layer_count{0};
    std::int64_t estimated_print_time_seconds{0};
    std::int64_t filament_micrometers{0};
    double total_cost{0.0};
    // What the G-code used of each filament it prints with.
    std::vector<FilamentUsage> filaments;
    bool toolpaths_written{false};
    // What the plate keeps of the G-code for its 3MF files (slice_info.hpp),
    // which a printer that takes a .gcode.3mf is sent with.
    bool slice_info_written{false};
    // GCodeProcessorResult::settings_ids: the presets the G-code's own
    // configuration names, which the legend's "Settings" lists.
    std::string printer_settings;
    std::string print_settings;
    std::vector<std::string> filament_settings;
    // The G-code's plate type became the project's (curr_bed_type).
    bool bed_type_changed{false};
};

// Plater::load_gcode() and Print::export_gcode_from_previous_file(): the G-code
// file at gcode_path processed with its moves standing on the plate at
// plate_index of plate_count (GCodeProcessor::set_xy_offset), and written as
// the preview's toolpaths into toolpaths_path, with the plate's filament
// colours and the cost the G-code's densities and costs give, and its slice
// info into slice_info_path. With apply_bed_type the G-code's plate type
// becomes the project's, as load_gcode() sets it.
GcodeLoad load_gcode(
    const std::string& gcode_path,
    const std::string& toolpaths_path,
    const std::string& slice_info_path,
    int plate_index,
    int plate_count,
    bool apply_bed_type
);

}  // namespace orcinus::orca
