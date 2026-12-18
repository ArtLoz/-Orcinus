// Device tests for the Android facade over OrcaSlicer. OrcaSlicer's own suites
// cover the algorithms; these cover what the app adds: installing the bundled
// vendor profiles through the Setup Wizard and selecting presets, the full
// slice/export/cancel path, and the plate and model geometry exported for the
// 3D view.
//
// scripts/engine-test.ps1 pushes the vendor profiles and upstream test data to
// ENGINE_DEVICE_TEST_DIR before running this executable. It runs the hidden
// [FirstRun] cases first in an empty data directory, then the others in another.

#include <catch2/catch_approx.hpp>
#include <catch2/catch_test_macros.hpp>

#include <algorithm>
#include <array>
#include <cmath>
#include <utility>
#include <functional>
#include <chrono>
#include <cstdint>
#include <cctype>
#include <cstring>
#include <limits>
#include <map>
#include <numeric>
#include <set>
#include <sstream>
#include <fstream>
#include <iterator>
#include <string>
#include <vector>

#include <boost/filesystem.hpp>
#include <boost/format.hpp>

#include <miniz/miniz.h>

#include <Eigen/Geometry>

#include <BRepPrimAPI_MakeBox.hxx>
#include <STEPControl_Writer.hxx>
#include <gp_Pnt.hxx>

#include <nlohmann/json.hpp>

#include "orca_engine_adapter.hpp"
#include "toolpaths_file.hpp"
#include "libslic3r/AppConfig.hpp"
#include "libslic3r/I18N.hpp"
#include "libslic3r/PNGReadWrite.hpp"
#include "libslic3r/PrintConfig.hpp"
#include "libslic3r/TextureDisplacement.hpp"
#include "libslic3r/TriangleSelector.hpp"
#include "libslic3r/Utils.hpp"

namespace orca = orcinus::orca;
namespace fs = boost::filesystem;

namespace {

const std::string device_dir = ENGINE_DEVICE_TEST_DIR;

orca::ProfileSelection k2_plus_profiles()
{
    orca::ProfileSelection profiles;
    profiles.printer = "Creality K2 Plus 0.4 nozzle";
    profiles.filament = "Generic PLA @K2 Plus-all";
    profiles.process = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    return profiles;
}

const std::string data_dir = device_dir + "/orca/data";

void initialize_engine()
{
    orca::EngineDirectories directories;
    directories.data_dir = data_dir;
    directories.resources_dir = device_dir + "/orca/resources";
    directories.temporary_dir = device_dir + "/tmp/orca";
    const orca::EngineInitialization initialization = orca::initialize(directories);
    INFO(initialization.message);
    REQUIRE(initialization.ready);
}

const orca::PresetItem* find_item(const std::vector<orca::PresetItem>& items, const std::string& name)
{
    const auto item = std::find_if(items.begin(), items.end(), [&name](const orca::PresetItem& candidate) { return candidate.name == name; });
    return item == items.end() ? nullptr : &*item;
}

// The engine with the K2 Plus installed as the Setup Wizard installs it.
void require_engine()
{
    initialize_engine();
    const orca::PresetState presets = orca::describe_presets();
    INFO(presets.message);
    REQUIRE(presets.status == orca::SceneStatus::success);
    if (find_item(presets.printers, "Creality K2 Plus") == nullptr) {
        const orca::PresetState installed = orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"});
        INFO(installed.message);
        REQUIRE(installed.status == orca::SceneStatus::success);
    }
}

std::string output_path(const std::string& name)
{
    const fs::path path = fs::path(device_dir) / "tmp" / name;
    fs::remove(path);
    return path.string();
}

std::string read_file(const std::string& path)
{
    std::ifstream input(path, std::ios::binary);
    return {std::istreambuf_iterator<char>(input), std::istreambuf_iterator<char>()};
}

std::uint32_t read_u32(const std::string& data, const std::size_t offset)
{
    std::uint32_t value = 0;
    std::memcpy(&value, data.data() + offset, sizeof(value));
    return value;
}

// A plate with the object of model_path, empty for the calibration cube; an
// empty placement places it as a new object.
std::vector<orca::PlateObject> plate_of(const std::string& model_path, const std::vector<double>& placement = {})
{
    orca::PlateObject object;
    object.model_path = model_path;
    if (!placement.empty()) {
        orca::ObjectPlacement& instance = object.instances.emplace_back();
        instance.matrix = placement;
    }
    return {object};
}

std::vector<double> matrix_of(const orca::ModelInspection& inspection)
{
    return {inspection.instance_matrix.begin(), inspection.instance_matrix.end()};
}

struct Bounds {
    double min_x{std::numeric_limits<double>::max()};
    double min_y{std::numeric_limits<double>::max()};
    double max_x{std::numeric_limits<double>::lowest()};
    double max_y{std::numeric_limits<double>::lowest()};
};

// The extent of the extrusions from the second layer on, which outline the objects.
Bounds extrusion_bounds(const std::string& gcode_path)
{
    std::istringstream gcode(read_file(gcode_path));
    std::string line;
    Bounds bounds;
    int layer = 0;
    while (std::getline(gcode, line)) {
        if (line.rfind(";LAYER_CHANGE", 0) == 0) {
            ++layer;
        }
        const std::size_t x = line.find(" X");
        const std::size_t y = line.find(" Y");
        if (layer < 2 || line.rfind("G1 ", 0) != 0 || x == std::string::npos || y == std::string::npos || line.find(" E") == std::string::npos) {
            continue;
        }
        const double px = std::stod(line.substr(x + 2));
        const double py = std::stod(line.substr(y + 2));
        bounds.min_x = std::min(bounds.min_x, px);
        bounds.max_x = std::max(bounds.max_x, px);
        bounds.min_y = std::min(bounds.min_y, py);
        bounds.max_y = std::max(bounds.max_y, py);
    }
    return bounds;
}

}  // namespace

TEST_CASE("On first run the Setup Wizard is required, and closing it installs Orca's default printer", "[.][FirstRun]")
{
    initialize_engine();
    const std::string config_path = data_dir + "/OrcaSlicer.conf";
    REQUIRE_FALSE(fs::exists(config_path));

    const orca::PresetState first = orca::describe_presets();

    INFO(first.message);
    REQUIRE(first.status == orca::SceneStatus::success);
    CHECK(first.setup_required);

    const orca::PresetState closed = orca::apply_default_setup();

    INFO(closed.message);
    REQUIRE(closed.status == orca::SceneStatus::success);
    CHECK_FALSE(closed.setup_required);
    CHECK(closed.selection.printer == "MyKlipper 0.4 nozzle");
    CHECK(closed.selection.filament == "Generic PLA @System");
    CHECK_FALSE(closed.selection.process.empty());
    const orca::PresetItem* model = find_item(closed.printers, "Generic Klipper Printer");
    REQUIRE(model != nullptr);
    CHECK(model->group == orca::PresetGroup::system);
    CHECK(model->selected);
    CHECK(fs::exists(config_path));
    CHECK(read_file(config_path).find("MyKlipper 0.4 nozzle") != std::string::npos);

    // A printer chosen in the wizard and its bed type, before anything else
    // exported its selections: the next start still loads the configuration
    // (AppConfig::load() reads each printer's entry by its "machine").
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_bed_type("Cool Plate").status == orca::SceneStatus::success);
    Slic3r::AppConfig reloaded;
    CHECK(reloaded.load().empty());
    CHECK(reloaded.get_printer_setting("Creality K2 Plus 0.4 nozzle", "curr_bed_type") == std::to_string(int(Slic3r::btPC)));
}

TEST_CASE("The Setup Wizard offers every bundled printer model and the filaments for the chosen ones", "[Adapter][Setup]")
{
    require_engine();

    const orca::SetupPrinters printers = orca::describe_setup_printers();

    INFO(printers.message);
    REQUIRE(printers.status == orca::SceneStatus::success);
    CHECK(printers.models.size() > 300);
    const auto k2_plus = std::find_if(printers.models.begin(), printers.models.end(), [](const orca::SetupPrinterModel& model) {
        return model.model == "Creality K2 Plus";
    });
    REQUIRE(k2_plus != printers.models.end());
    CHECK(k2_plus->vendor == "Creality");
    CHECK(k2_plus->nozzle_diameters == std::vector<std::string>{"0.2", "0.4", "0.6", "0.8"});
    // The wizard installs a model with all its nozzle diameters.
    CHECK(k2_plus->installed_nozzles == k2_plus->nozzle_diameters);
    CHECK(std::count(k2_plus->default_materials.begin(), k2_plus->default_materials.end(), "Generic PLA @Creality K2-all") == 1);
    CHECK(fs::exists(k2_plus->cover));
    const auto klipper = std::find_if(printers.models.begin(), printers.models.end(), [](const orca::SetupPrinterModel& model) {
        return model.model == "Generic Klipper Printer";
    });
    REQUIRE(klipper != printers.models.end());
    CHECK(klipper->vendor == "Custom");

    const orca::SetupFilaments filaments = orca::describe_setup_filaments({"Creality K2 Plus", "Generic Klipper Printer"});

    INFO(filaments.message);
    REQUIRE(filaments.status == orca::SceneStatus::success);
    const auto find_filament = [&filaments](const std::string& name) -> const orca::SetupFilament* {
        const auto filament = std::find_if(filaments.filaments.begin(), filaments.filaments.end(), [&name](const orca::SetupFilament& candidate) {
            return candidate.name == name;
        });
        return filament == filaments.filaments.end() ? nullptr : &*filament;
    };
    // Installed, for the K2 Plus.
    const orca::SetupFilament* installed = find_filament("Generic PLA @K2 Plus-all");
    REQUIRE(installed != nullptr);
    CHECK(installed->models == std::vector<std::int32_t>{0});
    CHECK(installed->selected);
    CHECK(installed->type == "PLA");
    // A default material of the K2 Plus.
    const orca::SetupFilament* default_material = find_filament("Generic PLA @Creality K2-all");
    REQUIRE(default_material != nullptr);
    CHECK(default_material->selected);
    CHECK(default_material->models == std::vector<std::int32_t>{0});
    CHECK(default_material->type == "PLA");
    // The filament library's presets are offered for every printer.
    const orca::SetupFilament* library = find_filament("Generic PLA @System");
    REQUIRE(library != nullptr);
    CHECK(library->models.empty());
    CHECK(library->selected);
    CHECK(library->vendor == "Generic");
    // Not for the chosen printers.
    CHECK(find_filament("Generic PLA @K1C-all") == nullptr);

    CHECK(orca::describe_setup_filaments({"No Such Printer"}).status == orca::SceneStatus::profile_not_found);
}

TEST_CASE("Finishing the Setup Wizard installs the chosen printers and selects the one it adds", "[Adapter][Setup]")
{
    require_engine();

    const orca::PresetState added = orca::apply_setup({"Creality K2 Plus", "Creality K1C"}, {"Generic PLA @K2 Plus-all", "Generic PLA @K1C-all"});

    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    CHECK_FALSE(added.setup_required);
    // The K2 Plus was installed before, so the K1C is selected, with its 0.4 mm nozzle.
    CHECK(added.selection.printer == "Creality K1C 0.4 nozzle");
    CHECK(added.selection.filament == "Generic PLA @K1C-all");
    REQUIRE(find_item(added.printers, "Creality K2 Plus") != nullptr);
    REQUIRE(find_item(added.printers, "Creality K1C") != nullptr);
    CHECK(find_item(added.printers, "Creality K1C")->selected);
    CHECK(added.nozzle_diameters == std::vector<std::string>{"0.4", "0.6", "0.8"});

    // A cube near the far corner of the K2 Plus's 350 mm plate is off the K1C's 220 mm plate.
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("k1c.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> corner = matrix_of(cube);
    corner[12] = 300.0;
    corner[13] = 300.0;
    const orca::PlateInspection on_k1c = orca::place_objects(plate_of({}, corner), {}, added.selection, orca::PlateManipulation::update_print_volume_state, {});
    INFO(on_k1c.message);
    REQUIRE(on_k1c.status == orca::SceneStatus::success);
    REQUIRE(on_k1c.objects.size() == 1);
    CHECK(on_k1c.objects[0].instances.front().volume_state == orca::VolumeState::outside);
    CHECK(on_k1c.objects[0].instances.front().instance_matrix[12] == Catch::Approx(300.0));
    CHECK(orca::place_objects(plate_of({}, corner), {}, k2_plus_profiles(), orca::PlateManipulation::update_print_volume_state, {}).objects[0].instances.front().volume_state
          == orca::VolumeState::inside);

    const orca::PresetState removed = orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"});

    INFO(removed.message);
    REQUIRE(removed.status == orca::SceneStatus::success);
    CHECK(find_item(removed.printers, "Creality K1C") == nullptr);
    CHECK(removed.selection.printer.rfind("Creality K2 Plus ", 0) == 0);
    CHECK(orca::apply_setup({"No Such Printer"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::profile_not_found);
}

TEST_CASE("The Preferences read and write the app configuration with its defaults", "[Adapter][Preferences]")
{
    require_engine();

    // AppConfig::set_defaults(): a key never set reads its default, one without a default reads empty.
    const orca::AppConfigValues defaults = orca::app_config_values({"remember_printer_config", "camera_orbit_mult", "no_warn_when_modified_gcodes"});
    REQUIRE(defaults.status == orca::SceneStatus::success);
    REQUIRE(defaults.values.size() == 3);
    CHECK(defaults.values[0] == "true");
    CHECK(defaults.values[1] == "1.0");
    CHECK(defaults.values[2].empty());

    // A value is written into OrcaSlicer.conf at once, and read back.
    const std::string before = orca::app_config_values({"auto_arrange"}).values.front();
    CHECK(orca::set_app_config_value("auto_arrange", "false").values == std::vector<std::string>{"false"});
    CHECK(orca::app_config_values({"auto_arrange"}).values == std::vector<std::string>{"false"});
    // AppConfig::save() writes "true" and "false" as JSON booleans.
    CHECK(read_file(data_dir + "/OrcaSlicer.conf").find("\"auto_arrange\": false") != std::string::npos);
    orca::set_app_config_value("auto_arrange", before);
}

TEST_CASE("The Preferences group user filaments and show unsupported presets", "[Adapter][Preferences]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    const std::string name = "Orcinus grouping test PLA";
    REQUIRE(orca::save_preset(orca::PresetKind::filament, name).status == orca::SceneStatus::success);
    const auto user_item = [&name]() {
        const orca::PresetState state = orca::describe_presets();
        const auto found = std::find_if(state.filaments.begin(), state.filaments.end(), [&name](const orca::PresetItem& item) { return item.name == name; });
        REQUIRE(found != state.filaments.end());
        return *found;
    };

    // PlaterPresetComboBox::update(): "1" (the default) lists user filaments
    // without a submenu, "0" all under "Custom", "2" by type, "3" by vendor.
    orca::set_app_config_value("group_filament_presets", "1");
    CHECK(user_item().group == orca::PresetGroup::user);
    CHECK(user_item().subgroup.empty());
    orca::set_app_config_value("group_filament_presets", "0");
    CHECK(user_item().subgroup == "Custom");
    CHECK(user_item().subgroup_msgid);
    orca::set_app_config_value("group_filament_presets", "2");
    CHECK(user_item().subgroup == "PLA");
    CHECK_FALSE(user_item().subgroup_msgid);
    orca::set_app_config_value("group_filament_presets", "3");
    CHECK(user_item().subgroup == "Generic");
    orca::set_app_config_value("group_filament_presets", "1");

    // Unsupported presets are listed only with the preference, last, in an
    // "Unsupported" submenu the app translates, none of them selected.
    const auto unsupported = [](const orca::PresetState& state) {
        return std::count_if(state.filaments.begin(), state.filaments.end(), [](const orca::PresetItem& item) {
            return item.group == orca::PresetGroup::unsupported;
        });
    };
    CHECK(unsupported(orca::describe_presets()) == 0);
    orca::set_app_config_value("show_unsupported_presets", "true");
    const orca::PresetState shown = orca::describe_presets();
    const auto first = std::find_if(shown.filaments.begin(), shown.filaments.end(), [](const orca::PresetItem& item) {
        return item.group == orca::PresetGroup::unsupported;
    });
    CHECK(std::all_of(first, shown.filaments.end(), [](const orca::PresetItem& item) {
        return item.group == orca::PresetGroup::unsupported && item.subgroup == "Unsupported" && item.subgroup_msgid && !item.selected;
    }));
    orca::set_app_config_value("show_unsupported_presets", "false");

    REQUIRE(orca::delete_preset(orca::PresetKind::filament, {{"delete_preset", true}}).status == orca::SceneStatus::success);
}

TEST_CASE("A filament saved under a new name takes the old one's place in every slot", "[Adapter][Presets]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    // The new slot takes the preset of the last one.
    const orca::PresetState added = orca::add_filament("#FF0000");
    REQUIRE(added.status == orca::SceneStatus::success);
    REQUIRE(added.selection.filaments == std::vector<std::string>{"Generic PLA @K2 Plus-all", "Generic PLA @K2 Plus-all"});

    // Tab::save_preset() -> Sidebar::update_presets_from_to()
    const std::string name = "Orcinus slots test PLA";
    REQUIRE(orca::save_preset(orca::PresetKind::filament, name).status == orca::SceneStatus::success);
    CHECK(orca::describe_presets().selection.filaments == std::vector<std::string>{name, name});

    REQUIRE(orca::delete_preset(orca::PresetKind::filament, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
}

TEST_CASE("With several filaments a slot takes its preset alone, and the filament tab edits the slot it opened on", "[Adapter][Presets]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    const orca::PresetState added = orca::add_filament("#FF0000");
    REQUIRE(added.status == orca::SceneStatus::success);
    // Sidebar::should_show_SEMM_buttons(): the K2 Plus prints several materials with one extruder.
    CHECK(added.multi_material_buttons);

    // Plater::priv::on_select_preset() with several filaments: the first slot
    // takes the preset alone, and the filament tab keeps its own.
    const orca::PresetState first = orca::select_filament(0, "CR-PETG @K2 Plus-all");
    INFO(first.message);
    REQUIRE(first.status == orca::SceneStatus::success);
    CHECK_FALSE(first.asks_unsaved_changes);
    CHECK(first.selection.filaments == std::vector<std::string>{"CR-PETG @K2 Plus-all", "Generic PLA @K2 Plus-all"});
    CHECK(orca::describe_settings(orca::PresetKind::filament, {}, {}).preset == "Generic PLA @K2 Plus-all");

    // Sidebar::edit_filament() of the first slot: the tab selects its preset;
    // another preset the tab selects then goes to that slot.
    REQUIRE(orca::select_preset(orca::PresetChoice::edit_filament, "0").status == orca::SceneStatus::success);
    CHECK(orca::describe_settings(orca::PresetKind::filament, {}, {}).preset == "CR-PETG @K2 Plus-all");
    // Slicing, validating or the flushing volumes leave the slot the tab edits
    // alone: the second slot's preset is not the first's.
    REQUIRE(orca::select_preset(orca::PresetChoice::edit_filament, "1").status == orca::SceneStatus::success);
    REQUIRE(orca::change_setting(orca::PresetKind::filament, "Filament", "filament_type", "PETG", {}).dirty);
    REQUIRE(orca::describe_flush_volumes(plate_of({}), orca::describe_presets().selection, {}).status == orca::SceneStatus::success);
    const orca::PresetSettings still = orca::describe_settings(orca::PresetKind::filament, {}, {});
    CHECK(still.preset == "Generic PLA @K2 Plus-all");
    CHECK(still.dirty);
    REQUIRE_FALSE(orca::reset_settings(orca::PresetKind::filament, "Filament", {}, {}).dirty);
    REQUIRE(orca::select_preset(orca::PresetChoice::edit_filament, "0").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    CHECK(orca::describe_presets().selection.filaments == std::vector<std::string>{"Generic PLA @K2 Plus-all", "Generic PLA @K2 Plus-all"});

    // ParamsDialog closing: the tab edits no slot, and its choice leaves them as they are.
    orca::finish_filament_edit();
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "CR-PETG @K2 Plus-all").status == orca::SceneStatus::success);
    CHECK(orca::describe_presets().selection.filaments == std::vector<std::string>{"Generic PLA @K2 Plus-all", "Generic PLA @K2 Plus-all"});

    // The only filament takes what the tab selects.
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "CR-PETG @K2 Plus-all").status == orca::SceneStatus::success);
    CHECK(orca::describe_presets().selection.filaments == std::vector<std::string>{"CR-PETG @K2 Plus-all"});
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
}

TEST_CASE("The sidebar selects presets as the desktop app does", "[Adapter][Presets]")
{
    require_engine();

    const orca::PresetState printer = orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle");

    INFO(printer.message);
    REQUIRE(printer.status == orca::SceneStatus::success);
    CHECK(printer.selection.printer == "Creality K2 Plus 0.4 nozzle");
    // System printers are listed once per model.
    const orca::PresetItem* model = find_item(printer.printers, "Creality K2 Plus");
    REQUIRE(model != nullptr);
    CHECK(model->label == "Creality K2 Plus");
    CHECK(model->group == orca::PresetGroup::system);
    CHECK(model->selected);
    CHECK(find_item(printer.printers, "Creality K2 Plus 0.4 nozzle") == nullptr);
    CHECK(printer.nozzle_diameters == std::vector<std::string>{"0.2", "0.4", "0.6", "0.8"});
    CHECK(printer.nozzle_diameter == "0.4");
    // Only processes for the selected printer.
    CHECK(find_item(printer.processes, "0.20mm Strength @Creality K2 Plus 0.4 nozzle") != nullptr);
    CHECK(find_item(printer.processes, "0.30mm Standard @Creality K2 Plus 0.6 nozzle") == nullptr);
    const orca::PresetItem* filament = find_item(printer.filaments, printer.selection.filament);
    REQUIRE(filament != nullptr);
    CHECK(filament->selected);

    const orca::PresetState process = orca::select_preset(orca::PresetChoice::process, "0.20mm Strength @Creality K2 Plus 0.4 nozzle");

    REQUIRE(process.status == orca::SceneStatus::success);
    CHECK(process.selection.process == "0.20mm Strength @Creality K2 Plus 0.4 nozzle");
    CHECK(find_item(process.processes, "0.20mm Strength @Creality K2 Plus 0.4 nozzle")->selected);

    // Another nozzle selects the model's printer for it, and a process for that printer.
    const orca::PresetState larger = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.6");

    REQUIRE(larger.status == orca::SceneStatus::success);
    CHECK(larger.selection.printer == "Creality K2 Plus 0.6 nozzle");
    CHECK(larger.nozzle_diameter == "0.6");
    CHECK(larger.selection.process.find("@Creality K2 Plus 0.6 nozzle") != std::string::npos);

    // Back on the 0.4 mm nozzle, the printer's process is remembered.
    const orca::PresetState back = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.4");

    REQUIRE(back.status == orca::SceneStatus::success);
    CHECK(back.selection.printer == "Creality K2 Plus 0.4 nozzle");
    CHECK(back.selection.process == "0.20mm Strength @Creality K2 Plus 0.4 nozzle");

    // The model keeps the selected nozzle.
    CHECK(orca::select_preset(orca::PresetChoice::printer_model, "Creality K2 Plus").selection.printer == "Creality K2 Plus 0.4 nozzle");

    const orca::PresetState pla = orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all");

    REQUIRE(pla.status == orca::SceneStatus::success);
    CHECK(pla.selection.filament == "Generic PLA @K2 Plus-all");
    // Remembered in the app configuration, as describe_presets() reports it.
    CHECK(read_file(data_dir + "/OrcaSlicer.conf").find("0.20mm Strength @Creality K2 Plus 0.4 nozzle") != std::string::npos);
    CHECK(orca::describe_presets().selection.process == "0.20mm Strength @Creality K2 Plus 0.4 nozzle");

    CHECK(orca::select_preset(orca::PresetChoice::printer, "No Such Printer").status == orca::SceneStatus::profile_not_found);
    CHECK(orca::select_preset(orca::PresetChoice::filament, "No Such Filament").status == orca::SceneStatus::profile_not_found);
}

TEST_CASE("The process tab edits the print preset as the desktop app does", "[Adapter][Settings]")
{
    require_engine();
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    // The requests carry the page the app shows, whose fields the tab toggles.
    const std::string quality = "Quality";
    const std::string strength = "Strength";
    const std::string speed = "Speed";
    const std::string others = "Others";

    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    const auto has_notice = [](const orca::PresetSettings& settings, const std::string& id) {
        return std::any_of(settings.notices.begin(), settings.notices.end(), [&id](const orca::SettingsDialog& dialog) { return dialog.id == id; });
    };

    SECTION("definitions come from PrintConfigDef")
    {
        const orca::SettingDefinitions definitions = orca::describe_setting_definitions(print);
        REQUIRE(definitions.status == orca::SceneStatus::success);
        const auto definition = [&definitions](const std::string& key) -> const orca::SettingDefinition& {
            const auto found = std::find_if(definitions.settings.begin(), definitions.settings.end(), [&key](const auto& candidate) { return candidate.key == key; });
            INFO(key);
            REQUIRE(found != definitions.settings.end());
            return *found;
        };
        CHECK(definition("layer_height").label == "Layer height");
        CHECK(definition("layer_height").sidetext == "mm");
        CHECK(definition("layer_height").type == 1);  // coFloat
        const orca::SettingDefinition& pattern = definition("sparse_infill_pattern");
        CHECK(pattern.type == 9);  // coEnum
        CHECK(std::find(pattern.enum_values.begin(), pattern.enum_values.end(), "gyroid") != pattern.enum_values.end());
        CHECK(definition("infill_anchor").gui_type == 2);  // f_enum_open
        CHECK(definition("support_filament").gui_type == 1);  // i_enum_open
        // The filament and printer tabs define their own settings.
        CHECK(orca::describe_setting_definitions(orca::PresetKind::filament).status == orca::SceneStatus::success);
        CHECK(orca::describe_setting_definitions(orca::PresetKind::printer).status == orca::SceneStatus::success);
    }

    SECTION("a system preset, its fields, and what the tab toggles")
    {
        const orca::PresetSettings settings = orca::describe_settings(print, others, {});
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.preset == standard);
        CHECK(settings.label == standard);
        CHECK_FALSE(settings.dirty);
        CHECK(settings.is_system);
        CHECK(settings.has_parent);
        CHECK_FALSE(settings.can_delete);
        CHECK(settings.save_name == standard);
        CHECK(settings.save_name_copy_suffix);
        const orca::PresetSettings quality_page = orca::describe_settings(print, quality, {});
        CHECK(setting(quality_page, "layer_height").value == "0.2");
        CHECK(setting(quality_page, "layer_height").system);
        CHECK_FALSE(setting(quality_page, "layer_height").modified);
        CHECK(setting(orca::describe_settings(print, strength, {}), "sparse_infill_density").value == "15");
        CHECK(setting(settings, "spiral_mode").value == "0");
        // Only Bambu Lab printers offer the timelapse type and a cone prime tower.
        CHECK_FALSE(setting(settings, "timelapse_type").visible);
        const orca::PresetSettings multimaterial = orca::describe_settings(print, "Multimaterial", {});
        CHECK(setting(multimaterial, "wipe_tower_wall_type").has_choices);
        CHECK(setting(multimaterial, "wipe_tower_wall_type").choice_values == std::vector<std::string>{"rectangle", "cone", "rib"});
        // Normal supports offer the normal styles.
        const orca::PresetSettings support = orca::describe_settings(print, "Support", {});
        CHECK(setting(support, "support_style").choice_values == std::vector<std::string>{"default", "grid", "snug"});
        // One filament: "Default" and the filament's type.
        CHECK(setting(support, "support_filament").choice_labels == std::vector<std::string>{"Default", "PLA"});
        // The pages are the ones TabPrint::build() lays out.
        REQUIRE_FALSE(settings.pages.empty());
        CHECK(settings.pages.front().title == "Quality");
        CHECK(settings.active_page == others);
    }

    SECTION("a changed field modifies the preset, and the undo button restores it")
    {
        const orca::PresetSettings changed = orca::change_setting(print, quality, "layer_height", "0.16", {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(changed.dirty);
        CHECK(changed.label == "* " + standard);
        CHECK(setting(changed, "layer_height").value == "0.16");
        CHECK(setting(changed, "layer_height").modified);
        CHECK_FALSE(setting(changed, "layer_height").system);
        // The sidebar's process list marks the preset too.
        const orca::PresetState presets = orca::describe_presets();
        REQUIRE(find_item(presets.processes, standard) != nullptr);
        CHECK(find_item(presets.processes, standard)->label == "* " + standard);

        // No infill hides the infill pattern.
        const orca::PresetSettings no_infill = orca::change_setting(print, strength, "sparse_infill_density", "0%", {});
        CHECK(setting(no_infill, "sparse_infill_density").value == "0");
        CHECK_FALSE(setting(no_infill, "sparse_infill_pattern").visible);

        const orca::PresetSettings undone = orca::reset_settings(print, quality, {"layer_height"}, {});
        CHECK(setting(undone, "layer_height").value == "0.2");
        CHECK_FALSE(setting(undone, "layer_height").modified);
        CHECK(undone.dirty);

        const orca::PresetSettings reverted = orca::reset_settings(print, strength, {}, {});
        CHECK_FALSE(reverted.dirty);
        CHECK(reverted.label == standard);
        CHECK(setting(reverted, "sparse_infill_density").value == "15");
        CHECK(setting(reverted, "sparse_infill_pattern").visible);
    }

    SECTION("the fields correct what they are given and tell why")
    {
        // A layer height of 0 is below the printer's limit: set to it.
        const orca::PresetSettings zero = orca::change_setting(print, quality, "layer_height", "0", {});
        CHECK(has_notice(zero, "layer_height_too_small"));
        CHECK(setting(zero, "layer_height").value == "0.08");

        // Not a number.
        // A speed has a value per extruder variant, its field the first one's.
        const orca::PresetSettings letters = orca::change_setting(print, speed, "outer_wall_speed#0", "fast", {});
        CHECK(has_notice(letters, "invalid_numeric"));

        // The same value changes nothing.
        const orca::PresetSettings same = orca::change_setting(print, strength, "wall_loops", setting(letters, "wall_loops").value, {});
        CHECK(same.notices.empty());

        CHECK_FALSE(orca::reset_settings(print, quality, {}, {}).dirty);
    }

    SECTION("a question abandons the change until it is answered")
    {
        const orca::PresetSettings asked = orca::change_setting(print, quality, "layer_height", "0.32", {});
        REQUIRE(asked.has_question);
        CHECK(asked.question.id == "layer_height_limits");
        CHECK(asked.question.yes.msgid == "Adjust");
        CHECK(asked.question.no.msgid == "Ignore");
        CHECK(setting(orca::describe_settings(print, quality, {}), "layer_height").value == "0.2");

        // Adjust: the printer's maximum.
        const orca::PresetSettings adjusted = orca::change_setting(print, quality, "layer_height", "0.32", {{"layer_height_limits", true}});
        CHECK_FALSE(adjusted.has_question);
        CHECK(setting(adjusted, "layer_height").value == "0.3");

        // Spiral vase mode asks to change what it needs.
        const orca::PresetSettings spiral = orca::change_setting(print, others, "spiral_mode", "1", {});
        REQUIRE(spiral.has_question);
        CHECK(spiral.question.id == "spiral_mode");
        const orca::PresetSettings vase = orca::change_setting(print, others, "spiral_mode", "1", {{"spiral_mode", true}});
        CHECK(setting(vase, "spiral_mode").value == "1");
        CHECK(setting(vase, "spiral_mode_smooth").visible);
        const orca::PresetSettings walls = orca::describe_settings(print, strength, {});
        CHECK(setting(walls, "wall_loops").value == "1");
        CHECK(setting(walls, "top_shell_layers").value == "0");
        CHECK(setting(walls, "sparse_infill_density").value == "0");

        const orca::PresetSettings reverted = orca::reset_settings(print, quality, {}, {});
        CHECK_FALSE(reverted.dirty);
        CHECK(setting(reverted, "spiral_mode").value == "0");

        // No: spiral mode stays off.
        const orca::PresetSettings declined = orca::change_setting(print, others, "spiral_mode", "1", {{"spiral_mode", false}});
        CHECK(setting(declined, "spiral_mode").value == "0");
        CHECK_FALSE(declined.dirty);
    }

    SECTION("the view mode is remembered")
    {
        CHECK(orca::set_settings_mode(print, orca::SettingsMode::expert).mode == orca::SettingsMode::expert);
        CHECK(orca::describe_settings(print, quality, {}).mode == orca::SettingsMode::expert);
        CHECK(read_file(data_dir + "/OrcaSlicer.conf").find("\"expert\"") != std::string::npos);
        CHECK(orca::set_settings_mode(print, orca::SettingsMode::simple).mode == orca::SettingsMode::simple);
    }

    SECTION("a tooltip shows the parent's value and the range")
    {
        std::vector<std::string> parts;
        for (const orca::UiText& text : orca::setting_tooltip(print, "wall_loops")) {
            parts.push_back(text.msgid);
        }
        CHECK(std::find(parts.begin(), parts.end(), "parameter name") != parts.end());
        CHECK(std::find(parts.begin(), parts.end(), ": wall_loops") != parts.end());
        CHECK(std::find(parts.begin(), parts.end(), "Default") != parts.end());
        CHECK(std::find(parts.begin(), parts.end(), "Range") != parts.end());
    }

    SECTION("an edited preset is saved as a user preset and deleted again")
    {
        CHECK(orca::check_preset_name(print, standard).check == orca::PresetNameCheck::invalid);
        CHECK(orca::check_preset_name(print, "bad/name").check == orca::PresetNameCheck::invalid);
        CHECK(orca::check_preset_name(print, " leading space").check == orca::PresetNameCheck::invalid);
        CHECK(orca::check_preset_name(print, "* marked").check == orca::PresetNameCheck::invalid);
        const orca::PresetNameValidation fresh = orca::check_preset_name(print, "Orcinus test process");
        CHECK(fresh.check == orca::PresetNameCheck::valid);
        CHECK(fresh.info.empty());

        REQUIRE(orca::change_setting(print, quality, "layer_height", "0.16", {}).dirty);
        const orca::PresetSettings saved = orca::save_preset(print, "Orcinus test process");
        INFO(saved.message);
        REQUIRE(saved.status == orca::SceneStatus::success);
        CHECK(saved.preset == "Orcinus test process");
        CHECK_FALSE(saved.dirty);
        CHECK_FALSE(saved.is_system);
        CHECK(saved.has_parent);
        CHECK(saved.can_delete);
        CHECK(saved.save_name == "Orcinus test process");
        CHECK_FALSE(saved.save_name_copy_suffix);
        CHECK(setting(saved, "layer_height").value == "0.16");
        CHECK_FALSE(setting(saved, "layer_height").modified);
        CHECK_FALSE(setting(saved, "layer_height").system);
        CHECK(setting(saved, "wall_loops").system);

        bool file_written = false;
        for (fs::recursive_directory_iterator it(data_dir), end; it != end; ++it) {
            file_written = file_written || it->path().filename() == "Orcinus test process.json";
        }
        CHECK(file_written);
        const orca::PresetState presets = orca::describe_presets();
        const orca::PresetItem* item = find_item(presets.processes, "Orcinus test process");
        REQUIRE(item != nullptr);
        CHECK(item->group == orca::PresetGroup::user);
        CHECK(item->selected);
        CHECK(presets.selection.process == "Orcinus test process");

        // Saving under the selected name overwrites it silently; another preset's name warns.
        CHECK(orca::check_preset_name(print, "Orcinus test process").check == orca::PresetNameCheck::valid);
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
        const orca::PresetNameValidation existing = orca::check_preset_name(print, "Orcinus test process");
        CHECK(existing.check == orca::PresetNameCheck::warning);
        REQUIRE_FALSE(existing.info.empty());
        CHECK(existing.info.front().msgid == "Preset \"%1%\" already exists.");
        REQUIRE(orca::select_preset(orca::PresetChoice::process, "Orcinus test process").status == orca::SceneStatus::success);

        const orca::PresetSettings asked = orca::delete_preset(print, {});
        REQUIRE(asked.has_question);
        CHECK(asked.question.id == "delete_preset");
        CHECK(orca::describe_settings(print, quality, {}).preset == "Orcinus test process");

        const orca::PresetSettings deleted = orca::delete_preset(print, {{"delete_preset", true}});
        INFO(deleted.message);
        REQUIRE(deleted.status == orca::SceneStatus::success);
        // The parent preset is selected.
        CHECK(deleted.preset == standard);
        CHECK(find_item(orca::describe_presets().processes, "Orcinus test process") == nullptr);
        bool file_left = false;
        for (fs::recursive_directory_iterator it(data_dir), end; it != end; ++it) {
            file_left = file_left || it->path().filename() == "Orcinus test process.json";
        }
        CHECK_FALSE(file_left);
    }

    SECTION("an edited preset is saved inside the project, or detached from its parent")
    {
        // SavePresetDialog's "User Preset" / "Preset Inside Project".
        const orca::PresetNameValidation fresh = orca::check_preset_name(print, "Orcinus project process");
        CHECK_FALSE(fresh.existing);
        CHECK_FALSE(fresh.edited_in_project);
        // A change stars the project until the project is saved
        // (update_saved_preset_from_current_preset()); the preset stays modified.
        const orca::PresetSettings changed = orca::change_setting(print, quality, "layer_height", "0.16", {});
        REQUIRE(changed.dirty);
        CHECK(changed.saved_dirty);
        orca::update_saved_presets();
        const orca::PresetSettings project_saved = orca::describe_settings(print, quality, {});
        CHECK(project_saved.dirty);
        CHECK_FALSE(project_saved.saved_dirty);
        const orca::PresetSettings saved = orca::save_preset(print, "Orcinus project process", false, true);
        INFO(saved.message);
        REQUIRE(saved.status == orca::SceneStatus::success);
        const orca::PresetItem* item = find_item(orca::describe_presets().processes, "Orcinus project process");
        REQUIRE(item != nullptr);
        CHECK(item->group == orca::PresetGroup::project);
        bool file_written = false;
        for (fs::recursive_directory_iterator it(data_dir), end; it != end; ++it) {
            file_written = file_written || it->path().filename() == "Orcinus project process.json";
        }
        CHECK_FALSE(file_written);
        const orca::PresetNameValidation same = orca::check_preset_name(print, "Orcinus project process");
        CHECK(same.existing);
        CHECK(same.existing_in_project);
        CHECK(same.edited_in_project);

        // "Detach from parent": a user preset of its own.
        REQUIRE(orca::change_setting(print, quality, "layer_height", "0.12", {}).dirty);
        const orca::PresetSettings detached = orca::save_preset(print, "Orcinus detached process", true, false);
        INFO(detached.message);
        REQUIRE(detached.status == orca::SceneStatus::success);
        CHECK(setting(detached, "layer_height").value == "0.12");
        // Without a parent the file holds every value, not only the changed ones.
        std::string detached_file;
        for (fs::recursive_directory_iterator it(data_dir), end; it != end; ++it) {
            if (it->path().filename() == "Orcinus detached process.json") {
                std::ifstream input(it->path().string());
                detached_file.assign(std::istreambuf_iterator<char>(input), std::istreambuf_iterator<char>());
            }
        }
        REQUIRE_FALSE(detached_file.empty());
        CHECK(detached_file.find("\"wall_loops\"") != std::string::npos);

        REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::process, "Orcinus project process").status == orca::SceneStatus::success);
        REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
        CHECK(find_item(orca::describe_presets().processes, "Orcinus project process") == nullptr);
        CHECK(find_item(orca::describe_presets().processes, "Orcinus detached process") == nullptr);
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
    }

    // The slicing tests use the saved preset.
    CHECK_FALSE(orca::reset_settings(print, quality, {}, {}).dirty);
}

TEST_CASE("The filament tab edits the filament preset and its overrides", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto filament = orca::PresetKind::filament;
    const std::string selected = orca::describe_presets().selection.filament;

    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    const auto find_line = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingsLine* {
        for (const orca::SettingsPage& page : settings.pages) {
            for (const orca::SettingsGroup& group : page.groups) {
                for (const orca::SettingsLine& line : group.lines) {
                    for (const orca::SettingsLineOption& option : line.options) {
                        if (option.id == id) {
                            return &line;
                        }
                    }
                }
            }
        }
        return nullptr;
    };

    SECTION("the ramming dialog's OK writes the parameters it built into the filament")
    {
        const std::string page = "Multimaterial";
        const orca::PresetSettings before = orca::describe_settings(filament, page, {});
        REQUIRE(before.status == orca::SceneStatus::success);
        // The line shows the "Set ..." button of RammingDialog in place of its field.
        const orca::SettingsLine* line = find_line(before, "filament_ramming_parameters");
        REQUIRE(line != nullptr);
        CHECK(line->widget == orca::SettingWidget::ramming);
        CHECK(setting(before, "filament_ramming_parameters").value.find('|') != std::string::npos);

        const std::string written = "150 80 6.3871 6.77419 9.96774 14.0323| 0.05 6.6 0.45 6.8 0.95 15.5419 1.45 8.3";
        const orca::PresetSettings changed = orca::set_ramming_parameters(filament, page, written, {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(setting(changed, "filament_ramming_parameters").value == written);
        CHECK(setting(changed, "filament_ramming_parameters").modified);
        CHECK(changed.dirty);
        CHECK_FALSE(orca::reset_settings(filament, page, {}, {}).dirty);
    }

    SECTION("the pages are the ones TabFilament::build() lays out")
    {
        const orca::PresetSettings settings = orca::describe_settings(filament, "Filament", {});
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.kind == filament);
        CHECK(settings.preset == selected);
        CHECK(settings.active_page == "Filament");
        std::vector<std::string> titles;
        for (const orca::SettingsPage& page : settings.pages) {
            titles.push_back(page.title);
        }
        CHECK(titles.front() == "Filament");
        CHECK(std::find(titles.begin(), titles.end(), "Setting Overrides") != titles.end());
        CHECK(std::find(titles.begin(), titles.end(), "Advanced") != titles.end());
        CHECK(std::find(titles.begin(), titles.end(), "Dependencies") != titles.end());
        CHECK(setting(settings, "filament_type").value == "PLA");
        const std::string colour = setting(settings, "default_filament_colour").value;
        CHECK((colour.empty() || colour.front() == '#'));
        // One value of a vector setting is an option of its own.
        CHECK(setting(settings, "nozzle_temperature#0").value == std::to_string(std::atoi(setting(settings, "nozzle_temperature#0").value.c_str())));
    }

    SECTION("an override is switched on, changed, and switched off again")
    {
        const std::string overrides = "Setting Overrides";
        const orca::PresetSettings described = orca::describe_settings(filament, overrides, {});
        REQUIRE(described.status == orca::SceneStatus::success);
        const std::string id = "filament_wipe_distance#0";
        const orca::SettingsLine* line = find_line(described, id);
        REQUIRE(line != nullptr);
        // Tab::create_near_label_widget(): the check box before the label.
        CHECK(line->has_override);
        CHECK(setting(described, id).nullable);

        // The check box leaves the value to the printer, or takes it over.
        const bool was_nil = setting(described, id).is_nil;
        const orca::PresetSettings toggled = orca::set_setting_override(filament, overrides, id, was_nil, {});
        INFO(toggled.message);
        REQUIRE(toggled.status == orca::SceneStatus::success);
        CHECK(setting(toggled, id).is_nil != was_nil);
        CHECK(toggled.dirty);

        if (was_nil) {
            const orca::PresetSettings changed = orca::change_setting(filament, overrides, id, "1.5", {});
            CHECK(setting(changed, id).value == "1.5");
        }

        const orca::PresetSettings back = orca::set_setting_override(filament, overrides, id, !was_nil, {});
        CHECK(setting(back, id).is_nil == was_nil);
        CHECK_FALSE(orca::reset_settings(filament, overrides, {}, {}).dirty);
    }

    SECTION("the presets the filament is compatible with")
    {
        const std::string dependencies = "Dependencies";
        const orca::PresetSettings described = orca::describe_settings(filament, dependencies, {});
        const orca::SettingsLine* line = find_line(described, "compatible_printers");
        REQUIRE(line != nullptr);
        CHECK(line->widget == orca::SettingWidget::compatible_printers);

        const orca::PresetNames choices = orca::compatible_preset_choices(filament, "compatible_printers");
        REQUIRE(choices.status == orca::SceneStatus::success);
        REQUIRE_FALSE(choices.names.empty());
        CHECK(std::find(choices.names.begin(), choices.names.end(), "Creality K2 Plus 0.4 nozzle") != choices.names.end());

        const orca::PresetSettings set = orca::set_compatible_presets(filament, dependencies, "compatible_printers", {"Creality K2 Plus 0.4 nozzle"}, {});
        INFO(set.message);
        REQUIRE(set.status == orca::SceneStatus::success);
        CHECK(setting(set, "compatible_printers").list_values == std::vector<std::string>{"Creality K2 Plus 0.4 nozzle"});
        CHECK(set.dirty);
        // An empty list is every printer, as the dialog's "All" leaves it.
        const orca::PresetSettings all = orca::set_compatible_presets(filament, dependencies, "compatible_printers", {}, {});
        CHECK(setting(all, "compatible_printers").list_values.empty());
        // Every printer ticked is written as none: "leave list empty if all items checked".
        REQUIRE(orca::set_compatible_presets(filament, dependencies, "compatible_printers", {"Creality K2 Plus 0.4 nozzle"}, {}).dirty);
        const orca::PresetSettings ticked = orca::set_compatible_presets(filament, dependencies, "compatible_printers", choices.names, {});
        CHECK(setting(ticked, "compatible_printers").list_values.empty());
        CHECK_FALSE(orca::reset_settings(filament, dependencies, {}, {}).dirty);
    }
}

TEST_CASE("The fields read what Orca's controls read: a filament's type, an extruder's offset and a colour", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };

    SECTION("the type of a filament, a list of strings, changes at once (Choice::propagate_value())")
    {
        const orca::PresetSettings changed = orca::change_setting(orca::PresetKind::filament, "Filament", "filament_type", "PETG", {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(setting(changed, "filament_type").value == "PETG");
        CHECK(changed.dirty);
        CHECK_FALSE(orca::reset_settings(orca::PresetKind::filament, "Filament", {}, {}).dirty);
        // The type it already has leaves the preset as it is.
        const orca::PresetSettings same = orca::change_setting(orca::PresetKind::filament, "Filament", "filament_type", "PLA", {});
        INFO(setting(same, "filament_type").value);
        CHECK_FALSE(same.dirty);
    }
    SECTION("a colour is written as encode_color() writes it")
    {
        const orca::PresetSettings changed = orca::change_setting(orca::PresetKind::filament, "Filament", "default_filament_colour", "#a1b2c3", {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(setting(changed, "default_filament_colour").value == "#A1B2C3");
        CHECK_FALSE(orca::reset_settings(orca::PresetKind::filament, "Filament", {}, {}).dirty);
    }
    SECTION("an extruder's offset takes its two numbers (PointCtrl::get_value())")
    {
        const orca::PresetSettings moved = orca::change_setting(orca::PresetKind::printer, "Extruder", "extruder_offset#0", "1.5x-2", {});
        INFO(moved.message);
        REQUIRE(moved.status == orca::SceneStatus::success);
        CHECK(setting(moved, "extruder_offset#0").value == "1.5x-2");
        CHECK(moved.dirty);
        // A text that is no number keeps the point, and says so.
        const orca::PresetSettings wrong = orca::change_setting(orca::PresetKind::printer, "Extruder", "extruder_offset#0", "ax2", {});
        CHECK(setting(wrong, "extruder_offset#0").value == "1.5x-2");
        CHECK(std::any_of(wrong.notices.begin(), wrong.notices.end(), [](const orca::SettingsDialog& dialog) { return dialog.id == "invalid_numeric"; }));
        CHECK_FALSE(orca::reset_settings(orca::PresetKind::printer, "Extruder", {}, {}).dirty);
    }
}

TEST_CASE("A filament whose first-layer and other-layer temperatures are too far apart is warned of", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    const auto filament = orca::PresetKind::filament;
    // Tab::validate_filament_temperature_pairs(): an unchanged preset is not checked.
    CHECK(orca::filament_temperature_warning().empty());

    const orca::PresetSettings described = orca::describe_settings(filament, "Filament", {});
    const auto value = [&described](const std::string& id) {
        const auto state = std::find_if(described.settings.begin(), described.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        REQUIRE(state != described.settings.end());
        return std::atoi(state->value.c_str());
    };
    const int other_layers = value("textured_plate_temp");
    REQUIRE(other_layers > 0);
    // The bed's limit is 15 degrees.
    REQUIRE(orca::change_setting(filament, "Filament", "textured_plate_temp_initial_layer", std::to_string(other_layers + 30), {}).dirty);
    const std::vector<std::string> warning = orca::filament_temperature_warning();
    REQUIRE(warning.size() == 2);
    CHECK(warning[0] == "Generic PLA @K2 Plus-all");
    CHECK(warning[1].find("Textured PEI Plate") != std::string::npos);
    CHECK(warning[1].find("current delta 30") != std::string::npos);

    // "Don't warn again for this preset", while the app runs.
    orca::suppress_filament_temperature_warning(warning[0]);
    CHECK(orca::filament_temperature_warning().empty());
    CHECK_FALSE(orca::reset_settings(filament, "Filament", {}, {}).dirty);
}

TEST_CASE("The printer tab edits the machine preset and its extruder pages", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto printer = orca::PresetKind::printer;
    const std::string basic = "Basic information";

    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };

    SECTION("the pages are the ones TabPrinter::build_fff() lays out, with the extruder pages")
    {
        const orca::PresetSettings settings = orca::describe_settings(printer, basic, {});
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.preset == "Creality K2 Plus 0.4 nozzle");
        std::vector<std::string> titles;
        for (const orca::SettingsPage& page : settings.pages) {
            titles.push_back(page.title);
        }
        CHECK(titles.front() == basic);
        CHECK(std::find(titles.begin(), titles.end(), "Machine G-code") != titles.end());
        // One extruder: the page of the desktop app is named after it alone.
        CHECK(std::find(titles.begin(), titles.end(), "Extruder") != titles.end());
        // The bed is a line with a widget of its own.
        CHECK(setting(settings, "printable_area").value.find('x') != std::string::npos);
        CHECK(setting(settings, "printable_height").value == "350");
    }

    SECTION("the thumbnails are written back as the desktop app lists them, and name their format")
    {
        const auto value = [&setting](const orca::PresetSettings& settings, const std::string& id) { return setting(settings, id).value; };
        // validate_thumbnails_string(): each size with its format.
        const orca::PresetSettings listed = orca::change_setting(printer, basic, "thumbnails", "300x300, 96x96/JPG", {});
        INFO(listed.message);
        REQUIRE(listed.status == orca::SceneStatus::success);
        CHECK(value(listed, "thumbnails") == "300x300/PNG, 96x96/JPG");

        // The format of the first thumbnail becomes thumbnails_format, which
        // the G-code the edited preset slices lists in its configuration.
        const orca::PresetSettings jpeg = orca::change_setting(printer, basic, "thumbnails", "300x300/JPG, 96x96/PNG", {});
        REQUIRE(jpeg.status == orca::SceneStatus::success);
        CHECK(jpeg.dirty);
        const std::string output = output_path("thumbnails-format.gcode");
        // The selection the tab edits, which slicing takes with its changes.
        const orca::ProfileSelection selection = orca::describe_presets().selection;
        REQUIRE(orca::slice("thumbnails-format", plate_of({}), output, {}, selection, {}, {}).status == orca::SliceStatus::success);
        CHECK(read_file(output).find("; thumbnails_format = JPG") != std::string::npos);

        // A size out of range is reported, and the valid rest is kept.
        const orca::PresetSettings invalid = orca::change_setting(printer, basic, "thumbnails", "300x300/PNG, 5000x5000/PNG", {});
        CHECK(std::any_of(invalid.notices.begin(), invalid.notices.end(), [](const orca::SettingsDialog& dialog) { return dialog.id == "thumbnails"; }));
        CHECK_FALSE(orca::reset_settings(printer, basic, {}, {}).dirty);
    }

    SECTION("a custom G-code is checked as the desktop app checks it")
    {
        const std::string gcode_page = "Machine G-code";
        const orca::PresetSettings changed = orca::change_setting(printer, gcode_page, "machine_start_gcode", "G28 ; home\n", {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(setting(changed, "machine_start_gcode").value == "G28 ; home\n");
        CHECK(changed.dirty);

        // Tab::validate_custom_gcode(): a reserved keyword is reported.
        // A keyword both the Bambu Lab and the compatible tag lists reserve.
        const orca::PresetSettings reserved = orca::change_setting(printer, gcode_page, "machine_start_gcode", ";_GP_LAST_LINE_M73_PLACEHOLDER\nG28\n", {});
        CHECK(std::any_of(reserved.notices.begin(), reserved.notices.end(), [](const orca::SettingsDialog& dialog) {
            return dialog.id == "reserved_keywords";
        }));
        CHECK_FALSE(orca::reset_settings(printer, gcode_page, {}, {}).dirty);
    }
}

TEST_CASE("Selecting another preset asks what happens to the unsaved changes", "[Adapter][Settings]")
{
    require_engine();
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    const std::string strength = "0.20mm Strength @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    const std::string quality = "Quality";

    const auto value_of = [](const orca::PresetSettings& settings, const std::string& id) {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        REQUIRE(state != settings.settings.end());
        return state->value;
    };

    REQUIRE(orca::change_setting(print, quality, "layer_height", "0.16", {}).dirty);

    // Tab::may_discard_current_dirty_preset(): nothing is selected yet.
    const orca::PresetState asked = orca::select_preset(orca::PresetChoice::process, strength);
    REQUIRE(asked.status == orca::SceneStatus::success);
    CHECK(asked.asks_unsaved_changes);
    CHECK(asked.changed_kind == print);
    CHECK(asked.changed_preset == standard);
    CHECK(asked.can_transfer);
    CHECK_FALSE(asked.cancel_selects);
    CHECK(asked.save_name == standard);
    CHECK(asked.save_name_copy_suffix);
    CHECK(asked.selection.process == standard);
    REQUIRE_FALSE(asked.unsaved_changes.empty());
    const orca::PresetChange& change = asked.unsaved_changes.front();
    CHECK(change.id == "layer_height");
    CHECK(change.category.front().msgid == "Quality");
    CHECK(change.label.front().msgid == "Layer height");
    CHECK(change.old_value.front().args.front() == "0.2");
    CHECK(change.new_value.front().args.front() == "0.16");

    SECTION("discarding leaves the changes behind")
    {
        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::process, strength, orca::PresetChangeAction::discard);
        REQUIRE(selected.status == orca::SceneStatus::success);
        CHECK_FALSE(selected.asks_unsaved_changes);
        CHECK(selected.selection.process == strength);
        CHECK(value_of(orca::describe_settings(print, quality, {}), "layer_height") == "0.2");
    }

    SECTION("transferring moves them to the preset that is selected")
    {
        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::process, strength, orca::PresetChangeAction::transfer);
        REQUIRE(selected.status == orca::SceneStatus::success);
        CHECK(selected.selection.process == strength);
        const orca::PresetSettings settings = orca::describe_settings(print, quality, {});
        CHECK(settings.dirty);
        CHECK(value_of(settings, "layer_height") == "0.16");
    }

    SECTION("another printer the changed process does not suit asks about it, and a Cancel keeps the printer")
    {
        const std::string a1 = "Bambu Lab A1 0.4 nozzle";
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
        REQUIRE(orca::apply_setup({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
        REQUIRE(orca::change_setting(print, quality, "layer_height", "0.16", {}).dirty);
        const orca::PresetState dependent = orca::select_preset(orca::PresetChoice::printer, a1);
        REQUIRE(dependent.status == orca::SceneStatus::success);
        REQUIRE(dependent.asks_unsaved_changes);
        CHECK(dependent.changed_kind == print);
        CHECK(dependent.changed_preset == standard);
        // UnsavedChangesDialog::build(): the printers print the same technology.
        CHECK(dependent.can_transfer);
        CHECK_FALSE(dependent.cancel_selects);
        CHECK(dependent.selection.printer == "Creality K2 Plus 0.4 nozzle");
        // The dialog's Cancel: the printer stays, and so do the changes.
        const orca::PresetState canceled = orca::select_preset(orca::PresetChoice::printer, a1, orca::PresetChangeAction::cancel);
        REQUIRE(canceled.status == orca::SceneStatus::success);
        CHECK_FALSE(canceled.asks_unsaved_changes);
        CHECK(canceled.selection.printer == "Creality K2 Plus 0.4 nozzle");
        CHECK(orca::describe_settings(print, quality, {}).dirty);
        // "Don't save": the process leaves its changes behind, and the printer is selected.
        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, a1, orca::PresetChangeAction::discard);
        REQUIRE(selected.status == orca::SceneStatus::success);
        CHECK_FALSE(selected.asks_unsaved_changes);
        CHECK(selected.selection.printer == a1);
        REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    }

    SECTION("another printer asks about the edited printer first, then about every changed preset that depends on it, and moves them")
    {
        const auto filament = orca::PresetKind::filament;
        const auto printer = orca::PresetKind::printer;
        const std::string pla = "Generic PLA @K2 Plus-all";
        REQUIRE(orca::select_preset(orca::PresetChoice::filament, pla).status == orca::SceneStatus::success);
        REQUIRE(orca::change_setting(filament, "Filament", "nozzle_temperature#0", "215", {}).dirty);
        REQUIRE(orca::change_setting(printer, "Notes", "printer_notes", "edited", {}).dirty);

        // Tab::select_preset(): the printer that is left, without a Transfer.
        const orca::PresetState own = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.6");
        REQUIRE(own.asks_unsaved_changes);
        CHECK(own.changed_kind == printer);
        CHECK_FALSE(own.can_transfer);
        CHECK_FALSE(own.cancel_selects);
        // Then the process, which the 0.6 mm printer does not suit.
        const orca::PresetState process = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.6", orca::PresetChangeAction::discard);
        REQUIRE(process.asks_unsaved_changes);
        CHECK(process.changed_kind == print);
        CHECK(process.can_transfer);
        CHECK_FALSE(process.cancel_selects);
        // Then the filament, which it suits: Cancel goes on with the selection.
        const std::vector<orca::PresetChangeAction> answers = {orca::PresetChangeAction::discard, orca::PresetChangeAction::transfer};
        const orca::PresetState kept = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.6", answers);
        REQUIRE(kept.asks_unsaved_changes);
        CHECK(kept.changed_kind == filament);
        CHECK(kept.changed_preset == pla);
        CHECK(kept.can_transfer);
        CHECK(kept.cancel_selects);
        CHECK(kept.selection.printer == "Creality K2 Plus 0.4 nozzle");

        // The changes the Transfers moved are in the presets the printer brings.
        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.6",
                                                               {orca::PresetChangeAction::discard, orca::PresetChangeAction::transfer,
                                                                orca::PresetChangeAction::transfer});
        INFO(selected.message);
        REQUIRE(selected.status == orca::SceneStatus::success);
        CHECK_FALSE(selected.asks_unsaved_changes);
        CHECK(selected.selection.printer == "Creality K2 Plus 0.6 nozzle");
        CHECK(selected.selection.process.find("@Creality K2 Plus 0.6 nozzle") != std::string::npos);
        const orca::PresetSettings moved = orca::describe_settings(print, quality, {});
        CHECK(moved.dirty);
        CHECK(value_of(moved, "layer_height") == "0.16");
        const orca::PresetSettings moved_filament = orca::describe_settings(filament, "Filament", {});
        CHECK(moved_filament.dirty);
        CHECK(value_of(moved_filament, "nozzle_temperature#0") == "215");
        CHECK_FALSE(orca::describe_settings(printer, {}, {}).dirty);

        // Back to the 0.4 mm nozzle, leaving the changes behind.
        const orca::PresetState back = orca::select_preset(orca::PresetChoice::nozzle_diameter, "0.4",
                                                           {orca::PresetChangeAction::discard, orca::PresetChangeAction::discard});
        REQUIRE(back.status == orca::SceneStatus::success);
        CHECK(back.selection.printer == "Creality K2 Plus 0.4 nozzle");
        REQUIRE(orca::select_preset(orca::PresetChoice::filament, pla, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
    }

    SECTION("another process asks about a changed filament it suits, whose changes a Cancel keeps")
    {
        const auto filament = orca::PresetKind::filament;
        const std::string pla = "Generic PLA @K2 Plus-all";
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::filament, pla).status == orca::SceneStatus::success);
        REQUIRE(orca::change_setting(filament, "Filament", "nozzle_temperature#0", "215", {}).dirty);

        const orca::PresetState asked_filament = orca::select_preset(orca::PresetChoice::process, strength);
        REQUIRE(asked_filament.asks_unsaved_changes);
        CHECK(asked_filament.changed_kind == filament);
        CHECK(asked_filament.can_transfer);
        CHECK(asked_filament.cancel_selects);
        CHECK(asked_filament.transfer_dropped.empty());

        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::process, strength, orca::PresetChangeAction::cancel);
        REQUIRE(selected.status == orca::SceneStatus::success);
        CHECK_FALSE(selected.asks_unsaved_changes);
        CHECK(selected.selection.process == strength);
        const orca::PresetSettings kept = orca::describe_settings(filament, "Filament", {});
        CHECK(kept.dirty);
        CHECK(value_of(kept, "nozzle_temperature#0") == "215");
        REQUIRE(orca::select_preset(orca::PresetChoice::filament, pla, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    }

    SECTION("the Setup Wizard that installs another printer keeps the changes when asked to")
    {
        // GuideFrame::apply_config(): check_unsaved_preset_changes, then
        // apply_keeped_preset_modifications() for "Keep".
        CHECK(orca::setup_changes_installation({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"}));
        REQUIRE(orca::apply_setup({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"}, true).status == orca::SceneStatus::success);
        const orca::PresetSettings kept = orca::describe_settings(print, quality, {});
        CHECK(kept.dirty);
        CHECK(value_of(kept, "layer_height") == "0.16");
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
        REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    }

    SECTION("the Setup Wizard keeps only the changes whose box was ticked")
    {
        // check_and_keep_current_preset_changes(): cache_config_diff() of
        // get_selected_options(type), the unticked one left behind.
        const std::string first_layer = value_of(orca::describe_settings(print, quality, {}), "initial_layer_print_height");
        REQUIRE(first_layer != "0.24");
        REQUIRE(orca::change_setting(print, quality, "initial_layer_print_height", "0.24", {}).dirty);
        CHECK(orca::setup_changes_installation({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"}));
        const orca::UnselectedOptions unticked{{print, {"initial_layer_print_height"}}};
        REQUIRE(orca::apply_setup({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"}, true, unticked).status == orca::SceneStatus::success);
        const orca::PresetSettings kept = orca::describe_settings(print, quality, {});
        CHECK(kept.dirty);
        CHECK(value_of(kept, "layer_height") == "0.16");
        CHECK(value_of(kept, "initial_layer_print_height") == first_layer);
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
        REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
        REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    }

    // The tests that follow slice with the unchanged preset.
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    CHECK_FALSE(orca::describe_settings(print, quality, {}).dirty);
}

TEST_CASE("The preset lists and the pages of a tab show what was changed", "[Adapter][Settings]")
{
    require_engine();
    const std::string k2_plus = "Creality K2 Plus 0.4 nozzle";
    const std::string pla = "Generic PLA @K2 Plus-all";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, k2_plus, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, pla, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    const auto printer = orca::PresetKind::printer;
    const auto filament = orca::PresetKind::filament;

    // TabPresetComboBox::update() of the printer tab: every preset by its own
    // name, the nozzles of a model too, without the sidebar's models.
    const orca::PresetState presets = orca::describe_presets();
    REQUIRE(presets.status == orca::SceneStatus::success);
    const orca::PresetItem* own = find_item(presets.tab_printers, k2_plus);
    REQUIRE(own != nullptr);
    CHECK(own->selected);
    CHECK(own->label == k2_plus);
    CHECK(own->group == orca::PresetGroup::system);
    CHECK(own->subgroup.empty());
    CHECK(find_item(presets.tab_printers, "Creality K2 Plus 0.6 nozzle") != nullptr);
    CHECK(find_item(presets.tab_printers, "Creality K2 Plus") == nullptr);
    const orca::PresetItem* own_filament = find_item(presets.tab_filaments, pla);
    REQUIRE(own_filament != nullptr);
    CHECK(own_filament->selected);
    CHECK(own_filament->subgroup.empty());

    // PresetComboBox::get_bmp(): the filament's default colour, the edited one's for the selected filament.
    REQUIRE(orca::change_setting(filament, "Filament", "default_filament_colour", "#FF0000", {}).dirty);
    const orca::PresetState coloured = orca::describe_presets();
    CHECK(find_item(coloured.tab_filaments, pla)->color == "#FF0000");
    CHECK(find_item(coloured.filaments, pla)->color == "#FF0000");
    CHECK(find_item(coloured.tab_filaments, pla)->label == "* " + pla);
    REQUIRE_FALSE(orca::reset_settings(filament, "Filament", {}, {}).dirty);

    // PlaterPresetComboBox::update(): an edited system printer is "* <model>",
    // which still selects its model.
    REQUIRE(orca::change_setting(printer, "Notes", "printer_notes", "edited", {}).dirty);
    const orca::PresetState edited = orca::describe_presets();
    const orca::PresetItem* model = find_item(edited.printers, "Creality K2 Plus");
    REQUIRE(model != nullptr);
    CHECK(model->label == "* Creality K2 Plus");
    CHECK(model->selected);
    CHECK(find_item(edited.tab_printers, k2_plus)->label == "* " + k2_plus);

    // Tab::update_changed_tree_ui(): the page the change is on.
    const orca::PresetSettings settings = orca::describe_settings(printer, "Notes", {});
    REQUIRE(settings.status == orca::SceneStatus::success);
    for (const orca::SettingsPage& page : settings.pages) {
        INFO(page.title);
        CHECK(page.modified == (page.title == "Notes"));
    }
    const orca::PresetSettings reset = orca::reset_settings(printer, "Notes", {}, {});
    REQUIRE_FALSE(reset.dirty);
    for (const orca::SettingsPage& page : reset.pages) {
        CHECK_FALSE(page.modified);
    }
    CHECK(find_item(orca::describe_presets().printers, "Creality K2 Plus")->label == "Creality K2 Plus");

    // OptionsGroup::get_url(): the line's page of the wiki.
    const orca::PresetSettings process = orca::describe_settings(orca::PresetKind::print, "Quality", {});
    std::string path;
    for (const orca::SettingsPage& page : process.pages) {
        for (const orca::SettingsGroup& group : page.groups) {
            for (const orca::SettingsLine& line : group.lines) {
                if (!line.options.empty() && line.options.front().id == "layer_height") {
                    path = line.label_path;
                }
            }
        }
    }
    CHECK(path == "quality_settings_layer_height");
}

TEST_CASE("The settings of an object and of the plate override the process preset", "[Adapter][Settings]")
{
    require_engine();
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard).status == orca::SceneStatus::success);
    const auto object = orca::PresetKind::object;
    const auto plate = orca::PresetKind::plate;
    const std::string frequent = "Frequent";
    const std::string plate_page = "Plate Settings";

    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    // What an object or the plate overrides, as the app keeps it.
    const auto overridden = [](const orca::ModelSettings& settings, const std::string& key) {
        const auto found = std::find(settings.keys.begin(), settings.keys.end(), key);
        return found == settings.keys.end() ? std::string("<unset>") : settings.values[std::size_t(found - settings.keys.begin())];
    };
    // The overrides of one selected object, as the app sends them.
    const auto request_of = [](const std::vector<std::pair<std::string, std::string>>& overrides) {
        orca::ModelSettingsRequest request;
        orca::ModelSettings settings;
        for (const auto& [key, value] : overrides) {
            settings.keys.push_back(key);
            settings.values.push_back(value);
        }
        request.settings.push_back(settings);
        return request;
    };
    const auto first_of = [](const orca::PresetSettings& settings) {
        REQUIRE_FALSE(settings.model_settings.empty());
        return settings.model_settings.front();
    };

    SECTION("the object tab shows the process preset with the overrides of the object")
    {
        // The app asks for the tab of the object the plate has selected, which
        // overrides nothing yet.
        const orca::PresetSettings settings = orca::describe_settings(object, frequent, {}, request_of({}));
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.kind == object);
        // TabPrintModel::build(): the Frequent page comes first, and only the
        // settings an object may override are left on the pages.
        REQUIRE_FALSE(settings.pages.empty());
        CHECK(settings.pages.front().title == frequent);
        REQUIRE_FALSE(settings.pages.front().groups.empty());
        CHECK(settings.pages.front().groups.front().lines.size() == 4);
        CHECK(setting(settings, "layer_height").value == "0.2");
        CHECK_FALSE(setting(settings, "layer_height").modified);
        CHECK(settings.has_model_settings);
        CHECK(first_of(settings).keys.empty());
        // A setting of the printer is on no page of an object.
        const auto machine = std::find_if(settings.settings.begin(), settings.settings.end(),
                                          [](const orca::SettingState& state) { return state.key == "spiral_mode"; });
        CHECK(machine == settings.settings.end());
    }

    SECTION("a change becomes an override of the object, and the undo removes it")
    {
        const orca::PresetSettings changed = orca::change_setting(object, frequent, "layer_height", "0.28", {}, request_of({}));
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(setting(changed, "layer_height").value == "0.28");
        CHECK(setting(changed, "layer_height").modified);
        CHECK(overridden(first_of(changed), "layer_height") == "0.28");
        // The process preset itself is untouched.
        CHECK(orca::describe_settings(orca::PresetKind::print, "Quality", {}).dirty == false);

        // The tab is described again with what the app keeps.
        const orca::ModelSettingsRequest kept = request_of({{"layer_height", "0.28"}});
        const orca::PresetSettings shown = orca::describe_settings(object, frequent, {}, kept);
        CHECK(setting(shown, "layer_height").value == "0.28");
        CHECK(setting(shown, "layer_height").modified);
        // Tab::update_changed_tree_ui(): an object's page of an override has the colour of a modified value.
        for (const orca::SettingsPage& page : shown.pages) {
            INFO(page.title);
            CHECK(page.modified == (page.title == frequent || page.title == "Quality"));
        }

        // The undo of a line removes the override, and the preset's value applies again.
        const orca::PresetSettings undone = orca::reset_settings(object, frequent, {"layer_height"}, {}, kept);
        INFO(undone.message);
        REQUIRE(undone.status == orca::SceneStatus::success);
        CHECK(setting(undone, "layer_height").value == "0.2");
        CHECK(first_of(undone).keys.empty());

        // Reset Options removes every override of the object.
        const orca::ModelSettingsRequest several = request_of({{"layer_height", "0.28"}, {"wall_loops", "5"}});
        const orca::PresetSettings reset = orca::reset_settings(object, frequent, {}, {}, several);
        REQUIRE(reset.status == orca::SceneStatus::success);
        CHECK(first_of(reset).keys.empty());
        CHECK(setting(reset, "wall_loops").value == "2");
    }

    SECTION("several selected objects show what they agree on, and a change reaches all of them")
    {
        // TabPrintModel::update_model_config(): a value they disagree on is a
        // null key, which the tab shows no value for.
        orca::ModelSettingsRequest both;
        orca::ModelSettings first;
        first.keys = {"layer_height", "wall_loops"};
        first.values = {"0.28", "5"};
        orca::ModelSettings second;
        // The second object overrides the walls with the same value, and the
        // layer height with another one.
        second.keys = {"layer_height", "wall_loops"};
        second.values = {"0.24", "5"};
        both.settings = {first, second};

        const orca::PresetSettings shown = orca::describe_settings(object, frequent, {}, both);
        INFO(shown.message);
        REQUIRE(shown.status == orca::SceneStatus::success);
        CHECK(setting(shown, "layer_height").mixed);
        CHECK(setting(shown, "layer_height").value.empty());
        // Both hold the same value for the walls, which the tab shows.
        CHECK_FALSE(setting(shown, "wall_loops").mixed);
        CHECK(setting(shown, "wall_loops").value == "5");

        const orca::PresetSettings changed = orca::change_setting(object, frequent, "layer_height", "0.3", {}, both);
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        REQUIRE(changed.model_settings.size() == 2);
        CHECK(overridden(changed.model_settings[0], "layer_height") == "0.3");
        CHECK(overridden(changed.model_settings[1], "layer_height") == "0.3");
        // The walls they agreed on stay as they were.
        CHECK(overridden(changed.model_settings[0], "wall_loops") == "5");
        CHECK(overridden(changed.model_settings[1], "wall_loops") == "5");

        // A check box they disagree on holds apply_null_fff_config()'s "on"
        // behind the field that shows nothing: checking it is still a change.
        orca::ModelSettingsRequest supports;
        orca::ModelSettings supported;
        supported.keys = {"enable_support"};
        supported.values = {"1"};
        supports.settings = {supported, orca::ModelSettings{}};
        const orca::PresetSettings checked = orca::change_setting(object, frequent, "enable_support", "1", {}, supports);
        INFO(checked.message);
        REQUIRE(checked.status == orca::SceneStatus::success);
        REQUIRE(checked.model_settings.size() == 2);
        CHECK(overridden(checked.model_settings[1], "enable_support") == "1");
    }

    SECTION("the plate tab holds the settings of the plate, starting from the project's bed type")
    {
        const orca::PresetSettings settings = orca::describe_settings(plate, plate_page, {});
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.kind == plate);
        REQUIRE(settings.pages.size() == 1);
        CHECK(settings.pages.front().title == plate_page);
        CHECK(setting(settings, "print_sequence").value == "by layer");
        CHECK(setting(settings, "spiral_mode").value == "0");
        CHECK(setting(settings, "first_layer_sequence_choice").value == "Auto");
        // The bed type of the project, which the plate follows until it is changed.
        CHECK_FALSE(setting(settings, "curr_bed_type").value.empty());
        CHECK(first_of(settings).keys.empty());

        const orca::PresetSettings changed = orca::change_setting(plate, plate_page, "print_sequence", "by object", {}, {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(setting(changed, "print_sequence").value == "by object");
        CHECK(overridden(first_of(changed), "print_sequence") == "by object");
        // The settings of an object follow the plate's.
        orca::ModelSettingsRequest with_plate;
        with_plate.plate = first_of(changed);
        CHECK(orca::describe_settings(object, frequent, {}, with_plate).status == orca::SceneStatus::success);
    }

    SECTION("the plate is sliced with the settings of its objects")
    {
        std::vector<orca::PlateObject> objects = plate_of({});
        objects.front().settings.keys = {"layer_height"};
        objects.front().settings.values = {"0.3"};
        const orca::SliceResult result = orca::slice("object-settings", objects, output_path("object.gcode"), {}, k2_plus_profiles(), {},
                                                    [](int, const std::string&) {});
        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        // The 20 mm cube at 0.3 mm layers over a 0.2 mm first layer, where the
        // preset alone gives 100 layers of 0.2 mm.
        CHECK(result.layer_count == 67);

        // The settings of the plate reach the print as well
        // (BackgroundSlicingProcess::apply).
        orca::ModelSettings plate_settings;
        plate_settings.keys = {"curr_bed_type"};
        plate_settings.values = {"Textured PEI Plate"};
        const std::string bed_output = output_path("plate-settings.gcode");
        const orca::SliceResult on_pei = orca::slice("plate-settings", plate_of({}), bed_output, {}, k2_plus_profiles(), plate_settings,
                                                    [](int, const std::string&) {});
        INFO(on_pei.message);
        REQUIRE(on_pei.status == orca::SliceStatus::success);
        CHECK(read_file(bed_output).find("; curr_bed_type = Textured PEI Plate") != std::string::npos);
    }
}

TEST_CASE("The G-code is named after the process's filename_format", "[Adapter]")
{
    require_engine();
    const auto starts_with = [](const std::string& text, const std::string& start) { return text.rfind(start, 0) == 0; };
    const auto ends_with = [](const std::string& text, const std::string& end) {
        return text.size() >= end.size() && text.compare(text.size() - end.size(), end.size(), end) == 0;
    };

    // "{input_filename_base}_{filament_type[initial_tool]}_{print_time}.gcode":
    // without a project file, the first printed object's name.
    const orca::SliceResult unnamed = orca::slice("named", plate_of({}), output_path("named.gcode"), {}, k2_plus_profiles(), {},
                                                  [](int, const std::string&) {});
    INFO(unnamed.message);
    REQUIRE(unnamed.status == orca::SliceStatus::success);
    INFO(unnamed.output_name);
    CHECK(starts_with(unnamed.output_name, "calibration-cube-20mm_PLA_"));
    CHECK(ends_with(unnamed.output_name, ".gcode"));
    CHECK(unnamed.output_name_error.empty());

    // The project's name, its accented letters folded as Plater::export_gcode() folds them.
    orca::OutputNaming project;
    project.filename_base = "\xC3\x89t\xC3\xA9";
    const orca::SliceResult named = orca::slice("named", plate_of({}), output_path("named.gcode"), {}, k2_plus_profiles(), {},
                                                [](int, const std::string&) {}, {}, {}, {}, {}, {}, {}, project);
    INFO(named.output_name);
    CHECK(starts_with(named.output_name, "Ete_PLA_"));

    // A template that cannot be processed leaves no name and Orca's message.
    orca::ModelSettings broken;
    broken.keys = {"filename_format"};
    broken.values = {"{input_filename_base"};
    const orca::SliceResult failed = orca::slice("named", plate_of({}), output_path("named.gcode"), {}, k2_plus_profiles(), broken,
                                                 [](int, const std::string&) {});
    REQUIRE(failed.status == orca::SliceStatus::success);
    CHECK(failed.output_name.empty());
    CHECK(failed.output_name_error.find("Processing of the filename_format template failed.") != std::string::npos);
}

TEST_CASE("Bundled K2 Plus profiles slice the calibration cube into Orca G-code", "[Adapter]")
{
    require_engine();
    const std::string output = output_path("cube.gcode");
    const std::string toolpaths = output_path("cube.toolpaths");
    int last_percent = -1;

    const orca::SliceResult result = orca::slice(
        "cube",
        plate_of({}),
        output,
        toolpaths,
        k2_plus_profiles(),
        {},
        [&last_percent](const int percent, const std::string&) { last_percent = percent; }
    );

    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    CHECK(result.layer_count == 100);
    CHECK(result.estimated_print_time_seconds > 0);
    CHECK(result.filament_micrometers > 0);
    CHECK(last_percent >= 80);
    CHECK_FALSE(fs::exists(output + ".part"));

    const std::string gcode = read_file(output);
    CHECK(gcode.find("; generated by OrcaSlicer ") != std::string::npos);
    CHECK(gcode.find("; printer_settings_id = Creality K2 Plus 0.4 nozzle") != std::string::npos);
    CHECK(gcode.find("; filament_settings_id = \"Generic PLA @K2 Plus-all\"") != std::string::npos);
    // z_hop_types comes only from the root fdm_machine_common profile.
    CHECK(gcode.find("; z_hop_types = Normal Lift") != std::string::npos);

    // The toolpaths for libvgcode: every layer extrudes, in the filament's colour.
    REQUIRE(result.toolpaths_written);
    CHECK_FALSE(fs::exists(toolpaths + ".part"));
    libvgcode::GCodeInputData data;
    orcinus::toolpaths::Statistics statistics;
    orcinus::toolpaths::Belt belt;
    REQUIRE(orcinus::toolpaths::read_file(toolpaths, data, statistics, belt));
    // No belt view of a printer without a belt.
    CHECK_FALSE(belt.enabled);
    CHECK(belt.layer_zs.empty());
    // Layer i of the 0.2 mm process extrudes at (i + 1) * 0.2 mm, within float rounding.
    std::set<std::uint32_t> extrusion_layers;
    float worst_height_error = 0.0f;
    for (const libvgcode::PathVertex& vertex : data.vertices) {
        if (vertex.type == libvgcode::EMoveType::Extrude) {
            extrusion_layers.insert(vertex.layer_id);
            const float expected = 0.2f * static_cast<float>(vertex.layer_id + 1);
            worst_height_error = std::max(worst_height_error, std::abs(vertex.position[2] - expected));
        }
    }
    CHECK(extrusion_layers.size() == 100);
    CHECK(*extrusion_layers.rbegin() == 99);
    CHECK(worst_height_error < 1e-3f);
    REQUIRE(data.tools_colors.size() == 1);
    CHECK(data.color_print_colors == data.tools_colors);
    CHECK_FALSE(data.spiral_vase_mode);

    // The legend's figures agree with the slice result: time, filament, and travel.
    CHECK(statistics.time[0] == Catch::Approx(static_cast<float>(result.estimated_print_time_seconds)).margin(1.0));
    CHECK(statistics.total_used_filament == Catch::Approx(result.filament_micrometers / 1000.0).margin(0.01));
    CHECK(statistics.model_filament[0] == Catch::Approx(statistics.total_used_filament / 1000.0).epsilon(0.05));
    // The ColorPrint legend's columns: the one filament's model column holds it all.
    REQUIRE(statistics.filament_per_extruder.size() == 1);
    CHECK(statistics.filament_per_extruder.front().first == 0);
    CHECK((statistics.filament_listed.front() & 1) != 0);
    CHECK(statistics.filament_per_extruder.front().second[0] == Catch::Approx(statistics.model_filament[0]));
    CHECK(statistics.filament_per_extruder.front().second[1] == Catch::Approx(statistics.model_filament[1]));
    CHECK(statistics.total_weight > 0.0);
    CHECK(statistics.total_travel_moves > 0);
    CHECK_FALSE(statistics.used_filament_per_role.empty());
    CHECK(statistics.move_counts[static_cast<std::size_t>(libvgcode::EMoveType::Extrude)] > 0);
}

TEST_CASE("The G-code holds the thumbnails the app rendered, in the printer's sizes", "[Adapter][Scene]")
{
    require_engine();
    const orca::ThumbnailSizes sizes = orca::thumbnail_sizes(k2_plus_profiles());
    INFO(sizes.message);
    REQUIRE(sizes.status == orca::SceneStatus::success);
    // The K2 Plus profile: "thumbnails": ["300x300", "96x96"], thumbnails_format PNG.
    CHECK(sizes.sizes == std::vector<std::int32_t>{300, 300, 96, 96});

    // A picture of every size, as the app reads it back from its framebuffer.
    std::vector<orca::ThumbnailImage> images;
    for (std::size_t i = 0; i + 1 < sizes.sizes.size(); i += 2) {
        orca::ThumbnailImage& image = images.emplace_back();
        image.width = sizes.sizes[i];
        image.height = sizes.sizes[i + 1];
        image.path = output_path("thumbnail-" + std::to_string(image.width) + ".rgba");
        std::vector<unsigned char> pixels(std::size_t(image.width) * std::size_t(image.height) * 4, 0);
        for (std::size_t pixel = 0; pixel < pixels.size(); pixel += 4) {
            pixels[pixel + 1] = 150;
            pixels[pixel + 2] = 136;
            pixels[pixel + 3] = 255;
        }
        std::ofstream(image.path, std::ios::binary).write(reinterpret_cast<const char*>(pixels.data()), std::streamsize(pixels.size()));
    }

    const std::string output = output_path("thumbnails.gcode");
    const orca::SliceResult result = orca::slice("thumbnails", plate_of({}), output, {}, k2_plus_profiles(), {}, {}, {}, images);
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string gcode = read_file(output);
    // GCodeThumbnails::export_thumbnails_to_file(): PNG, base64, in the header.
    CHECK(gcode.find("; THUMBNAIL_BLOCK_START") != std::string::npos);
    const std::size_t large = gcode.find("; thumbnail begin 300x300 ");
    const std::size_t small = gcode.find("; thumbnail begin 96x96 ");
    CHECK(large != std::string::npos);
    CHECK(small != std::string::npos);
    CHECK(large < small);
    CHECK(small < gcode.find("; EXECUTABLE_BLOCK_START"));

    // Without pictures the G-code holds none, as it would if the desktop app's
    // renderer made no valid thumbnail.
    const std::string bare = output_path("no-thumbnails.gcode");
    REQUIRE(orca::slice("no-thumbnails", plate_of({}), bare, {}, k2_plus_profiles(), {}, {}).status == orca::SliceStatus::success);
    CHECK(read_file(bare).find("; THUMBNAIL_BLOCK_START") == std::string::npos);
}

TEST_CASE("A Bambu Lab printer slices the cube with two filaments, each at its own temperature", "[Adapter]")
{
    require_engine();
    // The print knows it is a Bambu printer before it validates
    // (BackgroundSlicingProcess::validate()), whose relative extrusion needs no
    // G92 E0 in its layer change G-code; the filaments keep their own values
    // (full_config(false) of Plater::priv::update_background_process()).
    const orca::PresetState added = orca::apply_setup({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"});
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);

    orca::ProfileSelection profiles;
    profiles.printer = "Bambu Lab A1 0.4 nozzle";
    profiles.process = "0.20mm Standard @BBL A1";
    profiles.filament = "Bambu PLA Basic @BBL A1";
    profiles.filaments = {"Bambu PLA Basic @BBL A1", "Bambu PETG Basic @BBL A1"};
    const std::string output = output_path("bambu-cube.gcode");
    const orca::SliceResult result = orca::slice("cube", plate_of({}), output, output_path("bambu-cube.toolpaths"), profiles, {}, nullptr);

    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string gcode = read_file(output);
    CHECK(gcode.find("; printer_settings_id = Bambu Lab A1 0.4 nozzle") != std::string::npos);
    CHECK(gcode.find("; nozzle_temperature = 220,245") != std::string::npos);

    // Back to the printer the other tests work with.
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}

TEST_CASE("The project prints on the plate type its printer takes, which the sidebar chooses", "[Adapter][Presets]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto has = [](const std::vector<std::string>& values, const std::string& value) {
        return std::find(values.begin(), values.end(), value) != values.end();
    };

    // support_multi_bed_types: the sidebar chooses the plate type; the plate
    // settings dialog chooses a plate's own for a Bambu Lab printer alone.
    const orca::PresetState k2 = orca::describe_presets();
    INFO(k2.message);
    REQUIRE(k2.status == orca::SceneStatus::success);
    CHECK(k2.bed_type_selectable);
    CHECK_FALSE(k2.plate_bed_type_selectable);
    CHECK(has(k2.bed_type_values, "Textured PEI Plate"));
    CHECK(has(k2.bed_type_values, k2.bed_type));

    // Plater::priv::on_select_bed_type()
    const orca::PresetState cool = orca::select_bed_type("Cool Plate");
    INFO(cool.message);
    REQUIRE(cool.status == orca::SceneStatus::success);
    CHECK(cool.bed_type == "Cool Plate");
    CHECK(orca::select_bed_type("No Such Plate").status != orca::SceneStatus::success);

    // Another printer takes its own plate type; the K2 Plus takes back the
    // one remembered for it (app_config's printer setting).
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Bambu Lab A1"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    const orca::PresetState a1 = orca::select_preset(orca::PresetChoice::printer, "Bambu Lab A1 0.4 nozzle");
    INFO(a1.message);
    REQUIRE(a1.status == orca::SceneStatus::success);
    CHECK(a1.bed_type_selectable);
    CHECK(a1.plate_bed_type_selectable);
    CHECK(has(a1.bed_type_values, a1.bed_type));
    const orca::PresetState back = orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle");
    REQUIRE(back.status == orca::SceneStatus::success);
    CHECK(back.bed_type == "Cool Plate");

    // Back to the K2 Plus' own plate type and printer for the other tests.
    REQUIRE(orca::select_bed_type("Textured PEI Plate").status == orca::SceneStatus::success);
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}

TEST_CASE("The sidebar shows the printer's cover, its nozzle type and its extruders", "[Adapter][Presets]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);

    // Sidebar::update_printer_thumbnail(), update_presets() and layout_printer().
    const orca::PresetState k2 = orca::describe_presets();
    INFO(k2.message);
    REQUIRE(k2.status == orca::SceneStatus::success);
    const boost::filesystem::path cover(k2.printer_cover);
    CHECK(cover.filename().string() == "Creality K2 Plus_cover.png");
    CHECK(cover.parent_path().filename().string() == "Creality");
    CHECK(boost::filesystem::exists(cover));
    CHECK(k2.nozzle_type == "Hardened Steel");
    CHECK(k2.extruder_count == 1);
    CHECK_FALSE(k2.pellet_printer);
}

TEST_CASE("An imported STL is sliced through the same pipeline", "[Adapter]")
{
    require_engine();
    const std::string output = output_path("20mmbox.gcode");

    const orca::SliceResult result = orca::slice(
        "stl",
        plate_of(device_dir + "/data/test_stl/ASCII/20mmbox-LF.stl"),
        output,
        {},
        k2_plus_profiles(),
        {},
        {}
    );

    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    CHECK(result.layer_count > 0);
    CHECK(fs::file_size(output) > 0);
}

TEST_CASE("Unknown profiles and unreadable models are reported", "[Adapter]")
{
    require_engine();

    orca::ProfileSelection unknown_printer = k2_plus_profiles();
    unknown_printer.printer = "No Such Printer";
    CHECK(orca::slice("unknown", plate_of({}), output_path("unknown.gcode"), {}, unknown_printer, {}, {}).status
          == orca::SliceStatus::profile_not_found);

    CHECK(orca::slice("missing", plate_of(device_dir + "/data/missing.stl"), output_path("missing.gcode"), {}, k2_plus_profiles(), {}, {}).status
          == orca::SliceStatus::model_read_failed);
}

TEST_CASE("Cancelling the active job stops slicing without output", "[Adapter]")
{
    require_engine();
    const std::string output = output_path("cancelled.gcode");
    bool other_job_rejected = false;
    bool cancel_accepted = false;

    // Catch2 assertions are not thread-safe; the callback only records results.
    const orca::SliceResult result = orca::slice(
        "cancel-me",
        plate_of({}),
        output,
        {},
        k2_plus_profiles(),
        {},
        [&](const int percent, const std::string&) {
            if (percent >= 10 && !cancel_accepted) {
                other_job_rejected = !orca::cancel("other-job");
                cancel_accepted = orca::cancel("cancel-me");
            }
        }
    );

    CHECK(other_job_rejected);
    CHECK(cancel_accepted);
    CHECK(result.status == orca::SliceStatus::cancelled);
    CHECK_FALSE(fs::exists(output));
    CHECK_FALSE(fs::exists(output + ".part"));
}

TEST_CASE("A slicing error names the objects it stopped at", "[Adapter][SlicingError]")
{
    require_engine();
    // A pyramid standing on its tip, 10 mm wide at 30 mm: its first layer has
    // nothing to print (GCode::collect_layers_to_print() throws SlicingErrors).
    const double v[5][3] = {{0, 0, 0}, {-5, -5, 30}, {5, -5, 30}, {5, 5, 30}, {-5, 5, 30}};
    const int f[6][3] = {{0, 2, 1}, {0, 3, 2}, {0, 4, 3}, {0, 1, 4}, {1, 2, 3}, {1, 3, 4}};
    std::ostringstream stl;
    stl << "solid tip\n";
    for (const auto& face : f) {
        stl << "facet normal 0 0 0\nouter loop\n";
        for (const int index : face) {
            stl << "vertex " << v[index][0] << ' ' << v[index][1] << ' ' << v[index][2] << '\n';
        }
        stl << "endloop\nendfacet\n";
    }
    stl << "endsolid tip\n";
    const std::string tip_path = output_path("tip.stl");
    std::ofstream(tip_path) << stl.str();

    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("tip-cube.mesh"), {});
    const orca::ModelInspection tip = orca::inspect_model(tip_path, k2_plus_profiles(), output_path("tip.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    REQUIRE(tip.status == orca::SceneStatus::success);
    std::vector<double> left = matrix_of(cube);
    std::vector<double> right = matrix_of(tip);
    left[12] = 100.0;
    right[12] = 250.0;
    std::vector<orca::PlateObject> plate = plate_of({}, left);
    plate.push_back(plate_of(tip_path, right).front());
    const std::string output = output_path("tip.gcode");

    const orca::SliceResult result = orca::slice("tip", plate, output, {}, k2_plus_profiles(), {}, {});

    INFO(result.message);
    CHECK(result.status == orca::SliceStatus::slicing_error);
    CHECK(result.message.find("empty first layer") != std::string::npos);
    // The pyramid is the plate's second object; the cube's first layer prints.
    CHECK(result.error_objects == std::vector<std::int32_t>{1});
    CHECK_FALSE(fs::exists(output));
    CHECK_FALSE(fs::exists(output + ".part"));
}

TEST_CASE("The K2 Plus plate is described as OrcaSlicer draws it", "[Adapter][Scene]")
{
    require_engine();
    const std::string directory = (fs::path(device_dir) / "tmp" / "plate").string();

    const orca::PlateDescription plate = orca::describe_plate(k2_plus_profiles(), directory);

    INFO(plate.message);
    REQUIRE(plate.status == orca::SceneStatus::success);
    CHECK(plate.printable_area == std::vector<double>{0, 0, 350, 0, 350, 350, 0, 350});
    CHECK(plate.printable_height == 350.0);
    // A rectangle is two triangles; the "0x0" exclude area is none.
    CHECK(plate.plate_triangles.size() == 12);
    CHECK(plate.exclude_triangles.empty());
    // Bed_2D::generate_grid(): a 10 mm grid over 350 mm walks each axis from the
    // origin both ways, so the line at 0 is bold twice; 36 lines per axis, every
    // fifth bold. The thin set also carries the 4 contour edges.
    CHECK(plate.bold_grid_lines.size() == 4 * (9 + 9));
    CHECK(plate.thin_grid_lines.size() == 4 * (28 + 28 + 4));
    CHECK(plate.filament_colour.size() == 7);
    CHECK(plate.filament_colour.front() == '#');

    REQUIRE_FALSE(plate.bed_model_mesh.empty());
    const std::string mesh = read_file(plate.bed_model_mesh);
    REQUIRE(mesh.size() >= 16);
    CHECK(mesh.compare(0, 4, "OMSH") == 0);
    CHECK(read_u32(mesh, 4) == orca::mesh_file_version);
    const std::uint32_t vertex_count = read_u32(mesh, 8);
    const std::uint32_t triangle_count = read_u32(mesh, 12);
    // creality_k2plus_buildplate_model.stl
    CHECK(triangle_count == 432);
    CHECK(mesh.size() == 16 + 12 * static_cast<std::size_t>(vertex_count) + 12 * static_cast<std::size_t>(triangle_count));

    REQUIRE_FALSE(plate.bed_texture.empty());
    CHECK(read_file(plate.bed_texture).compare(1, 3, "PNG") == 0);

    // GCodeViewer::init(): the K2 Plus names no hotend model, so the marker is OrcaSlicer's hotend.stl.
    REQUIRE_FALSE(plate.hotend_model_mesh.empty());
    const std::string hotend = read_file(plate.hotend_model_mesh);
    REQUIRE(hotend.size() >= 16);
    CHECK(hotend.compare(0, 4, "OMSH") == 0);
    CHECK(read_u32(hotend, 12) > 0);
}

TEST_CASE("A model is placed and meshed the way slicing places it", "[Adapter][Scene]")
{
    require_engine();
    const std::string mesh_path = output_path("cube.mesh");

    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), mesh_path, {});

    INFO(cube.message);
    REQUIRE(cube.status == orca::SceneStatus::success);
    CHECK(cube.facet_count == 12);
    CHECK(cube.size_x == Catch::Approx(20.0));
    CHECK(cube.size_y == Catch::Approx(20.0));
    CHECK(cube.size_z == Catch::Approx(20.0));
    // Centred on the 350 mm plate and resting on it.
    CHECK(cube.instance_matrix[12] == Catch::Approx(175.0));
    CHECK(cube.instance_matrix[13] == Catch::Approx(175.0));
    CHECK(cube.instance_matrix[14] == Catch::Approx(10.0));
    CHECK(cube.instance_matrix[15] == 1.0);

    const std::string mesh = read_file(mesh_path);
    CHECK(mesh.size() == 16 + 12 * 8 + 12 * 12);
    CHECK_FALSE(fs::exists(mesh_path + ".part"));

    orca::ProfileSelection unknown_printer = k2_plus_profiles();
    unknown_printer.printer = "No Such Printer";
    CHECK(orca::inspect_model({}, unknown_printer, output_path("unknown.mesh"), {}).status == orca::SceneStatus::profile_not_found);
    CHECK(orca::inspect_model(device_dir + "/data/missing.stl", k2_plus_profiles(), output_path("missing.mesh"), {}).status
          == orca::SceneStatus::model_read_failed);
}

TEST_CASE("A moved object is sliced where the user placed it", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("moved.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);

    // Drag the cube from the plate centre to (100, 120).
    std::vector<double> placement = matrix_of(cube);
    placement[12] = 100.0;
    placement[13] = 120.0;
    const std::string output = output_path("moved.gcode");

    const orca::SliceResult result = orca::slice("moved", plate_of({}, placement), output, {}, k2_plus_profiles(), {}, {});

    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    CHECK(result.layer_count == 100);

    // The extrusions outline the cube at its new position.
    const Bounds bounds = extrusion_bounds(output);
    REQUIRE(bounds.min_x < bounds.max_x);
    CHECK((bounds.min_x + bounds.max_x) / 2.0 == Catch::Approx(100.0).margin(1.0));
    CHECK((bounds.min_y + bounds.max_y) / 2.0 == Catch::Approx(120.0).margin(1.0));
    CHECK(bounds.max_x - bounds.min_x == Catch::Approx(20.0).margin(1.0));
}

TEST_CASE("Every object on the plate is sliced where it stands", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("pair.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> left = matrix_of(cube);
    std::vector<double> right = left;
    left[12] = 100.0;
    right[12] = 250.0;
    std::vector<orca::PlateObject> plate = plate_of({}, left);
    plate.push_back(plate_of({}, right).front());
    const std::string output = output_path("pair.gcode");

    SECTION("two cubes on the plate")
    {
        const orca::SliceResult result = orca::slice("pair", plate, output, {}, k2_plus_profiles(), {}, {});

        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        CHECK(result.layer_count == 100);
        const Bounds bounds = extrusion_bounds(output);
        CHECK(bounds.min_x == Catch::Approx(90.0).margin(1.0));
        CHECK(bounds.max_x == Catch::Approx(260.0).margin(1.0));
    }
    SECTION("a cube entirely off the plate is not printed")
    {
        plate[1].instances.front().matrix[12] = -100.0;

        const orca::SliceResult result = orca::slice("pair-off", plate, output, {}, k2_plus_profiles(), {}, {});

        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        const Bounds bounds = extrusion_bounds(output);
        CHECK(bounds.min_x == Catch::Approx(90.0).margin(1.0));
        CHECK(bounds.max_x == Catch::Approx(110.0).margin(1.0));
    }
    SECTION("a cube the object list marked as not printable is left out")
    {
        // ObjectList::toggle_printable_state(): ModelInstance::is_printable().
        plate[1].instances.front().printable = false;

        const orca::SliceResult result = orca::slice("pair-unprintable", plate, output, {}, k2_plus_profiles(), {}, {});

        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        const Bounds bounds = extrusion_bounds(output);
        CHECK(bounds.min_x == Catch::Approx(90.0).margin(1.0));
        CHECK(bounds.max_x == Catch::Approx(110.0).margin(1.0));
    }
    SECTION("a plate whose objects are all unprintable has nothing to slice")
    {
        plate[0].instances.front().printable = false;
        plate[1].instances.front().printable = false;

        const orca::SliceResult result = orca::slice("pair-none", plate, output, {}, k2_plus_profiles(), {}, {});

        CHECK(result.status == orca::SliceStatus::invalid_print);
    }
}

TEST_CASE("Every copy of an object is placed and printed", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("copies.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // Plater::increase_instances(): another copy, offset from the first.
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::ObjectPlacement copy = plate.front().instances.front();
    copy.matrix[12] += 60.0;
    plate.front().instances.push_back(copy);
    const std::string output = output_path("copies.gcode");

    const orca::PlateInspection placed = orca::place_objects(plate, {}, k2_plus_profiles(), orca::PlateManipulation::update_print_volume_state, {});
    INFO(placed.message);
    REQUIRE(placed.status == orca::SceneStatus::success);
    REQUIRE(placed.objects.size() == 1);
    REQUIRE(placed.objects.front().instances.size() == 2);
    CHECK(placed.objects.front().instances[0].instance_matrix[12] == Catch::Approx(175.0).margin(1.0));
    CHECK(placed.objects.front().instances[1].instance_matrix[12] == Catch::Approx(235.0).margin(1.0));
    CHECK(placed.objects.front().instances[1].volume_state == orca::VolumeState::inside);

    const orca::SliceResult result = orca::slice("copies", plate, output, {}, k2_plus_profiles(), {}, {});
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    CHECK(result.layer_count == 100);
    // Both copies are printed, so the extrusions span them.
    const Bounds bounds = extrusion_bounds(output);
    CHECK(bounds.min_x == Catch::Approx(165.0).margin(1.0));
    CHECK(bounds.max_x == Catch::Approx(245.0).margin(1.0));

    SECTION("a copy the object list marked as not printable is left out")
    {
        plate.front().instances[1].printable = false;

        const orca::SliceResult one = orca::slice("copies-one", plate, output, {}, k2_plus_profiles(), {}, {});

        INFO(one.message);
        REQUIRE(one.status == orca::SliceStatus::success);
        const Bounds printed = extrusion_bounds(output);
        CHECK(printed.max_x == Catch::Approx(185.0).margin(1.0));
    }
}

TEST_CASE("The settings of a part sit on the ones of the object it belongs to", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, "0.20mm Standard @Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto part = orca::PresetKind::part;
    const std::string frequent = "Frequent";

    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(),
                                        [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    const auto model_settings = [](const std::vector<std::pair<std::string, std::string>>& overrides) {
        orca::ModelSettings settings;
        for (const auto& [key, value] : overrides) {
            settings.keys.push_back(key);
            settings.values.push_back(value);
        }
        return settings;
    };
    const auto overridden = [](const orca::ModelSettings& settings, const std::string& key) {
        const auto found = std::find(settings.keys.begin(), settings.keys.end(), key);
        return found == settings.keys.end() ? std::string("<unset>") : settings.values[std::size_t(found - settings.keys.begin())];
    };

    SECTION("the part shows the settings of its object, which its own override")
    {
        // TabPrintPart::m_parent_tab is the model tab: the object overrides the
        // walls, and the part alone overrides them again.
        orca::ModelSettingsRequest request;
        request.settings = {model_settings({{"wall_loops", "7"}})};
        request.parent = model_settings({{"wall_loops", "5"}, {"sparse_infill_density", "35%"}});

        const orca::PresetSettings settings = orca::describe_settings(part, frequent, {}, request);
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.kind == part);
        CHECK(setting(settings, "wall_loops").value == "7");
        // The object's own value applies where the part overrides nothing; a
        // percent field shows the number alone, as the desktop app's does.
        CHECK(setting(settings, "sparse_infill_density").value == "35");
    }

    SECTION("a part overrides the settings of its region alone")
    {
        // TabPrintPart: PrintRegionConfig().keys(), so the layer height of the
        // object is on no page of a part.
        orca::ModelSettingsRequest request;
        request.settings = {orca::ModelSettings{}};
        const orca::PresetSettings settings = orca::describe_settings(part, frequent, {}, request);
        REQUIRE(settings.status == orca::SceneStatus::success);
        const auto height = std::find_if(settings.settings.begin(), settings.settings.end(),
                                         [](const orca::SettingState& state) { return state.key == "layer_height"; });
        CHECK(height == settings.settings.end());
        CHECK(std::any_of(settings.settings.begin(), settings.settings.end(),
                          [](const orca::SettingState& state) { return state.key == "wall_loops"; }));
    }

    SECTION("a change becomes an override of the part, and the undo goes back to the object")
    {
        orca::ModelSettingsRequest request;
        request.settings = {orca::ModelSettings{}};
        request.parent = model_settings({{"wall_loops", "5"}});

        const orca::PresetSettings changed = orca::change_setting(part, frequent, "wall_loops", "9", {}, request);
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        REQUIRE_FALSE(changed.model_settings.empty());
        CHECK(overridden(changed.model_settings.front(), "wall_loops") == "9");
        CHECK(setting(changed, "wall_loops").modified);

        orca::ModelSettingsRequest kept = request;
        kept.settings = {model_settings({{"wall_loops", "9"}})};
        const orca::PresetSettings undone = orca::reset_settings(part, frequent, {"wall_loops"}, {}, kept);
        REQUIRE(undone.status == orca::SceneStatus::success);
        REQUIRE_FALSE(undone.model_settings.empty());
        CHECK(undone.model_settings.front().keys.empty());
        // Back to the value of the object, not of the process preset.
        CHECK(setting(undone, "wall_loops").value == "5");
    }
}

TEST_CASE("A part added to an object prints with it, and a negative volume is taken out", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("parts.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::string output = output_path("parts.gcode");

    const orca::SliceResult alone = orca::slice("parts-alone", plate, output, {}, k2_plus_profiles(), {}, {});
    INFO(alone.message);
    REQUIRE(alone.status == orca::SliceStatus::success);

    // ObjectList::load_generic_subobject(): the shape joins the object beside it.
    const orca::ModelInspection added = orca::add_object_part(plate.front(), "Cube", orca::VolumeType::part, k2_plus_profiles(), output_path("part.mesh"));
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    CHECK(added.facet_count == 12);
    // 5% of the largest side of the bed is 17.5 mm, and the shape is twice that.
    CHECK(added.size_x == Catch::Approx(35.0).margin(0.01));
    REQUIRE(added.instance_matrix.size() == 16);

    orca::ObjectPart part;
    part.shape = "Cube";
    part.type = orca::VolumeType::part;
    part.matrix.assign(added.instance_matrix.begin(), added.instance_matrix.end());
    plate.front().parts.push_back(part);

    const orca::SliceResult with_part = orca::slice("parts-with", plate, output, {}, k2_plus_profiles(), {}, {});
    INFO(with_part.message);
    REQUIRE(with_part.status == orca::SliceStatus::success);
    CHECK(with_part.filament_micrometers > alone.filament_micrometers);
    // The part stands beside the object, so the print reaches further.
    const Bounds bounds = extrusion_bounds(output);
    CHECK(bounds.max_x > 195.0);

    SECTION("a negative volume is taken out of the object")
    {
        // The shape overlaps the right half of the cube, which is centred
        // around the origin, so the print keeps only what is left of it.
        plate.front().parts.front().type = orca::VolumeType::negative;
        std::vector<double>& matrix = plate.front().parts.front().matrix;
        matrix[12] = 20.0;
        matrix[13] = 0.0;
        matrix[14] = 0.0;

        const orca::SliceResult cut = orca::slice("parts-negative", plate, output, {}, k2_plus_profiles(), {}, {});

        INFO(cut.message);
        REQUIRE(cut.status == orca::SliceStatus::success);
        const Bounds cut_bounds = extrusion_bounds(output);
        // The cube reached 185 mm; the shape starts at 2.5 mm of its own.
        CHECK(cut_bounds.max_x == Catch::Approx(177.5).margin(1.0));
        CHECK(cut.filament_micrometers < with_part.filament_micrometers);
    }
}

TEST_CASE("A height range prints with its own layer height", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("ranges.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::string output = output_path("ranges.gcode");

    const orca::SliceResult plain = orca::slice("ranges-plain", plate, output, {}, k2_plus_profiles(), {}, {});
    INFO(plain.message);
    REQUIRE(plain.status == orca::SliceStatus::success);
    // A 20 mm cube at 0.2 mm is 100 layers.
    CHECK(plain.layer_count == 100);

    SECTION("the range slices its own slab thinner")
    {
        // ObjectList::layers_editing(): the first range the desktop app adds is
        // 0 to 2 mm. At 0.1 mm its 2 mm hold the 0.2 mm first layer and 18
        // layers of its own (19 instead of 10), and the 18 mm above it stay at
        // 0.2 mm: 19 + 90 = 109 layers.
        orca::LayerRange range;
        range.bottom = 0.0;
        range.top = 2.0;
        range.settings.keys = {"layer_height"};
        range.settings.values = {"0.1"};
        plate.front().layer_ranges.push_back(range);

        const orca::SliceResult sliced = orca::slice("ranges-thin", plate, output, {}, k2_plus_profiles(), {}, {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        CHECK(sliced.layer_count == 109);
    }

    SECTION("a range above the object changes nothing")
    {
        orca::LayerRange range;
        range.bottom = 30.0;
        range.top = 32.0;
        range.settings.keys = {"layer_height"};
        range.settings.values = {"0.1"};
        plate.front().layer_ranges.push_back(range);

        const orca::SliceResult sliced = orca::slice("ranges-above", plate, output, {}, k2_plus_profiles(), {}, {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        CHECK(sliced.layer_count == plain.layer_count);
    }
}

TEST_CASE("A plate with two filaments prints each object with its own", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection first = orca::inspect_model({}, k2_plus_profiles(), output_path("mm-first.mesh"), {});
    REQUIRE(first.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(first));
    // A second cube beside the first one, printed with the other filament.
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(first), true, true});
    second.instances.front().matrix[12] = 60.0;
    second.settings.keys = {"extruder"};
    second.settings.values = {"2"};
    plate.push_back(second);

    orca::ProfileSelection profiles = k2_plus_profiles();
    // Two slots of the same filament: OrcaSlicer refuses materials whose nozzle
    // temperatures do not overlap, which is a check of its own.
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};
    const std::string output = output_path("multi.gcode");

    const std::string tower = output_path("multi.tower.mesh");
    const orca::SliceResult sliced = orca::slice("multi", plate, output, {}, profiles, {}, {}, tower);
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);
    // load_real_wipe_tower_preview(): the tower the slice built is written for the plate.
    CHECK(sliced.wipe_tower_written);
    CHECK(std::ifstream(tower).good());

    // The print changes tools, which only a plate with two filaments does.
    std::ifstream gcode(output);
    REQUIRE(gcode.is_open());
    bool changes_tool = false;
    std::string line;
    while (std::getline(gcode, line)) {
        if (line.rfind("T1", 0) == 0) {
            changes_tool = true;
            break;
        }
    }
    CHECK(changes_tool);
}

TEST_CASE("A part and a height range print with the filament they are given", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("mm-part.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    // A part of the model standing in the cube, printed with the second
    // filament while the object itself keeps the first one
    // (ObjectList::set_extruder_for_selected_items).
    const orca::ModelInspection added = orca::add_object_part(plate.front(), "Cube", orca::VolumeType::part, k2_plus_profiles(), output_path("mm-part-shape.mesh"));
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    REQUIRE(added.instance_matrix.size() == 16);

    orca::ObjectPart part;
    part.shape = "Cube";
    part.type = orca::VolumeType::part;
    part.matrix.assign(added.instance_matrix.begin(), added.instance_matrix.end());
    part.settings.keys = {"extruder"};
    part.settings.values = {"2"};
    plate.front().parts.push_back(part);

    // And a range of the object printed with the second one as well.
    orca::LayerRange range;
    range.bottom = 0.0;
    range.top = 2.0;
    range.settings.keys = {"layer_height", "extruder"};
    range.settings.values = {"0.1", "2"};
    plate.front().layer_ranges.push_back(range);

    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};
    const std::string output = output_path("multi-part.gcode");

    const orca::SliceResult sliced = orca::slice("multi-part", plate, output, {}, profiles, {}, {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);

    std::ifstream gcode(output);
    REQUIRE(gcode.is_open());
    bool changes_tool = false;
    std::string line;
    while (std::getline(gcode, line)) {
        if (line.rfind("T1", 0) == 0) {
            changes_tool = true;
            break;
        }
    }
    CHECK(changes_tool);
}

TEST_CASE("The settings of an object's own mesh reach the print", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("volume.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    // The first ModelVolume prints with the second filament, as the object
    // list sets it on the row of the object's own mesh.
    plate.front().volume_settings.keys = {"extruder"};
    plate.front().volume_settings.values = {"2"};

    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};
    const std::string output = output_path("volume-extruder.gcode");
    const orca::SliceResult sliced = orca::slice("volume-extruder", plate, output, {}, profiles, {}, {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);

    std::ifstream gcode(output);
    REQUIRE(gcode.is_open());
    // The first tool the print selects is the second filament's.
    std::string line;
    std::string first_tool;
    while (first_tool.empty() && std::getline(gcode, line)) {
        if (line.size() >= 2 && line[0] == 'T' && std::isdigit(static_cast<unsigned char>(line[1]))) {
            first_tool = line;
        }
    }
    CHECK(first_tool == "T1");
}

TEST_CASE("The wipe tower stands on a plate that prints with two filaments", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("wt.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    // One filament: the plate has nothing to wipe.
    const orca::WipeTowerState alone = orca::describe_wipe_tower(plate, k2_plus_profiles(), {});
    INFO(alone.message);
    REQUIRE(alone.status == orca::SceneStatus::success);
    CHECK_FALSE(alone.shown);
    // What the object menu's Flush Options go by is described all the same:
    // the filaments printed, and the process preset's prime tower.
    CHECK(alone.filaments == std::vector<int>{1});
    CHECK(alone.prime_tower);

    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};
    std::vector<orca::PlateObject> two = plate;
    two.front().settings.keys = {"extruder"};
    two.front().settings.values = {"2"};
    // A second cube beside the first one, printed with the first filament.
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    second.instances.front().matrix[12] = 60.0;
    two.push_back(second);

    const orca::WipeTowerState tower = orca::describe_wipe_tower(two, profiles, {});
    INFO(tower.message);
    REQUIRE(tower.status == orca::SceneStatus::success);
    CHECK(tower.shown);
    // PartPlate::get_extruders(): both filaments are printed on the plate.
    CHECK(tower.filaments == std::vector<int>{1, 2});
    // estimate_wipe_tower_size(): this printer's profile asks for Orca's rib
    // wall, whose tower is square and as deep as the wiped volume needs; it is
    // printed up to the tallest object of the plate.
    CHECK(tower.depth > 0.0);
    CHECK(tower.width == Catch::Approx(tower.depth).margin(0.01));
    CHECK(tower.height == Catch::Approx(20.0).margin(0.01));
    // set_default_wipe_tower_pos_for_plate(): the desktop position, clamped
    // into the 350 x 350 plate with room for the brim.
    CHECK(tower.x == Catch::Approx(165.0).margin(0.01));
    CHECK(tower.y < 350.0);
    CHECK(tower.y + tower.depth < 350.0);

    // The project places it: the app keeps the position among the plate's settings.
    orca::ModelSettings placed;
    placed.keys = {"wipe_tower_x", "wipe_tower_y"};
    placed.values = {"40", "30"};
    const orca::WipeTowerState moved = orca::describe_wipe_tower(two, profiles, placed);
    INFO(moved.message);
    REQUIRE(moved.status == orca::SceneStatus::success);
    CHECK(moved.shown);
    CHECK(moved.x == Catch::Approx(40.0).margin(0.01));
    CHECK(moved.y == Catch::Approx(30.0).margin(0.01));
}

TEST_CASE("Arranging the plates keeps clear of the wipe tower", "[Adapter][Scene][ArrangeTower]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("arrange-tower.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};
    // Two cubes, one of each filament, so the plate prints a tower.
    std::vector<orca::PlateObject> two = plate_of({}, matrix_of(cube));
    two.front().settings.keys = {"extruder"};
    two.front().settings.values = {"2"};
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    second.instances.front().matrix[12] = 60.0;
    two.push_back(second);
    // The tower stands in the middle of the plate, where arranging would put a cube.
    orca::ModelSettings placed;
    placed.keys = {"wipe_tower_x", "wipe_tower_y"};
    placed.values = {"165", "165"};
    const orca::WipeTowerState tower = orca::describe_wipe_tower(two, profiles, placed);
    REQUIRE(tower.status == orca::SceneStatus::success);
    REQUIRE(tower.shown);

    const orca::PlateInspection arranged = orca::place_objects(two, {}, profiles, orca::PlateManipulation::arrange, {}, -1, {}, {placed});
    INFO(arranged.message);
    REQUIRE(arranged.status == orca::SceneStatus::success);
    REQUIRE(arranged.objects.size() == 2);
    for (const orca::PlateObjectInspection& object : arranged.objects) {
        const double x = object.instances.front().instance_matrix[12];
        const double y = object.instances.front().instance_matrix[13];
        INFO(x << ", " << y << " against " << tower.x << ", " << tower.y << ", " << tower.width << " x " << tower.depth);
        CHECK((x + 10.0 <= tower.x || x - 10.0 >= tower.x + tower.width || y + 10.0 <= tower.y || y - 10.0 >= tower.y + tower.depth));
    }
}

TEST_CASE("The jobs that place objects tell their progress and stop when cancelled", "[Adapter][Scene][PlateJobs]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("plate-jobs.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> two = plate_of({}, matrix_of(cube));
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    second.instances.front().matrix[12] = 60.0;
    two.push_back(second);

    SECTION("arranging tells \"Arranging\" first, then the object packed, up to all of them")
    {
        std::vector<std::pair<orca::PlateJob, int>> told;
        const orca::PlateInspection arranged = orca::place_objects(two, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {}, -1, {}, {},
            [&told](const orca::PlateJob job, const int percent, const std::string&) { told.emplace_back(job, percent); });
        INFO(arranged.message);
        REQUIRE(arranged.status == orca::SceneStatus::success);
        CHECK_FALSE(arranged.canceled);
        REQUIRE(told.size() >= 2);
        CHECK(told.front() == std::make_pair(orca::PlateJob::arrange, 0));
        CHECK(told.back() == std::make_pair(orca::PlateJob::arrange, 100));
    }
    SECTION("a cancelled job answers so and moves nothing; the cancel of another job does not stop it")
    {
        orca::cancel_placement(42);
        const orca::PlateInspection cancelled = orca::place_objects(two, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {}, -1, {}, {}, nullptr, 42);
        REQUIRE(cancelled.status == orca::SceneStatus::success);
        CHECK(cancelled.canceled);
        CHECK(cancelled.objects.empty());
        const orca::PlateInspection oriented = orca::place_objects(two, {}, k2_plus_profiles(), orca::PlateManipulation::auto_orient, {}, -1, {}, {}, nullptr, 42);
        CHECK(oriented.canceled);
        const orca::PlateInspection other = orca::place_objects(two, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {}, -1, {}, {}, nullptr, 43);
        REQUIRE(other.status == orca::SceneStatus::success);
        CHECK_FALSE(other.canceled);
        CHECK(other.objects.size() == 2);
    }
}

TEST_CASE("Arranging on a Bambu Lab printer that scans its first layer keeps the calibration region free", "[Adapter][Scene][PlateJobs]")
{
    require_engine();
    const orca::PresetState added = orca::apply_setup({"Creality K2 Plus", "Bambu Lab X1 Carbon"}, {"Generic PLA @K2 Plus-all"});
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    orca::ProfileSelection x1c;
    x1c.printer = "Bambu Lab X1 Carbon 0.4 nozzle";
    x1c.process = "0.20mm Standard @BBL X1C";
    x1c.filament = "Bambu PLA Basic @BBL X1C";
    const orca::ModelInspection cube = orca::inspect_model({}, x1c, output_path("calibration-region.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // A bar 230 mm deep, which the arrangement centres on the 256 mm plate: its
    // front end stands in the region unless the region stays free. (A bar the
    // plate holds only over the region goes there all the same: firstfit
    // tries such an item again with the excluded areas alone.)
    std::vector<double> bar = matrix_of(cube);
    bar[5] = 11.5;
    // PartPlateList::preprocess_nonprefered_areas(): x from 18 to 240 mm, y from 0 to 15 mm.
    const auto in_region = [](const orca::PlateInspection& arranged) {
        const orca::ModelInspection& copy = arranged.objects.front().instances.front();
        INFO(copy.box_center[0] << ", " << copy.box_center[1] << ": " << copy.size_x << " x " << copy.size_y);
        return copy.box_center[1] - copy.size_y / 2 < 15.0 && copy.box_center[1] + copy.size_y / 2 > 0.0 &&
               copy.box_center[0] + copy.size_x / 2 > 18.0 && copy.box_center[0] - copy.size_x / 2 < 240.0;
    };

    orca::ArrangeSettings not_avoiding;
    not_avoiding.avoid_extrusion_cali_region = false;
    const orca::PlateInspection anywhere = orca::place_objects(plate_of({}, bar), {}, x1c, orca::PlateManipulation::arrange, not_avoiding);
    INFO(anywhere.message);
    REQUIRE(anywhere.status == orca::SceneStatus::success);
    CHECK(in_region(anywhere));

    const orca::PlateInspection kept_free = orca::place_objects(plate_of({}, bar), {}, x1c, orca::PlateManipulation::arrange, {});
    REQUIRE(kept_free.status == orca::SceneStatus::success);
    const orca::ModelInspection& placed = kept_free.objects.front().instances.front();
    INFO("kept free: " << placed.box_center[0] << ", " << placed.box_center[1] << ": " << placed.size_x << " x " << placed.size_y);
    const orca::ModelInspection& anywhere_placed = anywhere.objects.front().instances.front();
    INFO("anywhere: " << anywhere_placed.box_center[0] << ", " << anywhere_placed.box_center[1]);
    CHECK_FALSE(in_region(kept_free));

    // Back to the printer the other tests work with.
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}

TEST_CASE("Arranging sorts the objects in the order they were laid out", "[Adapter][Scene][ArrangeOrder]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("arrange-order.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // A small cube first, a cube three times as large second: the arrangement
    // lays the large one out first.
    std::vector<orca::PlateObject> two = plate_of({}, matrix_of(cube));
    orca::PlateObject large;
    large.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    large.instances.front().matrix[0] = 3.0;
    large.instances.front().matrix[5] = 3.0;
    large.instances.front().matrix[10] = 3.0;
    large.instances.front().matrix[12] = 100.0;
    two.push_back(large);

    // rebuild_plates_after_arrangement(): the large cube comes first.
    const orca::PlateInspection arranged = orca::place_objects(two, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {});
    INFO(arranged.message);
    REQUIRE(arranged.status == orca::SceneStatus::success);
    CHECK(arranged.object_order == std::vector<int>{1, 0});
    // FillBedJob keeps the order.
    const orca::PlateInspection filled = orca::place_objects(two, {false, true}, k2_plus_profiles(), orca::PlateManipulation::fill_bed, {});
    REQUIRE(filled.status == orca::SceneStatus::success);
    CHECK(filled.object_order.empty());
}

TEST_CASE("libslic3r's messages come in the language of the catalogue the app gives", "[Adapter]")
{
    orca::set_translations(
        "msgid \"\"\n"
        "msgstr \"\"\n"
        "\"Language: ru\\n\"\n"
        "\n"
        "msgid \"No object is on the plate.\"\n"
        "msgstr \"На столе нет \"\n"
        "\"объектов.\"\n"
        "\n"
        "msgctxt \"Camera\"\n"
        "msgid \"Left\"\n"
        "msgstr \"Слева\"\n"
        "\n"
        "msgid \"%1% is too close to others, and collisions may be caused.\"\n"
        "msgstr \"%1% слишком близко к другим, возможны столкновения.\"\n");
    // GUI_App::load_language(): L() of libslic3r translates, with the entries that have no context.
    CHECK(Slic3r::I18N::translate("No object is on the plate.") == "На столе нет объектов.");
    CHECK(Slic3r::I18N::translate("Left") == "Left");
    CHECK(Slic3r::I18N::translate("Untranslated") == "Untranslated");
    CHECK((boost::format(Slic3r::I18N::translate("%1% is too close to others, and collisions may be caused.")) % "Cube").str()
          == "Cube слишком близко к другим, возможны столкновения.");

    // English: the messages as they are.
    orca::set_translations("");
    CHECK(Slic3r::I18N::translate("No object is on the plate.") == "No object is on the plate.");
}

TEST_CASE("The overhangs are tinted from one degree past the support threshold angle", "[Adapter][Scene]")
{
    require_engine();
    // get_selection_support_normal_z(): the K2 Plus process supports from 30 degrees, counted inclusive.
    const double normal_z = orca::overhang_normal_z(k2_plus_profiles());
    CHECK(normal_z == Catch::Approx(-std::cos(31.0 * M_PI / 180.0)).epsilon(1e-6));

    orca::ProfileSelection unknown = k2_plus_profiles();
    unknown.printer = "No such printer";
    CHECK(std::isnan(orca::overhang_normal_z(unknown)));
}

TEST_CASE("The plate warns of PLA and PETG printed together, as the desktop's 3D editor does", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("mixture.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    second.instances.front().matrix[12] += 100.0;
    plate.push_back(second);
    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {profiles.filament, "Generic PETG @K2 Plus-all"};

    // One filament for both: nothing to warn of.
    const orca::PlateValidation one = orca::validate_plate(plate, profiles, {});
    REQUIRE(one.read);
    CHECK(std::find(one.notice_kinds.begin(), one.notice_kinds.end(), std::int32_t(orca::PlateNoticeKind::mix_pla_petg)) == one.notice_kinds.end());

    // PartPlate::check_mixture_of_pla_and_petg(): the second object prints PETG.
    plate[1].settings.keys = {"extruder"};
    plate[1].settings.values = {"2"};
    const orca::PlateValidation mixed = orca::validate_plate(plate, profiles, {});
    REQUIRE(mixed.read);
    const auto found = std::find(mixed.notice_kinds.begin(), mixed.notice_kinds.end(), std::int32_t(orca::PlateNoticeKind::mix_pla_petg));
    REQUIRE(found != mixed.notice_kinds.end());
    CHECK(mixed.notice_texts[std::size_t(found - mixed.notice_kinds.begin())].find("PETG") != std::string::npos);
}

TEST_CASE("The plate is validated after a change as the desktop app's background process does", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("validation.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    second.instances.front().matrix[12] += 100.0;
    plate.push_back(second);

    // By layer: valid, and no print order for the labels.
    const orca::PlateValidation by_layer = orca::validate_plate(plate, k2_plus_profiles(), {});
    REQUIRE(by_layer.read);
    CHECK(by_layer.error.text.empty());
    CHECK(by_layer.sequence.empty());
    // GCodeViewer::load_shells(): both objects are in the print, on the plate.
    CHECK(by_layer.print_objects == std::vector<std::int32_t>{0, 1});
    REQUIRE(by_layer.print_z_min.size() == 2);
    CHECK(by_layer.print_z_min[0] == Catch::Approx(0.0));
    // A raft lifts its object (SlicingParameters::object_print_z_min).
    plate.front().settings.keys = {"raft_layers"};
    plate.front().settings.values = {"3"};
    const orca::PlateValidation raft = orca::validate_plate(plate, k2_plus_profiles(), {});
    REQUIRE(raft.print_z_min.size() == 2);
    CHECK(raft.print_z_min[0] > 0.4);
    CHECK(raft.print_z_min[1] == Catch::Approx(0.0));
    plate.front().settings = {};

    // By object: Print::validate() numbers the copies in the object list's order.
    orca::ModelSettings by_object;
    by_object.keys = {"print_sequence"};
    by_object.values = {"by object"};
    const orca::PlateValidation apart = orca::validate_plate(plate, k2_plus_profiles(), by_object);
    REQUIRE(apart.read);
    INFO(apart.error.text);
    CHECK(apart.error.text.empty());
    CHECK(apart.sequence == std::vector<std::int32_t>{1, 2});
    CHECK(apart.clearance_counts.empty());

    // Closer than the extruder's clearance: the error names the second copy, and the outlines show.
    plate.back().instances.front().matrix[12] -= 70.0;
    const orca::PlateValidation close = orca::validate_plate(plate, k2_plus_profiles(), by_object);
    REQUIRE(close.read);
    CHECK(close.error.text.find("too close to others") != std::string::npos);
    CHECK(close.error.object == 1);
    CHECK(close.error.instance == 0);
    CHECK(!close.clearance_counts.empty());
    CHECK(close.clearance.size() == 2 * std::size_t(std::accumulate(close.clearance_counts.begin(), close.clearance_counts.end(), 0)));
    // SequentialPrintClearance::set_polygons(): their union as triangles, x and y of each corner.
    CHECK(!close.clearance_fill.empty());
    CHECK(close.clearance_fill.size() % 6 == 0);
}

TEST_CASE("A drag of a plate printed by object outlines every copy's clearance", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("hulls.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    // A second copy of the cube, turned by 45 degrees about Z beside the first.
    std::vector<double> turned = matrix_of(cube);
    const double c = std::cos(M_PI / 4.0);
    const double s = std::sin(M_PI / 4.0);
    for (int column = 0; column < 3; ++column) {
        const double x = turned[column * 4];
        const double y = turned[column * 4 + 1];
        turned[column * 4] = c * x - s * y;
        turned[column * 4 + 1] = s * x + c * y;
    }
    turned[12] += 100.0;
    plate.front().instances.push_back(orca::ObjectPlacement{turned, true, true});

    // update_sequential_clearance() returns at once while the plate prints by layer.
    const orca::PlateValidation by_layer = orca::validate_plate(plate, k2_plus_profiles(), {});
    REQUIRE(by_layer.read);
    CHECK(by_layer.copy_hull_counts.empty());

    orca::ModelSettings by_object;
    by_object.keys = {"print_sequence"};
    by_object.values = {"by object"};
    const orca::PlateValidation validation = orca::validate_plate(plate, k2_plus_profiles(), by_object);
    REQUIRE(validation.read);
    REQUIRE(validation.copy_hull_counts.size() == 2);
    CHECK(validation.copy_hulls.size() == 2 * std::size_t(validation.copy_hull_counts[0] + validation.copy_hull_counts[1]));
    REQUIRE(validation.copy_tops.size() == 2);
    CHECK(validation.copy_tops[0] == Catch::Approx(20.0).margin(0.01));
    CHECK(validation.copy_tops[1] == Catch::Approx(20.0).margin(0.01));
    const auto extent_x = [&validation](const std::size_t copy) {
        const std::size_t first = copy == 0 ? 0 : std::size_t(validation.copy_hull_counts[0]);
        double min_x = std::numeric_limits<double>::max();
        double max_x = std::numeric_limits<double>::lowest();
        for (std::size_t point = first; point < first + std::size_t(validation.copy_hull_counts[copy]); ++point) {
            min_x = std::min(min_x, validation.copy_hulls[point * 2]);
            max_x = std::max(max_x, validation.copy_hulls[point * 2]);
        }
        return std::make_pair(min_x, max_x);
    };
    // The 20 mm cube grown by half the K2 Plus' 64 mm clearance radius, less
    // 0.1 mm, about the copy's offset.
    const auto [first_min, first_max] = extent_x(0);
    CHECK(first_max == Catch::Approx(10.0 + 31.9).margin(0.05));
    CHECK(first_min == Catch::Approx(-first_max).margin(0.05));
    // The turned copy's outline is the first one's turned with it: its corner reaches further.
    const auto [second_min, second_max] = extent_x(1);
    CHECK(second_max == Catch::Approx(10.0 * std::sqrt(2.0) + 31.9).margin(0.5));
    CHECK(second_min == Catch::Approx(-second_max).margin(0.5));
}

TEST_CASE("A Bambu Lab plate shows its plate type, and a bed without a model is grey", "[Adapter][Scene]")
{
    require_engine();
    const std::string directory = (fs::path(device_dir) / "tmp" / "bed-logos").string();

    // Tab::select_preset() of a Bambu Lab printer: its plate type's pictures and
    // the X1 Carbon's calibration lines, rather than the bed texture.
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Bambu Lab X1 Carbon", "Afinia H+1(HS)"}, {"Generic PLA @K2 Plus-all"}).status
            == orca::SceneStatus::success);
    orca::ProfileSelection x1c;
    x1c.printer = "Bambu Lab X1 Carbon 0.4 nozzle";
    x1c.process = "0.20mm Standard @BBL X1C";
    x1c.filament = "Bambu PLA Basic @BBL X1C";
    const orca::PlateDescription bambu = orca::describe_plate(x1c, directory);
    INFO(bambu.message);
    REQUIRE(bambu.status == orca::SceneStatus::success);
    CHECK(bambu.bed_type_logo);
    CHECK_FALSE(bambu.default_bed);
    CHECK(bambu.bed_texture.empty());
    // Six plate types of two parts each, and the calibration lines.
    REQUIRE(bambu.logo_kinds.size() == 13);
    REQUIRE(bambu.logo_rects.size() == 4 * bambu.logo_kinds.size());
    REQUIRE(bambu.logo_textures.size() == bambu.logo_kinds.size());
    std::vector<std::vector<double>> textured_pei;
    for (std::size_t logo = 0; logo < bambu.logo_kinds.size(); ++logo) {
        CHECK(read_file(bambu.logo_textures[logo]).compare(1, 3, "PNG") == 0);
        const std::vector<double> rect(bambu.logo_rects.begin() + logo * 4, bambu.logo_rects.begin() + logo * 4 + 4);
        if (bambu.logo_kinds[logo] == std::int32_t(orca::BedLogoKind::bed_type) && bambu.logo_bed_types[logo] == "Textured PEI Plate") {
            textured_pei.push_back(rect);
        }
        if (bambu.logo_kinds[logo] == std::int32_t(orca::BedLogoKind::calibration)) {
            CHECK(rect == std::vector<double>{18, 2, 224, 16});
        }
    }
    // PartPlateList::init_bed_type_info() of a 256 x 256 mm plate.
    CHECK(textured_pei == std::vector<std::vector<double>>{{10, 80, 10, 160}, {74, -10, 148, 12}});

    // Bed3D::render_default() of a printer whose profile has no bed model.
    orca::ProfileSelection afinia;
    afinia.printer = "Afinia H+1(HS) 0.4 nozzle";
    afinia.process = "0.16mm Optimal @Afinia H+1(HS)";
    afinia.filament = "Afinia PLA@HS";
    const orca::PlateDescription grey = orca::describe_plate(afinia, directory);
    INFO(grey.message);
    REQUIRE(grey.status == orca::SceneStatus::success);
    CHECK(grey.default_bed);
    CHECK(grey.bed_model_mesh.empty());
    CHECK_FALSE(grey.bed_type_logo);
    CHECK(grey.logo_kinds.empty());

    // Back to the printer the other tests work with.
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const orca::PlateDescription k2 = orca::describe_plate(k2_plus_profiles(), directory);
    CHECK_FALSE(k2.default_bed);
    CHECK_FALSE(k2.bed_type_logo);
}

TEST_CASE("A code the layer slider puts on a layer runs where that layer starts", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("layer-code.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    orca::LayerGcode custom;
    custom.print_z = 2.0;
    custom.type = orca::LayerGcodeType::custom;
    custom.extra = "M117 ORCINUS LAYER";
    const std::string output = output_path("layer-code.gcode");

    const orca::SliceResult result =
        orca::slice("layer-code", plate_of({}, matrix_of(cube)), output, {}, k2_plus_profiles(), {}, {}, {}, {}, {custom});

    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    // One filament, printed by layer: the slider offers every code.
    CHECK_FALSE(result.sequential);
    CHECK(result.can_change_filament);
    const std::string gcode = read_file(output);
    const auto at = gcode.find("M117 ORCINUS LAYER");
    REQUIRE(at != std::string::npos);
    CHECK(gcode.find("M117 ORCINUS LAYER", at + 1) == std::string::npos);
    // The last layer change before it is the one to 2 mm.
    const auto layer = gcode.rfind(";Z:", at);
    REQUIRE(layer != std::string::npos);
    CHECK(std::stod(gcode.substr(layer + 3, 8)) == Catch::Approx(2.0).margin(1e-3));
}

TEST_CASE("The flushing volumes of the plate reach the G-code", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("flush-slice.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    plate.front().settings.keys = {"extruder"};
    plate.front().settings.values = {"2"};
    orca::PlateObject second;
    second.instances.push_back(orca::ObjectPlacement{matrix_of(cube), true, true});
    second.instances.front().matrix[12] = 60.0;
    plate.push_back(second);

    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};

    orca::ModelSettings plate_settings;
    plate_settings.keys = {"flush_volumes_matrix", "flush_multiplier"};
    plate_settings.values = {"0,600,400,0", "0.5"};
    const std::string output = output_path("flush-slice.gcode");
    const orca::SliceResult sliced = orca::slice("flush", plate, output, {}, profiles, plate_settings, {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);

    // GCode::append_full_config() writes the matrix multiplied by the
    // multiplier, which is what the print flushes.
    std::ifstream gcode(output);
    REQUIRE(gcode.is_open());
    std::string line;
    std::string matrix;
    while (std::getline(gcode, line)) {
        if (line.rfind("; flush_volumes_matrix", 0) == 0) {
            matrix = line;
        }
    }
    CHECK(matrix == "; flush_volumes_matrix = 0,300,200,0");

    // A matrix of one filament the plate kept from before the second joined:
    // ToolOrdering read the rows of two past its end (Crashlytics 47325b5f).
    plate_settings.values = {"0", "1"};
    const orca::SliceResult stale = orca::slice("flush-stale", plate, output_path("flush-stale.gcode"), {}, profiles, plate_settings, {});
    INFO(stale.message);
    CHECK(stale.status == orca::SliceStatus::success);
}

TEST_CASE("A painting tool's section view hides the model beyond its plane", "[Adapter][Scene][PaintSection]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("section.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> center = matrix_of(cube);
    // A plane across the middle of the cube facing up: its upper half is cut away.
    const std::vector<double> plane{0.0, 0.0, 1.0, center[14]};

    const orca::AssemblySection cut = orca::painting_section(plate.front(), k2_plus_profiles(), center, plane, output_path("section-cut.mesh"));
    INFO(cut.message);
    REQUIRE(cut.status == orca::SceneStatus::success);
    CHECK_FALSE(cut.mesh.empty());
    const orca::AssemblySection above =
        orca::painting_section(plate.front(), k2_plus_profiles(), center, {0.0, 0.0, 1.0, center[14] + 50.0}, output_path("section-above.mesh"));
    REQUIRE(above.status == orca::SceneStatus::success);
    CHECK(above.mesh.empty());

    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::color, k2_plus_profiles(), output_path("section-paint")).status ==
            orca::SceneStatus::success);
    orca::PaintStroke stroke;
    stroke.origin[0] = center[12];
    stroke.origin[1] = center[13];
    stroke.origin[2] = 100.0;
    stroke.direction[2] = -1.0;
    stroke.state = 1;
    std::copy(plane.begin(), plane.end(), stroke.clipping_plane);
    // From above, the top face is cut away: the nearest hit left is the bottom
    // face from inside the cube, which the finger does not meet.
    CHECK_FALSE(orca::paint(stroke, output_path("section-paint")).hit);
    // Along X under the plane, both sides are there.
    orca::PaintStroke below = stroke;
    below.origin[0] = center[12] + 100.0;
    below.origin[2] = center[14] - 5.0;
    below.direction[0] = -1.0;
    below.direction[2] = 0.0;
    CHECK(orca::paint(below, output_path("section-paint")).hit);
    // Over it, both are cut away.
    orca::PaintStroke over = below;
    over.origin[2] = center[14] + 5.0;
    CHECK_FALSE(orca::paint(over, output_path("section-paint")).hit);
    REQUIRE(orca::end_painting().status == orca::SceneStatus::success);
}

TEST_CASE("The canvas's section view caps the models where its plane cuts them", "[Adapter][SectionView]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("section-view.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> center = matrix_of(cube);

    // A plane across the middle of the cube facing up caps its lower half.
    const orca::AssemblySection cut = orca::section_view_cut(plate, k2_plus_profiles(), {0.0, 0.0, 1.0, center[14]}, output_path("section-view-cut.mesh"));
    INFO(cut.message);
    REQUIRE(cut.status == orca::SceneStatus::success);
    CHECK_FALSE(cut.mesh.empty());
    // Over the cube it meets nothing.
    const orca::AssemblySection above =
        orca::section_view_cut(plate, k2_plus_profiles(), {0.0, 0.0, 1.0, center[14] + 50.0}, output_path("section-view-above.mesh"));
    REQUIRE(above.status == orca::SceneStatus::success);
    CHECK(above.mesh.empty());
}

TEST_CASE("A model painted with a filament prints with it", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("paint.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};

    // GLGizmoMmuSegmentation: the tool opens on the object, paints, and closes.
    const orca::PaintingState opened =
        orca::begin_painting(plate.front(), orca::PaintKind::color, profiles, output_path("paint-face"));
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    CHECK(opened.states.empty());

    // A brush stroke onto the top of the cube, from straight above.
    orca::PaintStroke stroke;
    const std::vector<double> center = matrix_of(cube);
    stroke.origin[0] = center[12];
    stroke.origin[1] = center[13];
    stroke.origin[2] = 100.0;
    stroke.direction[2] = -1.0;
    stroke.state = 2;
    stroke.radius = 6.0;
    const orca::PaintingState painted = orca::paint(stroke, output_path("paint-face"));
    INFO(painted.message);
    REQUIRE(painted.status == orca::SceneStatus::success);
    CHECK(painted.hit);
    // The painted triangles are reported as a mesh per filament, for the 3D view.
    REQUIRE(painted.states.size() == 1);
    CHECK(painted.states.front() == 2);
    REQUIRE(painted.meshes.size() == 1);
    CHECK(std::ifstream(painted.meshes.front()).good());

    const orca::PaintingState closed = orca::end_painting();
    INFO(closed.message);
    REQUIRE(closed.status == orca::SceneStatus::success);
    REQUIRE_FALSE(closed.facets.empty());

    // The tool's own Undo and Redo: a stroke is undone as a whole, and a
    // stroke that begins off the model and moves onto it is one step too.
    {
        const orca::PaintingState again = orca::begin_painting(plate.front(), orca::PaintKind::color, profiles, output_path("paint-undo"));
        REQUIRE(again.status == orca::SceneStatus::success);
        CHECK_FALSE(again.can_undo);
        orca::PaintStroke first = stroke;
        first.starts = true;
        orca::PaintStroke off = stroke;
        off.origin[0] = center[12] + 500.0;
        off.starts = true;
        CHECK_FALSE(orca::paint(off, output_path("paint-undo")).can_undo);
        const orca::PaintingState onto = orca::paint(stroke, output_path("paint-undo"));
        CHECK(onto.can_undo);
        CHECK(onto.states.size() == 1);
        const orca::PaintingState undone = orca::undo_painting(output_path("paint-undo"));
        REQUIRE(undone.status == orca::SceneStatus::success);
        CHECK(undone.states.empty());
        CHECK_FALSE(undone.can_undo);
        CHECK(undone.can_redo);
        const orca::PaintingState redone = orca::redo_painting(output_path("paint-undo"));
        CHECK(redone.states.size() == 1);
        CHECK(redone.can_undo);
        CHECK_FALSE(redone.can_redo);
        // A new stroke drops what Undo left.
        CHECK(orca::undo_painting(output_path("paint-undo")).can_redo);
        const orca::PaintingState repainted = orca::paint(first, output_path("paint-undo"));
        CHECK(repainted.can_undo);
        CHECK_FALSE(repainted.can_redo);
        const orca::PaintingState kept = orca::end_painting();
        REQUIRE(kept.status == orca::SceneStatus::success);
        // The painting ends as it was, written to a file of its own.
        CHECK(read_file(kept.facets) == read_file(closed.facets));
    }

    // A stroke that misses the model paints nothing.
    plate.front().painted = closed.facets;
    const orca::PaintingState reopened =
        orca::begin_painting(plate.front(), orca::PaintKind::color, profiles, output_path("paint-again"));
    REQUIRE(reopened.status == orca::SceneStatus::success);
    // The painted facets come back with the session.
    REQUIRE(reopened.states.size() == 1);
    orca::PaintStroke away = stroke;
    away.origin[0] = center[12] + 500.0;
    const orca::PaintingState missed = orca::paint(away, output_path("paint-again"));
    REQUIRE(missed.status == orca::SceneStatus::success);
    CHECK_FALSE(missed.hit);
    REQUIRE(orca::end_painting().status == orca::SceneStatus::success);

    // The painted object prints with both filaments.
    plate.front().painted = closed.facets;
    const std::string output = output_path("painted.gcode");
    const orca::SliceResult sliced = orca::slice("painted", plate, output, {}, profiles, {}, {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);

    std::ifstream gcode(output);
    REQUIRE(gcode.is_open());
    bool changes_tool = false;
    std::string line;
    while (std::getline(gcode, line)) {
        if (line.rfind("T1", 0) == 0) {
            changes_tool = true;
            break;
        }
    }
    CHECK(changes_tool);
}

TEST_CASE("The flushing volumes follow the colours of the filaments", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("flush.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};

    orca::ModelSettings colors;
    colors.keys = {"filament_colour"};
    colors.values = {"#FFFFFF;#000000"};
    const orca::FlushVolumes apart = orca::describe_flush_volumes(plate, profiles, colors);
    INFO(apart.message);
    REQUIRE(apart.status == orca::SceneStatus::success);
    REQUIRE(apart.filaments == 2);
    REQUIRE(apart.nozzles == 1);
    REQUIRE(apart.matrix.size() == 4);
    REQUIRE(apart.automatic.size() == 4);
    REQUIRE(apart.multipliers.size() == 1);
    // flush_multiplier comes from the profile; this printer asks for 0.3.
    CHECK(apart.multipliers.front() > 0.0);
    // CalcFlushingVolumes(): a filament is never flushed into itself, and white
    // and black, as far apart as two colours get, ask for filament both ways.
    CHECK(apart.automatic[0] == 0.0);
    CHECK(apart.automatic[3] == 0.0);
    CHECK(apart.automatic[1] > 0.0);
    CHECK(apart.automatic[2] > 0.0);

    // Two filaments of the same colour need less than white into black.
    orca::ModelSettings same;
    same.keys = {"filament_colour"};
    same.values = {"#FFFFFF;#FFFFFF"};
    const orca::FlushVolumes alike = orca::describe_flush_volumes(plate, profiles, same);
    INFO(alike.message);
    REQUIRE(alike.status == orca::SceneStatus::success);
    CHECK(alike.automatic[1] < apart.automatic[1]);

    // The project's own matrix is reported as it stands, beside the calculated
    // volumes the app can go back to (is_flush_config_modified).
    orca::ModelSettings stored;
    stored.keys = {"filament_colour", "flush_volumes_matrix", "flush_multiplier"};
    stored.values = {"#FFFFFF;#000000", "0,123,456,0", "1"};
    const orca::FlushVolumes kept = orca::describe_flush_volumes(plate, profiles, stored);
    INFO(kept.message);
    REQUIRE(kept.status == orca::SceneStatus::success);
    REQUIRE(kept.matrix.size() == 4);
    CHECK(kept.matrix[1] == Catch::Approx(123.0));
    CHECK(kept.matrix[2] == Catch::Approx(456.0));
    CHECK(kept.multipliers.front() == Catch::Approx(1.0));
    CHECK(kept.modified);
    CHECK(kept.automatic == apart.automatic);
}

TEST_CASE("The flushing volumes are worked out again where the desktop app does it", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("flush-update.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const auto project = [](const std::string& colors, const std::string& matrix) {
        orca::ModelSettings settings;
        settings.keys = {"filament_colour", "flush_volumes_matrix", "flush_multiplier"};
        settings.values = {colors, matrix, "1"};
        return settings;
    };
    orca::ProfileSelection two = k2_plus_profiles();
    two.filaments = {two.filament, two.filament};
    orca::ProfileSelection three = two;
    three.filaments.push_back(two.filament);

    SECTION("a filament added to a project of two gets its own row and column, and the others stay")
    {
        const orca::FlushVolumesUpdate added =
            orca::update_flush_volumes(plate, three, project("#FFFFFF;#000000;#FF0000", "0,123,456,0"), orca::FlushVolumesChange::filament_added, 2);
        INFO(added.volumes.message);
        REQUIRE(added.volumes.status == orca::SceneStatus::success);
        CHECK(added.updated);
        const std::vector<double>& matrix = added.volumes.matrix;
        const std::vector<double>& automatic = added.volumes.automatic;
        REQUIRE(matrix.size() == 9);
        REQUIRE(automatic.size() == 9);
        // update_multi_material_filament_presets() keeps the pairs it had.
        CHECK(matrix[1] == Catch::Approx(123.0));
        CHECK(matrix[3] == Catch::Approx(456.0));
        // auto_calc_flushing_volumes() works the new filament out from the colours.
        for (const std::size_t cell : {2u, 5u, 6u, 7u}) {
            INFO(cell);
            CHECK(matrix[cell] == Catch::Approx(automatic[cell]));
            CHECK(matrix[cell] > 0.0);
        }
        CHECK(matrix[8] == 0.0);
    }

    SECTION("a colour change works the row and column of that filament out again")
    {
        const orca::FlushVolumesUpdate recoloured = orca::update_flush_volumes(
            plate, three, project("#FFFFFF;#00FF00;#FF0000", "0,11,12,21,0,23,31,32,0"), orca::FlushVolumesChange::color_changed, 1);
        INFO(recoloured.volumes.message);
        REQUIRE(recoloured.volumes.status == orca::SceneStatus::success);
        CHECK(recoloured.updated);
        const std::vector<double>& matrix = recoloured.volumes.matrix;
        REQUIRE(matrix.size() == 9);
        CHECK(matrix[2] == Catch::Approx(12.0));
        CHECK(matrix[6] == Catch::Approx(31.0));
        for (const std::size_t cell : {1u, 3u, 5u, 7u}) {
            INFO(cell);
            CHECK(matrix[cell] == Catch::Approx(recoloured.volumes.automatic[cell]));
        }
    }

    SECTION("a filament taken out takes its row and column with it, and nothing is worked out")
    {
        const orca::FlushVolumesUpdate removed = orca::update_flush_volumes(
            plate, two, project("#FFFFFF;#FF0000", "0,11,12,21,0,23,31,32,0"), orca::FlushVolumesChange::filament_removed, 1);
        INFO(removed.volumes.message);
        REQUIRE(removed.volumes.status == orca::SceneStatus::success);
        CHECK(removed.updated);
        CHECK(removed.volumes.matrix == std::vector<double>{0.0, 12.0, 31.0, 0.0});
    }

    SECTION("a project that already fits and has nothing to work out stays as it is")
    {
        const orca::FlushVolumesUpdate same = orca::update_flush_volumes(
            plate, two, project("#FFFFFF;#000000", "0,123,456,0"), orca::FlushVolumesChange::filament_removed, 5);
        REQUIRE(same.volumes.status == orca::SceneStatus::success);
        CHECK_FALSE(same.updated);
        CHECK(same.volumes.matrix == std::vector<double>{0.0, 123.0, 456.0, 0.0});
    }
}

TEST_CASE("A plate prints with several filaments the sidebar lists", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, k2_plus_profiles().filament).status == orca::SceneStatus::success);

    const orca::PresetState one = orca::describe_presets();
    REQUIRE(one.status == orca::SceneStatus::success);
    REQUIRE(one.selection.filaments.size() == 1);
    CHECK(one.selection.filaments.front() == k2_plus_profiles().filament);

    // Sidebar::add_custom_filament(): the new filament takes the next colour
    // of OrcaSlicer's palette, which goes round over the app's run
    // (Plater::get_next_color_for_filament()), and starts with the preset of
    // the first one.
    const orca::PresetState added = orca::add_filament();
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    REQUIRE(added.selection.filaments.size() == 2);
    REQUIRE(added.filament_colors.size() == 2);
    const std::vector<std::string> palette = {"#00C1AE", "#F4E2C1", "#ED1C24", "#00FF7F", "#F26722", "#FFEB31", "#7841CE", "#115877",
                                              "#ED1E79", "#2EBDEF", "#345B2F", "#800080", "#FA8173", "#800000", "#F7B763", "#A4C41E"};
    const auto color = std::find(palette.begin(), palette.end(), added.filament_colors[1]);
    REQUIRE(color != palette.end());

    // A slot of its own takes another preset, and the first one is untouched.
    const std::string other = "Generic PETG @K2 Plus-all";
    const orca::PresetState changed = orca::select_filament(1, other, orca::PresetChangeAction::discard);
    INFO(changed.message);
    REQUIRE(changed.status == orca::SceneStatus::success);
    REQUIRE(changed.selection.filaments.size() == 2);
    CHECK(changed.selection.filaments[0] == k2_plus_profiles().filament);
    CHECK(changed.selection.filaments[1] == other);
    // The tab still edits the first filament.
    CHECK(changed.selection.filament == k2_plus_profiles().filament);

    const orca::PresetState colored = orca::set_filament_color(1, {"#123456"}, false);
    REQUIRE(colored.status == orca::SceneStatus::success);
    REQUIRE(colored.filament_colors.size() == 2);
    CHECK(colored.filament_colors[1] == "#123456");

    // PlaterPresetComboBox::sync_colour_config() of a translucent gradient:
    // the colours in order, the first as filament_colour, and type "0".
    const orca::PresetState faded = orca::set_filament_color(1, {"#FF000080", "#00FF00", "#0000FF"}, true);
    REQUIRE(faded.status == orca::SceneStatus::success);
    CHECK(faded.filament_colors[1] == "#FF000080");
    REQUIRE(faded.filament_multi_colors.size() >= 2);
    CHECK(faded.filament_multi_colors[1] == "#FF000080 #00FF00 #0000FF");
    REQUIRE(faded.filament_colour_types.size() >= 2);
    CHECK(faded.filament_colour_types[1] == "0");
    CHECK(orca::set_filament_color(1, {}, false).status != orca::SceneStatus::success);

    // Sidebar::delete_filament(): the plate keeps at least one filament.
    const orca::PresetState removed = orca::remove_filament(1);
    INFO(removed.message);
    REQUIRE(removed.status == orca::SceneStatus::success);
    CHECK(removed.selection.filaments.size() == 1);
    CHECK(orca::remove_filament(0).status != orca::SceneStatus::success);
}

TEST_CASE("The printer tab shows how many extruders the printer has", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);

    // "extruders_count" is no setting of the preset: the tab fills it from the
    // number of nozzle diameters (TabPrinter::reload_config).
    const orca::PresetSettings settings = orca::describe_settings(orca::PresetKind::printer, "Multimaterial", {});
    INFO(settings.message);
    REQUIRE(settings.status == orca::SceneStatus::success);
    const auto count = std::find_if(settings.settings.begin(), settings.settings.end(),
                                    [](const orca::SettingState& state) { return state.key == "extruders_count"; });
    REQUIRE(count != settings.settings.end());
    CHECK(count->value == "1");

    // Changing it compared the number with the preset's value, which it has
    // none of, and crashed (Crashlytics 1f0b4f62).
    const orca::PresetSettings two = orca::change_setting(orca::PresetKind::printer, "Multimaterial", "extruders_count", "2", {});
    INFO(two.message);
    REQUIRE(two.status == orca::SceneStatus::success);
    const auto changed = std::find_if(two.settings.begin(), two.settings.end(),
                                      [](const orca::SettingState& state) { return state.key == "extruders_count"; });
    REQUIRE(changed != two.settings.end());
    CHECK(changed->value == "2");
    REQUIRE(orca::reset_settings(orca::PresetKind::printer, {}, {}, {}, {}).status == orca::SceneStatus::success);
}

TEST_CASE("The condition of compatible presets is edited only while none is listed", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto filament = orca::PresetKind::filament;
    const std::string page = "Dependencies";

    const auto condition = [](const orca::PresetSettings& settings) {
        const auto found = std::find_if(settings.settings.begin(), settings.settings.end(),
                                        [](const orca::SettingState& state) { return state.key == "compatible_printers_condition"; });
        REQUIRE(found != settings.settings.end());
        return *found;
    };

    // Tab::compatible_widget_reload(): with no printer listed the expression is
    // what says which printers the filament is for, so its field is editable.
    const orca::PresetSettings none = orca::describe_settings(filament, page, {});
    INFO(none.message);
    REQUIRE(none.status == orca::SceneStatus::success);
    CHECK(condition(none).enabled);

    // Listing printers takes the expression out of use.
    const orca::PresetSettings listed =
        orca::set_compatible_presets(filament, page, "compatible_printers", {"Creality K2 Plus 0.4 nozzle"}, {});
    INFO(listed.message);
    REQUIRE(listed.status == orca::SceneStatus::success);
    CHECK_FALSE(condition(listed).enabled);

    // The preset is left as it was found.
    REQUIRE(orca::set_compatible_presets(filament, page, "compatible_printers", {}, {}).status == orca::SceneStatus::success);
    REQUIRE(orca::reset_settings(filament, page, {}, {}, {}).status == orca::SceneStatus::success);
}

TEST_CASE("The host of the printer is kept on its preset as the Connection dialog keeps it", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto setting = [](const orca::PrinterConnection& connection, const std::string& key) {
        const auto found = std::find(connection.settings.keys.begin(), connection.settings.keys.end(), key);
        return found == connection.settings.keys.end() ? std::string("<unset>")
                                                       : connection.settings.values[std::size_t(found - connection.settings.keys.begin())];
    };

    // A system preset without a host: the dialog offers a copy of it, and the
    // Device tab asks for a connection.
    const orca::PrinterConnection none = orca::printer_connection();
    INFO(none.message);
    REQUIRE(none.status == orca::SceneStatus::success);
    CHECK(none.save_name == "Creality K2 Plus 0.4 nozzle");
    CHECK(none.save_name_copy_suffix);
    CHECK(setting(none, "print_host").empty());
    CHECK(none.webui.find("/web/orca/missing_connection.html") != std::string::npos);
    CHECK(none.webui.rfind("file://", 0) == 0);
    CHECK(none.api_key.empty());
    CHECK_FALSE(none.bbl_device_tab);
    // The printer's firmware and model come along for the hosts that read them
    // (Flashforge, ElegooLink), with the vendor model's id.
    CHECK(setting(none, "gcode_flavor") == "klipper");
    CHECK(setting(none, "printer_model") == "Creality K2 Plus");
    CHECK(none.printer_type == "Creality-K2-Plus");

    // OK: the host on the preset, saved as a user preset and selected.
    orca::ModelSettings host;
    // gcode_flavor comes back with the host's keys, but only the host's keys are saved.
    host.keys = {"host_type", "print_host", "printhost_apikey", "gcode_flavor"};
    host.values = {"crealityprint", "192.168.1.50", "abcdef", "marlin"};
    const orca::PresetSettings saved = orca::save_printer_connection(host, "Orcinus test printer");
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    CHECK(saved.preset == "Orcinus test printer");

    const orca::PrinterConnection set = orca::printer_connection();
    REQUIRE(set.status == orca::SceneStatus::success);
    CHECK(setting(set, "host_type") == "crealityprint");
    CHECK(setting(set, "print_host") == "192.168.1.50");
    CHECK(set.save_name == "Orcinus test printer");
    CHECK_FALSE(set.save_name_copy_suffix);
    // PrintHost::get_print_host_webui(): the host with http:// in front.
    CHECK(set.webui == "http://192.168.1.50");
    CHECK(set.api_key == "abcdef");
    CHECK(setting(set, "gcode_flavor") == "klipper");

    // The test leaves the profiles as it found them.
    REQUIRE(orca::delete_preset(orca::PresetKind::printer, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}

TEST_CASE("A user preset is exported to files and imported back", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, "0.20mm Standard @Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    const std::string name = "Orcinus exported process";
    const std::string directory = (fs::path(device_dir) / "tmp" / "configs").string();
    fs::remove_all(directory);

    // A preset of the user's own, which is what an export writes.
    REQUIRE(orca::change_setting(print, "Quality", "layer_height", "0.14", {}).dirty);
    REQUIRE(orca::save_preset(print, name).status == orca::SceneStatus::success);

    // The dialog lists the printer the user's process preset belongs to.
    const orca::ConfigExportOptions options = orca::config_export_options(orca::ConfigExportKind::process_presets);
    INFO(options.message);
    REQUIRE(options.status == orca::SceneStatus::success);
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    const auto exported_printer = std::find_if(options.entries.begin(), options.entries.end(),
                                               [&printer](const orca::ConfigExportEntry& entry) { return entry.name == printer; });
    REQUIRE(exported_printer != options.entries.end());
    CHECK(exported_printer->count >= 1);
    // A printer preset of the user's there is none of.
    const orca::ConfigExportOptions printers = orca::config_export_options(orca::ConfigExportKind::printer_presets);
    REQUIRE(printers.status == orca::SceneStatus::success);
    CHECK(std::none_of(printers.entries.begin(), printers.entries.end(),
                       [&printer](const orca::ConfigExportEntry& entry) { return entry.name == printer; }));

    const orca::ConfigTransfer exported = orca::export_configs(orca::ConfigExportKind::process_presets, {printer}, directory);
    INFO(exported.message);
    REQUIRE(exported.status == orca::SceneStatus::success);
    // Every user process preset of the printer goes into one archive.
    REQUIRE(exported.names.size() == 1);
    CHECK(fs::path(exported.names.front()).filename().string() == "Process presets.zip");
    REQUIRE(fs::exists(exported.names.front()));
    CHECK(fs::file_size(exported.names.front()) > 0);

    // The preset is deleted, and the file brings it back.
    const auto listed = [&name] {
        const orca::PresetState state = orca::describe_presets();
        return std::any_of(state.processes.begin(), state.processes.end(),
                           [&name](const orca::PresetItem& item) { return item.name == name; });
    };
    REQUIRE(listed());
    // Deleting a preset asks first, as the desktop app asks.
    REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    CHECK_FALSE(listed());

    const orca::ConfigTransfer imported = orca::import_presets({exported.names.front()});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    CHECK(imported.names.size() == 1);

    CHECK(listed());
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::process, name);
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    const orca::PresetSettings settings = orca::describe_settings(print, "Quality", {});
    REQUIRE(settings.status == orca::SceneStatus::success);
    CHECK(settings.preset == name);
    const auto height = std::find_if(settings.settings.begin(), settings.settings.end(),
                                     [](const orca::SettingState& state) { return state.id == "layer_height"; });
    REQUIRE(height != settings.settings.end());
    CHECK(height->value == "0.14");

    // The test leaves the profiles as it found them.
    REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    fs::remove_all(directory);
}

TEST_CASE("A printer of the user's own is created from a vendor's preset", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto contains = [](const std::vector<std::string>& names, const std::string& name) {
        return std::find(names.begin(), names.end(), name) != names.end();
    };
    const auto setting = [](const orca::PresetKind kind, const std::string& page, const std::string& id) {
        const orca::PresetSettings settings = orca::describe_settings(kind, page, {});
        for (const orca::SettingState& state : settings.settings) {
            if (state.id == id) {
                return state.value;
            }
        }
        return std::string();
    };
    const std::string k2_height = setting(orca::PresetKind::printer, "Basic information", "printable_height");
    REQUIRE_FALSE(k2_height.empty());

    // The first page offers the vendors and models the dialog knows, the
    // nozzles, and the installed printers a nozzle can be made for.
    orca::CreatePrinterRequest request;
    const orca::CreatePrinterOptions opened = orca::create_printer_options(request);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    CHECK(contains(opened.vendors, "Creality"));
    CHECK(contains(opened.nozzle_diameters, "0.4"));
    CHECK(opened.models.empty());
    CHECK(contains(opened.existing_printers, "Creality K2 Plus"));
    CHECK(opened.template_allowed);

    // validate_input_valid(): the first page's OK.
    CHECK(orca::check_printer_page(request, {}).message == "You have not selected the vendor and model or entered the custom vendor and model.");
    request.custom_printer = true;
    request.vendor = " Orcinus@ ";
    request.model = "Test;Printer";
    request.nozzle = "0.4";
    request.size_x = 200;
    request.size_y = 200;
    request.origin_x = 200;
    request.max_print_height = 200;
    CHECK(orca::check_printer_page(request, {}).message == "Please check bed printable shape and origin input.");
    request.origin_x = 0;
    const orca::PresetCreation first_page = orca::check_printer_page(request, {});
    INFO(first_page.message);
    REQUIRE(first_page.status == orca::SceneStatus::success);
    CHECK_FALSE(first_page.has_question);
    CHECK(first_page.name.empty());

    // A nozzle the installed printer has a system preset for is offered to
    // switch to; another one goes on to the second page.
    orca::CreatePrinterRequest nozzle_request;
    nozzle_request.create_nozzle = true;
    nozzle_request.nozzle = "0.4";
    CHECK(orca::check_printer_page(nozzle_request, {}).message == "You have not yet selected the printer to replace the nozzle, please choose.");
    nozzle_request.existing_printer = "Creality K2 Plus";
    const orca::PresetCreation system_preset = orca::check_printer_page(nozzle_request, {});
    CHECK(system_preset.has_question);
    CHECK(system_preset.question.id == "printer_system_preset");
    nozzle_request.custom_nozzle = true;
    nozzle_request.custom_nozzle_diameter = "0,45";
    const orca::PresetCreation nozzle_page = orca::check_printer_page(nozzle_request, {});
    INFO(nozzle_page.message);
    REQUIRE(nozzle_page.status == orca::SceneStatus::success);
    CHECK_FALSE(nozzle_page.has_question);

    // The second page: the vendor's printer presets, those of the nozzle of
    // the list first, and the presets of the templates or of the printer.
    nozzle_request.preset_vendor = "Creality";
    const orca::CreatePrinterOptions of_vendor = orca::create_printer_options(nozzle_request);
    INFO(of_vendor.message);
    REQUIRE(of_vendor.status == orca::SceneStatus::success);
    REQUIRE_FALSE(of_vendor.printer_presets.empty());
    CHECK(of_vendor.printer_presets.front().find("@ 0.4 nozzle") != std::string::npos);
    nozzle_request.printer_preset = "Creality K2 Plus @ 0.4 nozzle";
    REQUIRE(contains(of_vendor.printer_presets, nozzle_request.printer_preset));
    nozzle_request.from_template = false;
    const orca::CreatePrinterOptions based = orca::create_printer_options(nozzle_request);
    INFO(based.message);
    REQUIRE(based.message.empty());
    REQUIRE_FALSE(based.filament_presets.empty());
    CHECK_FALSE(contains(based.filament_presets, "Generic PLA template"));
    nozzle_request.from_template = true;
    const orca::CreatePrinterOptions templates = orca::create_printer_options(nozzle_request);
    INFO(templates.message);
    REQUIRE(templates.message.empty());
    REQUIRE(contains(templates.filament_presets, "Generic PLA template"));
    REQUIRE(contains(templates.process_presets, "process template"));

    // Create: a nozzle of 0.45 mm for the K2 Plus, with a process template
    // that takes the nozzle (generate_process_presets_data()).
    CHECK(orca::create_printer(nozzle_request, {}).message == "You need to select at least one filament preset.");
    nozzle_request.filament_presets = {"Generic PLA template"};
    nozzle_request.process_presets = {"process template"};
    const std::string printer_name = "Creality K2 Plus 0.45 nozzle";
    // A printer of that name from an earlier run is overwritten, as answering
    // the dialog's question does.
    const orca::DialogAnswers answers = {
        {"printer_name_exists", true}, {"rewrite_filament_presets", true}, {"rewrite_process_presets", true}};
    const orca::PresetCreation created = orca::create_printer(nozzle_request, answers);
    INFO(created.message);
    REQUIRE(created.status == orca::SceneStatus::success);
    CHECK_FALSE(created.has_question);
    CHECK(created.name == printer_name);

    // The printer prints on the plate of the K2 Plus with the new nozzle.
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, printer_name);
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    CHECK(selected.selection.printer == printer_name);
    CHECK(setting(orca::PresetKind::printer, "Basic information", "printable_height") == k2_height);
    CHECK(selected.nozzle_diameter == "0.45");
    const std::string process_name = "process template @" + printer_name;
    REQUIRE(orca::select_preset(orca::PresetChoice::process, process_name).status == orca::SceneStatus::success);
    CHECK(setting(orca::PresetKind::print, "Quality", "layer_height") == "0.225");

    // The test leaves the profiles as it found them: the presets it made go
    // first, then the printer they were made for.
    for (const orca::PresetItem& item : orca::describe_presets().filaments) {
        if (item.name.find(printer_name) != std::string::npos) {
            orca::delete_filament_preset(item.name, {{"delete_filament_preset", true}});
        }
    }
    for (const orca::PresetItem& item : orca::describe_presets().processes) {
        if (item.name.find(printer_name) != std::string::npos) {
            REQUIRE(orca::select_preset(orca::PresetChoice::process, item.name).status == orca::SceneStatus::success);
            REQUIRE(orca::delete_preset(orca::PresetKind::print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
        }
    }
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer_name).status == orca::SceneStatus::success);
    // A printer of the user's own that inherits nothing asks about its presets too
    // (DeleteConfirmDialog); unanswered, it stayed and showed its nozzle to the
    // next test of the K2 Plus.
    const orca::PresetSettings deleted =
        orca::delete_preset(orca::PresetKind::printer, {{"delete_preset", true}, {"delete_printer_presets", true}});
    INFO(deleted.message + " | question " + deleted.question.id);
    REQUIRE(deleted.status == orca::SceneStatus::success);
    CHECK_FALSE(deleted.has_question);
    const orca::PresetState k2 = orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle");
    REQUIRE(k2.status == orca::SceneStatus::success);
    CHECK(std::find(k2.nozzle_diameters.begin(), k2.nozzle_diameters.end(), "0.45") == k2.nozzle_diameters.end());
}

TEST_CASE("A printer of the user's own takes its filament and process presets with it when it is deleted", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);

    // A printer of a vendor and model of the user's own, made from templates.
    orca::CreatePrinterRequest request;
    request.custom_printer = true;
    request.vendor = "Orcinus";
    request.model = "Delete test";
    request.nozzle = "0.4";
    request.size_x = 200;
    request.size_y = 200;
    request.max_print_height = 200;
    request.preset_vendor = "Creality";
    request.printer_preset = "Creality K2 Plus @ 0.4 nozzle";
    request.from_template = true;
    request.filament_presets = {"Generic PLA template"};
    request.process_presets = {"process template"};
    const orca::DialogAnswers answers = {
        {"printer_name_exists", true}, {"rewrite_filament_presets", true}, {"rewrite_process_presets", true}};
    const orca::PresetCreation created = orca::create_printer(request, answers);
    INFO(created.message);
    REQUIRE(created.status == orca::SceneStatus::success);
    const std::string printer = created.name;
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer).status == orca::SceneStatus::success);
    const auto of_printer = [&printer](const std::vector<orca::PresetItem>& items) {
        return std::count_if(items.begin(), items.end(), [&printer](const orca::PresetItem& item) { return item.name.find(printer) != std::string::npos; });
    };
    REQUIRE(of_printer(orca::describe_presets().filaments) == 1);
    REQUIRE(of_printer(orca::describe_presets().processes) == 1);

    // Tab::delete_preset(): DeleteConfirmDialog says how many presets go with
    // the printer, and asks nothing more.
    const orca::PresetSettings asked = orca::delete_preset(orca::PresetKind::printer, {});
    INFO(asked.message);
    REQUIRE(asked.has_question);
    CHECK(asked.question.id == "delete_printer_presets");
    // It counts every compatible preset, the system ones among them, but
    // PresetCollection::delete_preset() deletes only those of the user.
    REQUIRE_FALSE(asked.question.text.empty());
    REQUIRE(asked.question.text.front().args.size() == 2);
    CHECK(std::stoi(asked.question.text.front().args[0]) > 1);
    CHECK(asked.question.text.front().args[1] == "1");

    const orca::PresetSettings deleted = orca::delete_preset(orca::PresetKind::printer, {{"delete_printer_presets", true}});
    INFO(deleted.message);
    REQUIRE(deleted.status == orca::SceneStatus::success);
    CHECK_FALSE(deleted.has_question);
    const orca::PresetState after = orca::describe_presets();
    CHECK(after.selection.printer != printer);
    CHECK(std::none_of(after.printers.begin(), after.printers.end(), [&printer](const orca::PresetItem& item) { return item.name == printer; }));

    // The presets of the printer are gone, whichever printer shows them.
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const orca::PresetState k2 = orca::describe_presets();
    CHECK(of_printer(k2.filaments) == 0);
    CHECK(of_printer(k2.processes) == 0);
    CHECK(std::any_of(k2.filaments.begin(), k2.filaments.end(), [](const orca::PresetItem& item) { return item.name == k2_plus_profiles().filament; }));
}

TEST_CASE("A filament of the user's own is created from an installed one", "[Adapter][Settings]")
{
    require_engine();
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer).status == orca::SceneStatus::success);

    // The dialog opens with the vendors and the types it offers.
    const orca::CreateFilamentOptions opened = orca::create_filament_options({}, {});
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    CHECK(std::find(opened.vendors.begin(), opened.vendors.end(), "Creality") != opened.vendors.end());
    CHECK(std::find(opened.types.begin(), opened.types.end(), "PLA") != opened.types.end());
    CHECK(opened.base_filaments.empty());

    // With a type chosen it offers the filaments of that type and their presets.
    const orca::CreateFilamentOptions of_type = orca::create_filament_options("PLA", {});
    REQUIRE(of_type.status == orca::SceneStatus::success);
    REQUIRE_FALSE(of_type.base_filaments.empty());
    REQUIRE_FALSE(of_type.copy_presets.empty());
    const std::string base = of_type.base_filaments.front();

    const orca::CreateFilamentOptions chosen = orca::create_filament_options("PLA", base);
    REQUIRE(chosen.status == orca::SceneStatus::success);
    REQUIRE_FALSE(chosen.presets.empty());
    const auto for_printer = std::find_if(chosen.presets.begin(), chosen.presets.end(),
                                          [&printer](const orca::FilamentPresetChoice& choice) { return choice.printer == printer; });
    REQUIRE(for_printer != chosen.presets.end());

    orca::CreateFilamentRequest request;
    request.vendor = "Creality";
    request.type = "PLA";
    request.serial = "Orcinus test";
    request.presets = {*for_printer};

    const orca::PresetCreation created = orca::create_filament(request, {});
    INFO(created.message);
    REQUIRE(created.status == orca::SceneStatus::success);
    CHECK_FALSE(created.has_question);
    CHECK(created.name == "Creality PLA Orcinus test");

    // The filament is there, made for the printer that was chosen.
    const std::string preset_name = created.name + " @" + printer;
    const orca::PresetState state = orca::describe_presets();
    CHECK(std::any_of(state.filaments.begin(), state.filaments.end(),
                      [&preset_name](const orca::PresetItem& item) { return item.name == preset_name; }));

    // A serial that is missing is refused, as the dialog refuses it.
    orca::CreateFilamentRequest empty_serial = request;
    empty_serial.serial.clear();
    const orca::PresetCreation refused = orca::create_filament(empty_serial, {});
    CHECK(refused.status != orca::SceneStatus::success);
    CHECK(refused.message == "Filament serial is not entered, please enter serial.");

    // A filament of the same name asks before it is created again.
    const orca::PresetCreation asked = orca::create_filament(request, {});
    REQUIRE(asked.status == orca::SceneStatus::success);
    CHECK(asked.has_question);
    CHECK(asked.question.id == "filament_name_exists");

    // The test leaves the profiles as it found them.
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, preset_name).status == orca::SceneStatus::success);
    REQUIRE(orca::delete_preset(orca::PresetKind::filament, {{"delete_preset", true}}).status == orca::SceneStatus::success);
}

TEST_CASE("A filament of the user's own takes a preset for another printer, and is deleted whole", "[Adapter][Settings]")
{
    require_engine();
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    const std::string other_printer = "Creality K2 Plus 0.6 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    const orca::CreateFilamentOptions of_type = orca::create_filament_options("PLA", {});
    REQUIRE_FALSE(of_type.base_filaments.empty());
    const orca::CreateFilamentOptions chosen = orca::create_filament_options("PLA", of_type.base_filaments.front());
    const auto for_printer = std::find_if(chosen.presets.begin(), chosen.presets.end(),
                                          [&printer](const orca::FilamentPresetChoice& choice) { return choice.printer == printer; });
    REQUIRE(for_printer != chosen.presets.end());
    orca::CreateFilamentRequest request;
    request.vendor = "Creality";
    request.type = "PLA";
    request.serial = "Orcinus whole";
    request.presets = {*for_printer};
    const orca::PresetCreation created = orca::create_filament(request, {});
    INFO(created.message);
    REQUIRE(created.status == orca::SceneStatus::success);
    const orca::CustomFilaments custom = orca::custom_filaments();
    const auto filament = std::find_if(custom.filaments.begin(), custom.filaments.end(),
                                       [&created](const orca::CustomFilament& candidate) { return candidate.name == created.name; });
    REQUIRE(filament != custom.filaments.end());
    const std::string id = filament->id;

    // CreatePresetForPrinterDialog: the 0.6 mm nozzle with the PLA presets it suits.
    const orca::FilamentPresetList sources = orca::filament_preset_sources(id);
    INFO(sources.message);
    REQUIRE(sources.status == orca::SceneStatus::success);
    CHECK(sources.type == "PLA");
    CHECK(sources.name == created.name);
    const auto source = std::find_if(sources.presets.begin(), sources.presets.end(),
                                     [&other_printer](const orca::FilamentPresetChoice& choice) { return choice.printer == other_printer; });
    REQUIRE(source != sources.presets.end());
    const orca::PresetCreation added = orca::add_filament_preset(id, other_printer, source->preset, {});
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    CHECK_FALSE(added.has_question);
    CHECK(added.name == created.name + " @" + other_printer);
    const orca::FilamentPresetList listed = orca::filament_presets(id);
    CHECK(std::any_of(listed.presets.begin(), listed.presets.end(),
                      [&other_printer](const orca::FilamentPresetChoice& choice) { return choice.printer == other_printer; }));
    // Again it asks before it writes the preset anew; No leaves it as it is.
    const orca::PresetCreation again = orca::add_filament_preset(id, other_printer, source->preset, {});
    CHECK(again.has_question);
    CHECK(again.question.id == "rewrite_presets");
    const orca::PresetCreation kept = orca::add_filament_preset(id, other_printer, source->preset, {{"rewrite_presets", false}});
    CHECK(kept.status == orca::SceneStatus::success);
    CHECK(kept.name.empty());

    // EditFilamentPresetDialog's "Delete": its question, then every preset of the filament.
    const orca::PresetCreation asked = orca::delete_filament(id, {});
    CHECK(asked.has_question);
    CHECK(asked.question.id == "delete_filament");
    CHECK(orca::delete_filament(id, {{"delete_filament", false}}).name.empty());
    CHECK(orca::filament_presets(id).presets.size() == 2);
    const orca::PresetCreation deleted = orca::delete_filament(id, {{"delete_filament", true}});
    INFO(deleted.message);
    REQUIRE(deleted.status == orca::SceneStatus::success);
    CHECK(deleted.name == id);
    CHECK(orca::filament_presets(id).presets.empty());
    const orca::CustomFilaments after = orca::custom_filaments();
    CHECK(std::none_of(after.filaments.begin(), after.filaments.end(), [&id](const orca::CustomFilament& candidate) { return candidate.id == id; }));
    CHECK(orca::describe_presets().selection.filament.find("Orcinus whole") == std::string::npos);
}

TEST_CASE("An import asks before it replaces a preset that is already there", "[Adapter][Settings]")
{
    require_engine();
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, "0.20mm Standard @Creality K2 Plus 0.4 nozzle",
                                orca::PresetChangeAction::discard)
                .status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    const std::string name = "Orcinus import ask";
    const std::string directory = (fs::path(device_dir) / "tmp" / "imports").string();
    fs::remove_all(directory);

    REQUIRE(orca::change_setting(print, "Quality", "layer_height", "0.14", {}).dirty);
    REQUIRE(orca::save_preset(print, name).status == orca::SceneStatus::success);
    const orca::ConfigTransfer exported = orca::export_configs(orca::ConfigExportKind::process_presets, {printer}, directory);
    REQUIRE(exported.status == orca::SceneStatus::success);
    REQUIRE(exported.names.size() == 1);

    // The preset is still there, so the import stops and asks about it
    // (ConfigsOverwriteConfirmDialog).
    const orca::ConfigTransfer asked = orca::import_presets({exported.names.front()});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    CHECK(asked.overwrite_preset == name);

    // With the answer the import goes through and asks nothing more.
    const orca::ConfigTransfer imported = orca::import_presets({exported.names.front()}, {{name, orca::ConfigOverwriteAnswer::yes}});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    CHECK(imported.overwrite_preset.empty());

    // The test leaves the profiles as it found them.
    REQUIRE(orca::select_preset(orca::PresetChoice::process, name, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    fs::remove_all(directory);
}

TEST_CASE("A printer is exported with the presets it prints with", "[Adapter][Settings]")
{
    require_engine();
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, "0.20mm Standard @Creality K2 Plus 0.4 nozzle",
                                orca::PresetChangeAction::discard)
                .status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    const std::string name = "Orcinus exported bundle";
    const std::string directory = (fs::path(device_dir) / "tmp" / "bundles").string();
    fs::remove_all(directory);

    REQUIRE(orca::change_setting(print, "Quality", "layer_height", "0.14", {}).dirty);
    REQUIRE(orca::save_preset(print, name).status == orca::SceneStatus::success);

    // The printer carries the user's process preset, so the dialog lists it.
    const orca::ConfigExportOptions options = orca::config_export_options(orca::ConfigExportKind::printer_bundle);
    INFO(options.message);
    REQUIRE(options.status == orca::SceneStatus::success);
    const auto listed = std::find_if(options.entries.begin(), options.entries.end(),
                                     [&printer](const orca::ConfigExportEntry& entry) { return entry.name == printer; });
    REQUIRE(listed != options.entries.end());
    // The printer preset itself and the presets that came with it.
    CHECK(listed->count >= 2);

    const orca::ConfigTransfer exported = orca::export_configs(orca::ConfigExportKind::printer_bundle, {printer}, directory);
    INFO(exported.message);
    REQUIRE(exported.status == orca::SceneStatus::success);
    REQUIRE(exported.names.size() == 1);
    CHECK(fs::path(exported.names.front()).filename().string() == printer + ".orca_printer");
    REQUIRE(fs::exists(exported.names.front()));

    // The bundle holds the printer, the process preset and the file that
    // describes it (archive_preset_bundle_to_file).
    std::set<std::string> entries;
    mz_zip_archive zip_archive;
    mz_zip_zero_struct(&zip_archive);
    REQUIRE(mz_zip_reader_init_file(&zip_archive, exported.names.front().c_str(), 0) == MZ_TRUE);
    for (mz_uint index = 0; index < mz_zip_reader_get_num_files(&zip_archive); ++index) {
        mz_zip_archive_file_stat file_stat;
        if (mz_zip_reader_file_stat(&zip_archive, index, &file_stat) == MZ_TRUE) {
            entries.insert(file_stat.m_filename);
        }
    }
    mz_zip_reader_end(&zip_archive);
    CHECK(entries.count("bundle_structure.json") == 1);
    CHECK(entries.count("process/" + name + ".json") == 1);
    CHECK(std::any_of(entries.begin(), entries.end(),
                      [](const std::string& entry) { return entry.rfind("printer/", 0) == 0; }));

    // The test leaves the profiles as it found them.
    REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    fs::remove_all(directory);
}

TEST_CASE("An imported printer bundle is listed as a local preset bundle and deleted with its presets", "[Adapter][Settings]")
{
    require_engine();
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, "0.20mm Standard @Creality K2 Plus 0.4 nozzle",
                                orca::PresetChangeAction::discard)
                .status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    const std::string name = "Orcinus bundled process";
    const std::string directory = (fs::path(device_dir) / "tmp" / "preset-bundles").string();
    fs::remove_all(directory);
    // A bundle's preset is named after its folder, "_local/<bundle id>/<name>".
    const auto listed = [&name] {
        const orca::PresetState state = orca::describe_presets();
        return std::any_of(state.processes.begin(), state.processes.end(), [&name](const orca::PresetItem& item) {
            return item.name == name ||
                   (item.name.size() > name.size() && item.name.compare(item.name.size() - name.size() - 1, std::string::npos, "/" + name) == 0);
        });
    };

    // A printer bundle of the user's process preset, which is then deleted.
    REQUIRE(orca::change_setting(print, "Quality", "layer_height", "0.14", {}).dirty);
    REQUIRE(orca::save_preset(print, name).status == orca::SceneStatus::success);
    const orca::ConfigTransfer exported = orca::export_configs(orca::ConfigExportKind::printer_bundle, {printer}, directory);
    INFO(exported.message);
    REQUIRE(exported.status == orca::SceneStatus::success);
    REQUIRE(exported.names.size() == 1);
    REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    REQUIRE_FALSE(listed());

    // Its bundle_structure.json makes the import a local bundle, whose preset is back.
    const orca::PresetBundles before = orca::preset_bundles();
    REQUIRE(before.status == orca::SceneStatus::success);
    const orca::ConfigTransfer imported = orca::import_presets({exported.names.front()});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    CHECK(listed());
    const orca::PresetBundles after = orca::preset_bundles();
    REQUIRE(after.status == orca::SceneStatus::success);
    REQUIRE(after.bundles.size() == before.bundles.size() + 1);
    const auto added = std::find_if(after.bundles.begin(), after.bundles.end(), [&before](const orca::PresetBundleEntry& entry) {
        return std::none_of(before.bundles.begin(), before.bundles.end(),
                            [&entry](const orca::PresetBundleEntry& old) { return old.id == entry.id; });
    });
    REQUIRE(added != after.bundles.end());
    CHECK(added->type == orca::PresetBundleType::local);
    CHECK_FALSE(added->name.empty());
    CHECK_FALSE(added->update_available);

    // "Delete bundle": it goes, and so does the preset it brought.
    const orca::PresetBundles deleted = orca::delete_preset_bundle(added->id);
    INFO(deleted.message);
    REQUIRE(deleted.status == orca::SceneStatus::success);
    CHECK(deleted.bundles.size() == before.bundles.size());
    CHECK(std::none_of(deleted.bundles.begin(), deleted.bundles.end(),
                       [&added](const orca::PresetBundleEntry& entry) { return entry.id == added->id; }));
    CHECK_FALSE(listed());
    CHECK(orca::delete_preset_bundle(added->id).status != orca::SceneStatus::success);
    fs::remove_all(directory);
}

TEST_CASE("Two presets are compared as the diff dialog compares them", "[Adapter][Settings]")
{
    require_engine();
    const std::string printer = "Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer).status == orca::SceneStatus::success);
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    const std::string fine = "0.12mm Detail @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);

    const auto row = [](const orca::PresetComparison& diff, const orca::PresetKind kind) {
        const auto found = std::find_if(diff.kinds.begin(), diff.kinds.end(),
                                        [kind](const orca::PresetKindComparison& one) { return one.kind == kind; });
        REQUIRE(found != diff.kinds.end());
        return *found;
    };

    SECTION("the dialog opens with the presets the app has selected, a row for every kind")
    {
        const orca::PresetComparison diff = orca::compare_presets({}, {}, false);
        INFO(diff.message);
        REQUIRE(diff.status == orca::SceneStatus::success);
        REQUIRE(diff.kinds.size() == 3);
        // create_presets_sizer(): the printer, filament and process rows.
        CHECK(diff.kinds[0].kind == orca::PresetKind::printer);
        CHECK(diff.kinds[1].kind == orca::PresetKind::filament);
        CHECK(diff.kinds[2].kind == orca::PresetKind::print);
        for (const orca::PresetKindComparison& kind : diff.kinds) {
            CHECK(kind.left == kind.right);
            CHECK(kind.changes.empty());
            CHECK(kind.problem.empty());
        }
        CHECK(diff.kinds[0].left == printer);
        CHECK(diff.kinds[2].left == standard);
        // The combo box marks the preset it selects.
        const orca::PresetKindComparison prints = diff.kinds[2];
        const auto selected = std::find_if(prints.left_presets.begin(), prints.left_presets.end(),
                                           [](const orca::PresetItem& item) { return item.selected; });
        REQUIRE(selected != prints.left_presets.end());
        CHECK(selected->name == standard);
    }

    SECTION("the settings two process presets differ in carry both values")
    {
        const orca::PresetComparison compared = orca::compare_presets({printer, standard, {}}, {printer, fine, {}}, false);
        INFO(compared.message);
        REQUIRE(compared.status == orca::SceneStatus::success);
        const orca::PresetKindComparison diff = row(compared, orca::PresetKind::print);
        CHECK(diff.left == standard);
        CHECK(diff.right == fine);
        REQUIRE_FALSE(diff.changes.empty());
        CHECK(row(compared, orca::PresetKind::printer).changes.empty());

        const auto height = std::find_if(diff.changes.begin(), diff.changes.end(),
                                         [](const orca::PresetChange& change) { return change.id == "layer_height"; });
        REQUIRE(height != diff.changes.end());
        // The values of the two presets, in the order they were asked for.
        REQUIRE_FALSE(height->old_value.empty());
        REQUIRE_FALSE(height->new_value.empty());
        // A value crosses the boundary as a text with the value as its argument.
        REQUIRE_FALSE(height->old_value.front().args.empty());
        CHECK(height->old_value.front().args.front() == "0.2");
        REQUIRE_FALSE(height->new_value.front().args.empty());
        CHECK(height->new_value.front().args.front() == "0.12");
        // Where the setting sits, as the dialog groups its rows.
        REQUIRE_FALSE(height->category.empty());
        CHECK(height->category.front().msgid == "Quality");
    }

    SECTION("a combo box that does not list a preset selects its first one")
    {
        const orca::PresetComparison compared = orca::compare_presets({}, {printer, "no such preset", {}}, false);
        REQUIRE(compared.status == orca::SceneStatus::success);
        const orca::PresetKindComparison diff = row(compared, orca::PresetKind::print);
        REQUIRE_FALSE(diff.right_presets.empty());
        CHECK(diff.right == diff.right_presets.front().name);
        CHECK(diff.right_presets.front().selected);
    }

    SECTION("the incompatible presets are listed on request")
    {
        const orca::PresetComparison compatible = orca::compare_presets({}, {}, false);
        const orca::PresetComparison all = orca::compare_presets({}, {}, true);
        REQUIRE(all.status == orca::SceneStatus::success);
        CHECK(row(all, orca::PresetKind::print).left_presets.size() > row(compatible, orca::PresetKind::print).left_presets.size());
        CHECK(row(all, orca::PresetKind::filament).left_presets.size() > row(compatible, orca::PresetKind::filament).left_presets.size());
        // Not the printers, which the dialog lists the same either way.
        CHECK(row(all, orca::PresetKind::printer).left_presets.size() == row(compatible, orca::PresetKind::printer).left_presets.size());
    }

    SECTION("the dialog tells which preset the app edits, and whether it was modified")
    {
        REQUIRE(orca::change_setting(orca::PresetKind::print, "Quality", "layer_height", "0.16", {}).dirty);
        const orca::PresetComparison compared = orca::compare_presets({}, {}, false);
        const orca::PresetKindComparison diff = row(compared, orca::PresetKind::print);
        CHECK(diff.edited == standard);
        CHECK(diff.edited_dirty);
        // The saved values are compared, not the unsaved ones.
        CHECK(diff.changes.empty());
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    }
}

TEST_CASE("The diff dialog transfers the chosen values from the left preset to the right one", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    const std::string fine = "0.12mm Detail @Creality K2 Plus 0.4 nozzle";
    const auto print = orca::PresetKind::print;
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);

    const auto value = [print](const std::string& id) {
        const orca::PresetSettings settings = orca::describe_settings(print, "Quality", {});
        REQUIRE(settings.status == orca::SceneStatus::success);
        const auto found = std::find_if(settings.settings.begin(), settings.settings.end(),
                                        [&id](const orca::SettingState& state) { return state.id == id; });
        REQUIRE(found != settings.settings.end());
        return found->value;
    };

    SECTION("into the preset the app edits")
    {
        const orca::PresetState state = orca::transfer_preset_options(print, fine, standard, {"layer_height"});
        INFO(state.message);
        REQUIRE(state.status == orca::SceneStatus::success);
        CHECK(state.selection.process == standard);
        CHECK(value("layer_height") == "0.12");
        const orca::PresetSettings settings = orca::describe_settings(print, "Quality", {});
        CHECK(settings.preset == standard);
        CHECK(settings.dirty);
        // Only the chosen setting moved: it is the one unsaved change.
        const orca::PresetState leaving = orca::select_preset(orca::PresetChoice::process, fine);
        REQUIRE(leaving.asks_unsaved_changes);
        REQUIRE(leaving.unsaved_changes.size() == 1);
        CHECK(leaving.unsaved_changes.front().id == "layer_height");
    }

    SECTION("into another preset, which the app selects with the values as unsaved changes")
    {
        const orca::PresetState state = orca::transfer_preset_options(print, standard, fine, {"layer_height"});
        INFO(state.message);
        REQUIRE(state.status == orca::SceneStatus::success);
        CHECK(state.selection.process == fine);
        const orca::PresetSettings settings = orca::describe_settings(print, "Quality", {});
        CHECK(settings.preset == fine);
        CHECK(settings.dirty);
        CHECK(value("layer_height") == "0.2");
    }

    SECTION("not away from a preset with unsaved changes")
    {
        REQUIRE(orca::change_setting(print, "Quality", "layer_height", "0.16", {}).dirty);
        const orca::PresetState state = orca::transfer_preset_options(print, standard, fine, {"layer_height"});
        CHECK(state.status != orca::SceneStatus::success);
        CHECK(state.message == "You can only transfer to current active profile because it has been modified.");
        CHECK(value("layer_height") == "0.16");
    }

    // The test leaves the profiles as it found them.
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
}

TEST_CASE("The search catalogue holds every setting of the preset tabs", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);

    const orca::SearchCatalog catalog = orca::search_catalog();
    INFO(catalog.message);
    REQUIRE(catalog.status == orca::SceneStatus::success);
    // The process tab alone shows a few hundred settings.
    CHECK(catalog.options.size() > 300);

    const auto find = [&catalog](const std::string& key) {
        return std::find_if(catalog.options.begin(), catalog.options.end(),
                            [&key](const orca::SearchOption& option) { return option.key == key; });
    };

    const auto walls = find("wall_loops");
    REQUIRE(walls != catalog.options.end());
    CHECK(walls->kind == orca::PresetKind::print);
    REQUIRE_FALSE(walls->page.empty());
    CHECK(walls->page.front().msgid == "Strength");
    REQUIRE_FALSE(walls->group.empty());
    CHECK(walls->group.front().msgid == "Walls");
    REQUIRE_FALSE(walls->label.empty());
    CHECK(walls->label.front().msgid == "Wall loops");
    CHECK(walls->mode == orca::SettingsMode::simple);

    // Every tab is in the catalogue, and a setting of the printer keeps the
    // index its field is shown under.
    CHECK(find("filament_type") != catalog.options.end());
    CHECK(find("filament_type")->kind == orca::PresetKind::filament);
    const auto nozzle = find("nozzle_diameter");
    REQUIRE(nozzle != catalog.options.end());
    CHECK(nozzle->kind == orca::PresetKind::printer);
    CHECK(nozzle->id == "nozzle_diameter#0");
}

TEST_CASE("The G-code editor lists the placeholders the desktop dialog lists", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto printer = orca::PresetKind::printer;
    const std::string gcode_page = "Machine G-code";

    SECTION("the printer's custom G-codes offer the dialog, the other fields do not")
    {
        const orca::PresetSettings settings = orca::describe_settings(printer, gcode_page, {});
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        std::map<std::string, bool> editable;
        for (const orca::SettingsPage& page : settings.pages)
            for (const orca::SettingsGroup& group : page.groups)
                for (const orca::SettingsLine& line : group.lines)
                    for (const orca::SettingsLineOption& option : line.options)
                        editable[option.id] = option.edit_custom_gcode;
        CHECK(editable.at("machine_start_gcode"));
        CHECK(editable.at("change_filament_gcode"));
        CHECK(editable.at("template_custom_gcode"));
        CHECK_FALSE(editable.at("printer_notes"));
        CHECK_FALSE(editable.at("printable_height"));
    }

    SECTION("the groups come in the dialog's order, with the placeholders of the G-code expanded")
    {
        const orca::GcodePlaceholders placeholders = orca::describe_gcode_placeholders(printer, "change_filament_gcode");
        INFO(placeholders.message);
        REQUIRE(placeholders.status == orca::SceneStatus::success);
        const std::vector<orca::GcodePlaceholder>& nodes = placeholders.placeholders;

        std::vector<std::string> groups;
        for (const orca::GcodePlaceholder& node : nodes)
            if (node.parent < 0) {
                REQUIRE_FALSE(node.label.empty());
                groups.push_back(node.label.front().msgid);
            }
        CHECK(groups == std::vector<std::string>{"[Global] Slicing State", "Slicing State", "Print Statistics", "Objects Info", "Dimensions",
                                                 "Temperatures", "Timestamps", "Specific for %1%", "Presets"});

        const auto index_of = [&nodes](const std::function<bool(const orca::GcodePlaceholder&)>& match) {
            const auto found = std::find_if(nodes.begin(), nodes.end(), match);
            REQUIRE(found != nodes.end());
            return std::int32_t(found - nodes.begin());
        };
        const auto named = [](const std::string& msgid) {
            return [msgid](const orca::GcodePlaceholder& node) { return !node.label.empty() && node.label.front().msgid == msgid; };
        };
        const auto param = [](const std::string& key, const std::int32_t parent) {
            return [key, parent](const orca::GcodePlaceholder& node) { return node.key == key && node.parent == parent; };
        };

        // Specific for change_filament_gcode, without the placeholder the
        // parser only zeroes (fan_speed is coNone).
        const std::int32_t specific = index_of(named("Specific for %1%"));
        CHECK(nodes[specific].expanded);
        CHECK(nodes[specific].label.front().args == std::vector<std::string>{"change_filament_gcode"});
        const orca::GcodePlaceholder& next_extruder = nodes[index_of(param("next_extruder", specific))];
        CHECK(next_extruder.type == orca::GcodePlaceholderType::scalar);
        CHECK(next_extruder.text == "next_extruder");
        CHECK(next_extruder.icon == "custom-gcode_single");
        CHECK(std::none_of(nodes.begin(), nodes.end(), [](const orca::GcodePlaceholder& node) { return node.key == "fan_speed"; }));

        // [Global] Slicing State > Read Only > zhop
        const std::int32_t global = index_of(named("[Global] Slicing State"));
        CHECK_FALSE(nodes[global].expanded);
        const std::int32_t read_only = index_of(named("Read Only"));
        CHECK(nodes[read_only].parent == global);
        CHECK(nodes[read_only].icon == "lock_closed");
        index_of(param("zhop", read_only));

        // A vector placeholder is written with its brackets.
        const std::int32_t temperatures = index_of(named("Temperatures"));
        const orca::GcodePlaceholder& bed = nodes[index_of(param("bed_temperature", temperatures))];
        CHECK(bed.type == orca::GcodePlaceholderType::vector);
        CHECK(bed.text == "bed_temperature[]");

        // Presets: a subgroup per preset tab, and in it a subgroup per page.
        const std::int32_t presets = index_of(named("Presets"));
        const std::int32_t print_settings = index_of(named("Print settings"));
        const std::int32_t printer_settings = index_of(named("Printer settings"));
        CHECK(nodes[print_settings].parent == presets);
        CHECK(nodes[index_of(named("Filament settings"))].parent == presets);
        CHECK(nodes[printer_settings].parent == presets);
        const std::int32_t strength = index_of([print_settings](const orca::GcodePlaceholder& node) {
            return node.parent == print_settings && !node.label.empty() && node.label.front().msgid == "Strength";
        });
        CHECK(nodes[index_of(param("wall_loops", strength))].type == orca::GcodePlaceholderType::scalar);
        const std::int32_t machine_gcode = index_of([printer_settings](const orca::GcodePlaceholder& node) {
            return node.parent == printer_settings && !node.label.empty() && node.label.front().msgid == "Machine G-code";
        });
        CHECK(nodes[machine_gcode].icon == "custom-gcode_gcode");
        index_of(param("machine_start_gcode", machine_gcode));
        // The extruder page shows nozzle_diameter#0, which is no key of the
        // config, so the setting is listed under the tab itself.
        const orca::GcodePlaceholder& nozzle = nodes[index_of(param("nozzle_diameter", printer_settings))];
        CHECK(nozzle.text == "nozzle_diameter[]");
        // The other placeholders of the presets follow the three tabs.
        CHECK(index_of(param("print_preset", presets)) > printer_settings);
    }

    SECTION("a placeholder is described by its definition")
    {
        const orca::GcodePlaceholderInfo layer_z = orca::describe_gcode_placeholder("layer_z", false);
        REQUIRE(layer_z.label.size() == 1);
        CHECK(layer_z.label.front().msgid == "Layer Z");
        CHECK(layer_z.type == "float");
        REQUIRE(layer_z.description.size() == 1);
        CHECK(layer_z.description.front().msgid == "Height of the current layer above the print bed, measured to the top of the layer.");

        const orca::GcodePlaceholderInfo nozzle = orca::describe_gcode_placeholder("nozzle_diameter", true);
        CHECK(nozzle.type == "float[]");
        CHECK_FALSE(nozzle.undefined);

        CHECK(orca::describe_gcode_placeholder("no_such_placeholder", false).undefined);
    }

    SECTION("the dialog opens with the tab's G-code, and OK writes it without the field's checks")
    {
        const orca::GcodePlaceholders placeholders = orca::describe_gcode_placeholders(printer, "machine_start_gcode");
        REQUIRE(placeholders.status == orca::SceneStatus::success);
        const orca::PresetSettings saved = orca::describe_settings(printer, gcode_page, {});
        const auto value = [](const orca::PresetSettings& settings, const std::string& id) {
            const auto state = std::find_if(settings.settings.begin(), settings.settings.end(),
                                            [&id](const orca::SettingState& candidate) { return candidate.id == id; });
            REQUIRE(state != settings.settings.end());
            return state->value;
        };
        CHECK(placeholders.value == value(saved, "machine_start_gcode"));

        const std::string edited = ";_GP_LAST_LINE_M73_PLACEHOLDER\nG28\nM190 S[bed_temperature_initial_layer_single]\n";
        const orca::PresetSettings changed = orca::edit_custom_gcode(printer, gcode_page, "machine_start_gcode", edited, {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(value(changed, "machine_start_gcode") == edited);
        CHECK(changed.dirty);
        // Tab::edit_custom_gcode() does not validate the G-code as the field does.
        CHECK(changed.notices.empty());
        CHECK_FALSE(orca::reset_settings(printer, gcode_page, {}, {}).dirty);
    }

    SECTION("a filament's G-code is its first value")
    {
        const orca::GcodePlaceholders placeholders = orca::describe_gcode_placeholders(orca::PresetKind::filament, "filament_start_gcode");
        REQUIRE(placeholders.status == orca::SceneStatus::success);
        const orca::PresetSettings changed = orca::edit_custom_gcode(orca::PresetKind::filament, "Advanced", "filament_start_gcode", "; start\n", {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(changed.dirty);
        CHECK_FALSE(orca::reset_settings(orca::PresetKind::filament, "Advanced", {}, {}).dirty);
    }
}

TEST_CASE("The plate the 3D view draws follows the shape the dialog sets", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, k2_plus_profiles().filament).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, k2_plus_profiles().process).status == orca::SceneStatus::success);

    REQUIRE(orca::set_bed_shape(orca::BedShapeKind::rectangle, 200.0, 180.0, 0.0, 0.0, 0.0, {}, {}, {}, {}).status == orca::SceneStatus::success);
    CHECK(orca::describe_bed_shape().size_x == Catch::Approx(200.0));

    // The app asks for the presets before it describes the plate again
    // (SetBedShapeUseCase), which must not drop the unsaved shape.
    CHECK(orca::describe_presets().status == orca::SceneStatus::success);
    CHECK(orca::describe_bed_shape().size_x == Catch::Approx(200.0));

    const orca::PlateDescription plate = orca::describe_plate(k2_plus_profiles(), (fs::path(device_dir) / "tmp" / "shape").string());
    INFO(plate.message);
    REQUIRE(plate.status == orca::SceneStatus::success);
    double max_x = 0.0;
    double max_y = 0.0;
    for (std::size_t i = 0; i + 1 < plate.printable_area.size(); i += 2) {
        max_x = std::max(max_x, plate.printable_area[i]);
        max_y = std::max(max_y, plate.printable_area[i + 1]);
    }
    CHECK(max_x == Catch::Approx(200.0));
    CHECK(max_y == Catch::Approx(180.0));
    CHECK(orca::describe_bed_shape().size_x == Catch::Approx(200.0));

    // The Reset Options button of the tab, so the next test starts with the
    // printer as it is installed.
    REQUIRE(orca::reset_settings(orca::PresetKind::printer, {}, {}, {}, {}).status == orca::SceneStatus::success);
    CHECK(orca::describe_bed_shape().size_x == Catch::Approx(350.0));
}

TEST_CASE("The shape of the plate is described and set as its dialog does", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);

    SECTION("a rectangular plate is described by its size and origin")
    {
        const orca::BedShapeState shape = orca::describe_bed_shape();
        INFO(shape.message);
        REQUIRE(shape.status == orca::SceneStatus::success);
        CHECK(shape.kind == orca::BedShapeKind::rectangle);
        CHECK(shape.size_x == Catch::Approx(350.0));
        CHECK(shape.size_y == Catch::Approx(350.0));
        CHECK(shape.origin_x == Catch::Approx(0.0));
        CHECK(shape.origin_y == Catch::Approx(0.0));
        CHECK(shape.points.size() == 8);
    }

    SECTION("a size of its own reaches the printer preset")
    {
        const orca::PresetSettings changed = orca::set_bed_shape(orca::BedShapeKind::rectangle, 200.0, 180.0, 10.0, 0.0, 0.0, {}, {}, {}, {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        CHECK(changed.kind == orca::PresetKind::printer);
        // The preset now differs from the installed one.
        CHECK(changed.dirty);

        const orca::BedShapeState shape = orca::describe_bed_shape();
        REQUIRE(shape.status == orca::SceneStatus::success);
        CHECK(shape.kind == orca::BedShapeKind::rectangle);
        CHECK(shape.size_x == Catch::Approx(200.0));
        CHECK(shape.size_y == Catch::Approx(180.0));
        // BedShapePanel::update_shape() moves the rectangle by the origin.
        CHECK(shape.origin_x == Catch::Approx(10.0));
        CHECK(shape.origin_y == Catch::Approx(0.0));
    }

    SECTION("a round plate is described by its diameter")
    {
        const orca::PresetSettings changed = orca::set_bed_shape(orca::BedShapeKind::circle, 0.0, 0.0, 0.0, 0.0, 250.0, {}, {}, {}, {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);

        const orca::BedShapeState shape = orca::describe_bed_shape();
        REQUIRE(shape.status == orca::SceneStatus::success);
        CHECK(shape.kind == orca::BedShapeKind::circle);
        CHECK(shape.diameter == Catch::Approx(250.0).margin(0.5));
        // BedShapePanel::update_shape() draws a circle as 72 edges.
        CHECK(shape.points.size() == 144);
    }

    SECTION("a shape without a size is refused")
    {
        const orca::PresetSettings changed = orca::set_bed_shape(orca::BedShapeKind::rectangle, 0.0, 0.0, 0.0, 0.0, 0.0, {}, {}, {}, {});
        CHECK(changed.status != orca::SceneStatus::success);
    }

    SECTION("a custom shape comes from an STL file, and the dialog draws its grid")
    {
        // A box 120 x 80 mm, as an ASCII STL of its twelve triangles.
        const double v[8][3] = {{120, 80, 0}, {120, 0, 0}, {0, 0, 0}, {0, 80, 0}, {120, 80, 10}, {0, 80, 10}, {0, 0, 10}, {120, 0, 10}};
        const int f[12][3] = {{0, 1, 2}, {0, 2, 3}, {4, 5, 6}, {4, 6, 7}, {0, 4, 7}, {0, 7, 1},
                              {1, 7, 6}, {1, 6, 2}, {2, 6, 5}, {2, 5, 3}, {4, 0, 3}, {4, 3, 5}};
        std::ostringstream stl;
        stl << "solid box\n";
        for (const auto& face : f) {
            stl << "facet normal 0 0 0\nouter loop\n";
            for (const int index : face) {
                stl << "vertex " << v[index][0] << ' ' << v[index][1] << ' ' << v[index][2] << '\n';
            }
            stl << "endloop\nendfacet\n";
        }
        stl << "endsolid box\n";
        const std::string path = device_dir + "/tmp/import/bed-box.stl";
        fs::create_directories(fs::path(path).parent_path());
        std::ofstream(path) << stl.str();

        const orca::BedShapeState loaded = orca::load_bed_shape(path);
        INFO(loaded.message);
        REQUIRE(loaded.status == orca::SceneStatus::success);
        REQUIRE(loaded.points.size() == 8);
        // A file of another type is refused with Orca's message.
        CHECK(orca::load_bed_shape(device_dir + "/data/20mm_cube.obj").message == "Invalid file format.");

        const orca::PresetSettings changed = orca::set_bed_shape(orca::BedShapeKind::custom, 0.0, 0.0, 0.0, 0.0, 0.0, loaded.points, {}, {}, {});
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        const orca::BedShapeState shape = orca::describe_bed_shape();
        CHECK(shape.size_x == Catch::Approx(120.0));
        CHECK(shape.size_y == Catch::Approx(80.0));

        // Bed_2D: a grid of 10 mm, a bold line every five, clipped to the box:
        // 13 vertical and 9 horizontal lines, of which x 0, 50, 100 and y 0, 50 are bold.
        const std::vector<double> grid = orca::bed_preview_grid(loaded.points);
        REQUIRE(!grid.empty());
        CHECK(grid[0] == 10.0);
        CHECK(static_cast<int>(grid[1]) == 17);
    }

    // Every section leaves the printer as it is installed.
    REQUIRE(orca::reset_settings(orca::PresetKind::printer, {}, {}, {}, {}).status == orca::SceneStatus::success);
}

TEST_CASE("The settings of a height range sit on the ones of its object and always hold a layer height", "[Adapter][Settings]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, "0.20mm Standard @Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    const auto layer = orca::PresetKind::layer;
    const std::string frequent = "Frequent";

    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(),
                                        [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    const auto model_settings = [](const std::vector<std::pair<std::string, std::string>>& overrides) {
        orca::ModelSettings settings;
        for (const auto& [key, value] : overrides) {
            settings.keys.push_back(key);
            settings.values.push_back(value);
        }
        return settings;
    };
    const auto overridden = [](const orca::ModelSettings& settings, const std::string& key) {
        const auto found = std::find(settings.keys.begin(), settings.keys.end(), key);
        return found == settings.keys.end() ? std::string("<unset>") : settings.values[std::size_t(found - settings.keys.begin())];
    };

    SECTION("a range that carries no layer height takes the one of its object")
    {
        // TabPrintLayer::notify_changed(): the range is given the layer height
        // the object prints with, which is what the app keeps with it.
        orca::ModelSettingsRequest request;
        request.settings = {orca::ModelSettings{}};
        request.parent = model_settings({{"layer_height", "0.28"}});

        const orca::PresetSettings settings = orca::describe_settings(layer, frequent, {}, request);
        INFO(settings.message);
        REQUIRE(settings.status == orca::SceneStatus::success);
        CHECK(settings.kind == layer);
        REQUIRE_FALSE(settings.model_settings.empty());
        CHECK(overridden(settings.model_settings.front(), "layer_height") == "0.28");
        CHECK(setting(settings, "layer_height").value == "0.28");
        // A range whose height is the one of the object changes nothing, so the
        // desktop app does not mark it (TabPrintLayer::update_custom_dirty).
        CHECK_FALSE(setting(settings, "layer_height").modified);
    }

    SECTION("a layer height of its own is an override of the range")
    {
        orca::ModelSettingsRequest request;
        request.settings = {model_settings({{"layer_height", "0.2"}})};

        const orca::PresetSettings changed = orca::change_setting(layer, frequent, "layer_height", "0.1", {}, request);
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        REQUIRE_FALSE(changed.model_settings.empty());
        CHECK(overridden(changed.model_settings.front(), "layer_height") == "0.1");
        CHECK(setting(changed, "layer_height").modified);
    }

    SECTION("a reset of the range keeps a layer height, the one of its object")
    {
        // TabPrintModel::reset_model_config() erases every setting of the range;
        // TabPrintLayer::update_custom_dirty() gives the layer height back, which
        // the slicer reads of every range (generate_object_layers()).
        orca::ModelSettingsRequest request;
        request.settings = {model_settings({{"layer_height", "0.1"}, {"wall_loops", "5"}})};
        request.parent = model_settings({{"layer_height", "0.28"}});

        const orca::PresetSettings reset = orca::reset_settings(layer, frequent, {}, {}, request);
        INFO(reset.message);
        REQUIRE(reset.status == orca::SceneStatus::success);
        REQUIRE_FALSE(reset.model_settings.empty());
        CHECK(overridden(reset.model_settings.front(), "layer_height") == "0.28");
        CHECK(overridden(reset.model_settings.front(), "wall_loops") == "<unset>");
    }

    SECTION("a new range starts with the layer height of its object, or of the process, and the object's filament")
    {
        // ObjectList::get_default_layer_config()
        const orca::PastedSettings own = orca::default_layer_config(model_settings({{"layer_height", "0.12"}, {"extruder", "2"}}));
        INFO(own.message);
        REQUIRE(own.status == orca::SceneStatus::success);
        CHECK(overridden(own.settings, "layer_height") == "0.12");
        CHECK(overridden(own.settings, "extruder") == "0");

        const orca::PastedSettings process = orca::default_layer_config({});
        REQUIRE(process.status == orca::SceneStatus::success);
        CHECK(overridden(process.settings, "layer_height") == "0.2");
        CHECK(process.settings.keys.size() == 2);
    }
}

TEST_CASE("The filament tab offers the extruder variants of a printer that has several", "[Adapter][Settings]")
{
    require_engine();
    // A dual-nozzle printer: its filaments carry more than one extruder
    // variant, which is when the desktop shows Tab::m_variant_combo.
    const orca::PresetState added = orca::apply_setup({"Creality K2 Plus", "Bambu Lab H2D"}, {"Generic PLA @K2 Plus-all"});
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);

    // The tab opens on the page it showed last, which another test may have
    // left on one without variant options, such as Dependencies; there the
    // desktop hides the combo (Tab::update_variant_sizer_visibility()).
    const orca::PresetSettings filament = orca::describe_settings(orca::PresetKind::filament, "Filament", {});
    INFO(filament.message + " | filament " + filament.preset);
    REQUIRE(filament.status == orca::SceneStatus::success);
    INFO("variants: " + std::to_string(filament.variants.size()));
    REQUIRE(filament.variants.size() > 1);
    CHECK(filament.variant == 0);
    // generate_extruder_options(): "<drive> <nozzle flow tag>".
    CHECK(filament.variants.front() == "Direct Drive SF");

    const orca::PresetSettings switched =
        orca::set_settings_variant(orca::PresetKind::filament, filament.active_page, 1, {});
    INFO(switched.message);
    REQUIRE(switched.status == orca::SceneStatus::success);
    CHECK(switched.variant == 1);
    CHECK(switched.variants == filament.variants);

    // The tab keeps the variant until it is switched back.
    const orca::PresetSettings again = orca::describe_settings(orca::PresetKind::filament, {}, {});
    CHECK(again.variant == 1);
    CHECK(orca::set_settings_variant(orca::PresetKind::filament, filament.active_page, 0, {}).variant == 0);

    // Back to the printer the other tests work with.
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}

namespace {

void write_text(const std::string& path, const std::string& text)
{
    fs::create_directories(fs::path(path).parent_path());
    std::ofstream out(path, std::ios::binary | std::ios::trunc);
    out << text;
}

// A cube as an OBJ file, from its_make_cube(), with its corner at the origin.
std::string cube_obj(const double size)
{
    std::ostringstream obj;
    const double s = size;
    const double vertices[8][3] = {{s, s, 0}, {s, 0, 0}, {0, 0, 0}, {0, s, 0}, {s, s, s}, {0, s, s}, {0, 0, s}, {s, 0, s}};
    const int faces[12][3] = {{0, 1, 2}, {0, 2, 3}, {4, 5, 6}, {4, 6, 7}, {0, 4, 7}, {0, 7, 1},
                              {1, 7, 6}, {1, 6, 2}, {2, 6, 5}, {2, 5, 3}, {4, 0, 3}, {4, 3, 5}};
    for (const auto& vertex : vertices) {
        obj << "v " << vertex[0] << ' ' << vertex[1] << ' ' << vertex[2] << '\n';
    }
    for (const auto& face : faces) {
        obj << "f " << face[0] + 1 << ' ' << face[1] + 1 << ' ' << face[2] + 1 << '\n';
    }
    return obj.str();
}

// A cube of size mm with its corner at (x, y, z), as a part of a model
// exported file by file stands where it stood in the model.
std::string cube_obj_at(const double size, const double x, const double y, const double z)
{
    std::ostringstream obj;
    std::istringstream lines(cube_obj(size));
    for (std::string line; std::getline(lines, line);) {
        if (line.rfind("v ", 0) == 0) {
            std::istringstream values(line.substr(2));
            double vx = 0.0, vy = 0.0, vz = 0.0;
            values >> vx >> vy >> vz;
            obj << "v " << vx + x << ' ' << vy + y << ' ' << vz + z << '\n';
        } else {
            obj << line << '\n';
        }
    }
    return obj.str();
}

// Two 10 mm cubes as AMF objects, the second one lifted 20 mm by the
// constellation, as a file that stacks objects at several heights holds them.
std::string stacked_cubes_amf()
{
    const double s = 10;
    const double vertices[8][3] = {{s, s, 0}, {s, 0, 0}, {0, 0, 0}, {0, s, 0}, {s, s, s}, {0, s, s}, {0, 0, s}, {s, 0, s}};
    const int faces[12][3] = {{0, 1, 2}, {0, 2, 3}, {4, 5, 6}, {4, 6, 7}, {0, 4, 7}, {0, 7, 1},
                              {1, 7, 6}, {1, 6, 2}, {2, 6, 5}, {2, 5, 3}, {4, 0, 3}, {4, 3, 5}};
    std::ostringstream amf;
    amf << "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<amf unit=\"millimeter\">\n";
    for (int object = 0; object < 2; ++object) {
        amf << "<object id=\"" << object << "\"><mesh><vertices>\n";
        for (const auto& vertex : vertices) {
            amf << "<vertex><coordinates><x>" << vertex[0] << "</x><y>" << vertex[1] << "</y><z>" << vertex[2]
                << "</z></coordinates></vertex>\n";
        }
        amf << "</vertices><volume>\n";
        for (const auto& face : faces) {
            amf << "<triangle><v1>" << face[0] << "</v1><v2>" << face[1] << "</v2><v3>" << face[2] << "</v3></triangle>\n";
        }
        amf << "</volume></mesh></object>\n";
    }
    amf << "<constellation id=\"1\">\n"
        << "<instance objectid=\"0\"><deltax>0</deltax><deltay>0</deltay><deltaz>0</deltaz></instance>\n"
        << "<instance objectid=\"1\"><deltax>0</deltax><deltay>0</deltay><deltaz>20</deltaz></instance>\n"
        << "</constellation>\n</amf>\n";
    return amf.str();
}

// A STEP file with two bodies, each a shape of its own: a 20 mm box, and a
// 10 mm box beside it that reaches 5 mm lower.
void write_two_box_step(const std::string& path)
{
    fs::create_directories(fs::path(path).parent_path());
    STEPControl_Writer writer;
    writer.Transfer(BRepPrimAPI_MakeBox(gp_Pnt(0, 0, 0), 20, 20, 20).Shape(), STEPControl_AsIs);
    writer.Transfer(BRepPrimAPI_MakeBox(gp_Pnt(30, 0, -5), 10, 10, 10).Shape(), STEPControl_AsIs);
    REQUIRE(writer.Write(path.c_str()) == IFSelect_RetDone);
}

// An imported object as the app keeps it on the plate.
orca::PlateObject plate_object_of(const orca::ImportedObject& imported)
{
    orca::PlateObject object;
    object.model_path = imported.model_path;
    object.matrix = imported.matrix;
    object.settings = imported.settings;
    object.volume_settings = imported.volume_settings;
    object.name = imported.name;
    object.volume_name = imported.volume_name;
    object.painted = imported.painted;
    object.volume_from_inches = imported.volume_from_inches;
    object.volume_from_meters = imported.volume_from_meters;
    object.volume_input_file = imported.volume_input_file;
    object.layer_ranges = imported.layer_ranges;
    object.cut_id = imported.cut_id;
    object.volume_cut_info = imported.volume_cut_info;
    object.volume_emboss = imported.volume_emboss;
    object.volume_origin = imported.volume_origin;
    object.volume_mesh_errors = imported.volume_mesh_errors;
    object.origin_translation = imported.origin_translation;
    for (const orca::ImportedPart& part : imported.parts) {
        orca::ObjectPart& added = object.parts.emplace_back();
        added.model_path = part.model_path;
        added.name = part.name;
        added.type = part.type;
        added.matrix = part.matrix;
        added.settings = part.settings;
        added.painted = part.painted;
        added.from_inches = part.from_inches;
        added.from_meters = part.from_meters;
        added.input_file = part.input_file;
        added.cut_info = part.cut_info;
        added.emboss = part.emboss;
        added.origin = part.origin;
        added.mesh_errors = part.mesh_errors;
    }
    for (std::size_t index = 0; index < imported.instances.size(); ++index) {
        orca::ObjectPlacement& instance = object.instances.emplace_back();
        instance.matrix.assign(imported.instances[index].instance_matrix.begin(), imported.instances[index].instance_matrix.end());
        instance.auto_drop = index < imported.auto_drops.size() ? bool(imported.auto_drops[index]) : true;
        instance.printable = index < imported.printables.size() ? bool(imported.printables[index]) : true;
    }
    return object;
}

// An OBJ of two separate 10 mm cubes side by side: one mesh of two shells.
std::string two_cube_obj()
{
    std::ostringstream obj;
    const double s = 10;
    const double vertices[8][3] = {{s, s, 0}, {s, 0, 0}, {0, 0, 0}, {0, s, 0}, {s, s, s}, {0, s, s}, {0, 0, s}, {s, 0, s}};
    const int faces[12][3] = {{0, 1, 2}, {0, 2, 3}, {4, 5, 6}, {4, 6, 7}, {0, 4, 7}, {0, 7, 1},
                              {1, 7, 6}, {1, 6, 2}, {2, 6, 5}, {2, 5, 3}, {4, 0, 3}, {4, 3, 5}};
    for (int cube = 0; cube < 2; ++cube) {
        for (const auto& vertex : vertices) {
            obj << "v " << vertex[0] + cube * 20 << ' ' << vertex[1] << ' ' << vertex[2] << '\n';
        }
    }
    for (int cube = 0; cube < 2; ++cube) {
        for (const auto& face : faces) {
            obj << "f " << face[0] + 1 + cube * 8 << ' ' << face[1] + 1 + cube * 8 << ' ' << face[2] + 1 + cube * 8 << '\n';
        }
    }
    return obj.str();
}

std::string import_prefix(const std::string& name)
{
    const fs::path directory = fs::path(device_dir) / "tmp" / "import";
    fs::create_directories(directory);
    return (directory / name).string();
}

}  // namespace

TEST_CASE("A model file of another type than STL is imported as the desktop app loads it", "[Adapter][Import]")
{
    require_engine();

    SECTION("an OBJ file")
    {
        const orca::ImportedModels imported =
            orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("obj"), {});
        INFO(imported.message);
        REQUIRE(imported.status == orca::SceneStatus::success);
        REQUIRE_FALSE(imported.has_question);
        REQUIRE(imported.objects.size() == 1);
        const orca::ImportedObject& object = imported.objects.front();
        // An object without a name of its own takes the file's.
        CHECK(object.name == "20mm_cube.obj");
        CHECK(object.parts.empty());
        CHECK(object.instances.front().size_x == Catch::Approx(20.0));
        CHECK(object.instances.front().size_z == Catch::Approx(20.0));
        // load_model_objects(): an object alone on the plate stands at its centre.
        CHECK(object.instances.front().instance_matrix[12] == Catch::Approx(175.0));
        CHECK(object.instances.front().instance_matrix[13] == Catch::Approx(175.0));
        CHECK(fs::exists(object.model_path));
        CHECK(fs::exists(object.mesh_path));

        // The object slices from the mesh the import wrote.
        const orca::SliceResult sliced = orca::slice("import-obj", {plate_object_of(object)}, output_path("import-obj.gcode"), {},
                                                     k2_plus_profiles(), {}, {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        CHECK(sliced.layer_count == 100);

        // The same file again goes to the empty cell nearest to the centre.
        const orca::ImportedModels again = orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(),
                                                              {plate_object_of(object)}, import_prefix("obj-again"), {});
        INFO(again.message);
        REQUIRE(again.objects.size() == 1);
        const auto& beside = again.objects.front().instances.front().instance_matrix;
        CHECK(std::hypot(beside[12] - 175.0, beside[13] - 175.0) >= 10.0);
    }

    SECTION("a Draco file, which the desktop app's handy models are")
    {
        const orca::ImportedModels imported = orca::import_model(device_dir + "/orca/resources/handy_models/OrcaCube_v2.drc",
                                                                 k2_plus_profiles(), {}, import_prefix("drc"), {});
        INFO(imported.message);
        REQUIRE(imported.status == orca::SceneStatus::success);
        REQUIRE(imported.objects.size() == 1);
        CHECK(imported.objects.front().instances.front().size_z > 0.0);
    }

    SECTION("an SVG file, extruded as the desktop app loads one")
    {
        const std::string svg = device_dir + "/tmp/import/square.svg";
        write_text(svg, "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"20mm\" height=\"20mm\" viewBox=\"0 0 20 20\">"
                        "<path d=\"M0 0 L20 0 L20 20 L0 20 Z\" fill=\"#000000\"/></svg>");
        const orca::ImportedModels imported = orca::import_model(svg, k2_plus_profiles(), {}, import_prefix("svg"), {});
        INFO(imported.message);
        REQUIRE(imported.status == orca::SceneStatus::success);
        REQUIRE(imported.objects.size() == 1);
        CHECK(imported.objects.front().instances.front().size_x > 0.0);
    }

    SECTION("a file that does not exist: its error, then that the load brought no geometry")
    {
        const orca::ImportedModels imported =
            orca::import_model(device_dir + "/data/missing.obj", k2_plus_profiles(), {}, import_prefix("missing"), {});
        CHECK(imported.status == orca::SceneStatus::success);
        CHECK(imported.objects.empty());
        REQUIRE(imported.notices.size() == 2);
        CHECK(imported.notices[0].id == "load_failed");
        CHECK(imported.notices[1].id == "no_geometry");
    }
}

TEST_CASE("A STEP file with several bodies becomes one object with a part for each further body", "[Adapter][Import]")
{
    require_engine();
    const std::string step = device_dir + "/tmp/import/two-boxes.step";
    write_two_box_step(step);

    // With "Show options when importing STEP file" on, as by default, the load
    // waits for StepMeshDialog with the app configuration's values, and the
    // dialog counts the triangles of the file it loaded.
    const orca::ImportedModels asked = orca::import_model(step, k2_plus_profiles(), {}, import_prefix("step-asked"), {});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.step_mesh);
    CHECK(asked.objects.empty());
    CHECK(asked.step_linear_deflection == Catch::Approx(0.003));
    CHECK(asked.step_angle_deflection == Catch::Approx(0.5));
    CHECK(orca::step_triangle_count(step, 0.003, 0.5) == 24);
    CHECK(orca::step_triangle_count(device_dir + "/tmp/import/other.step", 0.003, 0.5) == 0);

    // Its OK loads the file with the values it chose.
    orca::StepMeshChoice choice;
    choice.chosen = true;
    const orca::ImportedModels imported = orca::import_model(step, k2_plus_profiles(), {}, import_prefix("step"), {}, orca::ModelLoad::geometry, false, choice);
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    const orca::ImportedObject& object = imported.objects.front();
    // Step::mesh(): one object, a volume per body.
    REQUIRE(object.parts.size() == 1);
    CHECK(object.parts.front().type == orca::VolumeType::part);
    // ModelObject::facets_count(), which the object's info shows: both boxes.
    CHECK(object.instances.front().facet_count == 24);
    CHECK(fs::exists(object.parts.front().model_path));
    // Both bodies count: 40 mm wide, 25 mm high with the lower box.
    CHECK(object.instances.front().size_x == Catch::Approx(40.0));
    CHECK(object.instances.front().size_z == Catch::Approx(25.0));

    const orca::PlateObject on_plate = plate_object_of(object);
    const orca::SliceResult sliced =
        orca::slice("import-step", {on_plate}, output_path("import-step.gcode"), {}, k2_plus_profiles(), {}, {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);
    CHECK(sliced.layer_count == 125);

    // A lifted object drops until its lowest body, the part, touches the plate.
    const std::vector<double> placed(object.instances.front().instance_matrix.begin(), object.instances.front().instance_matrix.end());
    std::vector<double> lifted = placed;
    lifted[14] += 30.0;
    const orca::ModelInspection dropped =
        orca::place_model(on_plate, k2_plus_profiles(), placed, lifted, true, orca::Manipulation::move, {});
    INFO(dropped.message);
    REQUIRE(dropped.status == orca::SceneStatus::success);
    CHECK(dropped.instance_matrix[14] == Catch::Approx(placed[14]));

    // The faces it can lie on come from both bodies.
    const orca::FlatteningPlanes faces = orca::describe_flattening_planes(on_plate, k2_plus_profiles(), placed);
    INFO(faces.message);
    REQUIRE(faces.status == orca::SceneStatus::success);
    CHECK_FALSE(faces.planes.empty());
}

TEST_CASE("Objects a file stacks at several heights can be loaded as one object with parts", "[Adapter][Import]")
{
    require_engine();
    const std::string amf = device_dir + "/tmp/import/stacked.amf";
    write_text(amf, stacked_cubes_amf());

    // Plater::priv::load_files() asks before it loads anything.
    const orca::ImportedModels asked = orca::import_model(amf, k2_plus_profiles(), {}, import_prefix("amf"), {});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.has_question);
    CHECK(asked.question.id == "multipart_object");
    CHECK(asked.objects.empty());

    SECTION("yes: one object with a part")
    {
        const orca::ImportedModels merged =
            orca::import_model(amf, k2_plus_profiles(), {}, import_prefix("amf-yes"), {{"multipart_object", true}});
        INFO(merged.message);
        REQUIRE(merged.status == orca::SceneStatus::success);
        REQUIRE_FALSE(merged.has_question);
        REQUIRE(merged.objects.size() == 1);
        const orca::ImportedObject& object = merged.objects.front();
        // Model::convert_multipart_object() names the object after the file.
        CHECK(object.name == "stacked");
        // convert_multipart_object() names every volume after the object it was.
        CHECK(object.volume_name == "stacked.amf");
        CHECK(object.parts.front().name == "stacked.amf");
        CHECK(object.parts.size() == 1);
        // The two cubes keep their heights: 30 mm from the lower to the upper one.
        CHECK(object.instances.front().size_z == Catch::Approx(30.0));
        // The object has no place from the file, so it stands in the centre.
        CHECK(object.instances.size() == 1);
        CHECK(object.instances.front().instance_matrix[12] == Catch::Approx(175.0));
        CHECK(object.instances.front().instance_matrix[13] == Catch::Approx(175.0));
    }

    SECTION("no: two objects where the file puts them")
    {
        const orca::ImportedModels apart =
            orca::import_model(amf, k2_plus_profiles(), {}, import_prefix("amf-no"), {{"multipart_object", false}});
        INFO(apart.message);
        REQUIRE(apart.status == orca::SceneStatus::success);
        REQUIRE(apart.objects.size() == 2);
        // load_model_objects() keeps the instances of the file's constellation,
        // and the upper cube drops onto the plate. ModelObject::rotate() by the
        // preferred orientation centred each mesh around its instance, which
        // then stands half a cube high.
        for (const orca::ImportedObject& object : apart.objects) {
            CHECK(object.parts.empty());
            REQUIRE(object.instances.size() == 1);
            CHECK(object.instances.front().instance_matrix[12] == Catch::Approx(0.0));
            CHECK(object.instances.front().instance_matrix[13] == Catch::Approx(0.0));
            CHECK(object.instances.front().instance_matrix[14] == Catch::Approx(5.0));
            CHECK(object.instances.front().size_z == Catch::Approx(10.0));
        }
    }
}

TEST_CASE("Split to objects makes every body an object where it stood", "[Adapter][Edit]")
{
    require_engine();
    const std::string step = device_dir + "/tmp/import/split-boxes.step";
    write_two_box_step(step);
    orca::StepMeshChoice choice;
    choice.chosen = true;
    const orca::ImportedModels imported = orca::import_model(step, k2_plus_profiles(), {}, import_prefix("split-step"), {}, orca::ModelLoad::geometry, false, choice);
    REQUIRE(imported.objects.size() == 1);
    const std::vector<orca::PlateObject> plate = {plate_object_of(imported.objects.front())};

    // The lower box rests on the plate, so the bigger one floats once it is
    // an object of its own: Plater::priv::split_object() asks first.
    const orca::ImportedModels asked =
        orca::edit_object(plate, 0, orca::ObjectEdit::split_to_objects, -1, k2_plus_profiles(), import_prefix("split-asked"), {});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.has_question);
    CHECK(asked.question.id == "split_auto_drop");

    SECTION("keeping auto drop: both rest on the plate")
    {
        const orca::ImportedModels split = orca::edit_object(plate, 0, orca::ObjectEdit::split_to_objects, -1, k2_plus_profiles(),
                                                             import_prefix("split-drop"), {{"split_auto_drop", false}});
        INFO(split.message);
        REQUIRE(split.status == orca::SceneStatus::success);
        CHECK(split.appended);
        REQUIRE(split.objects.size() == 2);
        // ModelObject::split(): an object of one body is named after the body.
        CHECK(split.objects[0].name == imported.objects.front().volume_name);
        CHECK(split.objects[1].name == imported.objects.front().parts.front().name);
        for (const orca::ImportedObject& object : split.objects) {
            CHECK(object.parts.empty());
            const orca::ModelInspection& copy = object.instances.front();
            CHECK(copy.box_center[2] - copy.size_z / 2 == Catch::Approx(0.0).margin(1e-6));
            CHECK(object.auto_drops.front());
        }
    }

    SECTION("without auto drop: the bigger box stays where it was")
    {
        const orca::ImportedModels split = orca::edit_object(plate, 0, orca::ObjectEdit::split_to_objects, -1, k2_plus_profiles(),
                                                             import_prefix("split-keep"), {{"split_auto_drop", true}});
        REQUIRE(split.objects.size() == 2);
        double highest_bottom = 0.0;
        for (const orca::ImportedObject& object : split.objects) {
            const orca::ModelInspection& copy = object.instances.front();
            highest_bottom = std::max(highest_bottom, copy.box_center[2] - copy.size_z / 2);
            CHECK_FALSE(object.auto_drops.front());
        }
        CHECK(highest_bottom == Catch::Approx(5.0));
    }
}

TEST_CASE("The cut gizmo describes its plane and cuts the object with it", "[Adapter][Edit]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("cut.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> placement = matrix_of(cube);
    // A horizontal plane through the cube's axis at the height z.
    const auto plane_at = [&](const double z) {
        std::vector<double> plane(16, 0.0);
        plane[0] = plane[5] = plane[10] = plane[15] = 1.0;
        plane[12] = placement[12];
        plane[13] = placement[13];
        plane[14] = z;
        return plane;
    };

    // GLGizmoCut3D::bounding_box(): the cube of 20 mm on the plate.
    const orca::CutObject bounds = orca::begin_cut(plate.front(), 0, k2_plus_profiles());
    INFO(bounds.message);
    REQUIRE(bounds.status == orca::SceneStatus::success);
    CHECK(bounds.max[2] - bounds.min[2] == Catch::Approx(20.0));
    CHECK(bounds.min[2] == Catch::Approx(0.0).margin(1e-6));

    // The plane through the middle: half the cube on either side of it, and
    // the outline of the section to draw.
    const std::string prefix = output_path("cut-contour");
    const orca::CutPlane middle = orca::describe_cut_plane(plane_at(10.0), {}, 0.3, 0.15, false, {}, false, prefix);
    REQUIRE(middle.status == orca::SceneStatus::success);
    CHECK(middle.min[2] == Catch::Approx(-10.0));
    CHECK(middle.max[2] == Catch::Approx(10.0));
    CHECK(middle.max[0] - middle.min[0] == Catch::Approx(20.0));
    CHECK(middle.valid_contour);
    CHECK_FALSE(middle.contour.empty());
    CHECK_FALSE(middle.section.empty());
    // Above the cube the plane cuts nothing ("Cut plane is placed out of object").
    const orca::CutPlane above = orca::describe_cut_plane(plane_at(30.0), {}, 0.3, 0.15, false, {}, false, prefix);
    CHECK_FALSE(above.valid_contour);
    CHECK(above.contour.empty());
    orca::end_cut();
    CHECK(orca::describe_cut_plane(plane_at(10.0), {}, 0.3, 0.15, false, {}, false, prefix).status != orca::SceneStatus::success);

    // "Perform cut" 5 mm above the plate: the halves are objects of their own
    // on the plate, the upper one 15 mm tall and the lower one 5 mm.
    orca::ObjectCut cut;
    cut.plane = plane_at(5.0);
    const orca::ImportedModels halves = orca::edit_object(plate, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut"), {}, cut);
    INFO(halves.message);
    REQUIRE(halves.status == orca::SceneStatus::success);
    CHECK_FALSE(halves.has_question);
    CHECK(halves.appended);
    REQUIRE(halves.objects.size() == 2);
    std::vector<double> heights;
    for (const orca::ImportedObject& half : halves.objects) {
        REQUIRE(half.instances.size() == 1);
        heights.push_back(half.instances.front().size_z);
    }
    std::sort(heights.begin(), heights.end());
    CHECK(heights[0] == Catch::Approx(5.0));
    CHECK(heights[1] == Catch::Approx(15.0));

    // "Cut to parts": one object, the upper half a part of it.
    cut.keep_as_parts = true;
    cut.place_on_cut_upper = false;
    const orca::ImportedModels parts = orca::edit_object(plate, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut-parts"), {}, cut);
    INFO(parts.message);
    REQUIRE(parts.status == orca::SceneStatus::success);
    REQUIRE(parts.objects.size() == 1);
    CHECK(parts.objects.front().parts.size() == 1);
    CHECK(parts.objects.front().instances.front().size_z == Catch::Approx(20.0));
}

TEST_CASE("The cut gizmo checks its connectors and cuts with them", "[Adapter][Edit]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("connectors.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> placement = matrix_of(cube);
    std::vector<double> plane(16, 0.0);
    plane[0] = plane[5] = plane[10] = plane[15] = 1.0;
    plane[12] = placement[12];
    plane[13] = placement[13];
    plane[14] = 10.0;

    // A plug of 5 mm across and 3 mm deep in the middle of the section.
    orca::CutConnectorData plug;
    plug.position[0] = placement[12];
    plug.position[1] = placement[13];
    plug.position[2] = 10.0;
    plug.radius = 2.5;
    plug.height = 3.0;
    orca::CutConnectorData outside = plug;
    outside.position[0] += 30.0;
    orca::CutConnectorData overlapping = plug;
    overlapping.position[0] += 1.0;
    orca::CutConnectorData deep = plug;
    deep.height = 30.0;

    REQUIRE(orca::begin_cut(plate.front(), 0, k2_plus_profiles()).status == orca::SceneStatus::success);
    const std::string prefix = output_path("connectors-plane");
    const orca::CutPlane valid = orca::describe_cut_plane(plane, {plug}, 0.3, 0.15, false, {}, false, prefix);
    REQUIRE(valid.status == orca::SceneStatus::success);
    CHECK(valid.invalid_connectors.empty());
    REQUIRE(valid.connector_meshes.size() == 1);
    CHECK_FALSE(valid.connector_meshes.front().empty());
    // "1 connector is out of cut contour"
    const orca::CutPlane off = orca::describe_cut_plane(plane, {plug, outside}, 0.3, 0.15, false, {}, false, prefix);
    CHECK(off.invalid_connectors == std::vector<int>{1});
    CHECK(off.outside_cut_contour == 1);
    // "Some connectors are overlapped"
    const orca::CutPlane overlapped = orca::describe_cut_plane(plane, {plug, overlapping}, 0.3, 0.15, false, {}, false, prefix);
    CHECK(overlapped.invalid_connectors == std::vector<int>{0, 1});
    CHECK(overlapped.overlap);
    // "1 connector is out of object"
    const orca::CutPlane too_deep = orca::describe_cut_plane(plane, {deep}, 0.3, 0.15, false, {}, false, prefix);
    CHECK(too_deep.outside_bounding_box == 1);
    orca::end_cut();

    // A plug: the lower half prints it, the upper one has its hole.
    orca::ObjectCut cut;
    cut.plane = plane;
    cut.connectors = {plug};
    const orca::ImportedModels plugged = orca::edit_object(plate, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut-plug"), {}, cut);
    INFO(plugged.message);
    REQUIRE(plugged.status == orca::SceneStatus::success);
    REQUIRE(plugged.objects.size() == 2);
    int plugs = 0;
    int holes = 0;
    for (const orca::ImportedObject& half : plugged.objects) {
        for (const orca::ImportedPart& part : half.parts) {
            CHECK(part.name == "Connector-1");
            if (part.type == orca::VolumeType::part) ++plugs;
            if (part.type == orca::VolumeType::negative) ++holes;
        }
    }
    CHECK(plugs == 1);
    CHECK(holes == 1);

    // The halves are the parts of one cut (ModelObject::cut_id), the plug and
    // the hole its connectors (ModelVolume::cut_info).
    const orca::ObjectCutId first = plugged.objects.front().cut_id;
    REQUIRE(first.id != 0);
    CHECK(plugged.objects.back().cut_id.id == first.id);
    CHECK(plugged.objects.back().cut_id.check_sum == first.check_sum);
    for (const orca::ImportedObject& half : plugged.objects) {
        CHECK_FALSE(half.volume_cut_info.connector);
        for (const orca::ImportedPart& part : half.parts) {
            CHECK(part.cut_info.connector);
        }
    }
    // Loaded again, a half is still a part of that cut: cutting it once more
    // keeps the cut (no InvalidateCutInfo) and counts the parts it adds.
    const std::vector<orca::PlateObject> halves{plate_object_of(plugged.objects.front()), plate_object_of(plugged.objects.back())};
    const auto& half_placement = plugged.objects.front().instances.front().instance_matrix;
    orca::ObjectCut again;
    again.plane = plane;
    again.plane[12] = half_placement[12];
    again.plane[13] = half_placement[13];
    again.plane[14] = 0.5 * plugged.objects.front().instances.front().size_z;
    const orca::ImportedModels quarters = orca::edit_object(halves, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut-again"), {}, again);
    INFO(quarters.message);
    REQUIRE(quarters.status == orca::SceneStatus::success);
    REQUIRE(quarters.objects.size() == 2);
    for (const orca::ImportedObject& quarter : quarters.objects) {
        CHECK(quarter.cut_id.id == first.id);
        CHECK(quarter.cut_id.check_sum == first.check_sum + 1);
    }

    // A dowel: an object of its own, with a hole in either half.
    cut.connectors.front().type = 1;
    const orca::ImportedModels doweled = orca::edit_object(plate, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut-dowel"), {}, cut);
    INFO(doweled.message);
    REQUIRE(doweled.status == orca::SceneStatus::success);
    REQUIRE(doweled.objects.size() == 3);
    CHECK(std::count_if(doweled.objects.begin(), doweled.objects.end(), [](const orca::ImportedObject& object) {
        return object.name.find("-Dowel-Connector-1") != std::string::npos;
    }) == 1);
}

TEST_CASE("The cut gizmo cuts with a dovetail", "[Adapter][Edit]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("dovetail.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> placement = matrix_of(cube);
    const auto plane_at = [&](const double z) {
        std::vector<double> plane(16, 0.0);
        plane[0] = plane[5] = plane[10] = plane[15] = 1.0;
        plane[12] = placement[12];
        plane[13] = placement[13];
        plane[14] = z;
        return plane;
    };
    // A groove 2 mm deep and 8 mm wide, its flaps at 60 degrees.
    orca::CutGroove groove;
    groove.depth = 2.0;
    groove.width = 8.0;
    groove.flaps_angle = M_PI / 3.0;

    REQUIRE(orca::begin_cut(plate.front(), 0, k2_plus_profiles()).status == orca::SceneStatus::success);
    const std::string prefix = output_path("dovetail-plane");
    const orca::CutPlane middle = orca::describe_cut_plane(plane_at(10.0), {}, 0.3, 0.15, true, groove, true, prefix);
    REQUIRE(middle.status == orca::SceneStatus::success);
    CHECK(middle.valid_groove);
    CHECK_FALSE(middle.groove_plane.empty());
    // No outline for the dovetail cut (m_contour_width 0).
    CHECK(middle.contour.empty());
    // process_contours(): the parts either side of the groove.
    CHECK(std::any_of(middle.preview_parts.begin(), middle.preview_parts.end(), [](const auto& part) { return part.upper; }));
    CHECK(std::any_of(middle.preview_parts.begin(), middle.preview_parts.end(), [](const auto& part) { return !part.upper; }));
    // Over the cube the groove meets nothing ("Cut plane with groove is invalid").
    const orca::CutPlane above = orca::describe_cut_plane(plane_at(40.0), {}, 0.3, 0.15, true, groove, true, prefix);
    CHECK_FALSE(above.valid_groove);
    CHECK(above.preview_parts.empty());
    orca::end_cut();

    orca::ObjectCut cut;
    cut.plane = plane_at(10.0);
    cut.dovetail = true;
    cut.groove = groove;
    cut.radius = std::sqrt(3.0) * 10.0;
    const orca::ImportedModels halves = orca::edit_object(plate, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut-dovetail"), {}, cut);
    INFO(halves.message);
    REQUIRE(halves.status == orca::SceneStatus::success);
    REQUIRE(halves.objects.size() == 2);
    // The tongue of one half fills the groove of the other: neither is 10 mm.
    for (const orca::ImportedObject& half : halves.objects) {
        CHECK(half.instances.front().size_z != Catch::Approx(10.0).margin(0.5));
    }
}

TEST_CASE("The cut gizmo cuts by the pieces a right click turned over", "[Adapter][Edit]")
{
    require_engine();
    orca::select_plate(0, 1);
    // Two cubes of 10 mm, 10 mm apart, in one mesh.
    const std::string obj = device_dir + "/tmp/import/two-cubes-cut.obj";
    write_text(obj, two_cube_obj());
    const orca::ImportedModels imported = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("two-cubes-cut"), {});
    INFO(imported.message);
    REQUIRE(imported.objects.size() == 1);
    const std::vector<orca::PlateObject> plate{plate_object_of(imported.objects.front())};
    const auto& placement = imported.objects.front().instances.front().instance_matrix;
    REQUIRE(placement.size() == 16);
    const double cx = placement[12];
    const double cy = placement[13];
    // The plane through the middle of both cubes.
    std::vector<double> plane(16, 0.0);
    plane[0] = plane[5] = plane[10] = plane[15] = 1.0;
    plane[12] = cx;
    plane[13] = cy;
    plane[14] = 5.0;
    // A plug in the middle of either section.
    orca::CutConnectorData left;
    left.position[0] = cx - 10.0;
    left.position[1] = cy;
    left.position[2] = 5.0;
    left.radius = 1.5;
    left.height = 2.0;
    orca::CutConnectorData right = left;
    right.position[0] = cx + 10.0;

    REQUIRE(orca::begin_cut(plate.front(), 0, k2_plus_profiles()).status == orca::SceneStatus::success);
    const std::string prefix = output_path("pieces");
    // A right click from above on the right cube: the pieces of both cubes,
    // the upper piece of the right one turned over to the lower part.
    const double origin[3]{cx + 10.0, cy, 50.0};
    const double down[3]{0.0, 0.0, -1.0};
    const orca::CutParts pieces = orca::select_cut_part(plane, {}, origin, down, prefix);
    INFO(pieces.message);
    REQUIRE(pieces.status == orca::SceneStatus::success);
    REQUIRE(pieces.parts.size() == 4);
    CHECK(std::count_if(pieces.parts.begin(), pieces.parts.end(), [](const auto& part) { return part.upper; }) == 1);
    CHECK(std::none_of(pieces.parts.begin(), pieces.parts.end(), [](const auto& part) { return part.mesh.empty() || part.modifier; }));
    std::vector<int> selected;
    for (const auto& part : pieces.parts) {
        selected.push_back(part.upper ? 1 : 0);
    }
    // The section of the right cube is left out, so its plug is out of the cut contour.
    const orca::CutPlane described = orca::describe_cut_plane(plane, {left, right}, 0.3, 0.15, false, {}, false, prefix, plane, selected);
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK(described.invalid_connectors == std::vector<int>{1});
    CHECK(described.outside_cut_contour == 1);
    const orca::CutPlane whole = orca::describe_cut_plane(plane, {left, right}, 0.3, 0.15, false, {}, false, prefix);
    CHECK(whole.invalid_connectors.empty());
    // The same click again turns the piece back.
    const orca::CutParts back = orca::select_cut_part(plane, selected, origin, down, prefix);
    CHECK(std::count_if(back.parts.begin(), back.parts.end(), [](const auto& part) { return part.upper; }) == 2);
    orca::end_cut();

    // perform_by_contour(): the upper half of the left cube alone above, the
    // right cube whole with the lower half of the left one below.
    orca::ObjectCut cut;
    cut.plane = plane;
    cut.parts_plane = plane;
    cut.parts = selected;
    cut.place_on_cut_upper = false;
    const orca::ImportedModels halves = orca::edit_object(plate, 0, orca::ObjectEdit::cut, -1, k2_plus_profiles(), import_prefix("cut-pieces"), {}, cut);
    INFO(halves.message);
    REQUIRE(halves.status == orca::SceneStatus::success);
    REQUIRE(halves.objects.size() == 2);
    std::vector<std::pair<double, double>> sizes;
    for (const orca::ImportedObject& half : halves.objects) {
        sizes.emplace_back(half.instances.front().size_x, half.instances.front().size_z);
    }
    std::sort(sizes.begin(), sizes.end());
    CHECK(sizes[0].first == Catch::Approx(10.0).margin(0.01));
    CHECK(sizes[0].second == Catch::Approx(5.0).margin(0.01));
    CHECK(sizes[1].first == Catch::Approx(30.0).margin(0.01));
    CHECK(sizes[1].second == Catch::Approx(10.0).margin(0.01));
}

TEST_CASE("An object of one shell cannot be split", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("unsplit.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const orca::ImportedModels split = orca::edit_object(plate_of({}, matrix_of(cube)), 0, orca::ObjectEdit::split_to_objects, -1,
                                                         k2_plus_profiles(), import_prefix("unsplit"), {});
    REQUIRE(split.status == orca::SceneStatus::success);
    CHECK(split.objects.empty());
    REQUIRE(split.notices.size() == 1);
    CHECK(split.notices.front().id == "split_failed");
}

TEST_CASE("Several model files load together and ask whether they make one object", "[Adapter][Import]")
{
    require_engine();
    // A 20 mm base and a 10 mm cube standing on it, exported as two files.
    const std::string base = device_dir + "/tmp/import/base.obj";
    const std::string top = device_dir + "/tmp/import/top.obj";
    write_text(base, cube_obj(20.0));
    write_text(top, cube_obj_at(10.0, 5.0, 5.0, 20.0));
    const auto load = [&](const orca::DialogAnswers& answers, const std::string& name) {
        return orca::import_models({base, top}, k2_plus_profiles(), {}, import_prefix(name), answers, orca::ModelLoad::geometry, false, {}, true);
    };

    const orca::ImportedModels asked = load({}, "files-asked");
    INFO(asked.message);
    REQUIRE(asked.has_question);
    CHECK(asked.question.id == "multiple_files_parts");
    CHECK(asked.question.checkbox.msgid == "Auto-Drop");
    CHECK(asked.question.checked);

    // Yes: one object of two parts, which keep their places to each other.
    const orca::ImportedModels single = load({{"multiple_files_parts", true}}, "files-single");
    INFO(single.message);
    REQUIRE(single.objects.size() == 1);
    CHECK(single.objects.front().parts.size() == 1);
    CHECK(single.objects.front().instances.front().size_z == Catch::Approx(30.0));
    CHECK_FALSE(single.split_to_objects);

    // No: two objects, each dropped onto the plate and named after its file.
    const orca::ImportedModels apart = load({{"multiple_files_parts", false}}, "files-apart");
    INFO(apart.message);
    REQUIRE(apart.objects.size() == 2);
    CHECK(apart.objects[0].input_file == "base.obj");
    CHECK(apart.objects[1].input_file == "top.obj");
    CHECK(apart.objects[1].instances.front().size_z == Catch::Approx(10.0));
    CHECK(apart.objects[1].auto_drops.front());
    CHECK_FALSE(apart.split_to_objects);

    // No without Auto-Drop: one object that keeps the heights, which split_object() then splits.
    const orca::ImportedModels kept =
        load({{"multiple_files_parts", false}, {std::string("multiple_files_parts") + orca::CHECKBOX_ANSWER, false}}, "files-kept");
    INFO(kept.message);
    REQUIRE(kept.objects.size() == 1);
    CHECK(kept.split_to_objects);
    CHECK_FALSE(kept.objects.front().auto_drops.front());
}

TEST_CASE("Import progress goes through every file, and its Cancel stops the load, which adds nothing", "[Adapter][Import]")
{
    require_engine();
    const std::string base = device_dir + "/tmp/import/progress-base.obj";
    const std::string top = device_dir + "/tmp/import/progress-top.obj";
    write_text(base, cube_obj(20.0));
    write_text(top, cube_obj_at(10.0, 5.0, 5.0, 20.0));
    const auto load = [&](const std::string& name, const orca::LoadProgressFn& progress) {
        return orca::import_models({base, top}, k2_plus_profiles(), {}, import_prefix(name), {}, orca::ModelLoad::geometry, false, {}, false, {}, progress);
    };

    // load_files(): each file has half of the dialog, which it fills to 90% once its objects are placed.
    std::vector<std::pair<int, std::string>> shown;
    const orca::ImportedModels loaded = load("progress-all", [&](int percent, const std::string& file) {
        shown.emplace_back(percent, file);
        return true;
    });
    INFO(loaded.message);
    REQUIRE(loaded.objects.size() == 2);
    CHECK_FALSE(loaded.cancelled);
    REQUIRE_FALSE(shown.empty());
    CHECK(shown.front() == std::make_pair(0, std::string("progress-base.obj")));
    CHECK(std::find(shown.begin(), shown.end(), std::make_pair(50, std::string("progress-top.obj"))) != shown.end());
    CHECK(shown.back() == std::make_pair(95, std::string("progress-top.obj")));
    CHECK(std::is_sorted(shown.begin(), shown.end(), [](const auto& a, const auto& b) { return a.first < b.first; }));

    // Cancel while the second file loads: nothing of either file is added, and no error or warning tells of it.
    const orca::ImportedModels cancelled = load("progress-cancel", [](int, const std::string& file) { return file != "progress-top.obj"; });
    INFO(cancelled.message);
    REQUIRE(cancelled.status == orca::SceneStatus::success);
    CHECK(cancelled.cancelled);
    CHECK(cancelled.objects.empty());
    CHECK(cancelled.notices.empty());
    CHECK_FALSE(cancelled.has_question);
}

TEST_CASE("Split to parts makes every shell of a mesh a part of the object", "[Adapter][Edit]")
{
    require_engine();
    const std::string obj = device_dir + "/tmp/import/two-cubes.obj";
    write_text(obj, two_cube_obj());
    const orca::ImportedModels imported = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("two-cubes"), {});
    INFO(imported.message);
    REQUIRE(imported.objects.size() == 1);
    // ModelVolume::is_splittable(): one mesh of two shells.
    CHECK(imported.objects.front().volume_splittable);
    CHECK(imported.objects.front().parts.empty());

    const orca::ImportedModels split = orca::edit_object({plate_object_of(imported.objects.front())}, 0, orca::ObjectEdit::split_to_parts,
                                                         -1, k2_plus_profiles(), import_prefix("two-cubes-parts"), {});
    INFO(split.message);
    REQUIRE(split.status == orca::SceneStatus::success);
    CHECK_FALSE(split.appended);
    REQUIRE(split.objects.size() == 1);
    const orca::ImportedObject& object = split.objects.front();
    REQUIRE(object.parts.size() == 1);
    CHECK_FALSE(object.volume_splittable);
    // The volume was read from the file, which "Replace all with 3D files"
    // looks for; ModelVolume::split() forgets it, so reload cannot undo the split.
    CHECK(fs::path(imported.objects.front().volume_input_file).filename() == "two-cubes.obj");
    CHECK(object.volume_input_file.empty());
    CHECK(object.parts.front().input_file.empty());
    // The object stays where it was, 30 mm wide.
    CHECK(object.instances.front().size_x == Catch::Approx(30.0));
    CHECK(object.instances.front().instance_matrix[12] == Catch::Approx(imported.objects.front().instances.front().instance_matrix[12]));
}

TEST_CASE("Fix model closes an open mesh with CGAL", "[Adapter][Edit]")
{
    require_engine();
    // A 20 mm cube without its top: 10 triangles and a square hole.
    std::string open = cube_obj(20.0);
    const std::string top = "f 5 6 7\nf 5 7 8\n";
    REQUIRE(open.find(top) != std::string::npos);
    open.replace(open.find(top), top.size(), "");
    const std::string obj = device_dir + "/tmp/import/open-cube.obj";
    write_text(obj, open);
    const orca::ImportedModels imported = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("open-cube"), {});
    INFO(imported.message);
    REQUIRE(imported.objects.size() == 1);
    CHECK(imported.objects.front().instances.front().facet_count == 10);
    // The four edges around the hole, which keep Subdivision mesh off.
    CHECK(imported.objects.front().instances.front().open_edges == 4);

    const orca::ImportedModels fixed = orca::edit_object({plate_object_of(imported.objects.front())}, 0, orca::ObjectEdit::fix, -1,
                                                         k2_plus_profiles(), import_prefix("open-cube-fixed"), {});
    INFO(fixed.message);
    REQUIRE(fixed.status == orca::SceneStatus::success);
    REQUIRE(fixed.objects.size() == 1);
    CHECK(fixed.objects.front().instances.front().facet_count >= 12);
    CHECK(fixed.objects.front().instances.front().open_edges == 0);
    // The CgalFinished notification names what it repaired.
    REQUIRE(fixed.notices.size() == 1);
    CHECK(fixed.notices.front().id == "fix_finished");
    CHECK(fixed.notices.front().text.front().msgid == "The following model object has been repaired");
}

TEST_CASE("Split to parts drops a flat shell, even the one the volume keeps", "[Adapter][Edit]")
{
    require_engine();
    // A 20 mm cube and a flat 10 mm square beside it, the square's faces
    // first, so that the first piece of the split, which the volume itself
    // becomes, is the flat one.
    std::string vertices;
    std::string cube_faces;
    std::istringstream cube(cube_obj(20.0));
    for (std::string line; std::getline(cube, line);) {
        (line.rfind("v ", 0) == 0 ? vertices : cube_faces) += line + "\n";
    }
    const std::string obj = device_dir + "/tmp/import/cube-and-square.obj";
    write_text(obj, vertices + "v 30 0 10\nv 40 0 10\nv 40 10 10\nv 30 10 10\nf 9 10 11\nf 9 11 12\n" + cube_faces);
    const orca::ImportedModels imported = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("cube-and-square"), {});
    INFO(imported.message);
    REQUIRE(imported.objects.size() == 1);
    REQUIRE(imported.objects.front().volume_splittable);

    // OrcaSlicer 2.4.2 deleted the volume itself here and read it after
    // (Crashlytics 489cae1a); patches/libslic3r-model-volume-split.patch.
    const orca::ImportedModels split = orca::edit_object({plate_object_of(imported.objects.front())}, 0, orca::ObjectEdit::split_to_parts,
                                                         -1, k2_plus_profiles(), import_prefix("cube-and-square-parts"), {});
    INFO(split.message);
    REQUIRE(split.status == orca::SceneStatus::success);
    REQUIRE(split.objects.size() == 1);
    CHECK(split.objects.front().parts.empty());
    CHECK(split.objects.front().instances.front().facet_count == 12);
    CHECK(split.objects.front().instances.front().size_x == Catch::Approx(20.0));
}

TEST_CASE("A flat mesh is removed on import as an object with zero volume", "[Adapter][Import]")
{
    require_engine();
    // A 10 mm square 10 mm above the origin: a surface without thickness. Up to
    // OrcaSlicer 2.4.2 its signed volume passed the zero-volume check, and Fix
    // model left the object without a volume, which crashed writing it
    // (Crashlytics a0afdc96); 2.5.3 removes it on import, as load_files() does.
    const std::string obj = device_dir + "/tmp/import/flat-square.obj";
    write_text(obj, "v 0 0 10\nv 10 0 10\nv 10 10 10\nv 0 10 10\nf 1 2 3\nf 1 3 4\n");
    const orca::ImportedModels flat = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("flat-square"), {});
    INFO(flat.message);
    CHECK(flat.objects.empty());
    // Then load_files() finds nothing left of the file.
    REQUIRE(flat.notices.size() == 2);
    CHECK(flat.notices[0].id == "zero_volume");
    CHECK(flat.notices[1].id == "no_geometry");
}

// A generated cylinder, a tenth of the bed wide, made 7 mm wide and moved into
// the middle of a 20 mm cube, through its top.
orca::ObjectPart through_hole(orca::ObjectPart part)
{
    part.matrix = {0.2, 0.0, 0.0, 0.0, 0.0, 0.2, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 1.0};
    return part;
}

TEST_CASE("Subdivision mesh gives every triangle four, and the object rests on the plate", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("smooth.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    CHECK(cube.open_edges == 0);

    const orca::ImportedModels smoothed = orca::edit_object(plate_of({}, matrix_of(cube)), 0, orca::ObjectEdit::smooth_mesh, -1,
                                                            k2_plus_profiles(), import_prefix("smoothed"), {});
    INFO(smoothed.message);
    REQUIRE(smoothed.status == orca::SceneStatus::success);
    CHECK_FALSE(smoothed.appended);
    REQUIRE(smoothed.objects.size() == 1);
    const orca::ModelInspection& copy = smoothed.objects.front().instances.front();
    CHECK(copy.facet_count == 48);
    CHECK(copy.box_center[2] == Catch::Approx(copy.size_z / 2).margin(1e-4));
}

TEST_CASE("Subdivision mesh takes a mesh with unused vertices, and refuses one with an edge of four triangles", "[Adapter][Edit]")
{
    require_engine();
    const auto smooth = [](const std::string& name, const std::string& obj_text) {
        const std::string obj = device_dir + "/tmp/import/" + name + ".obj";
        write_text(obj, obj_text);
        const orca::ImportedModels imported = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix(name), {});
        INFO(imported.message);
        REQUIRE(imported.objects.size() == 1);
        REQUIRE(imported.objects.front().instances.front().open_edges == 0);
        return orca::edit_object({plate_object_of(imported.objects.front())}, 0, orca::ObjectEdit::smooth_mesh, -1, k2_plus_profiles(),
                                 import_prefix(name + "-smoothed"), {});
    };

    // A vertex no triangle uses, last: igl::loop() read past its adjacency (Crashlytics 68777e90).
    const orca::ImportedModels unused = smooth("smooth-unused-vertex", cube_obj(20.0) + "v 50 50 50\n");
    INFO(unused.message);
    REQUIRE(unused.status == orca::SceneStatus::success);
    REQUIRE(unused.objects.size() == 1);
    CHECK(unused.objects.front().instances.front().facet_count == 48);
    CHECK(unused.notices.empty());

    // Two cubes on one edge, which four triangles share: the mesh error upstream shows, the mesh as it was.
    std::vector<std::string> vertices;
    std::string faces;
    for (const std::string& cube : {cube_obj(20.0), cube_obj_at(20.0, 20.0, 20.0, 0.0)}) {
        std::vector<std::size_t> index;
        std::istringstream lines(cube);
        for (std::string line; std::getline(lines, line);) {
            if (line.rfind("v ", 0) == 0) {
                const auto found = std::find(vertices.begin(), vertices.end(), line);
                index.push_back(std::size_t(found - vertices.begin()) + 1);
                if (found == vertices.end()) {
                    vertices.push_back(line);
                }
            } else if (line.rfind("f ", 0) == 0) {
                std::istringstream corners(line.substr(2));
                faces += "f";
                for (std::size_t corner = 0; corners >> corner;) {
                    faces += " " + std::to_string(index[corner - 1]);
                }
                faces += "\n";
            }
        }
    }
    REQUIRE(vertices.size() == 14);
    std::string shared;
    for (const std::string& vertex : vertices) {
        shared += vertex + "\n";
    }
    const orca::ImportedModels refused = smooth("smooth-shared-edge", shared + faces);
    INFO(refused.message);
    REQUIRE(refused.status == orca::SceneStatus::success);
    REQUIRE(refused.objects.size() == 1);
    CHECK(refused.objects.front().instances.front().facet_count == 24);
    REQUIRE(refused.notices.size() == 1);
    CHECK(refused.notices.front().id == "smooth_mesh_error");
}

TEST_CASE("Painting that does not fit the mesh is dropped instead of read past it", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("unfit-paint.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // The cube subdivided: each triangle becomes four, so its top lies past the cube's twelve.
    const orca::ImportedModels smoothed = orca::edit_object(plate_of({}, matrix_of(cube)), 0, orca::ObjectEdit::smooth_mesh, -1,
                                                            k2_plus_profiles(), import_prefix("unfit-smoothed"), {});
    REQUIRE(smoothed.objects.size() == 1);
    const orca::PlateObject fine = plate_object_of(smoothed.objects.front());
    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {profiles.filament, profiles.filament};
    REQUIRE(orca::begin_painting(fine, orca::PaintKind::color, profiles, output_path("unfit-paint")).status == orca::SceneStatus::success);
    orca::PaintStroke stroke;
    // Beside the middle of the top, where the subdivided triangles meet in an
    // edge a ray straight down may pass between.
    stroke.origin[0] = smoothed.objects.front().instances.front().instance_matrix[12] + 1.3;
    stroke.origin[1] = smoothed.objects.front().instances.front().instance_matrix[13] + 0.7;
    stroke.origin[2] = 100.0;
    stroke.direction[2] = -1.0;
    stroke.state = 2;
    stroke.radius = 6.0;
    REQUIRE(orca::paint(stroke, output_path("unfit-paint")).hit);
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE_FALSE(closed.facets.empty());

    // That painting on the cube itself, as painting kept for a mesh that changed:
    // Print::apply() read past the cube's triangles (Crashlytics c6f469ec).
    std::vector<orca::PlateObject> coarse = plate_of({}, matrix_of(cube));
    coarse.front().painted = closed.facets;
    const orca::PlateValidation validation = orca::validate_plate(coarse, profiles, {});
    CHECK(validation.read);
}

TEST_CASE("Mesh boolean makes one mesh of the object and its copies, its negative volumes taken out", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("boolean.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const orca::ModelInspection added =
        orca::add_object_part(plate.front(), "Cylinder", orca::VolumeType::negative, k2_plus_profiles(), output_path("boolean-hole.mesh"));
    REQUIRE(added.status == orca::SceneStatus::success);
    orca::ObjectPart hole;
    hole.shape = "Cylinder";
    hole.type = orca::VolumeType::negative;
    hole.matrix.assign(added.instance_matrix.begin(), added.instance_matrix.end());
    plate.front().parts.push_back(through_hole(hole));
    // A second copy 40 mm to the right.
    plate.front().instances.push_back(plate.front().instances.front());
    plate.front().instances[1].matrix[12] += 40.0;

    const orca::ImportedModels merged = orca::edit_object(plate, 0, orca::ObjectEdit::mesh_boolean, -1, k2_plus_profiles(),
                                                          import_prefix("merged"), {});
    INFO(merged.message);
    REQUIRE(merged.status == orca::SceneStatus::success);
    CHECK(merged.appended);
    CHECK(merged.notices.empty());
    REQUIRE(merged.objects.size() == 1);
    const orca::ImportedObject& object = merged.objects.front();
    CHECK(object.parts.empty());
    REQUIRE(object.instances.size() == 1);
    const orca::ModelInspection& copy = object.instances.front();
    // Both cubes, holed.
    CHECK(copy.size_x == Catch::Approx(60.0).margin(1e-3));
    CHECK(copy.facet_count > 24);
    CHECK(copy.box_center[0] == Catch::Approx(cube.instance_matrix[12] + 20.0).margin(1e-3));
    CHECK(copy.box_center[2] == Catch::Approx(10.0).margin(1e-3));
}

TEST_CASE("Change type makes a part a modifier, sorted after the solid parts; the last solid part keeps its type", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("type.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const orca::ModelInspection added =
        orca::add_object_part(plate.front(), "Cube", orca::VolumeType::negative, k2_plus_profiles(), output_path("type-negative.mesh"));
    REQUIRE(added.status == orca::SceneStatus::success);
    orca::ObjectPart negative;
    negative.shape = "Cube";
    negative.type = orca::VolumeType::negative;
    negative.matrix.assign(added.instance_matrix.begin(), added.instance_matrix.end());
    plate.front().parts.push_back(negative);

    SECTION("the negative volume becomes a part: the solid parts come first")
    {
        const orca::ImportedModels changed = orca::set_volume_type(plate, 0, 1, orca::VolumeType::part, k2_plus_profiles(), import_prefix("type-part"));

        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        REQUIRE(changed.objects.size() == 1);
        REQUIRE(changed.objects.front().parts.size() == 1);
        CHECK(changed.objects.front().parts.front().type == orca::VolumeType::part);
        CHECK(changed.selected_volume == 1);
    }
    SECTION("the cube itself becomes a modifier: the other volume is the object's own mesh now")
    {
        std::vector<orca::PlateObject> two = plate;
        two.front().parts.front().type = orca::VolumeType::part;
        const orca::ImportedModels changed = orca::set_volume_type(two, 0, 0, orca::VolumeType::modifier, k2_plus_profiles(), import_prefix("type-modifier"));

        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        REQUIRE(changed.objects.size() == 1);
        REQUIRE(changed.objects.front().parts.size() == 1);
        CHECK(changed.objects.front().parts.front().type == orca::VolumeType::modifier);
        CHECK(changed.selected_volume == 1);
    }
    SECTION("the last solid part stays one, and the message box says so")
    {
        const orca::ImportedModels refused = orca::set_volume_type(plate, 0, 0, orca::VolumeType::modifier, k2_plus_profiles(), import_prefix("type-refused"));

        REQUIRE(refused.status == orca::SceneStatus::success);
        CHECK(refused.objects.empty());
        REQUIRE(refused.notices.size() == 1);
        CHECK(refused.notices.front().id == "last_solid_part");
    }
}

TEST_CASE("Simplify decimates a volume for its preview, and Apply gives the volume that mesh", "[Adapter][Edit]")
{
    require_engine();
    const orca::ImportedModels sphere = orca::add_primitive({}, "Sphere", "Sphere", k2_plus_profiles(), import_prefix("simplify-sphere"));
    INFO(sphere.message);
    REQUIRE(sphere.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = {plate_object_of(sphere.objects.front())};
    const std::int64_t original = sphere.objects.front().instances.front().facet_count;
    REQUIRE(original > 100);

    SECTION("with the decimate ratio: half of the triangles taken away, the count worked out from the ratio")
    {
        orca::SimplifyConfig config;
        config.use_count = true;
        config.decimate_ratio = 50.f;
        const std::string path = output_path("simplify-preview.mesh");
        const orca::SimplifiedVolume preview = orca::simplify_volume(plate, 0, 0, config, k2_plus_profiles(), path);

        INFO(preview.message);
        REQUIRE(preview.status == orca::SceneStatus::success);
        CHECK(preview.original_count == original);
        CHECK(preview.triangle_count <= (original + 1) / 2);
        CHECK(preview.triangle_count > original / 4);
        CHECK(fs::file_size(path) > 16);
    }
    SECTION("with a detail level: only edges within the error collapse")
    {
        orca::SimplifyConfig config;
        config.max_error = 1.f;
        const orca::SimplifiedVolume preview = orca::simplify_volume(plate, 0, 0, config, k2_plus_profiles(), output_path("simplify-error.mesh"));

        INFO(preview.message);
        REQUIRE(preview.status == orca::SceneStatus::success);
        CHECK(preview.triangle_count < original);
    }
    SECTION("apply: the object's mesh is the decimated one, on the plate")
    {
        orca::SimplifyConfig config;
        config.use_count = true;
        config.wanted_count = 100;
        const orca::ImportedModels applied = orca::apply_simplify(plate, 0, 0, config, k2_plus_profiles(), import_prefix("simplified"));

        INFO(applied.message);
        REQUIRE(applied.status == orca::SceneStatus::success);
        REQUIRE(applied.objects.size() == 1);
        const orca::ModelInspection& copy = applied.objects.front().instances.front();
        CHECK(copy.facet_count <= 100);
        CHECK(copy.box_center[2] == Catch::Approx(copy.size_z / 2).margin(1e-3));
    }
    SECTION("a volume the object does not have is refused")
    {
        CHECK(orca::simplify_volume(plate, 0, 3, {}, k2_plus_profiles(), output_path("simplify-none.mesh")).status != orca::SceneStatus::success);
    }
}

TEST_CASE("Convert from inches scales an object, and Restore to inches scales it back", "[Adapter][Edit]")
{
    require_engine();
    const std::string obj = device_dir + "/tmp/import/inch-cube.obj";
    write_text(obj, cube_obj(1.0));
    // A 1 mm cube looks like inches; the load leaves it as it is.
    const orca::ImportedModels imported =
        orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("inch-cube"), {{"model_in_inches", false}, {"model_in_meters", false}});
    INFO(imported.message);
    REQUIRE(imported.objects.size() == 1);
    CHECK(imported.objects.front().instances.front().size_x == Catch::Approx(1.0));
    CHECK_FALSE(imported.objects.front().volume_from_inches);

    const orca::ImportedModels converted = orca::edit_object({plate_object_of(imported.objects.front())}, 0,
                                                             orca::ObjectEdit::convert_from_inches, -1, k2_plus_profiles(),
                                                             import_prefix("inch-cube-mm"), {});
    INFO(converted.message);
    REQUIRE(converted.objects.size() == 1);
    CHECK(converted.appended);
    CHECK(converted.objects.front().instances.front().size_x == Catch::Approx(25.4));
    CHECK(converted.objects.front().volume_from_inches);
    // The converted volume keeps the file it was read from, through the plate and back.
    CHECK(fs::path(converted.objects.front().volume_input_file).filename() == "inch-cube.obj");

    const orca::ImportedModels restored = orca::edit_object({plate_object_of(converted.objects.front())}, 0,
                                                            orca::ObjectEdit::restore_to_inches, -1, k2_plus_profiles(),
                                                            import_prefix("inch-cube-back"), {});
    REQUIRE(restored.objects.size() == 1);
    CHECK(restored.objects.front().instances.front().size_x == Catch::Approx(1.0));
    CHECK_FALSE(restored.objects.front().volume_from_inches);
}

TEST_CASE("Assemble makes one object of the selected objects and their copies, and Fix model names them all", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("assemble.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // A cube at x 100, and one of two copies at x 150 and 200, the second not printed.
    std::vector<double> left = matrix_of(cube);
    left[12] = 100.0;
    left[13] = 100.0;
    std::vector<double> right = left;
    right[12] = 150.0;
    std::vector<double> far = left;
    far[12] = 200.0;
    std::vector<orca::PlateObject> plate = plate_of({}, left);
    plate.push_back(plate_of({}, right).front());
    orca::ObjectPlacement& far_copy = plate[1].instances.emplace_back();
    far_copy.matrix = far;
    far_copy.printable = false;

    SECTION("assemble")
    {
        const orca::ImportedModels assembled =
            orca::edit_objects(plate, {0, 1}, orca::ObjectEdit::assemble, k2_plus_profiles(), import_prefix("assembly"), {});
        INFO(assembled.message);
        REQUIRE(assembled.status == orca::SceneStatus::success);
        CHECK(assembled.appended);
        REQUIRE(assembled.objects.size() == 1);
        const orca::ImportedObject& assembly = assembled.objects.front();
        CHECK(assembly.name == "Assembly");
        // Each copy became a part: its own mesh and two more, where the copies stood.
        CHECK(assembly.parts.size() == 2);
        REQUIRE(assembly.instances.size() == 1);
        CHECK(assembly.instances.front().size_x == Catch::Approx(120.0).margin(1e-3));
        CHECK(assembly.instances.front().box_center[0] == Catch::Approx(150.0).margin(1e-3));
        CHECK(assembly.instances.front().box_center[1] == Catch::Approx(100.0).margin(1e-3));
        // A copy that was not printed makes the assembly not printed.
        REQUIRE(assembly.printables.size() == 1);
        CHECK_FALSE(assembly.printables.front());
    }
    SECTION("fix model")
    {
        const orca::ImportedModels fixed =
            orca::edit_objects(plate, {0, 1}, orca::ObjectEdit::fix, k2_plus_profiles(), import_prefix("fixed-pair"), {});
        INFO(fixed.message);
        REQUIRE(fixed.status == orca::SceneStatus::success);
        CHECK_FALSE(fixed.appended);
        // Closed cubes: ModelVolume::repair() modifies neither, so the plate keeps them.
        CHECK(fixed.objects.empty());
        // One CgalFinished notification over both.
        REQUIRE(fixed.notices.size() == 1);
        CHECK(fixed.notices.front().id == "fix_finished");
        REQUIRE(fixed.notices.front().text.size() == 1);
        CHECK(fixed.notices.front().text.front().msgid_plural == "%1$d model objects needed no repair.");
        CHECK(fixed.notices.front().text.front().count == 2);
    }
    SECTION("the volumes of one object")
    {
        const orca::ImportedModels assembled =
            orca::edit_objects(plate, {0, 1}, orca::ObjectEdit::assemble, k2_plus_profiles(), import_prefix("assembly-volumes"), {});
        REQUIRE(assembled.objects.size() == 1);
        REQUIRE(assembled.objects.front().parts.size() == 2);
        const std::vector<orca::PlateObject> assembly{plate_object_of(assembled.objects.front())};

        // Plater::convert_unit() of the two parts alone: the object's own mesh stays in millimetres.
        const orca::ImportedModels converted = orca::edit_objects(assembly, {0}, orca::ObjectEdit::convert_from_inches, k2_plus_profiles(),
                                                                  import_prefix("assembly-inches"), {}, {1, 2});
        INFO(converted.message);
        REQUIRE(converted.status == orca::SceneStatus::success);
        REQUIRE(converted.objects.size() == 1);
        const orca::ImportedObject& object = converted.objects.front();
        CHECK_FALSE(object.volume_from_inches);
        REQUIRE(object.parts.size() == 2);
        CHECK(object.parts[0].from_inches);
        CHECK(object.parts[1].from_inches);

        // ObjectList::fix_through_cgal() of the two volumes: one notification naming both.
        const orca::ImportedModels fixed = orca::edit_objects(assembly, {0}, orca::ObjectEdit::fix, k2_plus_profiles(),
                                                              import_prefix("assembly-fixed"), {}, {0, 2});
        INFO(fixed.message);
        REQUIRE(fixed.status == orca::SceneStatus::success);
        CHECK(fixed.objects.empty());
        REQUIRE(fixed.notices.size() == 1);
        CHECK(fixed.notices.front().text.front().count == 2);
    }
}

TEST_CASE("A file with colours asks TextureImportDialog, and its OK paints the filaments it chose", "[Adapter][Import][Texture]")
{
    require_engine();
    // A 20 mm cube with red vertices at the bottom and blue ones at the top.
    std::string obj;
    {
        std::istringstream cube(cube_obj(20.0));
        std::string line;
        while (std::getline(cube, line)) {
            if (line.rfind("v ", 0) == 0) {
                const bool top = line.substr(line.rfind(' ') + 1) == "20";
                line += top ? " 0 0 1" : " 1 0 0";
            }
            obj += line + "\n";
        }
    }
    const std::string path = device_dir + "/tmp/import/colored-cube.obj";
    write_text(path, obj);

    const orca::ImportedModels asked = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("colored-cube"), {});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.texture);
    CHECK(asked.texture_file == 0);
    CHECK(asked.objects.empty());
    // run_textured_mesh_import_dialog(): the project's filaments.
    REQUIRE_FALSE(asked.texture_question.filaments.empty());
    CHECK(asked.texture_question.filaments.front().kind == orca::TextureFilamentKind::existing_physical);
    CHECK(asked.texture_question.filaments.front().project_index == 0);
    // Preset::label(false): the preset's alias.
    CHECK(asked.texture_question.filaments.front().name == "Generic PLA");
    CHECK(fs::exists(asked.texture_question.original_mesh));
    CHECK(fs::exists(asked.texture_question.original_colors));

    // start_computation(): two colours, the bottom's red and the top's blue.
    orca::TexturePaintingRequest request;
    request.color_count = 2;
    std::vector<int> told;
    const orca::TexturePainting painting =
        orca::texture_painting(path, request, output_path("colored-cube-painting"), [&told](const int percent) { told.push_back(percent); });
    REQUIRE(painting.ok);
    CHECK_FALSE(painting.repair_required);
    REQUIRE(painting.cluster_colors.size() == 2);
    CHECK(fs::exists(painting.painted_mesh));
    CHECK(fs::exists(painting.painted_colors));
    CHECK_FALSE(told.empty());
    std::vector<std::string> colors = painting.cluster_colors;
    std::sort(colors.begin(), colors.end());
    CHECK(colors[0].substr(5) > colors[0].substr(1, 2));
    CHECK(colors[1].substr(1, 2) > colors[1].substr(5));

    SECTION("OK")
    {
        orca::TextureImportChoice choice;
        choice.answer = orca::TextureImportAnswer::confirmed;
        choice.cluster_filaments = {0, 1};
        const orca::ImportedModels loaded = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("colored-cube-ok"), {},
                                                               orca::ModelLoad::geometry, false, {}, choice);
        INFO(loaded.message);
        REQUIRE(loaded.status == orca::SceneStatus::success);
        CHECK_FALSE(loaded.texture);
        REQUIRE(loaded.objects.size() == 1);
        // The faces of both colours are painted, and the object prints with the
        // lowest filament it uses.
        CHECK_FALSE(loaded.objects.front().painted.empty());
        const orca::ModelSettings& settings = loaded.objects.front().settings;
        const auto extruder = std::find(settings.keys.begin(), settings.keys.end(), "extruder");
        REQUIRE(extruder != settings.keys.end());
        CHECK(settings.values[std::size_t(extruder - settings.keys.begin())] == "1");
        const orca::PaintingState painted = orca::painted_colors(plate_object_of(loaded.objects.front()), k2_plus_profiles(), output_path("colored-cube-colors"));
        INFO(painted.message);
        REQUIRE(painted.status == orca::SceneStatus::success);
        std::vector<int> states = painted.states;
        std::sort(states.begin(), states.end());
        CHECK(states == std::vector<int>{1, 2});
    }
    SECTION("Skip Matching")
    {
        orca::TextureImportChoice choice;
        choice.answer = orca::TextureImportAnswer::skipped;
        const orca::ImportedModels loaded = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("colored-cube-skip"), {},
                                                               orca::ModelLoad::geometry, false, {}, choice);
        INFO(loaded.message);
        REQUIRE(loaded.objects.size() == 1);
        CHECK(loaded.objects.front().painted.empty());
        CHECK(loaded.notices.empty());
    }
    SECTION("A failed first computation imports the geometry with a warning")
    {
        orca::TextureImportChoice choice;
        choice.answer = orca::TextureImportAnswer::failed;
        const orca::ImportedModels loaded = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("colored-cube-failed"), {},
                                                               orca::ModelLoad::geometry, false, {}, choice);
        INFO(loaded.message);
        REQUIRE(loaded.objects.size() == 1);
        CHECK(loaded.objects.front().painted.empty());
        REQUIRE(loaded.notices.size() == 1);
        CHECK(loaded.notices.front().id == "texture_import_failed");
    }
    // The load ended, and its texture is let go.
    CHECK_FALSE(orca::texture_painting(path, request, output_path("colored-cube-released")).ok);
}

TEST_CASE("A GLB file with a texture asks TextureImportDialog, which finds its two colours", "[Adapter][Import][Texture]")
{
    require_engine();
    const std::string path = device_dir + "/data/texture_import/two_color_png.glb";
    const orca::ImportedModels asked = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("two-color-glb"), {});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.texture);
    // The dialog's first computation: "Auto" colours.
    const orca::TexturePainting painting = orca::texture_painting(path, {}, output_path("two-color-glb-painting"));
    REQUIRE(painting.ok);
    REQUIRE(painting.cluster_colors.size() >= 2);

    orca::TextureImportChoice choice;
    choice.answer = orca::TextureImportAnswer::confirmed;
    for (std::size_t cluster = 0; cluster < painting.cluster_colors.size(); ++cluster) {
        choice.cluster_filaments.push_back(int(cluster % 2));
    }
    const orca::ImportedModels loaded = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("two-color-glb-ok"), {},
                                                           orca::ModelLoad::geometry, false, {}, choice);
    INFO(loaded.message);
    REQUIRE(loaded.status == orca::SceneStatus::success);
    REQUIRE(loaded.objects.size() == 1);
    CHECK_FALSE(loaded.objects.front().painted.empty());
}

namespace {

// The texture file of the "Original" view (texture_file_magic of texture_import.cpp).
struct OriginalTexture {
    std::vector<std::array<std::uint32_t, 2>> sizes;
    std::vector<std::vector<unsigned char>> pixels;
    std::vector<std::int32_t> faces;
    std::vector<std::array<float, 6>> uvs;
};

OriginalTexture read_original_texture(const std::string& path)
{
    std::ifstream in(path, std::ios::binary);
    std::array<char, 4> magic{};
    in.read(magic.data(), 4);
    REQUIRE(std::string(magic.data(), 4) == "OTEX");
    const auto read_u32 = [&in]() {
        std::uint32_t value = 0;
        in.read(reinterpret_cast<char*>(&value), sizeof(value));
        return value;
    };
    REQUIRE(read_u32() == 1);
    OriginalTexture texture;
    const std::uint32_t images = read_u32();
    for (std::uint32_t i = 0; i < images; ++i) {
        const std::uint32_t width = read_u32();
        const std::uint32_t height = read_u32();
        texture.sizes.push_back({width, height});
        std::vector<unsigned char> pixels(std::size_t(width) * height * 3);
        in.read(reinterpret_cast<char*>(pixels.data()), std::streamsize(pixels.size()));
        texture.pixels.push_back(std::move(pixels));
    }
    const std::uint32_t faces = read_u32();
    for (std::uint32_t i = 0; i < faces; ++i) {
        std::int32_t id = 0;
        in.read(reinterpret_cast<char*>(&id), sizeof(id));
        std::array<float, 6> uv{};
        in.read(reinterpret_cast<char*>(uv.data()), sizeof(uv));
        texture.faces.push_back(id);
        texture.uvs.push_back(uv);
    }
    REQUIRE(in.good());
    return texture;
}

// A 4 x 2 PNG image: its left half red, its right half blue.
const std::vector<unsigned char> two_color_png = {
    0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52, 0x00, 0x00, 0x00, 0x04, 0x00,
    0x00, 0x00, 0x02, 0x08, 0x02, 0x00, 0x00, 0x00, 0xF0, 0xCA, 0xEA, 0x34, 0x00, 0x00, 0x00, 0x13, 0x49, 0x44, 0x41, 0x54, 0x78,
    0xDA, 0x63, 0xF8, 0xCF, 0xC0, 0x00, 0x44, 0x60, 0xE2, 0x3F, 0x03, 0x32, 0x07, 0x00, 0x67, 0xB2, 0x07, 0xF9, 0xF7, 0x92, 0x56,
    0x82, 0x00, 0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, 0xAE, 0x42, 0x60, 0x82};

// A 20 mm cube whose bottom, front and left faces take the red half of the
// texture and the others the blue half, through one material whose map_Kd
// names the image in another case than its file's.
const char* const textured_cube_obj = R"(mtllib cube.mtl
v 0 0 0
v 20 0 0
v 20 20 0
v 0 20 0
v 0 0 20
v 20 0 20
v 20 20 20
v 0 20 20
vt 0.25 0.5
vt 0.75 0.5
usemtl Painted
f 1/1 3/1 2/1
f 1/1 4/1 3/1
f 1/1 2/1 6/1
f 1/1 6/1 5/1
f 1/1 5/1 8/1
f 1/1 8/1 4/1
f 5/2 6/2 7/2
f 5/2 7/2 8/2
f 4/2 8/2 7/2
f 4/2 7/2 3/2
f 2/2 3/2 7/2
f 2/2 7/2 6/2
)";

}  // namespace

TEST_CASE("An OBJ file with its MTL file and texture beside it shows the texture in TextureImportDialog", "[Adapter][Import][Texture]")
{
    require_engine();
    // The files as they lie in a folder the user granted, or as the app unzips
    // them from an archive: the MTL file beside the OBJ file, the image in a folder.
    const std::string folder = device_dir + "/tmp/import/textured-cube";
    fs::remove_all(folder);
    const std::string obj = folder + "/cube.obj";
    write_text(obj, textured_cube_obj);

    SECTION("with its texture")
    {
        write_text(folder + "/cube.mtl", "newmtl Painted\nKd 1 1 1\nmap_Kd -s 1 1 1 Textures/Two_Colors.PNG\n");
        write_text(folder + "/textures/two_colors.png", std::string(two_color_png.begin(), two_color_png.end()));
        const orca::ImportedModels asked = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("textured-cube"), {});
        INFO(asked.message);
        REQUIRE(asked.status == orca::SceneStatus::success);
        REQUIRE(asked.texture);
        CHECK(fs::exists(asked.texture_question.original_mesh));
        CHECK(fs::exists(asked.texture_question.original_colors));
        REQUIRE_FALSE(asked.texture_question.original_texture.empty());
        // set_texture_render_data(): the image in RGB, and every face on it
        // with the UVs its corners name, V turned as obj_to_textured_mesh() turns it.
        const OriginalTexture texture = read_original_texture(asked.texture_question.original_texture);
        REQUIRE(texture.sizes.size() == 1);
        CHECK(texture.sizes.front() == std::array<std::uint32_t, 2>{4, 2});
        const std::vector<unsigned char>& pixels = texture.pixels.front();
        CHECK(std::vector<unsigned char>(pixels.begin(), pixels.begin() + 3) == std::vector<unsigned char>{255, 0, 0});
        CHECK(std::vector<unsigned char>(pixels.begin() + 9, pixels.begin() + 12) == std::vector<unsigned char>{0, 0, 255});
        REQUIRE(texture.faces.size() == 12);
        CHECK(std::all_of(texture.faces.begin(), texture.faces.end(), [](const std::int32_t id) { return id == 0; }));
        CHECK(texture.uvs.front()[0] == Catch::Approx(0.25f));
        CHECK(texture.uvs.front()[1] == Catch::Approx(0.5f));
        CHECK(texture.uvs.back()[0] == Catch::Approx(0.75f));

        // The texture's two colours are the painting's.
        orca::TexturePaintingRequest request;
        request.color_count = 2;
        const orca::TexturePainting painting = orca::texture_painting(obj, request, output_path("textured-cube-painting"));
        REQUIRE(painting.ok);
        REQUIRE(painting.cluster_colors.size() == 2);
        orca::TextureImportChoice skip;
        skip.answer = orca::TextureImportAnswer::skipped;
        const orca::ImportedModels loaded = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("textured-cube-skip"), {},
                                                               orca::ModelLoad::geometry, false, {}, skip);
        REQUIRE(loaded.objects.size() == 1);
    }
    SECTION("without its MTL file the geometry loads alone")
    {
        const orca::ImportedModels loaded = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("textured-cube-alone"), {});
        INFO(loaded.message);
        REQUIRE(loaded.status == orca::SceneStatus::success);
        CHECK_FALSE(loaded.texture);
        CHECK(loaded.objects.size() == 1);
    }
}

TEST_CASE("Orca's textured sphere shows its JPEG texture from a folder beside it", "[Adapter][Import][Texture]")
{
    require_engine();
    const std::string path = device_dir + "/data/texture_import/two_color_sphere/test_two_color_sphere_textured.obj";
    const orca::ImportedModels asked = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("textured-sphere"), {});
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.texture);
    REQUIRE_FALSE(asked.texture_question.original_texture.empty());
    const OriginalTexture texture = read_original_texture(asked.texture_question.original_texture);
    // Both materials name textures/two_color.jpg, which loads once.
    REQUIRE(texture.sizes.size() == 1);
    CHECK(texture.sizes.front() == std::array<std::uint32_t, 2>{8, 8});
    CHECK_FALSE(texture.faces.empty());
    CHECK(std::all_of(texture.faces.begin(), texture.faces.end(), [](const std::int32_t id) { return id == 0; }));
    // The load ended, and its texture is let go.
    orca::TextureImportChoice skip;
    skip.answer = orca::TextureImportAnswer::skipped;
    CHECK(orca::import_model(path, k2_plus_profiles(), {}, import_prefix("textured-sphere-skip"), {}, orca::ModelLoad::geometry, false, {}, skip)
              .objects.size() == 1);
}

TEST_CASE("A model that looks like metres offers to be scaled to millimetres", "[Adapter][Import]")
{
    require_engine();
    const std::string obj = device_dir + "/tmp/import/tiny.obj";
    write_text(obj, cube_obj(0.02));

    const orca::ImportedModels asked = orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("tiny"), {});
    INFO(asked.message);
    REQUIRE(asked.has_question);
    CHECK(asked.question.id == "model_in_meters");

    const orca::ImportedModels scaled =
        orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("tiny-yes"), {{"model_in_meters", true}});
    INFO(scaled.message);
    REQUIRE(scaled.status == orca::SceneStatus::success);
    REQUIRE(scaled.objects.size() == 1);
    CHECK(scaled.objects.front().instances.front().size_x == Catch::Approx(20.0));

    const orca::ImportedModels kept =
        orca::import_model(obj, k2_plus_profiles(), {}, import_prefix("tiny-no"), {{"model_in_meters", false}});
    REQUIRE(kept.objects.size() == 1);
    CHECK(kept.objects.front().instances.front().size_x == Catch::Approx(0.02));
}

TEST_CASE("The object menu mirrors a copy, centres it and drops it as the desktop app does", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("menu.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> placed = matrix_of(cube);

    SECTION("mirror along X: about the centre of its bounding box, still on the plate")
    {
        const orca::ModelInspection mirrored =
            orca::place_model({}, k2_plus_profiles(), placed, placed, true, orca::Manipulation::mirror_x, {});
        INFO(mirrored.message);
        REQUIRE(mirrored.status == orca::SceneStatus::success);
        CHECK(mirrored.instance_matrix[0] == Catch::Approx(-1.0));
        CHECK(mirrored.instance_matrix[5] == Catch::Approx(1.0));
        CHECK(mirrored.instance_matrix[12] == Catch::Approx(placed[12]));
        CHECK(mirrored.instance_matrix[14] == Catch::Approx(placed[14]));
    }

    SECTION("mirror along Z: the upside-down copy rests on the plate again")
    {
        const orca::ModelInspection mirrored =
            orca::place_model({}, k2_plus_profiles(), placed, placed, true, orca::Manipulation::mirror_z, {});
        REQUIRE(mirrored.status == orca::SceneStatus::success);
        CHECK(mirrored.instance_matrix[10] == Catch::Approx(-1.0));
        CHECK(mirrored.box_center[2] == Catch::Approx(10.0));
    }

    SECTION("center: over the centre of the plate, at the same height")
    {
        std::vector<double> aside = placed;
        aside[12] = 60.0;
        aside[13] = 80.0;
        const orca::ModelInspection centred =
            orca::place_model({}, k2_plus_profiles(), aside, aside, true, orca::Manipulation::center, {});
        REQUIRE(centred.status == orca::SceneStatus::success);
        CHECK(centred.box_center[0] == Catch::Approx(175.0));
        CHECK(centred.box_center[1] == Catch::Approx(175.0));
        CHECK(centred.instance_matrix[14] == Catch::Approx(placed[14]));
    }

    SECTION("drop: a copy that does not drop by itself comes down to the plate")
    {
        std::vector<double> lifted = placed;
        lifted[14] += 30.0;
        const orca::ModelInspection dropped =
            orca::place_model({}, k2_plus_profiles(), lifted, lifted, false, orca::Manipulation::drop, {});
        REQUIRE(dropped.status == orca::SceneStatus::success);
        CHECK(dropped.instance_matrix[14] == Catch::Approx(placed[14]));
    }
}

TEST_CASE("Objects are copied, pasted and cloned as the desktop app does", "[Adapter][Copy]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("copy.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> centred = matrix_of(cube);
    const std::vector<orca::PlateObject> plate = plate_of({}, centred);

    SECTION("pasted twice: each copy goes into the empty cell nearest to the cube")
    {
        const orca::ImportedModels pasted = orca::copy_objects(plate, plate, 2, orca::CopyPlacement::paste, k2_plus_profiles(), output_path("paste"));

        INFO(pasted.message);
        REQUIRE(pasted.status == orca::SceneStatus::success);
        REQUIRE(pasted.objects.size() == 2);
        REQUIRE(pasted.objects[0].instances.size() == 1);
        // The cells are the cube's size and 1 mm apart; the one under the cube is covered.
        const auto& first = pasted.objects[0].instances.front();
        const auto& second = pasted.objects[1].instances.front();
        CHECK(std::hypot(first.instance_matrix[12] - 175.0, first.instance_matrix[13] - 175.0) == Catch::Approx(21.0));
        CHECK(std::hypot(second.instance_matrix[12] - 175.0, second.instance_matrix[13] - 175.0) == Catch::Approx(21.0));
        CHECK(std::hypot(first.instance_matrix[12] - second.instance_matrix[12], first.instance_matrix[13] - second.instance_matrix[13]) > 20.0);
        CHECK(first.instance_matrix[14] == Catch::Approx(10.0));
        CHECK(first.volume_state == orca::VolumeState::inside);
        CHECK(!pasted.objects[0].mesh_path.empty());
        CHECK(pasted.objects[0].model_path != pasted.objects[1].model_path);
    }
    SECTION("kept: the copy of the second copy stands where that copy does")
    {
        std::vector<orca::PlateObject> two = plate;
        two[0].instances.push_back(two[0].instances.front());
        two[0].instances[1].matrix[12] = 100.0;
        std::vector<orca::PlateObject> sources = two;
        sources[0].instances.erase(sources[0].instances.begin());

        const orca::ImportedModels kept = orca::copy_objects(two, sources, 1, orca::CopyPlacement::keep, k2_plus_profiles(), output_path("keep"));

        INFO(kept.message);
        REQUIRE(kept.status == orca::SceneStatus::success);
        REQUIRE(kept.objects.size() == 1);
        REQUIRE(kept.objects[0].instances.size() == 1);
        CHECK(kept.objects[0].instances[0].instance_matrix[12] == Catch::Approx(100.0));
        CHECK(kept.objects[0].instances[0].instance_matrix[13] == Catch::Approx(175.0));
    }
    SECTION("several objects pasted keep their layout")
    {
        std::vector<orca::PlateObject> two = plate;
        two.push_back(two.front());
        two[0].instances[0].matrix[12] = 100.0;
        two[1].instances[0].matrix[12] = 150.0;

        const orca::ImportedModels pasted = orca::copy_objects(two, two, 1, orca::CopyPlacement::paste, k2_plus_profiles(), output_path("layout"));

        INFO(pasted.message);
        REQUIRE(pasted.status == orca::SceneStatus::success);
        REQUIRE(pasted.objects.size() == 2);
        const auto& a = pasted.objects[0].instances.front().instance_matrix;
        const auto& b = pasted.objects[1].instances.front().instance_matrix;
        CHECK(b[12] - a[12] == Catch::Approx(50.0));
        CHECK(b[13] == Catch::Approx(a[13]));
        // Wider than deep: the copies move on by the depth of the objects.
        CHECK(a[13] != Catch::Approx(175.0));
    }
    SECTION("nothing to copy is refused")
    {
        CHECK(orca::copy_objects(plate, {}, 1, orca::CopyPlacement::paste, k2_plus_profiles(), output_path("none")).status
              != orca::SceneStatus::success);
    }
    SECTION("a copied modifier joins another cube beside it, or keeps its place in a cube of the same file")
    {
        std::vector<orca::PlateObject> source = plate;
        const orca::ModelInspection added =
            orca::add_object_part(source.front(), "Cube", orca::VolumeType::modifier, k2_plus_profiles(), output_path("clip-part.mesh"));
        REQUIRE(added.status == orca::SceneStatus::success);
        orca::ObjectPart part;
        part.shape = "Cube";
        part.type = orca::VolumeType::modifier;
        part.matrix.assign(added.instance_matrix.begin(), added.instance_matrix.end());
        source.front().parts.push_back(part);
        std::vector<orca::PlateObject> target = plate;
        target[0].instances[0].matrix[12] = 100.0;

        const orca::ImportedModels beside =
            orca::paste_volumes(target, 0, 0, source.front(), {1}, false, k2_plus_profiles(), output_path("pasted-beside"));

        INFO(beside.message);
        REQUIRE(beside.status == orca::SceneStatus::success);
        REQUIRE(beside.objects.size() == 1);
        REQUIRE(beside.objects[0].parts.size() == 1);
        CHECK(beside.objects[0].parts[0].type == orca::VolumeType::modifier);
        CHECK(beside.selected_volume == 1);
        // Beside the right front corner of the cube, whose right side is 10 mm from its centre.
        CHECK(beside.objects[0].parts[0].matrix[12] >= 10.0 - 1e-6);
        CHECK(beside.objects[0].instances.front().instance_matrix[12] == Catch::Approx(100.0));

        const orca::ImportedModels kept =
            orca::paste_volumes(target, 0, 0, source.front(), {1}, true, k2_plus_profiles(), output_path("pasted-kept"));

        REQUIRE(kept.status == orca::SceneStatus::success);
        REQUIRE(kept.objects[0].parts.size() == 1);
        for (std::size_t index = 0; index < 16; ++index) {
            CHECK(kept.objects[0].parts[0].matrix[index] == Catch::Approx(part.matrix[index]).margin(1e-6));
        }
        CHECK(orca::paste_volumes(target, 0, 0, source.front(), {5}, false, k2_plus_profiles(), output_path("pasted-none")).status
              != orca::SceneStatus::success);
    }
}

TEST_CASE("A primitive joins the plate as an object of its own", "[Adapter][Copy]")
{
    require_engine();
    SECTION("a cylinder a tenth of the bed wide, on the empty plate's centre, printing with filament 1")
    {
        const orca::ImportedModels added = orca::add_primitive({}, "Cylinder", "Cylinder", k2_plus_profiles(), output_path("primitive"));

        INFO(added.message);
        REQUIRE(added.status == orca::SceneStatus::success);
        REQUIRE(added.objects.size() == 1);
        const orca::ImportedObject& cylinder = added.objects.front();
        CHECK(cylinder.name == "Cylinder");
        CHECK(cylinder.volume_name == "Cylinder");
        REQUIRE(cylinder.instances.size() == 1);
        // 10% of the K2 Plus's 350 mm bed.
        CHECK(cylinder.instances.front().size_x == Catch::Approx(35.0).margin(0.01));
        CHECK(cylinder.instances.front().size_z == Catch::Approx(35.0).margin(0.01));
        CHECK(cylinder.instances.front().instance_matrix[12] == Catch::Approx(175.0));
        CHECK(cylinder.instances.front().instance_matrix[13] == Catch::Approx(175.0));
        CHECK(cylinder.instances.front().box_center[2] == Catch::Approx(17.5).margin(0.01));
        const auto extruder = std::find(cylinder.settings.keys.begin(), cylinder.settings.keys.end(), "extruder");
        REQUIRE(extruder != cylinder.settings.keys.end());
        CHECK(cylinder.settings.values[extruder - cylinder.settings.keys.begin()] == "1");
    }
    SECTION("an unknown shape is refused")
    {
        CHECK(orca::add_primitive({}, "Pyramid", "Pyramid", k2_plus_profiles(), output_path("pyramid")).status != orca::SceneStatus::success);
    }
}

TEST_CASE("A primitive takes the size PrimitiveSizeDialog asks for", "[Adapter][PrimitiveSize]")
{
    require_engine();
    SECTION("a cube of 10 x 20 x 30 mm")
    {
        const orca::ImportedModels added = orca::add_primitive({}, "Cube", "Cube", k2_plus_profiles(), output_path("sized-cube"), {10.0, 20.0, 30.0});

        INFO(added.message);
        REQUIRE(added.status == orca::SceneStatus::success);
        REQUIRE(added.objects.size() == 1);
        REQUIRE(added.objects.front().instances.size() == 1);
        const orca::ModelInspection& cube = added.objects.front().instances.front();
        CHECK(cube.size_x == Catch::Approx(10.0).margin(0.01));
        CHECK(cube.size_y == Catch::Approx(20.0).margin(0.01));
        CHECK(cube.size_z == Catch::Approx(30.0).margin(0.01));
    }
    SECTION("a size of other count, or not above zero, leaves the default")
    {
        for (const std::vector<double>& size : {std::vector<double>{10.0, 20.0}, std::vector<double>{10.0, 0.0, 30.0}}) {
            const orca::ImportedModels added = orca::add_primitive({}, "Cube", "Cube", k2_plus_profiles(), output_path("unsized-cube"), size);

            INFO(added.message);
            REQUIRE(added.status == orca::SceneStatus::success);
            REQUIRE(added.objects.size() == 1);
            REQUIRE(added.objects.front().instances.size() == 1);
            // 10% of the K2 Plus's 350 mm bed.
            CHECK(added.objects.front().instances.front().size_x == Catch::Approx(35.0).margin(0.01));
        }
    }
}

// The triangles of a binary STL file, as their corners.
std::vector<std::array<float, 9>> stl_triangles(const std::string& path)
{
    const std::string data = read_file(path);
    std::vector<std::array<float, 9>> triangles;
    if (data.size() < 84) {
        return triangles;
    }
    const std::uint32_t count = read_u32(data, 80);
    for (std::uint32_t index = 0; index < count && 84 + (index + 1) * 50 <= data.size(); ++index) {
        std::array<float, 9> corners{};
        std::memcpy(corners.data(), data.data() + 84 + index * 50 + 12, sizeof(float) * 9);
        triangles.push_back(corners);
    }
    return triangles;
}

TEST_CASE("Export as one STL or DRC writes the whole object", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("export.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    SECTION("a cube as binary STL: its twelve triangles, 20 mm across")
    {
        const std::string path = output_path("export-cube.stl");
        const orca::MeshExport exported = orca::export_object_mesh(plate, 0, orca::MeshFormat::stl, k2_plus_profiles(), path);

        INFO(exported.message);
        REQUIRE(exported.status == orca::SceneStatus::success);
        CHECK(exported.warning.empty());
        const auto triangles = stl_triangles(path);
        REQUIRE(triangles.size() == 12);
        float min_x = std::numeric_limits<float>::max();
        float max_x = std::numeric_limits<float>::lowest();
        float min_z = std::numeric_limits<float>::max();
        float max_z = std::numeric_limits<float>::lowest();
        for (const auto& corners : triangles) {
            for (int corner = 0; corner < 3; ++corner) {
                min_x = std::min(min_x, corners[corner * 3]);
                max_x = std::max(max_x, corners[corner * 3]);
                min_z = std::min(min_z, corners[corner * 3 + 2]);
                max_z = std::max(max_z, corners[corner * 3 + 2]);
            }
        }
        CHECK(max_x - min_x == Catch::Approx(20.0).margin(1e-4));
        CHECK(max_z - min_z == Catch::Approx(20.0).margin(1e-4));
    }
    SECTION("a negative volume is taken out of the mesh")
    {
        std::vector<orca::PlateObject> holed = plate;
        const orca::ModelInspection added =
            orca::add_object_part(holed.front(), "Cylinder", orca::VolumeType::negative, k2_plus_profiles(), output_path("export-hole.mesh"));
        REQUIRE(added.status == orca::SceneStatus::success);
        orca::ObjectPart part;
        part.shape = "Cylinder";
        part.type = orca::VolumeType::negative;
        part.matrix.assign(added.instance_matrix.begin(), added.instance_matrix.end());
        holed.front().parts.push_back(through_hole(part));

        const std::string path = output_path("export-holed.stl");
        const orca::MeshExport exported = orca::export_object_mesh(holed, 0, orca::MeshFormat::stl, k2_plus_profiles(), path);

        INFO(exported.message);
        REQUIRE(exported.status == orca::SceneStatus::success);
        CHECK(exported.warning.empty());
        CHECK(stl_triangles(path).size() > 12);
    }
    SECTION("Draco: a file of the Draco format")
    {
        const std::string path = output_path("export-cube.drc");
        const orca::MeshExport exported = orca::export_object_mesh(plate, 0, orca::MeshFormat::drc, k2_plus_profiles(), path);

        INFO(exported.message);
        REQUIRE(exported.status == orca::SceneStatus::success);
        CHECK(read_file(path).rfind("DRACO", 0) == 0);
    }
    SECTION("an object the plate does not have is refused")
    {
        CHECK(orca::export_object_mesh(plate, 3, orca::MeshFormat::stl, k2_plus_profiles(), output_path("export-none.stl")).status
              != orca::SceneStatus::success);
    }
}

TEST_CASE("The File menu exports every object as one STL or as a file each", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("export-all.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> right = matrix_of(cube);
    right[12] += 60.0;
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    plate.push_back(plate_of({}, right).front());

    SECTION("every object merged where it stands")
    {
        const std::string path = output_path("export-all.stl");
        const orca::MeshExport exported = orca::export_meshes(plate, {}, false, orca::MeshFormat::stl, k2_plus_profiles(), path);
        INFO(exported.message);
        REQUIRE(exported.status == orca::SceneStatus::success);
        const auto triangles = stl_triangles(path);
        REQUIRE(triangles.size() == 24);
        float min_x = std::numeric_limits<float>::max();
        float max_x = std::numeric_limits<float>::lowest();
        for (const auto& corners : triangles) {
            for (int corner = 0; corner < 3; ++corner) {
                min_x = std::min(min_x, corners[corner * 3]);
                max_x = std::max(max_x, corners[corner * 3]);
            }
        }
        CHECK(max_x - min_x == Catch::Approx(80.0).margin(1e-3));
        CHECK(exported.paths.empty());
    }
    SECTION("a file per object, named after it")
    {
        const std::string path = output_path("export-each");
        const orca::MeshExport exported = orca::export_meshes(plate, {}, true, orca::MeshFormat::stl, k2_plus_profiles(), path);
        INFO(exported.message);
        REQUIRE(exported.status == orca::SceneStatus::success);
        REQUIRE(exported.paths.size() == 2);
        REQUIRE(exported.names.size() == 2);
        CHECK(stl_triangles(exported.paths[0]).size() == 12);
        CHECK(stl_triangles(exported.paths[1]).size() == 12);
    }
    SECTION("the selected copies alone")
    {
        const std::string path = output_path("export-selected.stl");
        const orca::MeshExport exported = orca::export_meshes(plate, {{1, 0}}, false, orca::MeshFormat::stl, k2_plus_profiles(), path);
        REQUIRE(exported.status == orca::SceneStatus::success);
        CHECK(stl_triangles(path).size() == 12);
        CHECK(orca::export_meshes(plate, {{2, 0}}, false, orca::MeshFormat::stl, k2_plus_profiles(), path).status != orca::SceneStatus::success);
    }
}

TEST_CASE("Replace 3D file gives a volume the mesh of another file", "[Adapter][Edit]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("replace.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    SECTION("the cube becomes the 2 x 20 x 10 mm block, the origins of both files together, on the plate")
    {
        const orca::ImportedModels replaced =
            orca::replace_volume(plate, 0, 0, device_dir + "/data/2x20x10.obj", k2_plus_profiles(), import_prefix("replaced"));

        INFO(replaced.message);
        REQUIRE(replaced.status == orca::SceneStatus::success);
        CHECK(replaced.notices.empty());
        REQUIRE(replaced.objects.size() == 1);
        const orca::ImportedObject& object = replaced.objects.front();
        CHECK(object.parts.empty());
        REQUIRE(object.instances.size() == 1);
        CHECK(object.instances.front().size_x == Catch::Approx(2.0).margin(1e-4));
        CHECK(object.instances.front().size_y == Catch::Approx(20.0).margin(1e-4));
        CHECK(object.instances.front().size_z == Catch::Approx(10.0).margin(1e-4));
        CHECK(object.instances.front().box_center[2] == Catch::Approx(5.0).margin(1e-4));
        // The volume moves by the difference of the meshes' offsets
        // (ModelVolume::source.mesh_offset): the block's corner is where the cube's was.
        CHECK(object.instances.front().box_center[0] == Catch::Approx(cube.instance_matrix[12] - 10.0 + 1.0).margin(1e-4));
        CHECK(object.instances.front().box_center[1] == Catch::Approx(cube.instance_matrix[13]).margin(1e-4));
        // The object of one volume takes the name of the new volume.
        CHECK(object.name == object.volume_name);
    }
    SECTION("a 3MF file of one volume replaces it as well")
    {
        // replace_volume_with_stl() reads the 3MF file's objects with read_from_file().
        const orca::ImportedModels block =
            orca::import_model(device_dir + "/data/2x20x10.obj", k2_plus_profiles(), {}, import_prefix("replace-block"), {});
        INFO(block.message);
        REQUIRE(block.status == orca::SceneStatus::success);
        const std::string project = output_path("replace-block.3mf");
        REQUIRE(orca::save_project(project, {plate_object_of(block.objects.front())}, k2_plus_profiles(), {orca::ProjectPlate()}).status
                == orca::SceneStatus::success);
        const orca::ImportedModels replaced = orca::replace_volume(plate, 0, 0, project, k2_plus_profiles(), import_prefix("replaced-3mf"));
        INFO(replaced.message);
        REQUIRE(replaced.status == orca::SceneStatus::success);
        REQUIRE(replaced.objects.size() == 1);
        REQUIRE(replaced.objects.front().instances.size() == 1);
        CHECK(replaced.objects.front().instances.front().size_x == Catch::Approx(2.0).margin(1e-4));
        CHECK(replaced.objects.front().instances.front().size_y == Catch::Approx(20.0).margin(1e-4));
        CHECK(replaced.objects.front().instances.front().size_z == Catch::Approx(10.0).margin(1e-4));
    }
    SECTION("a file that cannot be read changes nothing")
    {
        const orca::ImportedModels missing =
            orca::replace_volume(plate, 0, 0, device_dir + "/data/missing.obj", k2_plus_profiles(), import_prefix("replace-missing"));
        CHECK(missing.status != orca::SceneStatus::success);
        CHECK(missing.objects.empty());
    }
    SECTION("a volume the object does not have is refused")
    {
        CHECK(orca::replace_volume(plate, 0, 2, device_dir + "/data/2x20x10.obj", k2_plus_profiles(), import_prefix("replace-none")).status
              != orca::SceneStatus::success);
    }
}

TEST_CASE("Load... adds a volume from a file where it stood beside the object's own mesh", "[Adapter][Edit][LoadVolume]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("load-volume-cube"), {});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    const orca::ImportedObject& cube = imported.objects.front();
    // ModelVolume::source of the cube's mesh: its centre in the file, which the app keeps.
    CHECK(cube.volume_origin.mesh_offset[0] == Catch::Approx(10.0));
    CHECK(cube.volume_origin.mesh_offset[2] == Catch::Approx(10.0));
    // ModelObject::origin_translation: centre_around_origin() moved it by as much back.
    CHECK(cube.origin_translation[0] == Catch::Approx(-10.0));
    CHECK(cube.origin_translation[2] == Catch::Approx(-10.0));
    const std::vector<orca::PlateObject> plate{plate_object_of(cube)};
    const auto extruder_of = [](const orca::ModelSettings& settings) {
        const auto found = std::find(settings.keys.begin(), settings.keys.end(), "extruder");
        return found == settings.keys.end() ? std::string() : settings.values[found - settings.keys.begin()];
    };

    SECTION("a part: the block stands on the cube's left and bottom faces, as in the files")
    {
        const orca::ImportedModels loaded = orca::load_volume(plate, 0, device_dir + "/data/2x20x10.obj", "2x20x10.obj",
                                                              orca::VolumeType::part, k2_plus_profiles(), import_prefix("load-volume-part"));
        INFO(loaded.message);
        REQUIRE(loaded.status == orca::SceneStatus::success);
        CHECK(loaded.notices.empty());
        REQUIRE(loaded.objects.size() == 1);
        const orca::ImportedObject& object = loaded.objects.front();
        REQUIRE(object.parts.size() == 1);
        const orca::ImportedPart& part = object.parts.front();
        CHECK(part.name == "2x20x10.obj");
        CHECK(part.type == orca::VolumeType::part);
        CHECK(loaded.selected_volume == 1);
        // The block's mesh_offset (1, 10, 5) less the cube's (10, 10, 10).
        CHECK(object.matrix[12] == Catch::Approx(0.0).margin(1e-4));
        CHECK(part.matrix[12] == Catch::Approx(-9.0).margin(1e-4));
        CHECK(part.matrix[13] == Catch::Approx(0.0).margin(1e-4));
        CHECK(part.matrix[14] == Catch::Approx(-5.0).margin(1e-4));
        CHECK(part.origin.mesh_offset[0] == Catch::Approx(1.0));
        CHECK(part.origin.object_idx == 0);
        CHECK(part.origin.volume_idx == 1);
        // A part prints with the object's filament.
        const std::string object_extruder = extruder_of(object.settings);
        CHECK(extruder_of(part.settings) == (object_extruder.empty() ? "0" : object_extruder));
    }
    SECTION("a part of a file of several objects moves by the object's origin_translation")
    {
        // load_modifier(): each object of the file is centred and moved by
        // the difference of the origin translations, and the merged mesh
        // goes where its centre then is.
        const std::string amf = device_dir + "/tmp/import/stacked-part.amf";
        write_text(amf, stacked_cubes_amf());
        const orca::ImportedModels kept = orca::load_volume(plate, 0, amf, "stacked-part.amf", orca::VolumeType::part, k2_plus_profiles(),
                                                            import_prefix("load-volume-stacked"));
        std::vector<orca::PlateObject> centred = plate;
        centred.front().origin_translation = {0.0, 0.0, 0.0};
        const orca::ImportedModels plain = orca::load_volume(centred, 0, amf, "stacked-part.amf", orca::VolumeType::part, k2_plus_profiles(),
                                                             import_prefix("load-volume-stacked-plain"));
        INFO(kept.message);
        INFO(plain.message);
        REQUIRE(kept.status == orca::SceneStatus::success);
        REQUIRE(plain.status == orca::SceneStatus::success);
        REQUIRE(kept.objects.front().parts.size() == 1);
        REQUIRE(plain.objects.front().parts.size() == 1);
        const std::vector<double>& with = kept.objects.front().parts.front().matrix;
        const std::vector<double>& without = plain.objects.front().parts.front().matrix;
        CHECK(with[12] - without[12] == Catch::Approx(cube.origin_translation[0]).margin(1e-4));
        CHECK(with[13] - without[13] == Catch::Approx(cube.origin_translation[1]).margin(1e-4));
        CHECK(with[14] - without[14] == Catch::Approx(cube.origin_translation[2]).margin(1e-4));
        // The object keeps its origin translation.
        CHECK(kept.objects.front().origin_translation[0] == Catch::Approx(cube.origin_translation[0]));
    }
    SECTION("a modifier has no filament of its own")
    {
        const orca::ImportedModels loaded = orca::load_volume(plate, 0, device_dir + "/data/2x20x10.obj", "2x20x10.obj",
                                                              orca::VolumeType::modifier, k2_plus_profiles(), import_prefix("load-volume-modifier"));
        INFO(loaded.message);
        REQUIRE(loaded.status == orca::SceneStatus::success);
        REQUIRE(loaded.objects.size() == 1);
        REQUIRE(loaded.objects.front().parts.size() == 1);
        CHECK(loaded.objects.front().parts.front().type == orca::VolumeType::modifier);
        CHECK(extruder_of(loaded.objects.front().parts.front().settings) == "0");
    }
    SECTION("a file that cannot be read adds nothing and says so")
    {
        const orca::ImportedModels missing = orca::load_volume(plate, 0, device_dir + "/data/missing.obj", "missing.obj",
                                                               orca::VolumeType::part, k2_plus_profiles(), import_prefix("load-volume-missing"));
        CHECK(missing.status == orca::SceneStatus::success);
        CHECK(missing.objects.empty());
        REQUIRE(missing.notices.size() == 1);
        CHECK(missing.notices.front().id == "load_volume_failed");
    }
}

TEST_CASE("Reload from disk gives a volume the mesh its file has now", "[Adapter][Edit][Reload]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("reload-cube"), {});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    const std::vector<orca::PlateObject> plate{plate_object_of(imported.objects.front())};

    SECTION("a file of the volume's name holds the 2 x 20 x 10 mm block now")
    {
        const fs::path folder = fs::path(device_dir) / "tmp" / "reload-folder";
        fs::remove_all(folder);
        fs::create_directories(folder);
        const std::string changed = (folder / "20mm_cube.obj").string();
        fs::copy_file(device_dir + "/data/2x20x10.obj", changed, fs::copy_options::overwrite_existing);

        const orca::ImportedModels reloaded = orca::reload_volumes(plate, 0, {0}, changed, k2_plus_profiles(), import_prefix("reloaded"));
        INFO(reloaded.message);
        REQUIRE(reloaded.status == orca::SceneStatus::success);
        CHECK(reloaded.failed.empty());
        REQUIRE(reloaded.objects.size() == 1);
        const orca::ImportedObject& object = reloaded.objects.front();
        REQUIRE(object.instances.size() == 1);
        CHECK(object.instances.front().size_x == Catch::Approx(2.0).margin(1e-4));
        CHECK(object.instances.front().size_y == Catch::Approx(20.0).margin(1e-4));
        CHECK(object.instances.front().size_z == Catch::Approx(10.0).margin(1e-4));
        // The new volume keeps the old one's place in its file.
        CHECK(object.volume_origin.mesh_offset[0] == Catch::Approx(10.0));
        CHECK(object.volume_input_file == changed);
    }
    SECTION("a file of the volume's name with colours reloads its geometry without a question, as OrcaSlicer 2.5 does")
    {
        const fs::path folder = fs::path(device_dir) / "tmp" / "reload-colored";
        fs::remove_all(folder);
        fs::create_directories(folder);
        // The cube with red vertices at the bottom and blue ones at the top.
        std::string obj;
        std::istringstream cube(cube_obj(20.0));
        std::string line;
        while (std::getline(cube, line)) {
            if (line.rfind("v ", 0) == 0) {
                line += line.substr(line.rfind(' ') + 1) == "20" ? " 0 0 1" : " 1 0 0";
            }
            obj += line + "\n";
        }
        const std::string changed = (folder / "20mm_cube.obj").string();
        write_text(changed, obj);

        const orca::ImportedModels reloaded = orca::reload_volumes(plate, 0, {0}, changed, k2_plus_profiles(), import_prefix("reload-colored"));
        INFO(reloaded.message);
        REQUIRE(reloaded.status == orca::SceneStatus::success);
        CHECK_FALSE(reloaded.texture);
        REQUIRE(reloaded.objects.size() == 1);
        CHECK(reloaded.objects.front().painted.empty());
    }
    SECTION("a file of another name reloads nothing")
    {
        const orca::ImportedModels other =
            orca::reload_volumes(plate, 0, {0}, device_dir + "/data/2x20x10.obj", k2_plus_profiles(), import_prefix("reload-other"));
        CHECK(other.status == orca::SceneStatus::success);
        CHECK(other.objects.empty());
        CHECK(other.failed.empty());
    }
    SECTION("a file that cannot be read fails")
    {
        CHECK(orca::reload_volumes(plate, 0, {0}, device_dir + "/data/missing.obj", k2_plus_profiles(), import_prefix("reload-missing")).status
              != orca::SceneStatus::success);
    }
}

TEST_CASE("Mesh Boolean joins, subtracts and intersects two volumes of an object", "[Adapter][Edit][MeshBoolean]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("boolean-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    // The 2 x 20 x 10 mm block inside the cube, against its left and bottom faces.
    const orca::ImportedModels with_part = orca::load_volume({plate_object_of(imported.objects.front())}, 0, device_dir + "/data/2x20x10.obj",
                                                             "2x20x10.obj", orca::VolumeType::part, k2_plus_profiles(), import_prefix("boolean-part"));
    INFO(with_part.message);
    REQUIRE(with_part.status == orca::SceneStatus::success);
    REQUIRE(with_part.objects.size() == 1);
    // mcut leaves the faces the volumes share a few thousandths of a millimetre off.
    const orca::ImportedObject& object = with_part.objects.front();
    REQUIRE(object.parts.size() == 1);
    const std::vector<orca::PlateObject> plate{plate_object_of(object)};

    SECTION("a union takes the tool away, after a step of its own")
    {
        const orca::ImportedModels joined = orca::mesh_boolean(plate, 0, 0, 1, orca::MeshBooleanOperation::union_, false, k2_plus_profiles(),
                                                               import_prefix("boolean-union"));
        INFO(joined.message);
        REQUIRE(joined.status == orca::SceneStatus::success);
        REQUIRE(joined.objects.size() == 2);
        // Before the tool went: the result in the source's place, the tool beside it.
        CHECK(joined.objects[0].parts.size() == 1);
        const orca::ImportedObject& result = joined.objects[1];
        CHECK(result.parts.empty());
        CHECK(result.volume_name == object.volume_name + " - union");
        CHECK(joined.selected_volume == 0);
        REQUIRE(result.instances.size() == 1);
        CHECK(result.instances.front().size_x == Catch::Approx(20.0).margin(0.01));
        CHECK(result.instances.front().size_z == Catch::Approx(20.0).margin(0.01));
    }
    SECTION("a difference keeps the tool unless asked")
    {
        const orca::ImportedModels subtracted = orca::mesh_boolean(plate, 0, 0, 1, orca::MeshBooleanOperation::difference, false,
                                                                   k2_plus_profiles(), import_prefix("boolean-difference"));
        INFO(subtracted.message);
        REQUIRE(subtracted.status == orca::SceneStatus::success);
        REQUIRE(subtracted.objects.size() == 1);
        const orca::ImportedObject& result = subtracted.objects.front();
        REQUIRE(result.parts.size() == 1);
        CHECK(result.volume_name == object.volume_name + " - difference");
        CHECK(result.parts.front().name == "2x20x10.obj");
    }
    SECTION("an intersection that deletes its input leaves the block alone")
    {
        const orca::ImportedModels shared = orca::mesh_boolean(plate, 0, 0, 1, orca::MeshBooleanOperation::intersection, true,
                                                               k2_plus_profiles(), import_prefix("boolean-intersection"));
        INFO(shared.message);
        REQUIRE(shared.status == orca::SceneStatus::success);
        REQUIRE(shared.objects.size() == 2);
        const orca::ImportedObject& result = shared.objects[1];
        CHECK(result.parts.empty());
        REQUIRE(result.instances.size() == 1);
        CHECK(result.instances.front().size_x == Catch::Approx(2.0).margin(0.01));
        CHECK(result.instances.front().size_z == Catch::Approx(10.0).margin(0.01));
    }
}

TEST_CASE("A deleted filament's colour goes to the one that takes its place, and the later filaments come one lower", "[Adapter][Scene][PaintRenumber]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("renumber.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {profiles.filament, profiles.filament, profiles.filament};

    // The top of the cube in filament 3, its foot in filament 2.
    const orca::PaintingState opened = orca::begin_painting(plate.front(), orca::PaintKind::color, profiles, output_path("renumber-paint"));
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    const std::vector<double> center = matrix_of(cube);
    orca::PaintStroke top;
    top.origin[0] = center[12];
    top.origin[1] = center[13];
    top.origin[2] = 100.0;
    top.direction[2] = -1.0;
    top.state = 3;
    top.radius = 6.0;
    REQUIRE(orca::paint(top, output_path("renumber-paint")).hit);
    orca::PaintStroke foot = top;
    foot.origin[0] = center[12] + 100.0;
    foot.origin[2] = 0.5;
    foot.direction[0] = -1.0;
    foot.direction[2] = 0.0;
    foot.state = 2;
    foot.tool = orca::PaintTool::height_range;
    foot.cursor_height = 1.0;
    REQUIRE(orca::paint(foot, output_path("renumber-paint")).hit);
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE(closed.status == orca::SceneStatus::success);
    plate.front().painted = closed.facets;

    const auto states_of = [&profiles](const orca::PlateObject& object, const std::string& name) {
        const orca::PaintingState colors = orca::painted_colors(object, profiles, output_path(name));
        INFO(colors.message);
        REQUIRE(colors.status == orca::SceneStatus::success);
        return std::set<int>(colors.states.begin(), colors.states.end());
    };
    const auto renumbered = [&](int count, int deleted, int replace, const std::string& name) {
        const orca::PaintingState result = orca::renumber_painted_filaments(plate.front(), count, deleted, replace, profiles, output_path(name));
        INFO(result.message);
        REQUIRE(result.status == orca::SceneStatus::success);
        CHECK(result.part_facets.empty());
        orca::PlateObject after = plate.front();
        after.painted = result.facets;
        return states_of(after, name + "-colors");
    };
    CHECK(states_of(plate.front(), "renumber-before") == std::set<int>{2, 3});

    SECTION("deleting filament 2 takes its colour away, and filament 3 becomes 2")
    {
        CHECK(renumbered(2, 2, 0, "renumber-deleted") == std::set<int>{2});
    }
    SECTION("merging filament 2 into filament 1 paints its facets with filament 1")
    {
        CHECK(renumbered(2, 2, 1, "renumber-merged") == std::set<int>{1, 2});
    }
    SECTION("fewer filaments take the colours beyond them away")
    {
        CHECK(renumbered(2, 0, 0, "renumber-fewer") == std::set<int>{2});
    }
}

TEST_CASE("A painting tool paints every model part of its object", "[Adapter][Scene][PaintParts]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("paint-parts-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    const orca::ImportedModels with_part = orca::load_volume({plate_object_of(imported.objects.front())}, 0, device_dir + "/data/2x20x10.obj",
                                                             "2x20x10.obj", orca::VolumeType::part, k2_plus_profiles(), import_prefix("paint-parts-part"));
    REQUIRE(with_part.status == orca::SceneStatus::success);
    // The block stands beside the cube.
    std::vector<double> beside = with_part.objects.front().parts.front().matrix;
    beside[12] -= 25.0;
    const orca::ImportedModels placed = orca::place_volume({plate_object_of(with_part.objects.front())}, 0, 1, beside, orca::Manipulation::move,
                                                           k2_plus_profiles(), import_prefix("paint-parts-placed"));
    INFO(placed.message);
    REQUIRE(placed.status == orca::SceneStatus::success);
    const orca::ImportedObject& object = placed.objects.front();
    const std::array<double, 16>& instance = object.instances.front().instance_matrix;
    const std::vector<double>& part = object.parts.front().matrix;

    const orca::PaintingState opened = orca::begin_painting(plate_object_of(object), orca::PaintKind::color, k2_plus_profiles(), output_path("paint-parts"));
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    // A stroke from above onto the block paints the block.
    orca::PaintStroke stroke;
    stroke.origin[0] = instance[12] + part[12];
    stroke.origin[1] = instance[13] + part[13];
    stroke.origin[2] = 100.0;
    stroke.direction[2] = -1.0;
    stroke.state = 1;
    const orca::PaintingState painted = orca::paint(stroke, output_path("paint-parts"));
    REQUIRE(painted.status == orca::SceneStatus::success);
    CHECK(painted.hit);
    REQUIRE(painted.volumes.size() == painted.meshes.size());
    CHECK(painted.volumes == std::vector<int>{1});
    // The height range from the plate up a millimetre paints the cube's foot
    // and the block's together, met on the cube.
    orca::PaintStroke band = stroke;
    band.origin[0] = instance[12] + 100.0;
    band.origin[1] = instance[13];
    band.origin[2] = 0.5;
    band.direction[0] = -1.0;
    band.direction[2] = 0.0;
    band.state = 2;
    band.tool = orca::PaintTool::height_range;
    band.cursor_height = 1.0;
    const orca::PaintingState banded = orca::paint(band, output_path("paint-parts"));
    REQUIRE(banded.status == orca::SceneStatus::success);
    CHECK(banded.hit);
    std::set<std::pair<int, int>> painted_states;
    for (std::size_t index = 0; index < banded.meshes.size(); ++index) {
        painted_states.emplace(banded.volumes[index], banded.states[index]);
    }
    CHECK(painted_states.count({0, 2}) == 1);
    CHECK(painted_states.count({1, 2}) == 1);
    // Remap filaments: what filament 2 painted, filament 3 paints, on every part.
    const orca::PaintingState remapped = orca::remap_painting({0, 2}, output_path("paint-parts"));
    REQUIRE(remapped.status == orca::SceneStatus::success);
    CHECK(remapped.can_undo);
    std::set<std::pair<int, int>> remapped_states;
    for (std::size_t index = 0; index < remapped.meshes.size(); ++index) {
        remapped_states.emplace(remapped.volumes[index], remapped.states[index]);
    }
    CHECK(remapped_states.count({0, 2}) == 0);
    CHECK(remapped_states.count({0, 3}) == 1);
    CHECK(remapped_states.count({1, 3}) == 1);
    // The block's stroke of filament 1 stays.
    CHECK(remapped_states.count({1, 1}) == 1);
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE(closed.status == orca::SceneStatus::success);
    // Both have their painting now.
    CHECK_FALSE(closed.facets.empty());
    REQUIRE(closed.part_facets.size() == 1);
    CHECK_FALSE(closed.part_facets.front().empty());
}

// The corners of a mesh file the engine wrote for the 3D view, placed by the
// column-major matrix.
std::vector<std::array<double, 3>> mesh_corners(const std::string& path, const std::array<double, 16>& matrix)
{
    const std::string data = read_file(path);
    std::vector<std::array<double, 3>> corners;
    if (data.size() < 16) {
        return corners;
    }
    const std::uint32_t count = read_u32(data, 8);
    for (std::uint32_t vertex = 0; vertex < count && 16 + (vertex + 1) * 12 <= data.size(); ++vertex) {
        float v[3];
        std::memcpy(v, data.data() + 16 + vertex * 12, sizeof(v));
        std::array<double, 3> placed{};
        for (int axis = 0; axis < 3; ++axis) {
            placed[axis] = matrix[axis] * v[0] + matrix[4 + axis] * v[1] + matrix[8 + axis] * v[2] + matrix[12 + axis];
        }
        corners.push_back(placed);
    }
    return corners;
}

TEST_CASE("A brush stroke follows the finger's path on the screen over an edge of the model", "[Adapter][Scene][PaintPath]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("paint-path-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    const orca::ImportedObject& object = imported.objects.front();
    const std::array<double, 16>& instance = object.instances.front().instance_matrix;
    // The cube's centre, 10 mm from each of its faces.
    const double cx = instance[12];
    const double cy = instance[13];
    const double cz = instance[14];
    // The camera above the cube's +X side looks at it along the plane y = cy:
    // the finger goes from the middle of the top face to the middle of that
    // side, over the edge between them, the sphere of 1 mm painting.
    const std::array<double, 3> eye{cx + 60.0, cy, cz + 60.0};
    const auto stroke_to = [&](const double x, const double z) {
        orca::PaintStroke stroke;
        stroke.origin[0] = eye[0];
        stroke.origin[1] = eye[1];
        stroke.origin[2] = eye[2];
        stroke.direction[0] = x - eye[0];
        stroke.direction[1] = cy - eye[1];
        stroke.direction[2] = z - eye[2];
        stroke.state = 1;
        stroke.radius = 1.0;
        stroke.tool = orca::PaintTool::brush;
        return stroke;
    };
    // The edge's middle, which the paint reaches when it follows the path.
    const auto reaches_edge = [&](const orca::PaintingState& painted) {
        for (const std::string& mesh : painted.meshes) {
            for (const std::array<double, 3>& corner : mesh_corners(mesh, instance)) {
                if (std::hypot(corner[0] - (cx + 10.0), corner[1] - cy, corner[2] - (cz + 10.0)) < 1.5) {
                    return true;
                }
            }
        }
        return false;
    };
    // The finger's positions from the side back to the top, as the 3D view
    // casts them between its two touches; the top one last.
    const auto path_back_to_top = [&]() {
        std::vector<double> path;
        // An odd count, so that no ray goes through the edge itself.
        for (int step = 1; step <= 41; ++step) {
            const double t = step / 41.0;
            const orca::PaintStroke ray = stroke_to(cx + 10.0 - 10.0 * t, cz + 10.0 * t);
            path.insert(path.end(), {ray.origin[0], ray.origin[1], ray.origin[2], ray.direction[0], ray.direction[1], ray.direction[2]});
        }
        return path;
    };

    for (const bool along_path : {false, true}) {
        INFO("along the path: " << along_path);
        const std::string prefix = output_path(along_path ? "paint-path" : "paint-chord");
        REQUIRE(orca::begin_painting(plate_object_of(object), orca::PaintKind::color, k2_plus_profiles(), prefix).status == orca::SceneStatus::success);
        orca::PaintStroke top = stroke_to(cx, cz + 10.0);
        top.starts = true;
        const orca::PaintingState pressed = orca::paint(top, prefix);
        REQUIRE(pressed.status == orca::SceneStatus::success);
        REQUIRE(pressed.hit);
        orca::PaintStroke side = stroke_to(cx + 10.0, cz);
        if (along_path) {
            side.path = path_back_to_top();
        }
        const orca::PaintingState moved = orca::paint(side, prefix);
        REQUIRE(moved.status == orca::SceneStatus::success);
        CHECK(moved.hit);
        // get_projected_mouse_positions(): the path's hits on the two faces
        // are joined over the edge; a straight chord from the top to the side
        // passes 7 mm inside it.
        CHECK(reaches_edge(moved) == along_path);
        REQUIRE(orca::end_painting().status == orca::SceneStatus::success);
    }
}

// matrix with its offset moved by dz.
std::vector<double> raised(std::vector<double> matrix, double dz)
{
    matrix[14] += dz;
    return matrix;
}

TEST_CASE("A volume moved, turned or scaled drops its object as GLCanvas3D does", "[Adapter][Edit][PlaceVolume]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("place-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    const orca::ImportedObject& cube = imported.objects.front();
    const double cube_z = cube.instances.front().instance_matrix[14];

    SECTION("a move above the plate drops the object back")
    {
        const orca::ImportedModels moved = orca::place_volume({plate_object_of(cube)}, 0, 0, raised(cube.matrix, 10.0), orca::Manipulation::move,
                                                              k2_plus_profiles(), import_prefix("place-up"));
        INFO(moved.message);
        REQUIRE(moved.status == orca::SceneStatus::success);
        REQUIRE(moved.objects.size() == 1);
        CHECK(moved.selected_volume == 0);
        CHECK(moved.objects.front().matrix[14] == Catch::Approx(cube.matrix[14] + 10.0));
        CHECK(moved.objects.front().instances.front().instance_matrix[14] == Catch::Approx(cube_z - 10.0));
    }
    SECTION("in the assembly view the object stays where the move left it")
    {
        // do_move() of CanvasAssembleView: no copy drops, and nothing rises.
        const orca::ImportedModels up = orca::place_volume({plate_object_of(cube)}, 0, 0, raised(cube.matrix, 10.0), orca::Manipulation::move,
                                                           k2_plus_profiles(), import_prefix("place-assembly-up"), true);
        INFO(up.message);
        REQUIRE(up.status == orca::SceneStatus::success);
        CHECK(up.objects.front().matrix[14] == Catch::Approx(cube.matrix[14] + 10.0));
        CHECK(up.objects.front().instances.front().instance_matrix[14] == Catch::Approx(cube_z));
        const orca::ImportedModels under = orca::place_volume({plate_object_of(cube)}, 0, 0, raised(cube.matrix, -100.0), orca::Manipulation::move,
                                                              k2_plus_profiles(), import_prefix("place-assembly-under"), true);
        REQUIRE(under.status == orca::SceneStatus::success);
        CHECK(under.objects.front().matrix[14] == Catch::Approx(cube.matrix[14] - 100.0));
    }
    SECTION("a move that takes the whole object below the plate keeps its top above it")
    {
        // Selection::ensure_not_below_bed(): the top 0.05 mm above the plate, sunk otherwise.
        const orca::ImportedModels moved = orca::place_volume({plate_object_of(cube)}, 0, 0, raised(cube.matrix, -100.0), orca::Manipulation::move,
                                                              k2_plus_profiles(), import_prefix("place-under"));
        INFO(moved.message);
        REQUIRE(moved.status == orca::SceneStatus::success);
        CHECK(moved.objects.front().matrix[14] == Catch::Approx(cube.matrix[14] - 100.0 + 80.05));
        CHECK(moved.objects.front().instances.front().instance_matrix[14] == Catch::Approx(cube_z));

        const std::vector<double> placed(cube.instances.front().instance_matrix.begin(), cube.instances.front().instance_matrix.end());
        std::vector<double> under = placed;
        under[14] -= 100.0;
        const orca::ModelInspection copy =
            orca::place_model(plate_object_of(cube), k2_plus_profiles(), placed, under, true, orca::Manipulation::move, {});
        INFO(copy.message);
        REQUIRE(copy.status == orca::SceneStatus::success);
        CHECK(copy.instance_matrix[14] == Catch::Approx(placed[14] - 100.0 + 80.05));
    }

    const orca::ImportedModels with_part = orca::load_volume({plate_object_of(cube)}, 0, device_dir + "/data/2x20x10.obj", "2x20x10.obj",
                                                             orca::VolumeType::part, k2_plus_profiles(), import_prefix("place-part"));
    INFO(with_part.message);
    REQUIRE(with_part.status == orca::SceneStatus::success);
    const orca::ImportedObject& object = with_part.objects.front();
    REQUIRE(object.parts.size() == 1);
    const double object_z = object.instances.front().instance_matrix[14];
    const std::vector<double> sunk = raised(object.parts.front().matrix, -5.0);

    SECTION("a move into the plate leaves the object sunk")
    {
        const orca::ImportedModels moved = orca::place_volume({plate_object_of(object)}, 0, 1, sunk, orca::Manipulation::move,
                                                              k2_plus_profiles(), import_prefix("place-down"));
        INFO(moved.message);
        REQUIRE(moved.status == orca::SceneStatus::success);
        const orca::ImportedObject& result = moved.objects.front();
        CHECK(moved.selected_volume == 1);
        REQUIRE(result.parts.size() == 1);
        CHECK(result.parts.front().matrix[14] == Catch::Approx(sunk[14]));
        CHECK(result.instances.front().instance_matrix[14] == Catch::Approx(object_z));
        CHECK(result.instances.front().size_z == Catch::Approx(25.0).margin(0.01));
    }
    SECTION("a turn or a scale of an object that stood on the plate lifts it back")
    {
        const orca::ImportedModels turned = orca::place_volume({plate_object_of(object)}, 0, 1, sunk, orca::Manipulation::rotate,
                                                               k2_plus_profiles(), import_prefix("place-turn"));
        INFO(turned.message);
        REQUIRE(turned.status == orca::SceneStatus::success);
        CHECK(turned.objects.front().instances.front().instance_matrix[14] == Catch::Approx(object_z + 5.0));
    }
}

TEST_CASE("A volume selected alone is described by its own sphere and boxes", "[Adapter][Edit][DescribeVolume]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("describe-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    const orca::ImportedModels with_part = orca::load_volume({plate_object_of(imported.objects.front())}, 0, device_dir + "/data/2x20x10.obj",
                                                             "2x20x10.obj", orca::VolumeType::part, k2_plus_profiles(), import_prefix("describe-part"));
    REQUIRE(with_part.status == orca::SceneStatus::success);
    const orca::ImportedObject& object = with_part.objects.front();
    REQUIRE(object.parts.size() == 1);
    const std::array<double, 16>& instance = object.instances.front().instance_matrix;
    const std::vector<double> placement(instance.begin(), instance.end());

    const orca::VolumeDescription described = orca::describe_volume(plate_object_of(object), k2_plus_profiles(), placement, 1);
    INFO(described.message);
    REQUIRE(described.status == orca::SceneStatus::success);
    // The block's sphere is the one through its corners, about its own centre.
    const std::vector<double>& part = object.parts.front().matrix;
    for (int i = 0; i < 3; ++i) {
        CHECK(described.sphere_center[i] == Catch::Approx(instance[12 + i] + part[12 + i]).margin(0.001));
    }
    CHECK(described.sphere_radius == Catch::Approx(0.5 * std::sqrt(2.0 * 2.0 + 20.0 * 20.0 + 10.0 * 10.0)).margin(0.001));
    // World, Instance and Local: the copy and the block are not turned.
    for (int type = 0; type < 3; ++type) {
        CHECK(described.box_sizes[type][0] == Catch::Approx(2.0).margin(0.001));
        CHECK(described.box_sizes[type][1] == Catch::Approx(20.0).margin(0.001));
        CHECK(described.box_sizes[type][2] == Catch::Approx(10.0).margin(0.001));
    }
    // Plater::show_object_info(): the block's own volume, triangles and open edges.
    CHECK(described.mesh_volume == Catch::Approx(2.0 * 20.0 * 10.0).margin(0.01));
    CHECK(described.facet_count == 12);
    CHECK(described.open_edges == 0);
    // ... and the object's: both its model parts.
    CHECK(imported.objects.front().instances.front().volume == Catch::Approx(8000.0).margin(0.01));
    CHECK(object.instances.front().volume == Catch::Approx(8400.0).margin(0.01));
    CHECK(object.instances.front().facet_count == 24);
    CHECK(orca::describe_volume(plate_object_of(object), k2_plus_profiles(), placement, 2).status != orca::SceneStatus::success);
}

TEST_CASE("A volume dropped on another takes its place", "[Adapter][Edit][MoveVolume]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("move-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    const orca::ImportedModels with_part = orca::load_volume({plate_object_of(imported.objects.front())}, 0, device_dir + "/data/2x20x10.obj",
                                                             "2x20x10.obj", orca::VolumeType::part, k2_plus_profiles(), import_prefix("move-part"));
    REQUIRE(with_part.status == orca::SceneStatus::success);
    REQUIRE(with_part.objects.front().parts.size() == 1);
    const std::string block = with_part.objects.front().parts.front().name;

    // ObjectList::OnDrop(): the cube, dropped on the block, follows it.
    const orca::ImportedModels moved = orca::move_volume({plate_object_of(with_part.objects.front())}, 0, 0, 1, k2_plus_profiles(),
                                                         import_prefix("move-own"));
    INFO(moved.message);
    REQUIRE(moved.status == orca::SceneStatus::success);
    REQUIRE(moved.objects.size() == 1);
    REQUIRE(moved.objects.front().parts.size() == 1);
    CHECK(moved.objects.front().volume_name == block);
    CHECK(moved.objects.front().parts.front().name != block);
    CHECK(moved.selected_volume == 1);
    CHECK(moved.objects.front().instances.front().volume == Catch::Approx(8400.0).margin(0.01));
}

TEST_CASE("The object's own mesh is deleted and its part takes its place, but not the last solid part", "[Adapter][Edit][DeleteVolume]")
{
    require_engine();
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("delete-cube"), {});
    REQUIRE(imported.status == orca::SceneStatus::success);
    const orca::ImportedModels with_part = orca::load_volume({plate_object_of(imported.objects.front())}, 0, device_dir + "/data/2x20x10.obj",
                                                             "2x20x10.obj", orca::VolumeType::part, k2_plus_profiles(), import_prefix("delete-part"));
    REQUIRE(with_part.status == orca::SceneStatus::success);
    REQUIRE(with_part.objects.front().parts.size() == 1);

    // del_subobject_from_object(): the block alone is left, and lands on the bed.
    const orca::ImportedModels deleted = orca::edit_object({plate_object_of(with_part.objects.front())}, 0, orca::ObjectEdit::delete_volume, 0,
                                                           k2_plus_profiles(), import_prefix("delete-own"), {});
    INFO(deleted.message);
    REQUIRE(deleted.status == orca::SceneStatus::success);
    REQUIRE(deleted.objects.size() == 1);
    const orca::ImportedObject& block = deleted.objects.front();
    CHECK(block.parts.empty());
    CHECK(block.instances.front().volume == Catch::Approx(400.0).margin(0.01));
    CHECK(block.instances.front().box_center[2] - 0.5 * block.instances.front().size_z == Catch::Approx(0.0).margin(0.001));

    // The last solid part stays, with OrcaSlicer's message.
    const orca::ImportedModels refused = orca::edit_object({plate_object_of(block)}, 0, orca::ObjectEdit::delete_volume, 0,
                                                           k2_plus_profiles(), import_prefix("delete-last"), {});
    CHECK(refused.objects.empty());
    REQUIRE(refused.notices.size() == 1);
    CHECK(refused.notices.front().id == "delete_last_solid_part");
}

// The value of key among settings; empty when they do not set it.
std::string setting_of(const orca::ModelSettings& settings, const std::string& key)
{
    const auto found = std::find(settings.keys.begin(), settings.keys.end(), key);
    return found == settings.keys.end() ? std::string() : settings.values[found - settings.keys.begin()];
}

orca::ModelSettings settings_of(const std::vector<std::pair<std::string, std::string>>& entries)
{
    orca::ModelSettings settings;
    for (const auto& [key, value] : entries) {
        settings.keys.push_back(key);
        settings.values.push_back(value);
    }
    return settings;
}

TEST_CASE("Paste Process Settings gives an item the settings copied from another", "[Adapter][Settings]")
{
    require_engine();
    SECTION("an object takes every copied setting and keeps its filament")
    {
        const orca::PastedSettings pasted = orca::paste_model_settings(
            settings_of({{"layer_height", "0.12"}, {"wall_loops", "4"}, {"extruder", "2"}}),
            settings_of({{"extruder", "3"}, {"sparse_infill_density", "10%"}}),
            false,
            {});

        INFO(pasted.message);
        REQUIRE(pasted.status == orca::SceneStatus::success);
        CHECK(pasted.settings.keys.size() == 3);
        CHECK(setting_of(pasted.settings, "layer_height") == "0.12");
        CHECK(setting_of(pasted.settings, "wall_loops") == "4");
        CHECK(setting_of(pasted.settings, "extruder") == "3");
        CHECK(setting_of(pasted.settings, "sparse_infill_density").empty());
    }
    SECTION("a part takes what differs from its object, none of the object's own options, and keeps its filament")
    {
        const orca::PastedSettings pasted = orca::paste_model_settings(
            settings_of({{"layer_height", "0.11"}, {"wall_loops", "5"}, {"sparse_infill_density", "37%"}}),
            settings_of({{"extruder", "2"}, {"bottom_shell_layers", "9"}}),
            true,
            settings_of({{"wall_loops", "5"}, {"top_shell_layers", "17"}}));

        INFO(pasted.message);
        REQUIRE(pasted.status == orca::SceneStatus::success);
        CHECK(setting_of(pasted.settings, "sparse_infill_density") == "37%");
        // The object has it already.
        CHECK(setting_of(pasted.settings, "wall_loops").empty());
        // An option of the object alone.
        CHECK(setting_of(pasted.settings, "layer_height").empty());
        // What the object sets and the clipboard does not goes back to the process preset.
        CHECK_FALSE(setting_of(pasted.settings, "top_shell_layers").empty());
        CHECK(setting_of(pasted.settings, "top_shell_layers") != "17");
        CHECK(setting_of(pasted.settings, "bottom_shell_layers").empty());
        CHECK(setting_of(pasted.settings, "extruder") == "2");
    }
    SECTION("an item without a filament of its own gets none")
    {
        const orca::PastedSettings pasted =
            orca::paste_model_settings(settings_of({{"wall_loops", "3"}, {"extruder", "2"}}), {}, false, {});
        REQUIRE(pasted.status == orca::SceneStatus::success);
        CHECK(setting_of(pasted.settings, "extruder").empty());
        CHECK(setting_of(pasted.settings, "wall_loops") == "3");
    }
}

TEST_CASE("A sliced plate tells what its G-code does wrong, as the desktop's notifications do", "[Adapter]")
{
    require_engine();
    SECTION("a cube in the middle of the plate tells nothing and may be printed")
    {
        const orca::SliceResult result = orca::slice("notices", plate_of({}), output_path("notices.gcode"), {}, k2_plus_profiles(), {}, {});
        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        CHECK(result.notices.empty());
        CHECK(result.print_ready);
        CHECK_FALSE(result.post_process_skipped);
    }
    SECTION("a skirt beyond the plate is an error of the G-code, which is not printed")
    {
        const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("notices.mesh"), {});
        REQUIRE(cube.status == orca::SceneStatus::success);
        std::vector<double> placement(cube.instance_matrix.begin(), cube.instance_matrix.end());
        placement[12] = 12.0;
        std::vector<orca::PlateObject> objects = plate_of({}, placement);
        // The brim would be clipped to the bed (make_brim()); the skirt is not.
        const orca::ModelSettings skirt = settings_of({{"skirt_loops", "1"}, {"skirt_distance", "30"}, {"brim_type", "no_brim"}});

        const orca::SliceResult result = orca::slice("notices-skirt", objects, output_path("notices-skirt.gcode"), {}, k2_plus_profiles(), skirt, {});
        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        std::string listed;
        for (const orca::SliceNotice& notice : result.notices) {
            listed += (notice.text.empty() ? std::string() : notice.text.front().msgid) + " | ";
        }
        INFO("notices: " + listed);
        // GLCanvas3D::_set_warning_notification(EWarning::ToolpathOutside)
        const auto outside = std::find_if(result.notices.begin(), result.notices.end(), [](const orca::SliceNotice& notice) {
            return !notice.text.empty() && notice.text.front().msgid == "A G-code path goes beyond the plate boundaries.";
        });
        REQUIRE(outside != result.notices.end());
        CHECK(outside->level == orca::SliceNoticeLevel::error);
        CHECK_FALSE(outside->step_warning);
        // GCodeProcessor::check_multi_extruder_gcode_valid() marks the paths
        // beyond the plate (gcode_check_result's 1 << 2), and
        // is_slice_result_ready_for_print() refuses them.
        CHECK_FALSE(result.print_ready);
    }
}

TEST_CASE("The menu's arrangement leaves the objects off the plate, and the bed fills with instances", "[Adapter][Copy]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("fill.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> centred = matrix_of(cube);

    SECTION("arranging the plate from a menu keeps the cube off it where it is")
    {
        std::vector<orca::PlateObject> plate = plate_of({}, centred);
        plate.push_back(plate.front());
        plate[0].instances[0].matrix[12] = 20.0;
        plate[1].instances[0].matrix[12] = 500.0;

        const orca::PlateInspection menu = orca::place_objects(plate, {}, k2_plus_profiles(), orca::PlateManipulation::arrange_plate, {});
        const orca::PlateInspection all = orca::place_objects(plate, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {});

        INFO(menu.message);
        REQUIRE(menu.status == orca::SceneStatus::success);
        REQUIRE(all.status == orca::SceneStatus::success);
        CHECK(menu.objects[0].instances[0].instance_matrix[12] == Catch::Approx(175.0).margin(1.0));
        CHECK(menu.objects[1].instances[0].instance_matrix[12] == Catch::Approx(500.0));
        CHECK(menu.objects[1].instances[0].volume_state == orca::VolumeState::outside);
        CHECK(all.objects[1].instances[0].volume_state == orca::VolumeState::inside);
    }
    SECTION("fill bed adds copies of the cube, and none lies across the plate edge")
    {
        const orca::PlateInspection filled =
            orca::place_objects(plate_of({}, centred), {true}, k2_plus_profiles(), orca::PlateManipulation::fill_bed, {}, -1);

        INFO(filled.message);
        REQUIRE(filled.status == orca::SceneStatus::success);
        REQUIRE(filled.objects.size() == 1);
        const auto& copies = filled.objects[0].instances;
        INFO(copies.size() << " copies");
        const auto inside = std::count_if(copies.begin(), copies.end(), [](const orca::ModelInspection& copy) {
            return copy.volume_state == orca::VolumeState::inside;
        });
        CHECK(inside > 50);
        CHECK(std::none_of(copies.begin(), copies.end(), [](const orca::ModelInspection& copy) {
            return copy.volume_state == orca::VolumeState::partly_outside;
        }));
    }
    SECTION("fill bed needs a selected object")
    {
        CHECK(orca::place_objects(plate_of({}, centred), {false}, k2_plus_profiles(), orca::PlateManipulation::fill_bed, {}, -1).status
              != orca::SceneStatus::success);
    }
}

TEST_CASE("An object added to the plate goes to its centre, or to the empty cell nearest to it", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection first = orca::inspect_model({}, k2_plus_profiles(), output_path("first.mesh"), {});
    REQUIRE(first.status == orca::SceneStatus::success);
    std::vector<double> placement = matrix_of(first);

    SECTION("beside a cube in the centre")
    {
        const orca::ModelInspection second = orca::inspect_model({}, k2_plus_profiles(), output_path("second.mesh"), plate_of({}, placement));

        INFO(second.message);
        REQUIRE(second.status == orca::SceneStatus::success);
        // Cells lie 10 mm apart, and one on the first cube's contour is covered:
        // the second cube stands 20 mm from the centre, next to the first.
        CHECK(std::hypot(second.instance_matrix[12] - 175.0, second.instance_matrix[13] - 175.0) == Catch::Approx(20.0));
        CHECK(second.instance_matrix[14] == Catch::Approx(10.0));
        CHECK(second.volume_state == orca::VolumeState::inside);
    }
    SECTION("in the centre, when the cube there was moved away")
    {
        placement[12] = 60.0;
        placement[13] = 60.0;

        const orca::ModelInspection second = orca::inspect_model({}, k2_plus_profiles(), output_path("second.mesh"), plate_of({}, placement));

        REQUIRE(second.status == orca::SceneStatus::success);
        CHECK(second.instance_matrix[12] == Catch::Approx(175.0));
        CHECK(second.instance_matrix[13] == Catch::Approx(175.0));
    }
    SECTION("in the centre, when the other cube is entirely off the plate")
    {
        placement[12] = -100.0;

        const orca::ModelInspection second = orca::inspect_model({}, k2_plus_profiles(), output_path("second.mesh"), plate_of({}, placement));

        REQUIRE(second.status == orca::SceneStatus::success);
        CHECK(second.instance_matrix[12] == Catch::Approx(175.0));
        CHECK(second.instance_matrix[13] == Catch::Approx(175.0));
    }
    SECTION("a plate object that cannot be read fails the inspection")
    {
        CHECK(orca::inspect_model({}, k2_plus_profiles(), output_path("second.mesh"), plate_of(device_dir + "/data/missing.stl", placement)).status
              == orca::SceneStatus::model_read_failed);
    }
}

TEST_CASE("An object over the plate boundary is not sliced", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("outside.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> placement(cube.instance_matrix.begin(), cube.instance_matrix.end());

    SECTION("across the edge")
    {
        placement[12] = 0.0;
    }
    SECTION("entirely off the plate")
    {
        placement[12] = -100.0;
    }
    const std::string output = output_path("outside.gcode");
    boost::filesystem::remove(output);

    const orca::SliceResult result = orca::slice("outside", plate_of({}, placement), output, {}, k2_plus_profiles(), {}, {});

    CHECK(result.status == orca::SliceStatus::invalid_print);
    CHECK_FALSE(result.message.empty());
    CHECK_FALSE(boost::filesystem::exists(output));
}

TEST_CASE("A manipulated object is placed as the desktop app commits it", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("placed.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    CHECK(cube.volume_state == orca::VolumeState::inside);
    const std::vector<double> centred(cube.instance_matrix.begin(), cube.instance_matrix.end());
    std::vector<double> placement = centred;

    SECTION("lifted above the plate, it drops onto it")
    {
        placement[12] = 100.0;
        placement[13] = 120.0;
        placement[14] = 40.0;

        const orca::ModelInspection placed = orca::place_model({}, k2_plus_profiles(), centred, placement, true, orca::Manipulation::move, {});

        REQUIRE(placed.status == orca::SceneStatus::success);
        CHECK(placed.instance_matrix[12] == Catch::Approx(100.0));
        CHECK(placed.instance_matrix[13] == Catch::Approx(120.0));
        CHECK(placed.instance_matrix[14] == Catch::Approx(10.0));
        CHECK(placed.size_z == Catch::Approx(20.0));
        CHECK(placed.facet_count == 12);
        CHECK(placed.volume_state == orca::VolumeState::inside);
        // The sphere through the cube's corners, and no rotation or scale.
        CHECK(placed.sphere_center[0] == Catch::Approx(100.0).margin(0.01));
        CHECK(placed.sphere_center[2] == Catch::Approx(10.0).margin(0.01));
        CHECK(placed.sphere_radius == Catch::Approx(10.0 * std::sqrt(3.0)).margin(0.01));
        CHECK(placed.rotation_degrees[2] == 0.0);
        CHECK(placed.unscaled_size[0] == Catch::Approx(20.0));
        CHECK(placed.box_center[1] == Catch::Approx(120.0));
    }
    SECTION("turned by 45 degrees, its bounding box grows")
    {
        const double c = std::sqrt(0.5);
        placement[0] = c;
        placement[1] = c;
        placement[4] = -c;
        placement[5] = c;

        const orca::ModelInspection placed = orca::place_model({}, k2_plus_profiles(), centred, placement, true, orca::Manipulation::move, {});

        REQUIRE(placed.status == orca::SceneStatus::success);
        CHECK(placed.size_x == Catch::Approx(20.0 * std::sqrt(2.0)));
        CHECK(placed.size_y == Catch::Approx(20.0 * std::sqrt(2.0)));
        CHECK(placed.size_z == Catch::Approx(20.0));
        CHECK(placed.rotation_degrees[2] == Catch::Approx(45.0));

        const orca::ModelInspection reset = orca::place_model({}, k2_plus_profiles(), placement, placement, true, orca::Manipulation::reset_rotation, {});

        REQUIRE(reset.status == orca::SceneStatus::success);
        CHECK(reset.size_x == Catch::Approx(20.0));
        CHECK(reset.rotation_degrees[2] == 0.0);
        CHECK(reset.instance_matrix[12] == Catch::Approx(175.0));
    }
    SECTION("scaled to twice its size about its centre, it rests on the plate")
    {
        placement[0] = 2.0;
        placement[5] = 2.0;
        placement[10] = 2.0;

        const orca::ModelInspection placed = orca::place_model({}, k2_plus_profiles(), centred, placement, true, orca::Manipulation::scale, {});

        REQUIRE(placed.status == orca::SceneStatus::success);
        CHECK(placed.size_z == Catch::Approx(40.0));
        CHECK(placed.unscaled_size[2] == Catch::Approx(20.0));
        CHECK(placed.instance_matrix[14] == Catch::Approx(20.0));
        // A move leaves the same sunk object sunk.
        CHECK(orca::place_model({}, k2_plus_profiles(), centred, placement, true, orca::Manipulation::move, {}).instance_matrix[14] == Catch::Approx(10.0));
    }
    SECTION("across the edge of the plate, it does not fit")
    {
        placement[12] = 0.0;
        CHECK(orca::place_model({}, k2_plus_profiles(), centred, placement, true, orca::Manipulation::move, {}).volume_state == orca::VolumeState::partly_outside);
    }
    SECTION("off the plate, it is outside")
    {
        placement[12] = -100.0;
        CHECK(orca::place_model({}, k2_plus_profiles(), centred, placement, true, orca::Manipulation::move, {}).volume_state == orca::VolumeState::outside);
    }
    SECTION("a cube offers its six faces, and lying on a side turns it")
    {
        const orca::FlatteningPlanes faces = orca::describe_flattening_planes({}, k2_plus_profiles(), placement);

        REQUIRE(faces.status == orca::SceneStatus::success);
        REQUIRE(faces.planes.size() == 6);
        // Rounded corners: 2 * k * N points for a square, k = 10.
        CHECK(faces.planes.front().vertices.size() == 3 * 80);

        const orca::ModelInspection laid = orca::place_model(
            {}, k2_plus_profiles(), placement, placement, true, orca::Manipulation::lay_on_face, {1.0, 0.0, 0.0});

        REQUIRE(laid.status == orca::SceneStatus::success);
        // The +X face now points down: the object's X axis maps to -Z.
        CHECK(laid.instance_matrix[2] == Catch::Approx(-1.0));
        CHECK(laid.instance_matrix[14] == Catch::Approx(10.0));
    }
    SECTION("with auto drop off, a lifted object stays up until auto drop is on again")
    {
        placement[14] = 40.0;

        const orca::ModelInspection lifted = orca::place_model({}, k2_plus_profiles(), centred, placement, false, orca::Manipulation::move, {});

        REQUIRE(lifted.status == orca::SceneStatus::success);
        CHECK(lifted.instance_matrix[14] == Catch::Approx(40.0));
        const std::vector<double> up(lifted.instance_matrix.begin(), lifted.instance_matrix.end());
        CHECK(orca::place_model({}, k2_plus_profiles(), up, up, false, orca::Manipulation::rotate, {}).instance_matrix[14] == Catch::Approx(40.0));

        const orca::ModelInspection dropped = orca::place_model({}, k2_plus_profiles(), up, up, true, orca::Manipulation::ensure_on_bed, {});

        CHECK(dropped.instance_matrix[14] == Catch::Approx(10.0));
    }
    SECTION("a placement that is not a matrix is rejected")
    {
        CHECK(orca::place_model({}, k2_plus_profiles(), centred, {1.0, 2.0}, true, orca::Manipulation::move, {}).status != orca::SceneStatus::success);
    }
}

TEST_CASE("The desktop app's jobs place the objects of the plate", "[Adapter][Scene]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("jobs.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> centred = matrix_of(cube);

    SECTION("arranged from a corner, a cube goes to the plate's best position")
    {
        std::vector<double> corner = centred;
        corner[12] = 20.0;
        corner[13] = 20.0;

        const orca::PlateInspection arranged = orca::place_objects(plate_of({}, corner), {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {});

        INFO(arranged.message);
        REQUIRE(arranged.status == orca::SceneStatus::success);
        REQUIRE(arranged.objects.size() == 1);
        // best_object_pos is the plate centre for the K2 Plus.
        CHECK(arranged.objects[0].instances.front().instance_matrix[12] == Catch::Approx(175.0).margin(1.0));
        CHECK(arranged.objects[0].instances.front().instance_matrix[13] == Catch::Approx(175.0).margin(1.0));
        CHECK(arranged.objects[0].instances.front().volume_state == orca::VolumeState::inside);
    }
    SECTION("two cubes on top of each other are arranged apart")
    {
        std::vector<orca::PlateObject> plate = plate_of({}, centred);
        plate.push_back(plate.front());

        const orca::PlateInspection arranged = orca::place_objects(plate, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {});

        INFO(arranged.message);
        REQUIRE(arranged.status == orca::SceneStatus::success);
        REQUIRE(arranged.objects.size() == 2);
        const auto& a = arranged.objects[0].instances.front().instance_matrix;
        const auto& b = arranged.objects[1].instances.front().instance_matrix;
        CHECK(std::max(std::abs(a[12] - b[12]), std::abs(a[13] - b[13])) >= 20.0);
        CHECK(arranged.objects[0].instances.front().volume_state == orca::VolumeState::inside);
        CHECK(arranged.objects[1].instances.front().volume_state == orca::VolumeState::inside);
    }
    SECTION("auto orient lays the selected cubes flat, or every cube when none is selected")
    {
        // Both cubes tipped onto an edge.
        const double c = std::sqrt(0.5);
        std::vector<double> tipped = centred;
        tipped[5] = c;
        tipped[6] = c;
        tipped[9] = -c;
        tipped[10] = c;
        std::vector<orca::PlateObject> plate = plate_of({}, tipped);
        plate.push_back(plate.front());
        plate[0].instances.front().matrix[12] = 100.0;
        plate[1].instances.front().matrix[12] = 250.0;

        const orca::PlateInspection selected = orca::place_objects(plate, {false, true}, k2_plus_profiles(), orca::PlateManipulation::auto_orient, {});

        INFO(selected.message);
        REQUIRE(selected.status == orca::SceneStatus::success);
        REQUIRE(selected.objects.size() == 2);
        CHECK(selected.objects[0].instances.front().size_z == Catch::Approx(20.0 * std::sqrt(2.0)).margin(0.01));
        CHECK(selected.objects[1].instances.front().size_z == Catch::Approx(20.0).margin(0.01));

        const orca::PlateInspection all = orca::place_objects(plate, {false, false}, k2_plus_profiles(), orca::PlateManipulation::auto_orient, {});

        REQUIRE(all.status == orca::SceneStatus::success);
        CHECK(all.objects[0].instances.front().size_z == Catch::Approx(20.0).margin(0.01));
        CHECK(all.objects[1].instances.front().size_z == Catch::Approx(20.0).margin(0.01));
    }
    SECTION("a placement that is not a matrix is rejected")
    {
        CHECK(orca::place_objects(plate_of({}, {1.0, 2.0}), {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {}).status
              != orca::SceneStatus::success);
    }
}

TEST_CASE("A 3MF file opens as a project with its settings or loads its geometry alone", "[Adapter][Project]")
{
    require_engine();
    // A BambuStudio project OrcaSlicer ships: an A1 mini's settings, a plate
    // and the codes the pressure advance pattern puts on its layers.
    const std::string project = device_dir + "/orca/resources/calib/pressure_advance/pa_pattern.3mf";

    SECTION("its geometry alone gathers around the plate's centre, and the presets stay")
    {
        const orca::ImportedModels imported = orca::import_model(project, k2_plus_profiles(), {}, import_prefix("3mf-geometry"), {});
        INFO(imported.message);
        REQUIRE(imported.status == orca::SceneStatus::success);
        REQUIRE_FALSE(imported.objects.empty());
        CHECK_FALSE(imported.project);
        CHECK_FALSE(imported.presets_changed);
        CHECK(imported.plates.empty());
        const auto& placed = imported.objects.front().instances.front().instance_matrix;
        CHECK(std::hypot(placed[12] - 175.0, placed[13] - 175.0) < 100.0);
    }

    SECTION("as a project, its presets are selected and its plate keeps its codes")
    {
        const orca::ImportedModels imported =
            orca::import_model(project, k2_plus_profiles(), {}, import_prefix("3mf-project"), {}, orca::ModelLoad::project);
        INFO(imported.message);
        REQUIRE(imported.status == orca::SceneStatus::success);
        REQUIRE_FALSE(imported.objects.empty());
        CHECK(imported.project);
        CHECK(imported.presets_changed);
        REQUIRE_FALSE(imported.plates.empty());
        CHECK_FALSE(imported.plates.front().layer_gcodes.empty());
        const orca::PresetState presets = orca::describe_presets();
        INFO(presets.selection.printer);
        CHECK(presets.selection.printer != k2_plus_profiles().printer);
        // A request made with the presets before the project, then one with
        // the project's printer, which no vendor installed.
        CHECK(orca::thumbnail_sizes(k2_plus_profiles()).status == orca::SceneStatus::success);
        const orca::ThumbnailSizes project_sizes = orca::thumbnail_sizes(presets.selection);
        INFO(project_sizes.message);
        CHECK(project_sizes.status == orca::SceneStatus::success);

        // The next tests start from the K2 Plus.
        const orca::PresetState restored =
            orca::select_preset(orca::PresetChoice::printer, k2_plus_profiles().printer, orca::PresetChangeAction::discard);
        REQUIRE(restored.status == orca::SceneStatus::success);
    }
}

TEST_CASE("A saved project opens again with its plates, their objects, settings and layer codes", "[Adapter][Project]")
{
    require_engine();
    const std::string project = output_path("saved-project.3mf");
    // The plates' pictures as the app renders them: 512 x 512 RGBA.
    const std::string picture = output_path("saved-project.rgba");
    {
        std::ofstream file(picture, std::ios::binary);
        const std::string pixels(512 * 512 * 4, char(200));
        file.write(pixels.data(), std::streamsize(pixels.size()));
    }
    // A cube in the middle of each of the K2 Plus' two plates; the second
    // stands 420 mm to the right of the first.
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("saved-project.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> first = matrix_of(cube);
    first[12] = 175.0;
    first[13] = 175.0;
    std::vector<double> second = first;
    second[12] = 420.0 + 175.0;
    std::vector<orca::PlateObject> objects = plate_of("", first);
    objects.push_back(plate_of("", second).front());

    std::vector<orca::ProjectPlate> plates(2);
    plates[0].settings.keys = {"curr_bed_type", "wipe_tower_x", "wipe_tower_y"};
    plates[0].settings.values = {"Textured PEI Plate", "40.000", "250.000"};
    orca::LayerGcode pause;
    pause.print_z = 2.0;
    pause.type = orca::LayerGcodeType::pause_print;
    plates[0].layer_gcodes = {pause};
    plates[0].thumbnail = {512, 512, picture};
    plates[1].name = "Brackets";
    plates[1].locked = true;
    plates[1].settings.keys = {"print_sequence", "wipe_tower_x", "wipe_tower_y"};
    plates[1].settings.values = {"by object", "60.000", "200.000"};
    orca::LayerGcode custom;
    custom.print_z = 3.0;
    custom.type = orca::LayerGcodeType::custom;
    custom.extra = "M117 Brackets";
    plates[1].layer_gcodes = {custom};
    plates[1].thumbnail = {512, 512, picture};

    const orca::ProjectSave saved = orca::save_project(project, objects, k2_plus_profiles(), plates);
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    const std::string archive = read_file(project);
    CHECK(archive.find("Metadata/plate_1.png") != std::string::npos);
    CHECK(archive.find("Metadata/plate_2.png") != std::string::npos);

    const orca::ImportedModels opened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("saved-project"), {}, orca::ModelLoad::project);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    CHECK(opened.project);
    // The objects stand where they stood, one on each plate.
    REQUIRE(opened.objects.size() == 2);
    CHECK(opened.objects[0].instances.front().instance_matrix[12] == Catch::Approx(175.0));
    CHECK(opened.objects[1].instances.front().instance_matrix[12] == Catch::Approx(595.0));
    REQUIRE(opened.plates.size() == 2);
    const auto setting = [](const orca::ProjectPlate& plate, const std::string& key) {
        const auto& keys = plate.settings.keys;
        const auto found = std::find(keys.begin(), keys.end(), key);
        return found == keys.end() ? std::string() : plate.settings.values[std::size_t(found - keys.begin())];
    };
    CHECK(opened.plates[0].name.empty());
    CHECK_FALSE(opened.plates[0].locked);
    CHECK(setting(opened.plates[0], "curr_bed_type") == "Textured PEI Plate");
    CHECK(setting(opened.plates[0], "wipe_tower_x") == "40.000");
    CHECK(setting(opened.plates[0], "wipe_tower_y") == "250.000");
    REQUIRE(opened.plates[0].layer_gcodes.size() == 1);
    CHECK(opened.plates[0].layer_gcodes.front().print_z == Catch::Approx(2.0));
    CHECK(opened.plates[0].layer_gcodes.front().type == orca::LayerGcodeType::pause_print);
    CHECK(opened.plates[1].name == "Brackets");
    CHECK(opened.plates[1].locked);
    CHECK(setting(opened.plates[1], "print_sequence") == "by object");
    CHECK(setting(opened.plates[1], "curr_bed_type").empty());
    CHECK(setting(opened.plates[1], "wipe_tower_x") == "60.000");
    CHECK(setting(opened.plates[1], "wipe_tower_y") == "200.000");
    REQUIRE(opened.plates[1].layer_gcodes.size() == 1);
    CHECK(opened.plates[1].layer_gcodes.front().print_z == Catch::Approx(3.0));
    CHECK(opened.plates[1].layer_gcodes.front().extra == "M117 Brackets");
    const orca::PresetState presets = orca::describe_presets();
    CHECK(presets.selection.printer == k2_plus_profiles().printer);
}

TEST_CASE("The presets with unsaved changes are listed for a project, and their changes go on request", "[Adapter][Project]")
{
    require_engine();
    const std::string printer = k2_plus_profiles().printer;
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, printer, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    REQUIRE(orca::describe_settings(orca::PresetKind::print, "Quality", {}).status == orca::SceneStatus::success);
    REQUIRE(orca::dirty_presets().presets.empty());

    REQUIRE(orca::change_setting(orca::PresetKind::print, "Quality", "layer_height", "0.16", {}).dirty);
    const orca::DirtyPresets dirty = orca::dirty_presets();
    REQUIRE(dirty.status == orca::SceneStatus::success);
    REQUIRE(dirty.presets.size() == 1);
    CHECK(dirty.presets.front().kind == orca::PresetKind::print);
    CHECK(dirty.presets.front().name == standard);
    // A system preset is saved under another name.
    CHECK_FALSE(dirty.presets.front().can_overwrite);
    CHECK_FALSE(dirty.presets.front().changes.empty());

    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
    CHECK(orca::dirty_presets().presets.empty());
    CHECK(orca::reset_project_presets().selection.process == standard);
}

TEST_CASE("A project keeps its designer, license and auxiliary files through a save", "[Adapter][Project]")
{
    require_engine();
    // What an opened project left besides its objects (keep_project_info).
    const fs::path kept = fs::path(device_dir) / "tmp" / "kept-project";
    fs::remove_all(kept);
    fs::create_directories(kept / "Auxiliaries" / "Model Pictures");
    write_text((kept / "info.json").string(),
               R"({"design_info":{"DesignId":"","Designer":"Orcinus","DesignerUserId":""},)"
               R"("model_info":{"cover_file":"","license":"CC-BY","description":"A cube","copyright":"","model_name":"Cube","origin":"","metadata_items":{}}})");
    write_text((kept / "Auxiliaries" / "Model Pictures" / "cover.png").string(), "picture");

    const std::string project = output_path("kept-project.3mf");
    const orca::ProjectSave saved = orca::save_project(project, plate_of(""), k2_plus_profiles(), {orca::ProjectPlate{}}, kept.string());
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    CHECK(read_file(project).find("Auxiliaries/Model Pictures/cover.png") != std::string::npos);

    const orca::ImportedModels opened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("kept-project"), {}, orca::ModelLoad::project);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    REQUIRE_FALSE(opened.project_info.empty());
    const std::string info = read_file((fs::path(opened.project_info) / "info.json").string());
    CHECK(info.find("\"Designer\":\"Orcinus\"") != std::string::npos);
    CHECK(info.find("\"license\":\"CC-BY\"") != std::string::npos);
    CHECK(info.find("\"description\":\"A cube\"") != std::string::npos);
    CHECK(read_file((fs::path(opened.project_info) / "Auxiliaries" / "Model Pictures" / "cover.png").string()) == "picture");
}

TEST_CASE("The errors a repair fixed stay with the volume, and a project keeps them", "[Adapter][Project]")
{
    require_engine();
    // A box 20 mm, and one more facet with two corners alike, which the
    // repair on import takes away (stl_check_facets_exact()); OrcaSlicer 2.4
    // does not record it (TriangleMesh::from_stl() keeps the stats under #if 0).
    const double v[8][3] = {{20, 20, 0}, {20, 0, 0}, {0, 0, 0}, {0, 20, 0}, {20, 20, 20}, {0, 20, 20}, {0, 0, 20}, {20, 0, 20}};
    const int f[13][3] = {{0, 1, 2}, {0, 2, 3}, {4, 5, 6}, {4, 6, 7}, {0, 4, 7}, {0, 7, 1}, {1, 7, 6},
                          {1, 6, 2}, {2, 6, 5}, {2, 5, 3}, {4, 0, 3}, {4, 3, 5}, {2, 2, 1}};
    std::ostringstream stl;
    stl << "solid box\n";
    for (const auto& face : f) {
        stl << "facet normal 0 0 0\nouter loop\n";
        for (const int index : face) {
            stl << "vertex " << v[index][0] << ' ' << v[index][1] << ' ' << v[index][2] << '\n';
        }
        stl << "endloop\nendfacet\n";
    }
    stl << "endsolid box\n";
    const std::string path = device_dir + "/tmp/import/repaired-box.stl";
    fs::create_directories(fs::path(path).parent_path());
    std::ofstream(path) << stl.str();

    const orca::ImportedModels imported = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("repaired"), {});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    const orca::MeshErrors read = imported.objects.front().volume_mesh_errors;
    CHECK(read.degenerate_facets == 0);
    CHECK(read.facets_removed == 0);
    CHECK(read.open_edges == 0);

    // What a project's mesh_stat told of the volume, handed back with it, is
    // saved with the project again and read again.
    orca::MeshErrors errors;
    errors.edges_fixed = 2;
    errors.degenerate_facets = 1;
    errors.facets_removed = 1;
    std::vector<orca::PlateObject> plate = plate_of(imported.objects.front().model_path);
    plate.front().volume_mesh_errors = errors;
    const std::string project = output_path("repaired-project.3mf");
    const orca::ProjectSave saved = orca::save_project(project, plate, k2_plus_profiles(), {orca::ProjectPlate{}});
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    const orca::ImportedModels opened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("repaired-project"), {}, orca::ModelLoad::project);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    REQUIRE(opened.objects.size() == 1);
    CHECK(opened.objects.front().volume_mesh_errors.edges_fixed == 2);
    CHECK(opened.objects.front().volume_mesh_errors.degenerate_facets == 1);
    CHECK(opened.objects.front().volume_mesh_errors.facets_removed == 1);
}

TEST_CASE("Export Generic 3MF writes the project without the production extension", "[Adapter][Project]")
{
    require_engine();
    const std::string project = output_path("split-project.3mf");
    const std::string generic = output_path("generic-project.3mf");
    REQUIRE(orca::save_project(project, plate_of(""), k2_plus_profiles(), {orca::ProjectPlate{}}).status == orca::SceneStatus::success);
    const orca::ProjectSave saved = orca::save_project(generic, plate_of(""), k2_plus_profiles(), {orca::ProjectPlate{}}, {}, 0, orca::SlicedPlates::generic);
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    // SaveStrategy::SplitModel puts the objects in files of their own; Silence alone keeps them in the model.
    CHECK(read_file(project).find("3D/Objects/") != std::string::npos);
    CHECK(read_file(generic).find("3D/Objects/") == std::string::npos);

    const orca::ImportedModels opened = orca::import_model(generic, k2_plus_profiles(), {}, import_prefix("generic-project"), {}, orca::ModelLoad::project);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    CHECK(opened.objects.size() == 1);
}

TEST_CASE("A sliced plate's 3MF file carries its G-code, its slice info and its first layer", "[Adapter][Project]")
{
    require_engine();
    orca::select_plate(0, 1);
    const std::string gcode = output_path("sliced-plate.gcode");
    const std::string slice_info = output_path("sliced-plate.slice.json");
    const orca::SliceResult result =
        orca::slice("sliced-plate", plate_of({}), gcode, {}, k2_plus_profiles(), {}, {}, {}, {}, {}, {}, {}, slice_info);
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    REQUIRE(result.slice_info_written);

    orca::ProjectPlate plate;
    plate.slice_info_path = slice_info;
    plate.gcode_path = gcode;
    const std::string sliced = output_path("sliced-plate.gcode.3mf");
    const orca::ProjectSave saved = orca::save_project(sliced, plate_of({}), k2_plus_profiles(), {plate}, {}, 0, orca::SlicedPlates::current);
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);

    // export_3mf() with WithGcode: the plate's G-code and its checksum, the
    // slice info, and the first layer of the current plate.
    std::set<std::string> entries;
    std::string slice_config;
    mz_zip_archive zip_archive;
    mz_zip_zero_struct(&zip_archive);
    REQUIRE(mz_zip_reader_init_file(&zip_archive, sliced.c_str(), 0) == MZ_TRUE);
    for (mz_uint index = 0; index < mz_zip_reader_get_num_files(&zip_archive); ++index) {
        mz_zip_archive_file_stat file_stat;
        if (mz_zip_reader_file_stat(&zip_archive, index, &file_stat) == MZ_TRUE) {
            entries.insert(file_stat.m_filename);
        }
    }
    std::size_t size = 0;
    if (void* data = mz_zip_reader_extract_file_to_heap(&zip_archive, "Metadata/slice_info.config", &size, 0)) {
        slice_config.assign(static_cast<const char*>(data), size);
        mz_free(data);
    }
    mz_zip_reader_end(&zip_archive);
    CHECK(entries.count("Metadata/plate_1.gcode") == 1);
    CHECK(entries.count("Metadata/plate_1.gcode.md5") == 1);
    CHECK(entries.count("Metadata/plate_1.json") == 1);
    INFO(slice_config);
    CHECK(slice_config.find("key=\"prediction\" value=\"0\"") == std::string::npos);
    CHECK(slice_config.find("key=\"prediction\"") != std::string::npos);
    CHECK(slice_config.find("key=\"weight\"") != std::string::npos);
    // The copy goes by the number load_plate() gave it, as the G-code labels it.
    CHECK(slice_config.find("identify_id=\"1\"") != std::string::npos);
    CHECK(slice_config.find("<filament id=\"1\"") != std::string::npos);

    // Plater::send_gcode() for a printer that takes a .gcode.3mf: the plate's
    // G-code without the model's files (SkipModel | SkipAuxiliary).
    const std::string upload = output_path("upload-plate.gcode.3mf");
    const orca::ProjectSave uploaded = orca::save_project(upload, plate_of({}), k2_plus_profiles(), {plate}, {}, 0, orca::SlicedPlates::upload);
    INFO(uploaded.message);
    REQUIRE(uploaded.status == orca::SceneStatus::success);
    std::set<std::string> upload_entries;
    mz_zip_zero_struct(&zip_archive);
    REQUIRE(mz_zip_reader_init_file(&zip_archive, upload.c_str(), 0) == MZ_TRUE);
    for (mz_uint index = 0; index < mz_zip_reader_get_num_files(&zip_archive); ++index) {
        mz_zip_archive_file_stat file_stat;
        if (mz_zip_reader_file_stat(&zip_archive, index, &file_stat) == MZ_TRUE) {
            upload_entries.insert(file_stat.m_filename);
        }
    }
    mz_zip_reader_end(&zip_archive);
    CHECK(upload_entries.count("Metadata/plate_1.gcode") == 1);
    CHECK(std::none_of(upload_entries.begin(), upload_entries.end(), [](const std::string& entry) { return entry.rfind("3D/Objects/", 0) == 0; }));

    // "Print all" (send_gcode(PLATE_ALL_IDX)): every sliced plate's G-code, the model's files still left out.
    const std::string upload_all = output_path("upload-all.gcode.3mf");
    const orca::ProjectSave uploaded_all =
        orca::save_project(upload_all, plate_of({}), k2_plus_profiles(), {plate, plate}, {}, 0, orca::SlicedPlates::upload_all);
    INFO(uploaded_all.message);
    REQUIRE(uploaded_all.status == orca::SceneStatus::success);
    std::set<std::string> upload_all_entries;
    mz_zip_zero_struct(&zip_archive);
    REQUIRE(mz_zip_reader_init_file(&zip_archive, upload_all.c_str(), 0) == MZ_TRUE);
    for (mz_uint index = 0; index < mz_zip_reader_get_num_files(&zip_archive); ++index) {
        mz_zip_archive_file_stat file_stat;
        if (mz_zip_reader_file_stat(&zip_archive, index, &file_stat) == MZ_TRUE) {
            upload_all_entries.insert(file_stat.m_filename);
        }
    }
    mz_zip_reader_end(&zip_archive);
    CHECK(upload_all_entries.count("Metadata/plate_1.gcode") == 1);
    CHECK(upload_all_entries.count("Metadata/plate_2.gcode") == 1);
    CHECK(std::none_of(upload_all_entries.begin(), upload_all_entries.end(), [](const std::string& entry) { return entry.rfind("3D/Objects/", 0) == 0; }));
}

TEST_CASE("The current plate places, judges and slices objects from its own origin", "[Adapter][Plates]")
{
    require_engine();
    // The K2 Plus' second plate of two: 350 mm wide, one fifth of it apart
    // (PartPlateList::compute_origin, LOGICAL_PART_PLATE_GAP).
    orca::select_plate(1, 2);

    // A new object stands in the middle of the second plate.
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("plate-2.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    CHECK(cube.instance_matrix[12] == Catch::Approx(420.0 + 175.0));
    CHECK(cube.volume_state == orca::VolumeState::inside);

    // It is sliced from the plate's origin: the G-code puts it where it stands on the printer.
    std::vector<double> placement = matrix_of(cube);
    placement[12] = 420.0 + 100.0;
    placement[13] = 120.0;
    const std::string output = output_path("plate-2.gcode");
    const orca::SliceResult result = orca::slice("plate-2", plate_of({}, placement), output, {}, k2_plus_profiles(), {}, {});
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    // render_all_plates_stats(): the plate prints with the first filament, all of it for the model.
    REQUIRE(result.filaments.size() == 1);
    CHECK(result.filaments.front().filament == 1);
    CHECK(result.filaments.front().model[0] == Catch::Approx(result.filament_micrometers / 1e6).margin(0.01));
    CHECK(result.filaments.front().model[1] > 0.0);
    CHECK(result.filaments.front().wipe_tower[0] == 0.0);
    const Bounds bounds = extrusion_bounds(output);
    REQUIRE(bounds.min_x < bounds.max_x);
    CHECK((bounds.min_x + bounds.max_x) / 2.0 == Catch::Approx(100.0).margin(1.0));
    CHECK((bounds.min_y + bounds.max_y) / 2.0 == Catch::Approx(120.0).margin(1.0));

    // The first plate does not print what stands on the second one.
    orca::select_plate(0, 2);
    const orca::ModelInspection elsewhere =
        orca::place_model({}, k2_plus_profiles(), placement, placement, true, orca::Manipulation::move, {});
    CHECK(elsewhere.volume_state == orca::VolumeState::outside);

    // The fifth plate of five opens a third column and stands in the second row.
    orca::select_plate(4, 5);
    const orca::ModelInspection fifth = orca::inspect_model({}, k2_plus_profiles(), output_path("plate-5.mesh"), {});
    REQUIRE(fifth.status == orca::SceneStatus::success);
    CHECK(fifth.instance_matrix[12] == Catch::Approx(420.0 + 175.0));
    CHECK(fifth.instance_matrix[13] == Catch::Approx(-420.0 + 175.0));
    orca::select_plate(0, 1);
}

TEST_CASE("Arranging every plate leaves a locked plate alone and adds plates for what the others do not hold", "[Adapter][Plates]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("plates-arrange.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> centred = matrix_of(cube);

    SECTION("a locked plate keeps its cube, and the other plate's cube goes to its centre")
    {
        orca::select_plate(0, 2);
        std::vector<orca::PlateObject> plate = plate_of({}, centred);
        plate.push_back(plate.front());
        plate[0].instances[0].matrix[12] = 30.0;
        plate[1].instances[0].matrix[12] = 420.0 + 30.0;

        const orca::PlateInspection arranged =
            orca::place_objects(plate, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {}, -1, {true, false});

        INFO(arranged.message);
        REQUIRE(arranged.status == orca::SceneStatus::success);
        CHECK(arranged.plate_count == 2);
        CHECK(arranged.objects[0].instances[0].instance_matrix[12] == Catch::Approx(30.0));
        CHECK(arranged.objects[1].instances[0].instance_matrix[12] == Catch::Approx(420.0 + 175.0).margin(1.0));
        CHECK(arranged.objects[1].instances[0].instance_matrix[13] == Catch::Approx(175.0).margin(1.0));
    }
    SECTION("three cubes of 200 mm take a plate each, the third in the second row")
    {
        orca::select_plate(0, 1);
        std::vector<double> big = centred;
        big[0] = big[5] = big[10] = 10.0;
        big[14] = 100.0;
        const std::vector<orca::PlateObject> plate(3, plate_of({}, big).front());

        const orca::PlateInspection arranged = orca::place_objects(plate, {}, k2_plus_profiles(), orca::PlateManipulation::arrange, {});

        INFO(arranged.message);
        REQUIRE(arranged.status == orca::SceneStatus::success);
        CHECK(arranged.plate_count == 3);
        std::vector<std::pair<double, double>> centres;
        for (const orca::PlateObjectInspection& object : arranged.objects) {
            const auto& matrix = object.instances[0].instance_matrix;
            centres.emplace_back(matrix[12], matrix[13]);
        }
        // By plate column, then from the front.
        std::sort(centres.begin(), centres.end(), [](const auto& a, const auto& b) {
            return std::lround(a.first) != std::lround(b.first) ? a.first < b.first : a.second < b.second;
        });
        // Plates at (0, 0), (420, 0) and, with two columns, (0, -420).
        REQUIRE(centres.size() == 3);
        CHECK(centres[0].first == Catch::Approx(175.0).margin(1.0));
        CHECK(centres[0].second == Catch::Approx(-245.0).margin(1.0));
        CHECK(centres[1].first == Catch::Approx(175.0).margin(1.0));
        CHECK(centres[1].second == Catch::Approx(175.0).margin(1.0));
        CHECK(centres[2].first == Catch::Approx(595.0).margin(1.0));
        CHECK(centres[2].second == Catch::Approx(175.0).margin(1.0));
    }
    orca::select_plate(0, 1);
}

TEST_CASE("The temperature tower stands with a block for every 5 degrees, and its G-code steps the temperature down", "[Adapter][Calibration]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::CalibrationParams params;
    params.mode = orca::CalibrationMode::temp_tower;
    params.start = 230;
    params.end = 190;
    const orca::ImportedModels prepared = orca::prepare_calibration(params, k2_plus_profiles(), import_prefix("temp-tower"));
    INFO(prepared.message);
    REQUIRE(prepared.status == orca::SceneStatus::success);
    REQUIRE(prepared.objects.size() == 1);
    CHECK(prepared.presets_changed);
    // Nine blocks of 10 mm, from 230 down to 190 degrees, on the plate's centre.
    const orca::ModelInspection& tower = prepared.objects.front().instances.front();
    CHECK(tower.size_z == Catch::Approx(90.0).margin(0.1));
    CHECK(tower.instance_matrix[12] == Catch::Approx(175.0).margin(1.0));
    CHECK(tower.instance_matrix[13] == Catch::Approx(175.0).margin(1.0));

    const std::string output = output_path("temp-tower.gcode");
    const orca::SliceResult result =
        orca::slice("temp-tower", {plate_object_of(prepared.objects.front())}, output, {}, k2_plus_profiles(), {}, {}, {}, {}, {}, params);
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string gcode = read_file(output);
    CHECK(gcode.find("M104 S225") != std::string::npos);
    CHECK(gcode.find("M104 S190") != std::string::npos);

    // The next tests start from presets without the calibration's changes.
    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
}

TEST_CASE("The tests with a start, an end and a step stand cut to their range, and slice", "[Adapter][Calibration]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::CalibrationParams params;
    double height = 0.0;
    SECTION("max flowrate: a millimetre for every step, the speeds the volumes take told to the print")
    {
        params.mode = orca::CalibrationMode::vol_speed_tower;
        params.start = 5;
        params.end = 20;
        params.step = 0.5;
        height = (20 - 5 + 1) / 0.5;
    }
    SECTION("retraction: 1.4 mm and a millimetre for every step")
    {
        params.mode = orca::CalibrationMode::retraction_tower;
        params.start = 0;
        params.end = 2;
        params.step = 0.1;
        height = 1.0 + 0.4 + 2 / 0.1;
    }
    SECTION("VFA: 5 mm for every speed")
    {
        params.mode = orca::CalibrationMode::vfa_tower;
        params.start = 40;
        params.end = 200;
        params.step = 10;
        height = 5 * ((200 - 40) / 10 + 1);
    }
    const orca::ImportedModels prepared = orca::prepare_calibration(params, k2_plus_profiles(), import_prefix("range-test"));
    INFO(prepared.message);
    REQUIRE(prepared.status == orca::SceneStatus::success);
    REQUIRE(prepared.objects.size() == 1);
    CHECK(prepared.objects.front().instances.front().size_z == Catch::Approx(height).margin(0.1));
    CHECK(prepared.calibration.mode == params.mode);
    if (params.mode == orca::CalibrationMode::vol_speed_tower) {
        // Flow::mm3_per_mm() of a line 1.75 nozzles wide on a layer of 0.8 nozzles: speeds above the volumes, in their ratio.
        CHECK(prepared.calibration.start > params.start);
        CHECK(prepared.calibration.end / prepared.calibration.start == Catch::Approx(params.end / params.start));
    } else {
        CHECK(prepared.calibration.start == params.start);
    }

    const std::string output = output_path("range-test.gcode");
    const orca::SliceResult result = orca::slice(
        "range-test", {plate_object_of(prepared.objects.front())}, output, {}, k2_plus_profiles(), {}, {}, {}, {}, {}, prepared.calibration);
    INFO(result.message);
    CHECK(result.status == orca::SliceStatus::success);

    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
}

TEST_CASE("The pressure advance tower steps its PA a millimetre at a time, and the PA line test draws its lines", "[Adapter][Calibration]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::CalibrationParams params;
    params.start = 0.0;
    params.end = 0.1;
    params.step = 0.002;
    std::string marker;
    SECTION("tower: a millimetre for every step")
    {
        params.mode = orca::CalibrationMode::pa_tower;
        // GCode::change_layer(): set_pressure_advance(start + int(print_z) * step).
        marker = "SET_PRESSURE_ADVANCE ADVANCE=0.02";
    }
    SECTION("line: the G-code draws the lines with their numbers")
    {
        params.mode = orca::CalibrationMode::pa_line;
        params.print_numbers = true;
        marker = "SET_PRESSURE_ADVANCE ADVANCE=0.1";
    }
    const orca::ImportedModels prepared = orca::prepare_calibration(params, k2_plus_profiles(), import_prefix("pa-test"));
    INFO(prepared.message);
    REQUIRE(prepared.status == orca::SceneStatus::success);
    REQUIRE(prepared.objects.size() == 1);
    if (params.mode == orca::CalibrationMode::pa_tower) {
        CHECK(prepared.objects.front().instances.front().size_z == Catch::Approx(std::ceil(0.1 / 0.002) + 1).margin(0.1));
    }

    const std::string output = output_path("pa-test.gcode");
    const orca::SliceResult result = orca::slice(
        "pa-test", {plate_object_of(prepared.objects.front())}, output, {}, k2_plus_profiles(), {}, {}, {}, {}, {}, prepared.calibration);
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string gcode = read_file(output);
    INFO(marker);
    CHECK(gcode.find(marker) != std::string::npos);

    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
}

TEST_CASE("Supports painted under an overhang print there alone, and keep the colours painted before", "[Adapter][Scene]")
{
    require_engine();
    orca::select_plate(0, 1);
    // A T: a 6 mm pillar 15 mm high under a 30 x 30 x 5 mm slab, whose
    // underside overhangs the bed.
    const std::string path = device_dir + "/tmp/import/t-shape.obj";
    {
        std::ostringstream obj;
        int base = 0;
        const auto box = [&obj, &base](double x0, double y0, double z0, double x1, double y1, double z1) {
            const double v[8][3] = {{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z1}, {x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}};
            const int f[12][3] = {{0, 1, 2}, {0, 2, 3}, {4, 5, 6}, {4, 6, 7}, {0, 4, 7}, {0, 7, 1},
                                  {1, 7, 6}, {1, 6, 2}, {2, 6, 5}, {2, 5, 3}, {4, 0, 3}, {4, 3, 5}};
            for (const auto& vertex : v) {
                obj << "v " << vertex[0] << ' ' << vertex[1] << ' ' << vertex[2] << '\n';
            }
            for (const auto& face : f) {
                obj << "f " << base + face[0] + 1 << ' ' << base + face[1] + 1 << ' ' << base + face[2] + 1 << '\n';
            }
            base += 8;
        };
        box(12, 12, 0, 18, 18, 15);
        box(0, 0, 15, 30, 30, 20);
        write_text(path, obj.str());
    }
    const orca::ImportedModels imported = orca::import_model(path, k2_plus_profiles(), {}, import_prefix("t-shape"), {});
    INFO(imported.message);
    REQUIRE(imported.objects.size() == 1);
    const orca::ModelInspection& shape = imported.objects.front().instances.front();
    std::vector<orca::PlateObject> plate = {plate_object_of(imported.objects.front())};
    // Supports where they are painted alone (support_type "normal(manual)").
    plate.front().settings.keys = {"enable_support", "support_type"};
    plate.front().settings.values = {"1", "normal(manual)"};
    const std::vector<double> center = matrix_of(shape);

    // The object is painted with a colour first.
    orca::ProfileSelection profiles = k2_plus_profiles();
    profiles.filaments = {k2_plus_profiles().filament, k2_plus_profiles().filament};
    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::color, profiles, output_path("t-color")).status ==
            orca::SceneStatus::success);
    // Beside the pillar: straight over the middle the ray meets the slab's
    // underside and the pillar's top as one hit (AABBMesh::query_ray_hits()
    // keeps one of equal hits), an odd count unproject_on_mesh() takes for
    // a hit from inside the mesh.
    orca::PaintStroke dab;
    dab.origin[0] = center[12] + 10.0;
    dab.origin[1] = center[13] + 10.0;
    dab.origin[2] = 100.0;
    dab.direction[2] = -1.0;
    dab.state = 2;
    dab.radius = 3.0;
    REQUIRE(orca::paint(dab, output_path("t-color")).hit);
    const orca::PaintingState coloured = orca::end_painting();
    REQUIRE_FALSE(coloured.facets.empty());
    plate.front().painted = coloured.facets;

    // GLGizmoFdmSupports: the smart fill enforces supports under the slab, from below.
    const orca::PaintingState opened =
        orca::begin_painting(plate.front(), orca::PaintKind::supports, profiles, output_path("t-supports"));
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    // The colours are not the supports' paint.
    CHECK(opened.states.empty());
    orca::PaintStroke fill;
    fill.origin[0] = center[12] + 12.0;
    fill.origin[1] = center[13];
    fill.origin[2] = -50.0;
    fill.direction[2] = 1.0;
    fill.state = 1;  // EnforcerBlockerType::ENFORCER
    fill.tool = orca::PaintTool::fill;
    fill.starts = true;
    const orca::PaintingState enforced = orca::paint(fill, output_path("t-supports"));
    INFO(enforced.message);
    REQUIRE(enforced.hit);
    REQUIRE(enforced.states == std::vector<int>{1});

    // "Erase all" takes it off, and Undo brings it back.
    const orca::PaintingState erased = orca::clear_painting(output_path("t-supports"));
    REQUIRE(erased.status == orca::SceneStatus::success);
    CHECK(erased.states.empty());
    CHECK(erased.can_undo);
    CHECK(orca::undo_painting(output_path("t-supports")).states == std::vector<int>{1});
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE(closed.status == orca::SceneStatus::success);
    // Both kinds of paint are kept with the object.
    const std::string both = read_file(closed.facets);
    CHECK(both.find("supports=") != std::string::npos);
    CHECK(both.find("color=") != std::string::npos);

    const auto supports_of = [&](const std::string& painted, const std::string& name) {
        std::vector<orca::PlateObject> sliced_plate = plate;
        sliced_plate.front().painted = painted;
        const std::string output = output_path(name + ".gcode");
        const orca::SliceResult sliced = orca::slice(name, sliced_plate, output, {}, profiles, {}, {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        return read_file(output).find(";TYPE:Support") != std::string::npos;
    };
    CHECK_FALSE(supports_of(coloured.facets, "t-unpainted"));
    CHECK(supports_of(closed.facets, "t-enforced"));

    // Opening the colours again finds them as they were.
    plate.front().painted = closed.facets;
    const orca::PaintingState colours =
        orca::begin_painting(plate.front(), orca::PaintKind::color, profiles, output_path("t-color-again"));
    CHECK(colours.states == std::vector<int>{2});
    // Unchanged, the painting stays the file it was opened with.
    CHECK(orca::end_painting().facets == closed.facets);
}

TEST_CASE("The seam stands where it is enforced", "[Adapter][Scene]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("seam.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> center = matrix_of(cube);
    const double cx = center[12];
    const double cy = center[13];

    // Where the outer walls start: the point the extruder stands at when the
    // first extrusion of an outer wall begins.
    const auto seam_points = [&](const std::string& name) {
        const std::string output = output_path(name + ".gcode");
        const orca::SliceResult sliced = orca::slice(name, plate, output, {}, k2_plus_profiles(), {}, {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        std::istringstream gcode(read_file(output));
        std::vector<std::pair<double, double>> starts;
        double x = 0.0;
        double y = 0.0;
        bool outer = false;
        bool started = false;
        for (std::string line; std::getline(gcode, line);) {
            if (line.rfind(";TYPE:", 0) == 0) {
                outer = line == ";TYPE:Outer wall";
                started = false;
                continue;
            }
            if (line.rfind("G1 ", 0) != 0 && line.rfind("G0 ", 0) != 0) {
                continue;
            }
            double next_x = x;
            double next_y = y;
            bool extrudes = false;
            std::istringstream words(line);
            for (std::string word; words >> word;) {
                if (word[0] == ';') break;
                if (word[0] == 'X') next_x = std::stod(word.substr(1));
                if (word[0] == 'Y') next_y = std::stod(word.substr(1));
                if (word[0] == 'E' && std::stod(word.substr(1)) > 0.0) extrudes = true;
            }
            if (outer && extrudes && !started) {
                starts.emplace_back(x, y);
                started = true;
            }
            x = next_x;
            y = next_y;
        }
        return starts;
    };
    // The seam on the middle of the +X face.
    const auto on_face = [&](const std::vector<std::pair<double, double>>& starts) {
        return std::count_if(starts.begin(), starts.end(), [&](const std::pair<double, double>& p) {
            return std::abs(p.first - (cx + 10.0)) < 0.6 && std::abs(p.second - cy) < 3.0;
        });
    };
    CHECK(on_face(seam_points("seam-default")) == 0);

    // GLGizmoSeam: a circle enforcing the seam on the +X face, seen from +X.
    const std::string prefix = output_path("seam-paint");
    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::seam, k2_plus_profiles(), prefix).status ==
            orca::SceneStatus::success);
    orca::PaintStroke stroke;
    stroke.origin[0] = cx + 100.0;
    stroke.origin[1] = cy;
    stroke.origin[2] = 10.0;
    stroke.direction[0] = -1.0;
    stroke.state = 1;  // EnforcerBlockerType::ENFORCER
    stroke.radius = 4.0;
    stroke.tool = orca::PaintTool::circle;
    stroke.starts = true;
    REQUIRE(orca::paint(stroke, prefix).states == std::vector<int>{1});
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE(closed.status == orca::SceneStatus::success);
    CHECK(read_file(closed.facets).find("seam=") != std::string::npos);

    plate.front().painted = closed.facets;
    // The layers within the circle start their outer wall on it.
    CHECK(on_face(seam_points("seam-enforced")) > 10);
}

TEST_CASE("Painted fuzzy skin roughens the walls where it is painted", "[Adapter][Scene]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("fuzzy.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::vector<double> center = matrix_of(cube);

    // The process preset has fuzzy skin "Painted only"; an object of its own
    // with it "Disabled" is what the tool warns of, until the object has it
    // "Painted only" again.
    CHECK_FALSE(orca::fuzzy_skin_disabled(plate.front(), k2_plus_profiles()));
    plate.front().settings.keys = {"fuzzy_skin"};
    plate.front().settings.values = {"disabled_fuzzy"};
    CHECK(orca::fuzzy_skin_disabled(plate.front(), k2_plus_profiles()));
    plate.front().settings.values = {"none"};
    CHECK_FALSE(orca::fuzzy_skin_disabled(plate.front(), k2_plus_profiles()));

    // How many moves the outer walls are extruded with.
    const auto outer_moves = [&](const std::string& name) {
        const std::string output = output_path(name + ".gcode");
        const orca::SliceResult sliced = orca::slice(name, plate, output, {}, k2_plus_profiles(), {}, {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        std::istringstream gcode(read_file(output));
        std::size_t moves = 0;
        bool outer = false;
        for (std::string line; std::getline(gcode, line);) {
            if (line.rfind(";TYPE:", 0) == 0) {
                outer = line == ";TYPE:Outer wall";
            } else if (outer && line.rfind("G1 ", 0) == 0 && line.find(" E") != std::string::npos) {
                ++moves;
            }
        }
        return moves;
    };
    const std::size_t plain = outer_moves("fuzzy-plain");

    // GLGizmoFuzzySkin: Triangles adds fuzzy skin to one triangle of the +X
    // face, seen from +X.
    const std::string prefix = output_path("fuzzy-paint");
    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::fuzzy_skin, k2_plus_profiles(), prefix).status ==
            orca::SceneStatus::success);
    orca::PaintStroke stroke;
    stroke.origin[0] = center[12] + 100.0;
    stroke.origin[1] = center[13];
    stroke.origin[2] = 10.0;
    stroke.direction[0] = -1.0;
    stroke.state = 1;  // EnforcerBlockerType::FUZZY_SKIN
    stroke.tool = orca::PaintTool::triangle;
    stroke.starts = true;
    REQUIRE(orca::paint(stroke, prefix).states == std::vector<int>{1});
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE(closed.status == orca::SceneStatus::success);
    CHECK(read_file(closed.facets).find("fuzzy_skin=") != std::string::npos);

    // The walls under the triangle are jittered in many short moves.
    plate.front().painted = closed.facets;
    CHECK(outer_moves("fuzzy-painted") > plain + 100);
}

TEST_CASE("The gap fill shows the painting without its small patches, and merges them when asked", "[Adapter][Scene]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("gaps.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::string prefix = output_path("gaps");
    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::supports, k2_plus_profiles(), prefix).status ==
            orca::SceneStatus::success);

    // A dab of about 3 mm² enforcing supports on the top of the cube.
    orca::PaintStroke dab;
    const std::vector<double> center = matrix_of(cube);
    dab.origin[0] = center[12];
    dab.origin[1] = center[13];
    dab.origin[2] = 100.0;
    dab.direction[2] = -1.0;
    dab.state = 1;
    dab.radius = 1.0;
    dab.starts = true;
    REQUIRE(orca::paint(dab, prefix).states == std::vector<int>{1});

    // TriangleSelectorPatch's filter state: patches under the gap area are
    // shown in the state around them; none is under 0 mm².
    CHECK(orca::set_gap_fill(0.0, prefix).states == std::vector<int>{1});
    CHECK(orca::set_gap_fill(5.0, prefix).states.empty());
    // "Perform" merges the dab, which the tool's Undo brings back.
    const orca::PaintingState filled = orca::fill_gaps(prefix);
    REQUIRE(filled.status == orca::SceneStatus::success);
    CHECK(filled.can_undo);
    CHECK(orca::set_gap_fill(-1.0, prefix).states.empty());
    REQUIRE(orca::undo_painting(prefix).states == std::vector<int>{1});
    // A stroke of the gap fill paints nothing.
    orca::PaintStroke gap = dab;
    gap.tool = orca::PaintTool::gap_fill;
    gap.origin[0] += 5.0;
    CHECK(orca::paint(gap, prefix).states == std::vector<int>{1});
    REQUIRE(orca::end_painting().status == orca::SceneStatus::success);
}

TEST_CASE("The Input Shaping and Cornering dialogs read the printer's firmware and its input shapers", "[Adapter][Calibration]")
{
    require_engine();
    const orca::CalibrationPrinter printer = orca::describe_calibration_printer(k2_plus_profiles());
    INFO(printer.message);
    REQUIRE(printer.status == orca::SceneStatus::success);
    CHECK(printer.gcode_flavor == "klipper");
    CHECK_FALSE(printer.junction_deviation);
    // input_shaper_types_for_flavor(): Klipper's seven but Disable.
    CHECK(printer.shaper_types.size() == 7);
}

TEST_CASE("The Input Shaping and Cornering towers print as vases whose G-code steps the tested figure", "[Adapter][Calibration]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::CalibrationParams params;
    std::string marker;
    SECTION("input shaping frequency: the frequency of both axes")
    {
        params.mode = orca::CalibrationMode::input_shaping_freq;
        params.freq_start_x = params.freq_start_y = 15;
        params.freq_end_x = params.freq_end_y = 110;
        marker = "SHAPER_FREQ_X=";
    }
    SECTION("input shaping damping: the damping ratio")
    {
        params.mode = orca::CalibrationMode::input_shaping_damp;
        params.freq_start_x = params.freq_start_y = 30;
        params.start = 0;
        params.end = 0.4;
        marker = "DAMPING_RATIO_";
    }
    SECTION("cornering: the square corner velocity")
    {
        params.mode = orca::CalibrationMode::cornering;
        params.start = 1;
        params.end = 15;
        params.test_model = 2;
        marker = "SET_VELOCITY_LIMIT SQUARE_CORNER_VELOCITY=";
    }
    const orca::ImportedModels prepared = orca::prepare_calibration(params, k2_plus_profiles(), import_prefix("shaping-test"));
    INFO(prepared.message);
    REQUIRE(prepared.status == orca::SceneStatus::success);
    REQUIRE(prepared.objects.size() == 1);
    CHECK(prepared.presets_changed);

    const std::string output = output_path("shaping-test.gcode");
    const orca::SliceResult result = orca::slice(
        "shaping-test", {plate_object_of(prepared.objects.front())}, output, {}, k2_plus_profiles(), {}, {}, {}, {}, {}, prepared.calibration);
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string gcode = read_file(output);
    std::size_t steps = 0;
    for (std::size_t at = gcode.find(marker); at != std::string::npos; at = gcode.find(marker, at + 1)) {
        ++steps;
    }
    INFO(marker);
    // A step on (almost) every layer of the tower.
    CHECK(steps > 50);

    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
}

TEST_CASE("The flow ratio tests stand their blocks ten layers high, each with the flow ratio its name tells", "[Adapter][Calibration]")
{
    require_engine();
    orca::select_plate(0, 1);
    bool linear = true;
    int pass = 1;
    std::size_t blocks = 0;
    SECTION("YOLO: the flow ratio of the filament plus the block's")
    {
        blocks = 11;
    }
    SECTION("pass 1: a percentage of the filament's")
    {
        linear = false;
        blocks = 9;
    }
    const orca::ImportedModels prepared =
        orca::prepare_flow_rate_calibration(linear, pass, "monotonic", k2_plus_profiles(), import_prefix("flow-rate"));
    INFO(prepared.message);
    REQUIRE(prepared.status == orca::SceneStatus::success);
    REQUIRE(prepared.objects.size() == blocks);
    CHECK(prepared.presets_changed);
    CHECK(prepared.calibration.mode == orca::CalibrationMode::none);
    const auto setting = [](const orca::ImportedObject& object, const std::string& key) {
        const auto found = std::find(object.settings.keys.begin(), object.settings.keys.end(), key);
        return found == object.settings.keys.end() ? std::string() : object.settings.values[std::size_t(found - object.settings.keys.begin())];
    };
    // The filament's flow ratio, which flowrate_0.05 adds 0.05 to.
    double flow_ratio = 0.0;
    for (const orca::ImportedObject& object : prepared.objects) {
        if (object.name == "flowrate_0.05") {
            flow_ratio = 0.05 / (std::stod(setting(object, "print_flow_ratio")) - 1.0);
        }
    }
    for (const orca::ImportedObject& object : prepared.objects) {
        INFO(object.name);
        REQUIRE(object.name.rfind("flowrate_", 0) == 0);
        // A first layer and nine more of half the 0.4 mm nozzle.
        CHECK(object.instances.front().size_z == Catch::Approx(2.0).margin(0.01));
        CHECK(setting(object, "top_surface_pattern") == "monotonic");
        std::string modifier = object.name.substr(9);
        if (modifier[0] == 'm') {
            modifier[0] = '-';
        }
        const double ratio = std::stod(setting(object, "print_flow_ratio"));
        if (linear) {
            CHECK(ratio == Catch::Approx((flow_ratio + std::stod(modifier)) / flow_ratio).margin(1e-4));
        } else {
            CHECK(ratio == Catch::Approx(1.0 + std::stod(modifier) / 100.0).margin(1e-4));
        }
    }

    std::vector<orca::PlateObject> plate;
    for (const orca::ImportedObject& object : prepared.objects) {
        plate.push_back(plate_object_of(object));
    }
    const orca::SliceResult result = orca::slice("flow-rate", plate, output_path("flow-rate.gcode"), {}, k2_plus_profiles(), {}, {});
    INFO(result.message);
    CHECK(result.status == orca::SliceStatus::success);

    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
}

TEST_CASE("The PA pattern stands a handle for every speed, whose patterns the slice draws together", "[Adapter][Calibration]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::CalibrationParams params;
    params.mode = orca::CalibrationMode::pa_pattern;
    params.start = 0.0;
    params.end = 0.08;
    params.step = 0.005;
    params.speeds = {100, 200};
    const orca::ImportedModels prepared = orca::prepare_calibration(params, k2_plus_profiles(), import_prefix("pa-pattern"));
    INFO(prepared.message);
    REQUIRE(prepared.status == orca::SceneStatus::success);
    REQUIRE(prepared.objects.size() == 2);
    CHECK(prepared.plate_count == 1);
    // Without accelerations the test takes the outer wall's and says so.
    REQUIRE(prepared.notices.size() == 1);
    CHECK(prepared.notices.front().id == "pa_pattern_accelerations");
    CHECK(prepared.objects[0].name.rfind("pa_pattern_100_", 0) == 0);
    CHECK(prepared.objects[1].name.rfind("pa_pattern_200_", 0) == 0);
    // Each handle prints at its own speed.
    const orca::ModelSettings& settings = prepared.objects[1].settings;
    const auto speed = std::find(settings.keys.begin(), settings.keys.end(), "outer_wall_speed");
    REQUIRE(speed != settings.keys.end());
    CHECK(settings.values[std::size_t(speed - settings.keys.begin())] == "200");

    const std::string output = output_path("pa-pattern.gcode");
    const orca::SliceResult result = orca::slice(
        "pa-pattern", {plate_object_of(prepared.objects[0]), plate_object_of(prepared.objects[1])}, output, {}, k2_plus_profiles(), {}, {},
        {}, {}, {}, prepared.calibration, prepared.calibration);
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string gcode = read_file(output);
    // Both patterns on every layer, from the start's PA to the end's, the
    // second drawn with as many lines as the first.
    std::vector<std::string> patterns;
    const std::string start = "; start pressure advance pattern for layer";
    const std::string end = "; end pressure advance pattern for layer";
    for (std::size_t at = gcode.find(start); at != std::string::npos; at = gcode.find(start, at + 1)) {
        patterns.push_back(gcode.substr(at, gcode.find(end, at) - at));
    }
    REQUIRE(patterns.size() >= 2);
    CHECK(patterns.size() % 2 == 0);
    const auto lines = [](const std::string& pattern) {
        std::size_t count = 0;
        std::istringstream stream(pattern);
        for (std::string line; std::getline(stream, line);) {
            count += line.rfind("G1 X", 0) == 0 && line.find(" E") != std::string::npos;
        }
        return count;
    };
    // The frame, the tab of the numbers and 17 patterns of PA from 0 to 0.08.
    CHECK(lines(patterns[0]) > 17 * 2);
    CHECK(lines(patterns[1]) == lines(patterns[0]));
    CHECK(gcode.find("SET_PRESSURE_ADVANCE ADVANCE=0.08") != std::string::npos);
    // The plate keeps the pattern's codes (Model::plates_custom_gcodes), a custom one on each layer.
    CHECK(result.pattern_gcodes_set);
    REQUIRE(!result.plate_gcodes.empty());
    CHECK(std::all_of(result.plate_gcodes.begin(), result.plate_gcodes.end(),
                      [](const orca::LayerGcode& code) { return code.type == orca::LayerGcodeType::custom; }));
    CHECK(result.plate_gcodes.front().extra.find(start) != std::string::npos);
    CHECK(result.top_z == Catch::Approx(result.plate_gcodes.back().print_z).margin(1e-6));
    CHECK_FALSE(result.spiral_vase);

    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
}

TEST_CASE("The variable layer height is edited on the bar, adapted, smoothed and reset, and the object slices with it", "[Adapter][LayerHeight]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::LayerEditing opened = orca::begin_layer_editing(plate_of({}), 0, k2_plus_profiles(), {});
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    // The plain profile of the 20 mm cube: 100 layers of 0.2 mm.
    CHECK(opened.object_max_z == Catch::Approx(20.0));
    CHECK(opened.layer_height == Catch::Approx(0.2));
    CHECK(opened.fixed);
    CHECK(opened.layers.size() == 2 * 100);

    // "Add detail" held at the middle: the timer presses every 100 ms with
    // the default strength and band width.
    orca::LayerEditing detailed = opened;
    for (int press = 0; press < 20; ++press) {
        detailed = orca::edit_layer_heights(orca::LayerHeightEdit::decrease, 10.0, 0.005, 2.0);
        REQUIRE(detailed.status == orca::SceneStatus::success);
    }
    CHECK_FALSE(detailed.fixed);
    CHECK(detailed.layers.size() > 2 * 100);
    CHECK(detailed.profile.size() > 4);
    const orca::LayerEditing accepted = orca::accept_layer_heights();
    REQUIRE(accepted.status == orca::SceneStatus::success);
    CHECK(accepted.profile == detailed.profile);

    // The object slices with its profile, and a project keeps it.
    std::vector<orca::PlateObject> plate = plate_of({});
    plate.front().layer_height_profile = accepted.profile;
    const orca::SliceResult result =
        orca::slice("variable-layer-height", plate, output_path("variable-layer-height.gcode"), {}, k2_plus_profiles(), {}, {});
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    CHECK(result.layer_count == int(detailed.layers.size() / 2));
    const std::string project = output_path("variable-layer-height.3mf");
    REQUIRE(orca::save_project(project, plate, k2_plus_profiles(), {orca::ProjectPlate()}).status == orca::SceneStatus::success);
    const orca::ImportedModels reopened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("variable-layer-height"), {}, orca::ModelLoad::project);
    INFO(reopened.message);
    REQUIRE(reopened.status == orca::SceneStatus::success);
    REQUIRE(reopened.objects.size() == 1);
    REQUIRE(reopened.objects.front().layer_height_profile.size() == accepted.profile.size());
    for (std::size_t index = 0; index < accepted.profile.size(); ++index) {
        CHECK(reopened.objects.front().layer_height_profile[index] == Catch::Approx(accepted.profile[index]).margin(1e-6));
    }

    // Adaptive on a cube: its walls stand upright, so the layers grow thicker.
    const orca::LayerEditing adaptive = orca::adaptive_layer_heights(0.5);
    REQUIRE(adaptive.status == orca::SceneStatus::success);
    CHECK_FALSE(adaptive.fixed);
    CHECK(adaptive.layers.size() < 2 * 100);

    const orca::LayerEditing smoothed = orca::smooth_layer_heights(5, false);
    REQUIRE(smoothed.status == orca::SceneStatus::success);
    CHECK_FALSE(smoothed.profile.empty());

    const orca::LayerEditing reset = orca::reset_layer_heights();
    REQUIRE(reset.status == orca::SceneStatus::success);
    CHECK(reset.fixed);
    CHECK(reset.layers.size() == 2 * 100);
    orca::end_layer_editing();
    CHECK(orca::edit_layer_heights(orca::LayerHeightEdit::decrease, 10.0, 0.005, 2.0).status != orca::SceneStatus::success);
}

TEST_CASE("Text and SVG are embossed on an object, edited, sliced and kept in a project", "[Adapter][Emboss]")
{
    require_engine();
    orca::select_plate(0, 1);
    // The phone's own fonts; a file stb_truetype can't read has no face.
    const std::vector<orca::FontFace> faces = orca::describe_fonts({"/system/fonts/Roboto-Regular.ttf", output_path("no-such-font.ttf")});
    REQUIRE(faces.size() == 1);
    CHECK(faces.front().family == "Roboto");
    CHECK(faces.front().index == 0);
    CHECK(faces.front().weight == 400);
    CHECK_FALSE(faces.front().italic);
    const std::string font = faces.front().path;

    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("emboss-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    orca::TextStyle style;
    style.name = "NORMAL";
    style.font_path = font;
    style.face_name = "Roboto";
    style.size_in_mm = 10.0;
    style.depth = 1.0;

    // GLGizmoEmboss::create_volume() where a ray hits the front face of the cube.
    orca::EmbossPlacement front;
    front.object_index = 0;
    front.instance_index = 0;
    front.position = {cube.box_center[0], cube.box_center[1] - cube.size_y / 2, cube.box_center[2]};
    front.normal = {0.0, -1.0, 0.0};
    orca::ImportedModels result = orca::create_text(plate, front, orca::VolumeType::part, "Orca", style, k2_plus_profiles(), import_prefix("emboss-text"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    REQUIRE(result.objects.size() == 1);
    REQUIRE(result.objects.front().parts.size() == 1);
    CHECK(result.selected_volume == 1);
    const orca::ImportedPart& text_part = result.objects.front().parts.front();
    CHECK(text_part.emboss_kind == orca::EmbossKind::text);
    CHECK(text_part.name == "Orca");
    CHECK(boost::filesystem::exists(text_part.emboss));
    CHECK(result.objects.front().volume_emboss_kind == orca::EmbossKind::none);
    // It stands on the front face, at y = -10 in the object.
    REQUIRE(text_part.matrix.size() == 16);
    CHECK(text_part.matrix[13] == Catch::Approx(-10.0).margin(1e-3));
    const std::size_t first_size = read_file(text_part.model_path).size();
    plate = {plate_object_of(result.objects.front())};

    orca::EmbossVolume described = orca::describe_emboss(plate, 0, 1, k2_plus_profiles());
    INFO(described.message);
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK(described.kind == orca::EmbossKind::text);
    CHECK(described.text == "Orca");
    CHECK(described.style.font_path == font);
    CHECK(described.style.face_name == "Roboto");
    CHECK(described.style.size_in_mm == Catch::Approx(10.0));
    CHECK(described.style.depth == Catch::Approx(1.0));
    CHECK_FALSE(described.only_part);
    CHECK(described.type == orca::VolumeType::part);

    // GLGizmoEmboss::process(): another text makes another mesh.
    result = orca::update_text(plate, 0, 1, "Orca Slicer", style, {}, k2_plus_profiles(), import_prefix("emboss-longer"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    REQUIRE(result.objects.front().parts.size() == 1);
    CHECK(read_file(result.objects.front().parts.front().model_path).size() > first_size);
    CHECK(result.objects.front().parts.front().name == "Orca Slicer");
    plate = {plate_object_of(result.objects.front())};
    // Only white spaces emboss nothing.
    CHECK(orca::update_text(plate, 0, 1, " \n ", style, {}, k2_plus_profiles(), import_prefix("emboss-blank")).status != orca::SceneStatus::success);

    // "Use surface" cuts the text out of the face; per glyph places the glyphs along it.
    orca::TextStyle on_surface = style;
    on_surface.use_surface = true;
    result = orca::update_text(plate, 0, 1, "Orca", on_surface, {}, k2_plus_profiles(), import_prefix("emboss-surface"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    CHECK(orca::describe_emboss(plate, 0, 1, k2_plus_profiles()).style.use_surface);
    orca::TextStyle per_glyph = style;
    per_glyph.per_glyph = true;
    result = orca::update_text(plate, 0, 1, "Orca", per_glyph, {}, k2_plus_profiles(), import_prefix("emboss-glyphs"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    CHECK(orca::describe_emboss(plate, 0, 1, k2_plus_profiles()).style.per_glyph);

    // GLGizmoSVG::create_volume() on the top face.
    const std::string svg = output_path("emboss.svg");
    {
        std::ofstream file(svg);
        file << "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"20mm\" height=\"10mm\" viewBox=\"0 0 20 10\">"
                "<path d=\"M0 0 H20 V10 H0 Z M5 2 H15 V8 H5 Z\" fill=\"black\"/></svg>";
    }
    orca::EmbossPlacement top = front;
    top.position = {cube.box_center[0], cube.box_center[1], cube.box_center[2] + cube.size_z / 2};
    top.normal = {0.0, 0.0, 1.0};
    result = orca::create_svg(plate, top, orca::VolumeType::part, svg, k2_plus_profiles(), import_prefix("emboss-svg"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    REQUIRE(result.objects.front().parts.size() == 2);
    REQUIRE(result.selected_volume >= 1);
    const orca::ImportedPart& svg_part = result.objects.front().parts[std::size_t(result.selected_volume - 1)];
    CHECK(svg_part.emboss_kind == orca::EmbossKind::svg);
    CHECK(svg_part.name == "emboss");
    const std::size_t svg_volume = std::size_t(result.selected_volume);
    plate = {plate_object_of(result.objects.front())};
    described = orca::describe_emboss(plate, 0, svg_volume, k2_plus_profiles());
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK(described.kind == orca::EmbossKind::svg);
    CHECK(described.svg_name == "emboss");
    CHECK(described.svg_reloadable);
    CHECK(described.width > 0.0);
    CHECK(described.style.depth == Catch::Approx(10.0));
    result = orca::update_svg(plate, 0, svg_volume, 2.0, false, {}, {}, k2_plus_profiles(), import_prefix("emboss-svg-depth"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    CHECK(orca::describe_emboss(plate, 0, svg_volume, k2_plus_profiles()).style.depth == Catch::Approx(2.0));

    // The cube prints with its text and its SVG.
    const orca::SliceResult sliced = orca::slice("emboss", plate, output_path("emboss.gcode"), {}, k2_plus_profiles(), {}, {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);

    // CreateObjectJob: a text of its own on the plate.
    orca::EmbossPlacement on_bed;
    result = orca::create_text(plate, on_bed, orca::VolumeType::part, "Hi", style, k2_plus_profiles(), import_prefix("emboss-object"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    CHECK(result.appended);
    REQUIRE(result.objects.size() == 1);
    CHECK(result.objects.front().volume_emboss_kind == orca::EmbossKind::text);
    CHECK(result.objects.front().parts.empty());
    CHECK(result.objects.front().name == "Hi");
    plate.push_back(plate_object_of(result.objects.front()));
    CHECK(orca::describe_emboss(plate, 1, 0, k2_plus_profiles()).only_part);

    // A project keeps what the volumes were embossed from.
    const std::string project = output_path("emboss.3mf");
    REQUIRE(orca::save_project(project, plate, k2_plus_profiles(), {orca::ProjectPlate()}).status == orca::SceneStatus::success);
    const orca::ImportedModels opened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("emboss-project"), {}, orca::ModelLoad::project);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    REQUIRE(opened.objects.size() == 2);
    REQUIRE(opened.objects[0].parts.size() == 2);
    CHECK(opened.objects[0].parts[0].emboss_kind != orca::EmbossKind::none);
    CHECK(opened.objects[0].parts[1].emboss_kind != orca::EmbossKind::none);
    CHECK(opened.objects[1].volume_emboss_kind == orca::EmbossKind::text);
    std::vector<orca::PlateObject> reopened;
    for (const orca::ImportedObject& object : opened.objects) {
        reopened.push_back(plate_object_of(object));
    }
    described = orca::describe_emboss(reopened, 1, 0, k2_plus_profiles());
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK(described.text == "Hi");
    CHECK(described.style.font_path == font);
    // publish(): the SVG goes into the project, and the reopened part draws from it.
    described = orca::describe_emboss(reopened, 0, svg_volume, k2_plus_profiles());
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK(described.kind == orca::EmbossKind::svg);
    // The project keeps the SVG's bare file name, which the reopened part
    // names whole, and the part is sized from the SVG it keeps.
    CHECK(described.svg_name == "emboss");
    CHECK(described.width > 0.0);
    CHECK(described.height > 0.0);
    const orca::SvgPreview reopened_svg = orca::preview_svg(reopened, 0, svg_volume, output_path("emboss-reopened.png"), 64, k2_plus_profiles());
    INFO(reopened_svg.message);
    REQUIRE(reopened_svg.status == orca::SceneStatus::success);
    CHECK(reopened_svg.points > 0);
}

TEST_CASE("The text tool's styles are kept in the app configuration and a style is renamed in the texts", "[Adapter][Emboss]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::TextStyle normal;
    normal.name = "NORMAL";
    normal.font_path = "/system/fonts/Roboto-Regular.ttf";
    normal.face_name = "Roboto";
    normal.size_in_mm = 9.0;
    orca::TextStyle italic = normal;
    italic.name = "ITALIC";
    italic.skew = 0.2;
    italic.horizontal_align = 0;
    italic.vertical_align = 2;
    italic.use_surface = true;
    italic.char_gap = 3;
    italic.angle = 0.5;
    italic.depth = 2.0;

    // store_styles(): a shorter list empties the sections after it.
    REQUIRE(orca::store_text_styles({normal, italic, normal}, 2).status == orca::SceneStatus::success);
    REQUIRE(orca::store_text_styles({normal, italic}, 1).status == orca::SceneStatus::success);
    orca::TextStyles loaded = orca::load_text_styles();
    REQUIRE(loaded.status == orca::SceneStatus::success);
    REQUIRE(loaded.styles.size() == 2);
    CHECK(loaded.styles[0].name == "NORMAL");
    CHECK_FALSE(loaded.styles[0].skew.has_value());
    CHECK(loaded.styles[0].horizontal_align == 1);
    CHECK(loaded.styles[1].name == "ITALIC");
    CHECK(loaded.styles[1].font_path == normal.font_path);
    CHECK(loaded.styles[1].size_in_mm == Catch::Approx(9.0));
    CHECK(loaded.styles[1].depth == Catch::Approx(2.0));
    REQUIRE(loaded.styles[1].skew.has_value());
    CHECK(*loaded.styles[1].skew == Catch::Approx(0.2));
    CHECK(loaded.styles[1].horizontal_align == 0);
    CHECK(loaded.styles[1].vertical_align == 2);
    CHECK(loaded.styles[1].use_surface);
    CHECK(loaded.styles[1].char_gap == std::optional<int>(3));
    REQUIRE(loaded.styles[1].angle.has_value());
    CHECK(*loaded.styles[1].angle == Catch::Approx(0.5));
    // OrcaSlicer writes the active index from 0 and reads it from 1.
    CHECK(loaded.active == 0);
    // load_styles() gives a repeated name a number.
    REQUIRE(orca::store_text_styles({normal, normal}, 0).status == orca::SceneStatus::success);
    loaded = orca::load_text_styles();
    REQUIRE(loaded.styles.size() == 2);
    CHECK(loaded.styles[1].name == "NORMAL (2)");

    // draw_style_rename_popup(): the texts in the style take the new name.
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("style-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::EmbossPlacement front;
    front.object_index = 0;
    front.position = {cube.box_center[0], cube.box_center[1] - cube.size_y / 2, cube.box_center[2]};
    front.normal = {0.0, -1.0, 0.0};
    orca::ImportedModels result = orca::create_text(plate, front, orca::VolumeType::part, "Orca", normal, k2_plus_profiles(), import_prefix("style-text"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    // A name no text has writes nothing.
    result = orca::rename_text_style(plate, 0, "SMALL", "Mine", k2_plus_profiles(), import_prefix("style-none"));
    REQUIRE(result.status == orca::SceneStatus::success);
    CHECK(result.objects.empty());
    result = orca::rename_text_style(plate, 0, "NORMAL", "Mine", k2_plus_profiles(), import_prefix("style-renamed"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    REQUIRE(result.objects.size() == 1);
    plate = {plate_object_of(result.objects.front())};
    const orca::EmbossVolume described = orca::describe_emboss(plate, 0, 1, k2_plus_profiles());
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK(described.style.name == "Mine");
    CHECK(described.text == "Orca");
}

TEST_CASE("A text is turned, moved and faced to the camera as the text tool does", "[Adapter][Emboss]")
{
    require_engine();
    orca::select_plate(0, 1);
    orca::TextStyle style;
    style.name = "NORMAL";
    style.font_path = "/system/fonts/Roboto-Regular.ttf";
    style.face_name = "Roboto";
    style.size_in_mm = 10.0;
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("turn-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::EmbossPlacement front;
    front.object_index = 0;
    front.position = {cube.box_center[0], cube.box_center[1] - cube.size_y / 2, cube.box_center[2]};
    front.normal = {0.0, -1.0, 0.0};
    orca::ImportedModels result = orca::create_text(plate, front, orca::VolumeType::part, "Orca", style, k2_plus_profiles(), import_prefix("turn-text"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    orca::EmbossVolume described = orca::describe_emboss(plate, 0, 1, k2_plus_profiles());
    REQUIRE(described.status == orca::SceneStatus::success);
    CHECK_FALSE(described.style.angle.has_value());

    // do_local_z_rotate(): calc_angle() measures the turn back, clockwise.
    orca::EmbossTransform turn;
    turn.rotate = 0.5;
    result = orca::transform_emboss(plate, 0, 0, 1, turn, "Orca", style, false, k2_plus_profiles(), import_prefix("turned"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    described = orca::describe_emboss(plate, 0, 1, k2_plus_profiles());
    REQUIRE(described.style.angle.has_value());
    CHECK(std::abs(*described.style.angle) == Catch::Approx(0.5).margin(1e-3));

    // do_local_z_move(): the text stands a millimetre off the face.
    orca::EmbossTransform move;
    move.move = 1.0;
    result = orca::transform_emboss(plate, 0, 0, 1, move, "Orca", style, false, k2_plus_profiles(), import_prefix("moved"));
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    described = orca::describe_emboss(plate, 0, 1, k2_plus_profiles());
    REQUIRE(described.style.distance.has_value());
    CHECK(std::abs(*described.style.distance) == Catch::Approx(1.0).margin(1e-3));

    // face_selected_volume_to_camera(): a camera straight above turns the text up.
    orca::EmbossTransform face;
    face.camera_position = {cube.box_center[0], cube.box_center[1], 500.0};
    face.camera_forward = {0.0, 0.0, -1.0};
    face.perspective = false;
    face.keep_up = true;
    result = orca::transform_emboss(plate, 0, 0, 1, face, "Orca", style, false, k2_plus_profiles(), import_prefix("faced"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    const orca::ImportedPart& faced = result.objects.front().parts.front();
    REQUIRE(faced.matrix.size() == 16);
    // The text's Z axis, the third column, looks up.
    CHECK(faced.matrix[10] == Catch::Approx(1.0).margin(1e-6));
}

TEST_CASE("The SVG window draws its SVG, sizes, mirrors, saves, forgets and bakes it", "[Adapter][Emboss]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("svg-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const std::string svg = output_path("window.svg");
    {
        std::ofstream file(svg);
        file << "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"20mm\" height=\"10mm\" viewBox=\"0 0 20 10\">"
                "<path id=\"frame\" d=\"M0 0 H20 V10 H0 Z M5 2 H15 V8 H5 Z\" fill=\"black\" opacity=\"0.5\"/></svg>";
    }
    orca::EmbossPlacement top;
    top.object_index = 0;
    top.position = {cube.box_center[0], cube.box_center[1], cube.box_center[2] + cube.size_z / 2};
    top.normal = {0.0, 0.0, 1.0};
    orca::ImportedModels result = orca::create_svg(plate, top, orca::VolumeType::part, svg, k2_plus_profiles(), import_prefix("window-svg"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    const std::size_t volume = 1;

    // draw_preview(): the shape twice as wide as high; the opacity is warned about.
    const std::string png = output_path("window-preview.png");
    const orca::SvgPreview preview = orca::preview_svg(plate, 0, volume, png, 256, k2_plus_profiles());
    INFO(preview.message);
    REQUIRE(preview.status == orca::SceneStatus::success);
    CHECK(preview.width == 256);
    CHECK(preview.height == 128);
    CHECK(boost::filesystem::exists(png));
    CHECK(preview.svg_path == svg);
    CHECK(preview.points > 0);
    REQUIRE_FALSE(preview.warnings.empty());
    CHECK(preview.warnings.front().text.msgid == "Fill of shape (%1%) contains unsupported: %2%.");
    REQUIRE_FALSE(preview.warnings.front().unsupported.empty());
    CHECK(preview.warnings.front().unsupported.front().msgid == "Opacity (%1%)");

    // draw_size(): twice as wide and high.
    const double width = orca::describe_emboss(plate, 0, volume, k2_plus_profiles()).width;
    orca::EmbossTransform size;
    size.scale = {2.0, 2.0, 1.0};
    result = orca::transform_emboss(plate, 0, 0, volume, size, "", {}, false, k2_plus_profiles(), import_prefix("window-sized"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    CHECK(orca::describe_emboss(plate, 0, volume, k2_plus_profiles()).width == Catch::Approx(2 * width).epsilon(0.01));

    // draw_mirroring(): mirrored along X, the volume turns left-handed.
    orca::EmbossTransform mirror;
    mirror.mirror = 0;
    result = orca::transform_emboss(plate, 0, 0, volume, mirror, "", {}, false, k2_plus_profiles(), import_prefix("window-mirrored"));
    REQUIRE(result.status == orca::SceneStatus::success);
    const std::vector<double>& m = result.objects.front().parts.front().matrix;
    REQUIRE(m.size() == 16);
    const double det = m[0] * (m[5] * m[10] - m[9] * m[6]) - m[4] * (m[1] * m[10] - m[9] * m[2]) + m[8] * (m[1] * m[6] - m[5] * m[2]);
    CHECK(det < 0.0);
    plate = {plate_object_of(result.objects.front())};

    // "Save as": the SVG goes to the file, which it reloads from afterwards.
    const std::string saved = output_path("window-saved.svg");
    result = orca::edit_svg_file(plate, 0, volume, orca::SvgFileEdit::save_as, saved, k2_plus_profiles(), import_prefix("window-saved"));
    INFO(result.message);
    REQUIRE(result.status == orca::SceneStatus::success);
    CHECK(boost::filesystem::exists(saved));
    plate = {plate_object_of(result.objects.front())};
    CHECK(orca::preview_svg(plate, 0, volume, png, 64, k2_plus_profiles()).svg_path == saved);
    // publish(): a save gives the SVG its place in the 3MF, which the part keeps.
    REQUIRE(orca::save_project(output_path("window.3mf"), plate, k2_plus_profiles(), {orca::ProjectPlate()}).status == orca::SceneStatus::success);

    // "Forget the file path": no reload any more; the name comes from the place in the 3MF.
    result = orca::edit_svg_file(plate, 0, volume, orca::SvgFileEdit::forget_path, "", k2_plus_profiles(), import_prefix("window-forgot"));
    REQUIRE(result.status == orca::SceneStatus::success);
    plate = {plate_object_of(result.objects.front())};
    CHECK(orca::preview_svg(plate, 0, volume, png, 64, k2_plus_profiles()).svg_path.empty());
    CHECK_FALSE(orca::describe_emboss(plate, 0, volume, k2_plus_profiles()).svg_reloadable);
    CHECK(orca::describe_emboss(plate, 0, volume, k2_plus_profiles()).svg_name == "window-saved");

    // "Bake": a part of no SVG.
    result = orca::edit_svg_file(plate, 0, volume, orca::SvgFileEdit::bake, "", k2_plus_profiles(), import_prefix("window-baked"));
    REQUIRE(result.status == orca::SceneStatus::success);
    CHECK(result.objects.front().parts.front().emboss_kind == orca::EmbossKind::none);
}

TEST_CASE("The measuring tool selects a cube's faces and measures them", "[Adapter][Measure]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("measure-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::MeasureState state = orca::begin_measure(plate, {0, 0, -1}, k2_plus_profiles());
    INFO(state.message);
    REQUIRE(state.status == orca::SceneStatus::success);
    const double cx = cube.box_center[0];
    const double cy = cube.box_center[1];
    const double cz = cube.box_center[2];
    const double half = cube.size_x / 2;

    // A ray from above to the top face's middle: the top plane.
    orca::MeasureRay top;
    top.origin = {cx + 3.0, cy + 2.0, cz + 100.0};
    top.direction = {0.0, 0.0, -1.0};
    top.sphere_radius = 0.5;
    state = orca::hover_measure(top);
    REQUIRE(state.status == orca::SceneStatus::success);
    CHECK(state.hovered.type == 8);
    CHECK_FALSE(state.hovered.plane_triangles.empty());
    state = orca::select_measure(top);
    REQUIRE(state.first.selected);
    CHECK(state.first.feature.type == 8);
    CHECK_FALSE(state.second.selected);

    // The bottom face from below: parallel, the cube's height apart.
    orca::MeasureRay bottom = top;
    bottom.origin = {cx + 3.0, cy + 2.0, cz - 100.0};
    bottom.direction = {0.0, 0.0, 1.0};
    state = orca::select_measure(bottom);
    REQUIRE(state.second.selected);
    CHECK(state.second.feature.type == 8);
    REQUIRE(state.has_infinite);
    CHECK(state.infinite == Catch::Approx(cube.size_z).margin(1e-3));
    CHECK(state.hit_volumes == 1);

    // A side face instead: perpendicular.
    state = orca::reset_measure(2);
    CHECK_FALSE(state.second.selected);
    orca::MeasureRay side = top;
    side.origin = {cx + 100.0, cy + 1.0, cz + 2.0};
    side.direction = {-1.0, 0.0, 0.0};
    state = orca::select_measure(side);
    REQUIRE(state.second.selected);
    REQUIRE(state.has_angle);
    CHECK(state.angle == Catch::Approx(M_PI / 2).margin(1e-6));

    // An edge: a ray grazing the top face beside its edge picks the edge, its length the cube's side.
    state = orca::reset_measure(0);
    CHECK_FALSE(state.first.selected);
    orca::MeasureRay edge = top;
    edge.origin = {cx + half - 0.1, cy, cz + 100.0};
    state = orca::select_measure(edge);
    REQUIRE(state.first.selected);
    REQUIRE(state.first.feature.type == 2);
    const double length = std::sqrt(std::pow(state.first.feature.pt2[0] - state.first.feature.pt1[0], 2) +
        std::pow(state.first.feature.pt2[1] - state.first.feature.pt1[1], 2) + std::pow(state.first.feature.pt2[2] - state.first.feature.pt1[2], 2));
    CHECK(length == Catch::Approx(cube.size_y).margin(1e-3));

    // Selecting the same feature again deselects it.
    state = orca::select_measure(edge);
    CHECK_FALSE(state.first.selected);
    orca::end_measure();
    CHECK(orca::hover_measure(top).status != orca::SceneStatus::success);
}

TEST_CASE("The assembly tool sets the distance of two faces of two cubes", "[Adapter][Measure]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("assembly-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // Two cubes along X, 20 mm apart.
    std::vector<double> right = matrix_of(cube);
    right[12] += 40.0;
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    plate.push_back(plate_of({}, right).front());
    orca::MeasureState state = orca::begin_measure(plate, {0, 0, -1, 1, 0, -1}, k2_plus_profiles());
    INFO(state.message);
    REQUIRE(state.status == orca::SceneStatus::success);
    const double cx = cube.box_center[0];
    const double cy = cube.box_center[1];
    const double cz = cube.box_center[2];

    // Face to face: the left cube's right face, then the right cube's left face.
    orca::MeasureRay left_face;
    left_face.origin = {cx + 20.0, cy + 1.0, cz + 2.0};
    left_face.direction = {-1.0, 0.0, 0.0};
    left_face.only_select_plane = true;
    left_face.sphere_radius = 0.5;
    left_face.assembly_mode = 1;
    REQUIRE(orca::select_measure(left_face).first.selected);
    orca::MeasureRay right_face = left_face;
    right_face.direction = {1.0, 0.0, 0.0};
    state = orca::select_measure(right_face);
    REQUIRE(state.second.selected);
    CHECK(state.hit_volumes == 2);
    CHECK_FALSE(state.same_object);
    REQUIRE(state.has_parallel_distance);
    CHECK(state.parallel_distance == Catch::Approx(20.0).margin(1e-3));

    // "Parallel distance" 5: the right cube moves to 5 mm from the left one.
    const orca::MeasureEdit moved = orca::assemble_measure(plate, orca::AssemblyAction::parallel_distance, {5.0}, k2_plus_profiles(), output_path("assembly-moved"));
    INFO(moved.edit.message);
    REQUIRE(moved.edit.status == orca::SceneStatus::success);
    REQUIRE(moved.object_indexes == std::vector<int>{1});
    REQUIRE(moved.measure.status == orca::SceneStatus::success);
    REQUIRE(moved.measure.has_parallel_distance);
    CHECK(moved.measure.parallel_distance == Catch::Approx(5.0).margin(1e-3));
    orca::end_measure();
}

TEST_CASE("A copy takes its place in the assembly view on load and keeps it in a project", "[Adapter][Assembly]")
{
    require_engine();
    orca::select_plate(0, 1);
    // load_model_objects(): the copy's place in the assembly is where it stood before it found its place on the plate.
    const orca::ImportedModels imported =
        orca::import_model(device_dir + "/data/20mm_cube.obj", k2_plus_profiles(), {}, import_prefix("assembly-obj"), {});
    INFO(imported.message);
    REQUIRE(imported.status == orca::SceneStatus::success);
    REQUIRE(imported.objects.size() == 1);
    const orca::ImportedObject& object = imported.objects.front();
    REQUIRE(object.assemble_matrices.size() == 1);
    REQUIRE(object.assemble_matrices.front().size() == 16);
    // At the origin, resting on the plate.
    CHECK(object.assemble_matrices.front()[12] == Catch::Approx(0.0).margin(1e-6));
    CHECK(object.assemble_matrices.front()[13] == Catch::Approx(0.0).margin(1e-6));

    // A place in the assembly the copy was given stays in a project.
    std::vector<orca::PlateObject> plate = plate_of({});
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("assembly-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    plate.front().instances.push_back({matrix_of(cube)});
    std::vector<double> assemble = matrix_of(cube);
    assemble[12] = 5.0;
    assemble[13] = -7.0;
    assemble[14] = 30.0;
    plate.front().instances.front().assemble_matrix = assemble;
    const std::string project = output_path("assembly.3mf");
    REQUIRE(orca::save_project(project, plate, k2_plus_profiles(), {orca::ProjectPlate()}).status == orca::SceneStatus::success);
    const orca::ImportedModels reopened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("assembly-project"), {}, orca::ModelLoad::project);
    INFO(reopened.message);
    REQUIRE(reopened.status == orca::SceneStatus::success);
    REQUIRE(reopened.objects.size() == 1);
    REQUIRE(reopened.objects.front().assemble_matrices.size() == 1);
    REQUIRE(reopened.objects.front().assemble_matrices.front().size() == 16);
    CHECK(reopened.objects.front().assemble_matrices.front()[12] == Catch::Approx(5.0).margin(1e-4));
    CHECK(reopened.objects.front().assemble_matrices.front()[13] == Catch::Approx(-7.0).margin(1e-4));
    CHECK(reopened.objects.front().assemble_matrices.front()[14] == Catch::Approx(30.0).margin(1e-4));
}

TEST_CASE("The assembly tool moves a copy in the assembly view, not on the plate", "[Adapter][Assembly]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("assembly-view-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    // Two cubes 20 mm apart along X on the plate, and 50 mm above it in the assembly.
    std::vector<double> right = matrix_of(cube);
    right[12] += 40.0;
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    plate.push_back(plate_of({}, right).front());
    for (orca::PlateObject& object : plate) {
        object.instances.front().assemble_matrix = object.instances.front().matrix;
        object.instances.front().assemble_matrix[14] += 50.0;
    }
    orca::MeasureState state = orca::begin_measure(plate, {0, 0, -1, 1, 0, -1}, k2_plus_profiles(), true);
    INFO(state.message);
    REQUIRE(state.status == orca::SceneStatus::success);
    const double cx = cube.box_center[0];
    const double cy = cube.box_center[1];
    const double cz = cube.box_center[2] + 50.0;

    // Face to face where the cubes stand in the assembly.
    orca::MeasureRay left_face;
    left_face.origin = {cx + 20.0, cy + 1.0, cz + 2.0};
    left_face.direction = {-1.0, 0.0, 0.0};
    left_face.only_select_plane = true;
    left_face.sphere_radius = 0.5;
    left_face.assembly_mode = 1;
    REQUIRE(orca::select_measure(left_face).first.selected);
    orca::MeasureRay right_face = left_face;
    right_face.direction = {1.0, 0.0, 0.0};
    state = orca::select_measure(right_face);
    REQUIRE(state.second.selected);
    REQUIRE(state.has_parallel_distance);
    CHECK(state.parallel_distance == Catch::Approx(20.0).margin(1e-3));

    // "Parallel distance" 5: the right cube moves in the assembly, with nothing
    // dropped, and stays where it was on the plate.
    const orca::MeasureEdit moved =
        orca::assemble_measure(plate, orca::AssemblyAction::parallel_distance, {5.0}, k2_plus_profiles(), output_path("assembly-view-moved"));
    INFO(moved.edit.message);
    REQUIRE(moved.edit.status == orca::SceneStatus::success);
    REQUIRE(moved.object_indexes == std::vector<int>{1});
    REQUIRE(moved.edit.objects.size() == 1);
    const orca::ImportedObject& written = moved.edit.objects.front();
    REQUIRE(written.assemble_matrices.size() == 1);
    REQUIRE(written.assemble_matrices.front().size() == 16);
    CHECK(written.assemble_matrices.front()[12] == Catch::Approx(right[12] - 15.0).margin(1e-3));
    CHECK(written.assemble_matrices.front()[14] == Catch::Approx(right[14] + 50.0).margin(1e-3));
    REQUIRE(written.instances.size() == 1);
    CHECK(written.instances.front().instance_matrix[12] == Catch::Approx(right[12]).margin(1e-3));
    CHECK(written.instances.front().instance_matrix[14] == Catch::Approx(right[14]).margin(1e-3));
    REQUIRE(moved.measure.has_parallel_distance);
    CHECK(moved.measure.parallel_distance == Catch::Approx(5.0).margin(1e-3));

    // Edit to scale is not offered there.
    CHECK(orca::scale_measure(plate, 2.0, k2_plus_profiles(), output_path("assembly-view-scaled")).edit.status != orca::SceneStatus::success);
    orca::end_measure();
}

TEST_CASE("The brim ears of an object print with the painted brim and stay in a project", "[Adapter][BrimEars]")
{
    require_engine();
    orca::select_plate(0, 1);
    std::vector<orca::PlateObject> plate = plate_of({});
    plate.front().settings.keys.push_back("brim_type");
    plate.front().settings.values.push_back("painted");
    // A painted brim without ears prints no brim.
    const std::string none = output_path("brim-ears-none.gcode");
    orca::SliceResult result = orca::slice("brim-ears-none", plate, none, {}, k2_plus_profiles(), {}, {});
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    const std::string none_gcode = read_file(none);
    REQUIRE_FALSE(none_gcode.empty());
    CHECK(none_gcode.find(";TYPE:Brim") == std::string::npos);

    // An ear at a corner of the 20 mm cube, on the plate under it as the
    // gizmo places one (z -0.0001 in the world): the brim prints there.
    plate.front().brim_points = {10.0, 10.0, -10.0001, 4.0};
    const std::string eared = output_path("brim-ears.gcode");
    result = orca::slice("brim-ears", plate, eared, {}, k2_plus_profiles(), {}, {});
    INFO(result.message);
    REQUIRE(result.status == orca::SliceStatus::success);
    CHECK(read_file(eared).find(";TYPE:Brim") != std::string::npos);

    // A project keeps the ears.
    const std::string project = output_path("brim-ears.3mf");
    REQUIRE(orca::save_project(project, plate, k2_plus_profiles(), {orca::ProjectPlate()}).status == orca::SceneStatus::success);
    const orca::ImportedModels reopened =
        orca::import_model(project, k2_plus_profiles(), {}, import_prefix("brim-ears"), {}, orca::ModelLoad::project);
    INFO(reopened.message);
    REQUIRE(reopened.status == orca::SceneStatus::success);
    REQUIRE(reopened.objects.size() == 1);
    REQUIRE(reopened.objects.front().brim_points.size() == 4);
    CHECK(reopened.objects.front().brim_points[3] == Catch::Approx(4.0));
}

TEST_CASE("The brim ears tool places, generates and checks ears on the first layer of a cube", "[Adapter][BrimEars]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("brim-ears-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    const orca::BrimEars opened = orca::begin_brim_ears(plate, 0, 0, k2_plus_profiles());
    INFO(opened.message);
    REQUIRE(opened.status == orca::SceneStatus::success);
    CHECK_FALSE(opened.painted);
    CHECK(opened.default_head_radius > 0.0);
    CHECK(opened.detection_radius_max > 0.0);

    // A press on the top of the cube places an ear on the plate under it.
    const double cx = cube.box_center[0];
    const double cy = cube.box_center[1];
    const std::vector<double> clips_nothing{0.0, 0.0, 1.0, std::numeric_limits<double>::max()};
    const orca::BrimEarHit hit = orca::hit_brim_ears({cx + 2.0, cy + 3.0, 100.0}, {0.0, 0.0, -1.0}, clips_nothing);
    REQUIRE(hit.hit);
    REQUIRE(hit.position.size() == 3);
    REQUIRE(hit.ear.size() == 3);
    CHECK(hit.position[2] == Catch::Approx(10.0).margin(1e-3));
    CHECK(hit.ear[2] == Catch::Approx(-10.0001).margin(1e-3));
    CHECK_FALSE(orca::hit_brim_ears({cx + 50.0, cy, 100.0}, {0.0, 0.0, -1.0}, clips_nothing).hit);

    // "Section view" at 15 mm: the press from above passes by the clipped top
    // and meets the cube from inside, which places nothing (unproject_on_mesh());
    // a press on the side under the plane still places an ear.
    const std::vector<double> section{0.0, 0.0, 1.0, 15.0};
    CHECK_FALSE(orca::hit_brim_ears({cx + 2.0, cy + 3.0, 100.0}, {0.0, 0.0, -1.0}, section).hit);
    const orca::BrimEarHit side = orca::hit_brim_ears({cx + 100.0, cy, 5.0}, {-1.0, 0.0, 0.0}, section);
    REQUIRE(side.hit);
    CHECK(side.position[0] == Catch::Approx(10.0).margin(1e-3));
    CHECK_FALSE(orca::hit_brim_ears({cx + 100.0, cy, 18.0}, {-1.0, 0.0, 0.0}, section).hit);
    CHECK(orca::hit_brim_ears({cx + 2.0, cy + 3.0, 100.0}, {0.0, 0.0, -1.0}, {0.0, 0.0, 1.0, 25.0}).hit);

    // Auto-generate at 125 degrees: an ear at each of the cube's four corners, which touch its first layer.
    const std::vector<double> generated = orca::generate_brim_ears({}, 125.0, 1.0, opened.default_head_radius);
    REQUIRE(generated.size() == 4 * 4);
    CHECK(orca::check_brim_ears(generated).empty());
    // Again: the same ears are not added twice.
    CHECK(orca::generate_brim_ears(generated, 125.0, 1.0, opened.default_head_radius).size() == generated.size());

    // An ear far off the cube touches nothing.
    std::vector<double> with_single = generated;
    with_single.insert(with_single.end(), {40.0, 0.0, -10.0001, 2.0});
    const std::vector<int> invalid = orca::check_brim_ears(with_single);
    REQUIRE(invalid.size() == 1);
    CHECK(invalid.front() == 4);
    orca::end_brim_ears();
    CHECK(orca::check_brim_ears(with_single).empty());
}

TEST_CASE("The measuring tool scales the selection to a distance", "[Adapter][Measure]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("measure-scale-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::MeasureState state = orca::begin_measure(plate, {0, 0, -1}, k2_plus_profiles());
    INFO(state.message);
    REQUIRE(state.status == orca::SceneStatus::success);
    const double cx = cube.box_center[0];
    const double cy = cube.box_center[1];
    const double cz = cube.box_center[2];
    orca::MeasureRay top;
    top.origin = {cx + 3.0, cy + 2.0, cz + 100.0};
    top.direction = {0.0, 0.0, -1.0};
    top.sphere_radius = 0.5;
    orca::MeasureRay bottom = top;
    bottom.origin = {cx + 3.0, cy + 2.0, cz - 100.0};
    bottom.direction = {0.0, 0.0, 1.0};
    REQUIRE(orca::select_measure(top).first.selected);
    state = orca::select_measure(bottom);
    REQUIRE(state.has_infinite);

    // "Scale all" to twice the height: the cube doubles, rests on the plate
    // again, and its planes, still selected, measure the new height.
    const orca::MeasureEdit scaled = orca::scale_measure(plate, 2.0, k2_plus_profiles(), output_path("measure-scale"));
    INFO(scaled.edit.message);
    REQUIRE(scaled.edit.status == orca::SceneStatus::success);
    REQUIRE(scaled.object_indexes == std::vector<int>{0});
    REQUIRE(scaled.edit.objects.size() == 1);
    REQUIRE(scaled.measure.status == orca::SceneStatus::success);
    CHECK(scaled.measure.first.selected);
    CHECK(scaled.measure.second.selected);
    REQUIRE(scaled.measure.has_infinite);
    CHECK(scaled.measure.infinite == Catch::Approx(2.0 * cube.size_z).margin(1e-3));
    orca::end_measure();
}

namespace {

// The JSON string value of key in text replaced by value; the old value.
std::string replace_json_value(std::string& text, const std::string& key, const std::string& value)
{
    const std::size_t at = text.find("\"" + key + "\"");
    REQUIRE(at != std::string::npos);
    const std::size_t open = text.find('"', text.find(':', at) + 1);
    const std::size_t close = text.find('"', open + 1);
    REQUIRE(close != std::string::npos);
    const std::string old = text.substr(open + 1, close - open - 1);
    text.replace(open + 1, close - open - 1, value);
    return old;
}

std::string read_text(const fs::path& path)
{
    std::ifstream input(path.string(), std::ios::binary);
    return std::string(std::istreambuf_iterator<char>(input), std::istreambuf_iterator<char>());
}

void copy_tree(const fs::path& from, const fs::path& to)
{
    fs::create_directories(to);
    for (const fs::directory_entry& entry : fs::recursive_directory_iterator(from)) {
        const fs::path target = to / fs::relative(entry.path(), from);
        if (fs::is_directory(entry.path())) {
            fs::create_directories(target);
        } else {
            fs::copy_file(entry.path(), target, fs::copy_options::overwrite_existing);
        }
    }
}

}  // namespace

TEST_CASE("The Troubleshoot Center counts and lists the loaded profiles as GetProfilesOverview() does", "[Adapter][Troubleshoot]")
{
    require_engine();
    const orca::ProfilesOverview overview = orca::profiles_overview();
    REQUIRE_FALSE(overview.json.empty());
    const nlohmann::ordered_json root = nlohmann::ordered_json::parse(overview.json);
    const auto size_of = [&root](const char* key) { return static_cast<std::int32_t>(root.at(key).size()); };
    const auto contains = [](const nlohmann::ordered_json& names, const std::string& name) {
        return std::any_of(names.begin(), names.end(), [&name](const nlohmann::ordered_json& item) { return item.get<std::string>() == name; });
    };

    // The counts come first, then the lists they count.
    REQUIRE(root.begin().key() == "Overview");
    const nlohmann::ordered_json& counts = root.at("Overview");
    CHECK(counts.at("printers__act").get<std::int32_t>() == overview.printers_active);
    CHECK(counts.at("printers__usr").get<std::int32_t>() == overview.printers_user);
    CHECK(counts.at("filaments_act").get<std::int32_t>() == overview.filaments_active);
    CHECK(counts.at("filaments_usr").get<std::int32_t>() == overview.filaments_user);
    CHECK(counts.at("processes_act").get<std::int32_t>() == overview.processes_active);
    CHECK(counts.at("processes_usr").get<std::int32_t>() == overview.processes_user);
    CHECK(size_of("printers_enabled") == overview.printers_active);
    CHECK(size_of("printers_user") == overview.printers_user);
    CHECK(size_of("filaments_user") == overview.filaments_user);
    CHECK(size_of("processes_user") == overview.processes_user);
    if (overview.filaments_active > 0) {
        CHECK(size_of("filaments_enabled") == overview.filaments_active);
    }

    // The printer the Setup Wizard installed, and its processes under its preset.
    CHECK(contains(root.at("printers_enabled"), "Creality K2 Plus"));
    const nlohmann::ordered_json& processes = root.at("processes_enabled");
    REQUIRE(processes.contains(k2_plus_profiles().printer));
    CHECK(contains(processes.at(k2_plus_profiles().printer), k2_plus_profiles().process));
    std::int32_t listed = 0;
    for (const auto& item : processes.items()) {
        listed += static_cast<std::int32_t>(item.value().size());
    }
    CHECK(listed == overview.processes_active);

    CHECK(overview.printers_system > 0);
    CHECK(overview.filaments_system > 0);
    CHECK(overview.processes_system > 0);
    CHECK_FALSE(overview.system_cleaned);
}

TEST_CASE("Clean system profiles cache removes the system folder at the next start", "[Adapter][Troubleshoot]")
{
    initialize_engine();
    const fs::path scratch = fs::path(device_dir) / "tmp" / "troubleshoot-data";
    fs::remove_all(scratch);
    fs::create_directories(scratch / "system" / "Creality");
    {
        std::ofstream((scratch / "system" / "Creality.json").string()) << "{}";
    }

    // A start that was not asked to keeps the folder.
    orca::remove_cleaned_system_profiles(scratch.string());
    CHECK(fs::exists(scratch / "system" / "Creality.json"));

    // The engine marks the data directory it runs on: here the scratch one.
    const std::string engine_data_dir = Slic3r::data_dir();
    Slic3r::set_data_dir(scratch.string());
    const bool cleaned = orca::clean_system_profiles();
    const orca::ProfilesOverview overview = orca::profiles_overview();
    Slic3r::set_data_dir(engine_data_dir);
    REQUIRE(cleaned);
    CHECK(overview.system_cleaned);
    // The folder stays while the engine runs on the presets it loaded from it.
    CHECK(fs::exists(scratch / "system" / "Creality.json"));

    // The next start removes it, and only that start.
    orca::remove_cleaned_system_profiles(scratch.string());
    CHECK_FALSE(fs::exists(scratch / "system"));
    CHECK(fs::is_empty(scratch));
    fs::create_directories(scratch / "system");
    orca::remove_cleaned_system_profiles(scratch.string());
    CHECK(fs::exists(scratch / "system"));
    fs::remove_all(scratch);
}

TEST_CASE("A newer system bundle is cached, offered, installed and loaded as the profile updater does", "[Adapter][ProfileUpdates]")
{
    require_engine();
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, k2_plus_profiles().printer, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    const auto density = [] {
        const orca::PresetSettings strength = orca::describe_settings(orca::PresetKind::print, "Strength", {});
        const auto state = std::find_if(strength.settings.begin(), strength.settings.end(), [](const orca::SettingState& candidate) {
            return candidate.id == "sparse_infill_density";
        });
        REQUIRE(state != strength.settings.end());
        return state->value;
    };
    REQUIRE(density() == "15");

    // The installed bundle comes back whatever the test does.
    const fs::path system = fs::path(data_dir) / "system";
    const fs::path ota = fs::path(data_dir) / "ota";
    const fs::path backup = fs::path(device_dir) / "tmp" / "profile-update-backup";
    fs::remove_all(ota);
    fs::remove_all(backup);
    copy_tree(system / "Creality", backup / "Creality");
    fs::copy_file(system / "Creality.json", backup / "Creality.json", fs::copy_options::overwrite_existing);
    struct Restore {
        fs::path system;
        fs::path ota;
        fs::path backup;
        ~Restore()
        {
            fs::remove_all(system / "Creality");
            copy_tree(backup / "Creality", system / "Creality");
            fs::copy_file(backup / "Creality.json", system / "Creality.json", fs::copy_options::overwrite_existing);
            // The preset cache the update was loaded into would shadow the profile put back.
            fs::remove(system / "Creality.opc");
            fs::remove_all(ota);
            fs::remove_all(backup);
            orca::reload_system_presets();
        }
    } restore{system, ota, backup};

    // The check asks about the edited printer's vendor, once while the app runs.
    const std::string engine_version = orca::engine_version();
    const std::size_t slash = engine_version.find('/');
    const std::string orca_version = engine_version.substr(slash + 1, engine_version.find(' ') - slash - 1);
    const orca::ProfileUpdateRequest request = orca::profile_update_request(true);
    CHECK(request.enabled);
    CHECK(request.vendor == "Creality");
    CHECK(request.url == "https://check-version.orcaslicer.com/profile?vendor=Creality&orca_version=" + orca_version);
    CHECK(orca::profile_update_request(false).url.empty());

    // Answers that name no bundle.
    CHECK(orca::profile_update_answer("Creality", 404, R"({"error":"no profiles for this orca_version"})", "HTTP 404").url.empty());
    CHECK(orca::profile_update_answer("Creality", 200, "not json", "").url.empty());
    CHECK(orca::profile_update_answer("Creality", 200, R"({"vendor_version":"02.03.02.76"})", "").url.empty());
    CHECK(orca::profile_update_answer("Creality", 0, "", "timeout").url.empty());

    const orca::ProfileDownload download =
        orca::profile_update_answer("Creality", 200, R"({"vendor_version":"02.03.02.76","download_url":"https://example.invalid/Creality.zip"})", "");
    CHECK(download.url == "https://example.invalid/Creality.zip");
    CHECK(fs::path(download.path) == ota / "Creality.data");

    // A download that is not a zip.
    {
        std::ofstream(download.path, std::ios::binary) << "not a zip";
    }
    CHECK_FALSE(orca::cache_profile_update("Creality"));

    // The bundle: the installed one with its version raised, installed without
    // asking, a changelog beside it, and another infill density.
    std::string vendor_json = read_text(system / "Creality.json");
    const std::string installed = replace_json_value(vendor_json, "version", "");
    const std::size_t last_dot = installed.rfind('.');
    REQUIRE(last_dot != std::string::npos);
    const int build = std::stoi(installed.substr(last_dot + 1)) + 1;
    const std::string newer = installed.substr(0, last_dot + 1) + (build < 10 ? "0" : "") + std::to_string(build);
    replace_json_value(vendor_json, "version", newer);
    replace_json_value(vendor_json, "force_update", "1");
    int parts[4] = {0, 0, 0, 0};
    REQUIRE(std::sscanf(newer.c_str(), "%d.%d.%d.%d", &parts[0], &parts[1], &parts[2], &parts[3]) == 4);
    const std::string newer_version = (boost::format("%1%.%2%.%3%.%4%") % parts[0] % parts[1] % parts[2] % parts[3]).str();

    const fs::path process_file = system / "Creality" / "process" / (standard + ".json");
    std::string process_json = read_text(process_file);
    CHECK(replace_json_value(process_json, "sparse_infill_density", "25%") == "15%");

    mz_zip_archive zip;
    mz_zip_zero_struct(&zip);
    REQUIRE(mz_zip_writer_init_file(&zip, download.path.c_str(), 0) == MZ_TRUE);
    const auto add_text = [&zip](const std::string& name, const std::string& text) {
        REQUIRE(mz_zip_writer_add_mem(&zip, name.c_str(), text.data(), text.size(), MZ_BEST_SPEED) == MZ_TRUE);
    };
    add_text("Creality.json", vendor_json);
    add_text("Creality.changelog", "Orcinus test changelog");
    REQUIRE(mz_zip_writer_add_mem(&zip, "Creality/", nullptr, 0, MZ_NO_COMPRESSION) == MZ_TRUE);
    for (const fs::directory_entry& entry : fs::recursive_directory_iterator(system / "Creality")) {
        const std::string name = "Creality/" + fs::relative(entry.path(), system / "Creality").generic_string();
        if (fs::is_directory(entry.path())) {
            REQUIRE(mz_zip_writer_add_mem(&zip, (name + "/").c_str(), nullptr, 0, MZ_NO_COMPRESSION) == MZ_TRUE);
        } else if (entry.path() == process_file) {
            add_text(name, process_json);
        } else {
            REQUIRE(mz_zip_writer_add_file(&zip, name.c_str(), entry.path().string().c_str(), nullptr, 0, MZ_BEST_SPEED) == MZ_TRUE);
        }
    }
    REQUIRE(mz_zip_writer_finalize_archive(&zip) == MZ_TRUE);
    REQUIRE(mz_zip_writer_end(&zip) == MZ_TRUE);

    REQUIRE(orca::cache_profile_update("Creality"));
    CHECK_FALSE(fs::exists(download.path));
    CHECK(fs::exists(ota / "profiles" / "Creality.json"));
    CHECK(fs::exists(ota / "profiles" / "Creality" / "process" / (standard + ".json")));

    // The cached bundle is offered; until it is installed the presets stay as they were.
    const std::vector<orca::ProfileUpdate> updates = orca::profile_updates();
    REQUIRE(updates.size() == 1);
    CHECK(updates.front().vendor == "Creality");
    CHECK(updates.front().version == newer_version);
    CHECK(updates.front().changelog == "Orcinus test changelog");
    CHECK(updates.front().forced);
    CHECK(density() == "15");

    // Installed, it is no longer newer, and the presets load with it.
    REQUIRE(orca::perform_profile_updates());
    CHECK(orca::profile_updates().empty());
    CHECK(read_text(process_file).find("\"25%\"") != std::string::npos);
    const orca::PresetState reloaded = orca::reload_system_presets();
    INFO(reloaded.message);
    REQUIRE(reloaded.status == orca::SceneStatus::success);
    CHECK(reloaded.selection.process == standard);
    CHECK(density() == "25");
}

namespace {

// A column-major 4 x 4 placement: rotation by degrees about axis, then placed.
std::vector<double> turned(const std::vector<double>& placed, const int axis, const double degrees)
{
    Eigen::Matrix4d matrix = Eigen::Map<const Eigen::Matrix4d>(placed.data());
    Eigen::Matrix4d rotation = Eigen::Matrix4d::Identity();
    rotation.block<3, 3>(0, 0) = Eigen::AngleAxisd(degrees * M_PI / 180.0, Eigen::Vector3d::Unit(axis)).toRotationMatrix();
    const Eigen::Vector3d offset = matrix.block<3, 1>(0, 3);
    matrix.block<3, 3>(0, 0) = rotation.block<3, 3>(0, 0) * matrix.block<3, 3>(0, 0);
    matrix.block<3, 1>(0, 3) = offset;
    return {matrix.data(), matrix.data() + 16};
}

std::vector<double> scaled(const std::vector<double>& placed, const double factor)
{
    std::vector<double> result = placed;
    for (const int index : {0, 1, 2, 4, 5, 6, 8, 9, 10}) {
        result[index] *= factor;
    }
    return result;
}

}  // namespace

TEST_CASE("The other copies of an object follow the scale, tilt and reset of one, as the desktop canvas synchronizes them", "[Adapter][Scene][Copies]")
{
    require_engine();
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("copies.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> first = matrix_of(cube);
    // The second copy 40 mm to the right, turned a quarter about Z.
    std::vector<double> second = turned(first, 2, 90.0);
    second[12] += 40.0;
    orca::PlateObject object;
    object.instances.resize(2);
    object.instances[0].matrix = first;
    object.instances[1].matrix = second;

    SECTION("a scale: the other copy takes it, keeps its turn and rests on the plate")
    {
        const orca::InstancePlacement placed =
            orca::place_instance(object, 0, k2_plus_profiles(), first, scaled(first, 2.0), true, orca::Manipulation::scale, {});
        INFO(placed.message);
        REQUIRE(placed.status == orca::SceneStatus::success);
        CHECK(placed.inspection.size_x == Catch::Approx(40.0));
        REQUIRE(placed.synchronized_indexes == std::vector<std::int32_t>{1});
        const orca::ModelInspection& other = placed.synchronized.front();
        CHECK(other.size_x == Catch::Approx(40.0));
        CHECK(other.size_z == Catch::Approx(40.0));
        // Its X axis still points along Y: turned a quarter, twice as long.
        CHECK(other.instance_matrix[0] == Catch::Approx(0.0).margin(1e-9));
        CHECK(other.instance_matrix[1] == Catch::Approx(2.0));
        CHECK(other.instance_matrix[12] == Catch::Approx(second[12]));
        CHECK(other.box_center[2] == Catch::Approx(20.0));
    }

    SECTION("a turn about Z: the other copy keeps its own")
    {
        const orca::InstancePlacement placed =
            orca::place_instance(object, 0, k2_plus_profiles(), first, turned(first, 2, 30.0), true, orca::Manipulation::rotate, {});
        REQUIRE(placed.status == orca::SceneStatus::success);
        CHECK(placed.synchronized.empty());
    }

    SECTION("a tilt about X: the other copy tilts too, keeping its turn about Z, and a reset takes both back")
    {
        const std::vector<double> tilted = turned(first, 0, 90.0);
        const orca::InstancePlacement placed =
            orca::place_instance(object, 0, k2_plus_profiles(), first, tilted, true, orca::Manipulation::rotate, {});
        REQUIRE(placed.status == orca::SceneStatus::success);
        REQUIRE(placed.synchronized_indexes == std::vector<std::int32_t>{1});
        const orca::ModelInspection& other = placed.synchronized.front();
        // Its own Z axis lies in the plate's plane now, its turn about Z stays.
        CHECK(std::abs(other.instance_matrix[10]) < 1e-6);
        CHECK(other.box_center[2] == Catch::Approx(10.0));
        CHECK(other.instance_matrix[12] == Catch::Approx(second[12]));

        // GizmoObjectManipulation's reset: every copy loses its whole rotation.
        orca::PlateObject both_tilted = object;
        both_tilted.instances[0].matrix = matrix_of(placed.inspection);
        both_tilted.instances[1].matrix = matrix_of(other);
        const orca::InstancePlacement reset = orca::place_instance(
            both_tilted, 0, k2_plus_profiles(), matrix_of(placed.inspection), matrix_of(placed.inspection), true, orca::Manipulation::reset_rotation, {});
        REQUIRE(reset.status == orca::SceneStatus::success);
        CHECK(reset.inspection.instance_matrix[0] == Catch::Approx(1.0));
        REQUIRE(reset.synchronized.size() == 1);
        CHECK(reset.synchronized.front().instance_matrix[0] == Catch::Approx(1.0));
        CHECK(reset.synchronized.front().instance_matrix[5] == Catch::Approx(1.0));
    }

    SECTION("a move: a copy that does not drop by itself takes the height, one that does stays")
    {
        std::vector<double> lifted = first;
        lifted[14] += 30.0;
        const orca::InstancePlacement dropping =
            orca::place_instance(object, 0, k2_plus_profiles(), first, lifted, true, orca::Manipulation::move, {});
        REQUIRE(dropping.status == orca::SceneStatus::success);
        CHECK(dropping.inspection.instance_matrix[14] == Catch::Approx(first[14]));
        CHECK(dropping.synchronized.empty());

        orca::PlateObject floating = object;
        floating.instances[1].auto_drop = false;
        const orca::InstancePlacement placed =
            orca::place_instance(floating, 0, k2_plus_profiles(), first, lifted, true, orca::Manipulation::move, {});
        REQUIRE(placed.status == orca::SceneStatus::success);
        REQUIRE(placed.synchronized.size() == 1);
        CHECK(placed.synchronized.front().instance_matrix[14] == Catch::Approx(lifted[14]));
        CHECK(placed.synchronized.front().instance_matrix[12] == Catch::Approx(second[12]));
    }

    SECTION("the object menu's mirror: the other copy is mirrored in its own frame")
    {
        const orca::InstancePlacement placed =
            orca::place_instance(object, 0, k2_plus_profiles(), first, first, true, orca::Manipulation::mirror_x, {});
        REQUIRE(placed.status == orca::SceneStatus::success);
        REQUIRE(placed.synchronized.size() == 1);
        // old * old_first^-1 * mirrored_first = turn(90) * mirror(X): a left-handed copy.
        const std::vector<double> mirrored = matrix_of(placed.synchronized.front());
        const Eigen::Matrix3d linear = Eigen::Map<const Eigen::Matrix4d>(mirrored.data()).block<3, 3>(0, 0);
        CHECK(linear.determinant() == Catch::Approx(-1.0));
    }
}

TEST_CASE("A G-code file and a sliced plate's .gcode.3mf open in the preview, as Plater::load_gcode() and load_gcode_files() open them", "[Adapter][Gcode]")
{
    require_engine();
    orca::select_plate(0, 1);
    const std::string gcode = output_path("opened.gcode");
    const std::string slice_info = output_path("opened.slice.json");
    const orca::SliceResult sliced =
        orca::slice("opened-gcode", plate_of({}), gcode, {}, k2_plus_profiles(), {}, {}, {}, {}, {}, {}, {}, slice_info);
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);

    // Plater::load_gcode(): the G-code's moves, time, cost and presets.
    const std::string toolpaths = output_path("opened.toolpaths");
    const std::string opened_info = output_path("opened.toolpaths.slice.json");
    const orca::GcodeLoad opened = orca::load_gcode(gcode, toolpaths, opened_info, 0, 1, true);
    INFO(opened.message);
    REQUIRE(opened.status == orca::SliceStatus::success);
    CHECK(opened.valid);
    CHECK(opened.layer_count == sliced.layer_count);
    CHECK(opened.estimated_print_time_seconds == sliced.estimated_print_time_seconds);
    CHECK(opened.filament_micrometers == Catch::Approx(sliced.filament_micrometers).epsilon(0.02));
    CHECK(opened.total_cost == Catch::Approx(sliced.total_cost).epsilon(0.02));
    REQUIRE(opened.filaments.size() == 1);
    CHECK(opened.filaments.front().filament == 1);
    CHECK(opened.filaments.front().model[1] > 0.0);
    // The legend's "Settings": the presets the G-code names.
    CHECK(opened.printer_settings == "Creality K2 Plus 0.4 nozzle");
    CHECK(opened.print_settings == "0.20mm Standard @Creality K2 Plus 0.4 nozzle");
    REQUIRE(opened.filament_settings.size() == 1);
    CHECK(opened.filament_settings.front() == "Generic PLA @K2 Plus-all");
    REQUIRE(opened.toolpaths_written);
    // What a printer that takes a .gcode.3mf is sent with: its prediction and filament.
    REQUIRE(opened.slice_info_written);
    const std::string info = read_file(opened_info);
    CHECK(info.find("\"gcode_prediction\":") != std::string::npos);
    CHECK(info.find("\"gcode_prediction\":\"0\"") == std::string::npos);
    CHECK(info.find("\"used_g\"") != std::string::npos);
    // Plater::send_gcode() of the file to a printer that takes a .gcode.3mf: its
    // G-code without objects.
    {
        orca::ProjectPlate opened_plate;
        opened_plate.slice_info_path = opened_info;
        opened_plate.gcode_path = gcode;
        const std::string upload = output_path("opened-upload.gcode.3mf");
        const orca::ProjectSave uploaded = orca::save_project(upload, {}, k2_plus_profiles(), {opened_plate}, {}, 0, orca::SlicedPlates::upload);
        INFO(uploaded.message);
        REQUIRE(uploaded.status == orca::SceneStatus::success);
        mz_zip_archive zip_archive;
        mz_zip_zero_struct(&zip_archive);
        REQUIRE(mz_zip_reader_init_file(&zip_archive, upload.c_str(), 0) == MZ_TRUE);
        CHECK(mz_zip_reader_locate_file(&zip_archive, "Metadata/plate_1.gcode", nullptr, 0) >= 0);
        mz_zip_reader_end(&zip_archive);
    }
    libvgcode::GCodeInputData data;
    orcinus::toolpaths::Statistics statistics;
    orcinus::toolpaths::Belt belt;
    REQUIRE(orcinus::toolpaths::read_file(toolpaths, data, statistics, belt));
    REQUIRE_FALSE(data.vertices.empty());
    CHECK(data.vertices.back().layer_id + 1 == opened.layer_count);
    CHECK(statistics.total_cost == Catch::Approx(opened.total_cost));
    CHECK(statistics.total_weight > 0.0);
    const auto min_x = [](const libvgcode::GCodeInputData& input) {
        float x = std::numeric_limits<float>::max();
        for (const libvgcode::PathVertex& vertex : input.vertices) {
            if (vertex.type == libvgcode::EMoveType::Extrude) {
                x = std::min(x, vertex.position[0]);
            }
        }
        return x;
    };

    // export_gcode_from_previous_file() of the second of two plates: the moves
    // stand where that plate does, 420 mm to the right.
    const std::string second = output_path("opened-second.toolpaths");
    REQUIRE(orca::load_gcode(gcode, second, {}, 1, 2, false).toolpaths_written);
    libvgcode::GCodeInputData moved;
    REQUIRE(orcinus::toolpaths::read_file(second, moved, statistics, belt));
    CHECK(min_x(moved) == Catch::Approx(min_x(data) + 420.0f).margin(0.01));

    // "does not contain valid G-code.": a file without moves has no layers.
    const std::string text = output_path("opened.txt.gcode");
    std::ofstream(text) << "; not a print\n";
    const orca::GcodeLoad empty = orca::load_gcode(text, output_path("opened-empty.toolpaths"), output_path("opened-empty.slice.json"), 0, 1, true);
    REQUIRE(empty.status == orca::SliceStatus::success);
    CHECK_FALSE(empty.valid);
    CHECK_FALSE(empty.toolpaths_written);
    CHECK_FALSE(empty.slice_info_written);

    // load_files() of "Export plate sliced file": no objects, so the plate's G-code
    // is its slice result (m_exported_file), and no "no geometry" warning.
    orca::ProjectPlate plate;
    plate.slice_info_path = slice_info;
    plate.gcode_path = gcode;
    const std::string exported = output_path("opened-plate.gcode.3mf");
    const orca::ProjectSave saved = orca::save_project(exported, plate_of({}), k2_plus_profiles(), {plate}, {}, 0, orca::SlicedPlates::current);
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    const orca::ImportedModels project =
        orca::import_model(exported, k2_plus_profiles(), {}, import_prefix("opened-plate"), {}, orca::ModelLoad::project);
    INFO(project.message);
    REQUIRE(project.status == orca::SceneStatus::success);
    CHECK(project.project);
    CHECK(project.objects.empty());
    CHECK(std::none_of(project.notices.begin(), project.notices.end(), [](const orca::SettingsDialog& dialog) { return dialog.id == "no_geometry"; }));
    REQUIRE(project.plates.size() == 1);
    const std::string plate_gcode = project.plates.front().gcode_path;
    REQUIRE_FALSE(plate_gcode.empty());
    CHECK(read_file(plate_gcode) == read_file(gcode));
    const orca::GcodeLoad from_archive = orca::load_gcode(plate_gcode, output_path("opened-plate.toolpaths"), {}, 0, 1, false);
    REQUIRE(from_archive.status == orca::SliceStatus::success);
    CHECK(from_archive.valid);
    CHECK(from_archive.layer_count == opened.layer_count);
    CHECK(from_archive.estimated_print_time_seconds == opened.estimated_print_time_seconds);

    // A project with objects is no exported file: its plates' G-code is not taken.
    const std::string with_model = output_path("opened-model.3mf");
    REQUIRE(orca::save_project(with_model, plate_of({}), k2_plus_profiles(), {plate}, {}, 0, orca::SlicedPlates::none).status == orca::SceneStatus::success);
    const orca::ImportedModels modelled =
        orca::import_model(with_model, k2_plus_profiles(), {}, import_prefix("opened-model"), {}, orca::ModelLoad::project);
    REQUIRE(modelled.status == orca::SceneStatus::success);
    CHECK_FALSE(modelled.objects.empty());
    REQUIRE_FALSE(modelled.plates.empty());
    CHECK(modelled.plates.front().gcode_path.empty());
}


TEST_CASE("Mixed filaments follow the physical ones, blend their colours and keep their components", "[Adapter][Presets][Mixed]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    REQUIRE(orca::set_filament_color(0, {"#FFFFFF"}, false).status == orca::SceneStatus::success);
    const orca::PresetState two = orca::add_filament("#0000FF");
    REQUIRE(two.status == orca::SceneStatus::success);
    REQUIRE(two.physical_filaments == 2);
    CHECK(two.mixed_filaments.empty());

    // MixedFilamentDialog: the preview of white and blue, half and half, and the
    // same-type pairs it recommends.
    orca::MixedFilament mix;
    mix.components = {1, 2};
    mix.ratios = {50, 50};
    const orca::MixedFilamentPreview preview = orca::preview_mixed_filament(mix);
    REQUIRE(preview.status == orca::SceneStatus::success);
    CHECK(preview.color.size() == 7);
    CHECK(preview.ramp.empty());
    CHECK_FALSE(preview.has_unselected);
    CHECK(preview.mismatched_types.empty());
    REQUIRE(preview.recommendations.size() == 1);
    CHECK(preview.recommendations.front().components == std::vector<int>{1, 2});
    orca::MixedFilament unselected = mix;
    unselected.components = {1, 0};
    CHECK(orca::preview_mixed_filament(unselected).has_unselected);

    // create_mixed_filament_from_result(): the last slot, coloured with the blend.
    const orca::PresetState mixed = orca::add_mixed_filament(mix);
    REQUIRE(mixed.status == orca::SceneStatus::success);
    REQUIRE(mixed.selection.filaments.size() == 3);
    CHECK(mixed.physical_filaments == 2);
    REQUIRE(mixed.mixed_filaments.size() == 1);
    CHECK(mixed.mixed_filaments.front().slot == 2);
    CHECK(mixed.mixed_filaments.front().mix.components == std::vector<int>{1, 2});
    CHECK(mixed.mixed_filaments.front().mix.ratios == std::vector<int>{50, 50});
    CHECK_FALSE(mixed.mixed_filaments.front().broken);
    CHECK(mixed.filament_colors[2] == orca::preview_mixed_filament(mix).color);

    // edit_mixed_filament(): a gradient has a ramp from the bottom up.
    orca::MixedFilament gradient = mix;
    gradient.gradient = true;
    const orca::PresetState edited = orca::edit_mixed_filament(2, gradient);
    REQUIRE(edited.status == orca::SceneStatus::success);
    REQUIRE(edited.mixed_filaments.size() == 1);
    CHECK(edited.mixed_filaments.front().mix.gradient);
    CHECK(edited.mixed_filaments.front().mix.gradient_direction == 0);
    CHECK_FALSE(edited.mixed_filaments.front().ramp.empty());

    // A cube on the mix prints with both of its filaments, one sublayer after another.
    {
        std::vector<orca::PlateObject> objects = plate_of({});
        objects.front().settings.keys = {"extruder"};
        objects.front().settings.values = {"3"};
        orca::ProfileSelection profiles = k2_plus_profiles();
        profiles.filaments = edited.selection.filaments;
        const std::string output = output_path("mixed.gcode");
        const orca::SliceResult sliced = orca::slice("mixed", objects, output, {}, profiles, {}, [](int, const std::string&) {});
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        const std::string gcode = read_file(output);
        CHECK(gcode.find("\nT0") != std::string::npos);
        CHECK(gcode.find("\nT1") != std::string::npos);
    }

    // Sidebar::add_custom_filament(): a physical filament goes in before the mix.
    const orca::PresetState three = orca::add_filament("#FF0000");
    REQUIRE(three.status == orca::SceneStatus::success);
    CHECK(three.physical_filaments == 3);
    REQUIRE(three.mixed_filaments.size() == 1);
    CHECK(three.mixed_filaments.front().slot == 3);
    CHECK(three.filament_colors[2] == "#FF0000");
    CHECK(three.mixed_filaments.front().mix.components == std::vector<int>{1, 2});

    // A component that leaves breaks the mix (update_num_filaments() remaps it to 0).
    const orca::PresetState removed = orca::remove_filament(1);
    REQUIRE(removed.status == orca::SceneStatus::success);
    REQUIRE(removed.mixed_filaments.size() == 1);
    CHECK(removed.mixed_filaments.front().slot == 2);
    CHECK(removed.mixed_filaments.front().broken);

    // Back to one filament for the other tests.
    REQUIRE(orca::remove_filament(2).status == orca::SceneStatus::success);
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
    CHECK(orca::describe_presets().mixed_filaments.empty());
}

TEST_CASE("A mixed filament keeps its custom gradient curve, which its ramp follows", "[Adapter][Presets][Mixed][GradientCurve]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @K2 Plus-all").status == orca::SceneStatus::success);
    REQUIRE(orca::set_filament_color(0, {"#FFFFFF"}, false).status == orca::SceneStatus::success);
    REQUIRE(orca::add_filament("#0000FF").status == orca::SceneStatus::success);
    const auto red_of = [](const std::string& hex) { return std::stoi(hex.substr(1, 2), nullptr, 16); };

    // GradientCurveEditor: white 90 % at the bottom and the top, 10 % half way up.
    orca::MixedFilament mix;
    mix.components = {1, 2};
    mix.ratios = {50, 50};
    mix.gradient = true;
    mix.gradient_curve = {{0.0, 0.9}, {0.5, 0.1}, {1.0, 0.9}};
    const orca::MixedFilamentPreview preview = orca::preview_mixed_filament(mix);
    REQUIRE(preview.ramp.size() >= 3);
    const std::string bottom = preview.ramp.front();
    const std::string middle = preview.ramp[preview.ramp.size() / 2];
    const std::string top = preview.ramp.back();
    CHECK(std::abs(red_of(bottom) - red_of(top)) <= 2);
    CHECK(red_of(middle) + 64 < red_of(bottom));

    // add_mixed_filament(): the curve is kept, and the sidebar's ramp is the dialog's.
    const orca::PresetState added = orca::add_mixed_filament(mix);
    REQUIRE(added.status == orca::SceneStatus::success);
    REQUIRE(added.mixed_filaments.size() == 1);
    const orca::MixedFilament kept = added.mixed_filaments.front().mix;
    REQUIRE(kept.gradient_curve.size() == 3);
    CHECK(kept.gradient_curve[1].x == Catch::Approx(0.5));
    CHECK(kept.gradient_curve[1].y == Catch::Approx(0.1));
    CHECK_FALSE(std::isfinite(kept.gradient_curve[1].m_out));
    CHECK(added.mixed_filaments.front().ramp == preview.ramp);

    // A bent segment keeps its tangent; the straight line of the direction is no custom curve.
    orca::MixedFilament bent = mix;
    bent.gradient_curve[0].m_out = -1.5;
    const orca::PresetState edited = orca::edit_mixed_filament(2, bent);
    REQUIRE(edited.mixed_filaments.size() == 1);
    REQUIRE(edited.mixed_filaments.front().mix.gradient_curve.size() == 3);
    CHECK(edited.mixed_filaments.front().mix.gradient_curve[0].m_out == Catch::Approx(-1.5));
    orca::MixedFilament straight = mix;
    straight.gradient_curve = {{0.0, 0.9}, {1.0, 0.1}};
    const orca::PresetState linear = orca::edit_mixed_filament(2, straight);
    REQUIRE(linear.mixed_filaments.size() == 1);
    CHECK(linear.mixed_filaments.front().mix.gradient_curve.empty());

    REQUIRE(orca::remove_filament(2).status == orca::SceneStatus::success);
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
}

TEST_CASE("Decompose Color makes a colour of the project's filaments or of PLA Basic's base colours", "[Adapter][Presets][Mixed][Decompose]")
{
    require_engine();
    // Catch runs the cases in random order: the case installs the printer it
    // takes, as the setup wizard does, and starts from the one filament the
    // others may have left more of, whose preset the filament choice sets.
    const orca::PresetState installed = orca::apply_setup({"Bambu Lab A1"}, {"Bambu PLA Basic @BBL A1"});
    INFO(installed.message);
    REQUIRE(installed.status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Bambu Lab A1 0.4 nozzle").status == orca::SceneStatus::success);
    for (std::size_t count = orca::describe_presets().selection.filaments.size(); count > 1; --count) {
        REQUIRE(orca::remove_filament(std::int64_t(count) - 1).status == orca::SceneStatus::success);
    }
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Bambu PLA Basic @BBL A1").status == orca::SceneStatus::success);
    REQUIRE(orca::describe_presets().selection.filaments == std::vector<std::string>{"Bambu PLA Basic @BBL A1"});
    REQUIRE(orca::set_filament_color(0, {"#808080"}, false).status == orca::SceneStatus::success);
    REQUIRE(orca::add_filament("#FFFFFF", "Bambu PLA Basic @BBL A1").status == orca::SceneStatus::success);
    REQUIRE(orca::add_filament("#000000", "Bambu PLA Basic @BBL A1").status == orca::SceneStatus::success);

    // Sidebar::decompose_filament_color() of the grey filament.
    const orca::ColorDecomposition grey = orca::decompose_color(0, "", "");
    INFO(grey.message);
    REQUIRE(grey.status == orca::SceneStatus::success);
    CHECK(grey.target == "#808080");
    CHECK(grey.source == 0);
    CHECK(grey.filament_count == 3);
    CHECK(grey.preferred_type == "PLA Basic");
    CHECK(grey.types == std::vector<std::string>{"PLA Basic", "PLA Basic", "PLA Basic"});
    CHECK(grey.official == std::vector<bool>{true, true, true});
    REQUIRE(grey.results.size() == 3);

    // The material list: white and black, the source left out.
    const orca::ColorDecomposeResult& list = grey.results[0];
    CHECK(list.mode == orca::ColorDecomposeMode::material_list);
    REQUIRE(list.components.size() == 2);
    int ratio_sum = 0;
    for (const orca::DecomposeComponent& component : list.components) {
        CHECK((component.filament == 2 || component.filament == 3));
        ratio_sum += component.ratio;
    }
    CHECK(ratio_sum == 100);
    REQUIRE(list.mixable);
    CHECK(list.missing.empty());
    CHECK(list.new_physical == 0);
    CHECK(list.mix.components.size() == 2);

    // CMYW: white is the project's white PLA Basic, every other base colour joins with Bambu PLA Basic.
    const orca::ColorDecomposeResult& cmyw = grey.results[1];
    CHECK(cmyw.mode == orca::ColorDecomposeMode::cmyw);
    REQUIRE(cmyw.components.size() >= 2);
    REQUIRE(cmyw.mixable);
    std::size_t missing = 0;
    for (std::size_t i = 0; i < cmyw.components.size(); ++i) {
        const orca::DecomposeComponent& component = cmyw.components[i];
        CHECK(component.base != orca::DecomposeBaseColor::none);
        if (component.base == orca::DecomposeBaseColor::white) {
            CHECK(cmyw.mix.components[i] == 2);
            continue;
        }
        CHECK(cmyw.mix.components[i] == 0);
        REQUIRE(missing < cmyw.missing.size());
        const orca::DecomposeMissingComponent& added = cmyw.missing[missing++];
        CHECK(added.component == i);
        CHECK(added.base == component.base);
        CHECK(added.preset == "Bambu PLA Basic @BBL A1");
        CHECK(added.basic_type == "PLA Basic");
        if (component.base == orca::DecomposeBaseColor::cyan) CHECK(added.color == "#0086D6");
    }
    CHECK(missing == cmyw.missing.size());
    CHECK(cmyw.new_physical == missing);

    // A target that is PLA Basic's cyan is cyan alone, which makes no mix (try_build_single_base_result()).
    const orca::ColorDecomposition cyan = orca::decompose_color(-1, "#0086D6", "PLA Basic");
    REQUIRE(cyan.status == orca::SceneStatus::success);
    CHECK(cyan.source == -1);
    REQUIRE(cyan.results.size() == 3);
    REQUIRE(cyan.results[1].components.size() == 1);
    CHECK(cyan.results[1].components[0].base == orca::DecomposeBaseColor::cyan);
    CHECK(cyan.results[1].components[0].ratio == 100);
    CHECK_FALSE(cyan.results[1].mixable);

    // TextureImportDialog's one-click auto-mix: a recipe for a colour, none for what is not one.
    const std::vector<orca::StandardRecipe> recipes = orca::standard_recipes({"#808080", "grey"}, orca::ColorDecomposeMode::rybw);
    REQUIRE(recipes.size() == 2);
    REQUIRE(recipes[0].valid);
    CHECK(recipes[0].colors.size() >= 2);
    CHECK(recipes[0].colors.size() == recipes[0].ratios.size());
    CHECK(std::accumulate(recipes[0].ratios.begin(), recipes[0].ratios.end(), 0) == 100);
    CHECK_FALSE(recipes[1].valid);

    REQUIRE(orca::remove_filament(2).status == orca::SceneStatus::success);
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
}

TEST_CASE("FilamentPickerDialog offers Bambu Lab's official colours of the slot's filament", "[Adapter][Presets][FilamentPicker]")
{
    require_engine();
    // The case installs the printer and the one filament it takes, as Catch runs the cases in random order.
    const orca::PresetState installed = orca::apply_setup({"Bambu Lab A1"}, {"Bambu PLA Basic @BBL A1"});
    INFO(installed.message);
    REQUIRE(installed.status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Bambu Lab A1 0.4 nozzle").status == orca::SceneStatus::success);
    for (std::size_t count = orca::describe_presets().selection.filaments.size(); count > 1; --count) {
        REQUIRE(orca::remove_filament(std::int64_t(count) - 1).status == orca::SceneStatus::success);
    }
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Bambu PLA Basic @BBL A1").status == orca::SceneStatus::success);
    REQUIRE(orca::set_filament_color(0, {"#FF6A13"}, false).status == orca::SceneStatus::success);

    // The official filament's colours of filaments_color_codes.json (GFA00), with Orange (10300) the slot's.
    const orca::FilamentColorCodes orange = orca::filament_color_codes(0);
    INFO(orange.message);
    REQUIRE(orange.status == orca::SceneStatus::success);
    CHECK(orange.official);
    CHECK(orange.filament_type.rfind("Bambu PLA Basic", 0) == 0);
    CHECK(orange.current_colors == std::vector<std::string>{"#FF6A13FF"});
    REQUIRE(orange.codes.size() > 10);
    REQUIRE(orange.current_code >= 0);
    CHECK(orange.codes[std::size_t(orange.current_code)].code == "10300");
    // FilamentColor::operator<(): the colours of fewer colours first.
    CHECK(std::is_sorted(orange.codes.begin(), orange.codes.end(),
                         [](const orca::FilamentColorCode& a, const orca::FilamentColorCode& b) { return a.colors.size() < b.colors.size(); }));

    // A gradient matches whatever order its colours are in: Arctic Whisper (10900).
    REQUIRE(orca::set_filament_color(0, {"#FFFFFF", "#9CDBD9"}, true).status == orca::SceneStatus::success);
    const orca::FilamentColorCodes gradient = orca::filament_color_codes(0);
    REQUIRE(gradient.current_code >= 0);
    const orca::FilamentColorCode& whisper = gradient.codes[std::size_t(gradient.current_code)];
    CHECK(whisper.code == "10900");
    CHECK(whisper.type == 2);
    CHECK(whisper.colors.size() == 2);

    CHECK(orca::filament_color_codes(5).status != orca::SceneStatus::success);
    REQUIRE(orca::set_filament_color(0, {"#808080"}, false).status == orca::SceneStatus::success);
}

TEST_CASE("Texture displacement paints a layer onto the cube's top and bakes it into relief", "[Adapter][TextureDisplacement]")
{
    require_engine();
    const orca::ProfileSelection profiles = k2_plus_profiles();
    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path("texture-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    // TextureLibrary: the shipped height maps, by name.
    const std::vector<orca::TextureLibraryEntry> library = orca::texture_library();
    REQUIRE(library.size() >= 40);
    CHECK(library.front().name == "Bark");
    CHECK_FALSE(library.front().user);

    // add_texture_layer(): slot 0 on the library's first texture.
    orca::TextureLayerEdit add;
    add.kind = orca::TextureLayerEditKind::add;
    const orca::TextureDisplacementState added = orca::edit_texture_displacement(plate.front(), add, profiles, output_path("texture-add"));
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    REQUIRE(added.layers.size() == 1);
    CHECK(added.layers.front().settings.slot == 0);
    CHECK(added.layers.front().settings.name == "Bark");
    CHECK(added.layers.front().settings.depth == Catch::Approx(0.4));
    CHECK_FALSE(added.layers.front().painted);
    CHECK(fs::exists(added.layers.front().image));
    REQUIRE_FALSE(added.facets.empty());
    plate.front().painted = added.facets;
    // The painted file keeps the stack.
    REQUIRE(orca::texture_displacement_state(plate.front(), profiles, output_path("texture-read")).layers.size() == 1);

    // The layer's settings.
    orca::TextureLayerEdit deeper;
    deeper.kind = orca::TextureLayerEditKind::set_settings;
    deeper.settings = added.layers.front().settings;
    deeper.settings.depth = 1.0;
    const orca::TextureDisplacementState set = orca::edit_texture_displacement(plate.front(), deeper, profiles, output_path("texture-set"));
    REQUIRE(set.status == orca::SceneStatus::success);
    CHECK(set.layers.front().settings.depth == Catch::Approx(1.0));
    plate.front().painted = set.facets;

    // The bucket fill paints the top face into the layer's mask.
    orca::PaintPlacement placement;
    placement.texture_slot = 0;
    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::texture_displacement, profiles, output_path("texture-paint"), placement).status ==
            orca::SceneStatus::success);
    orca::PaintStroke stroke;
    const std::vector<double> center = matrix_of(cube);
    stroke.origin[0] = center[12];
    stroke.origin[1] = center[13];
    stroke.origin[2] = 100.0;
    stroke.direction[2] = -1.0;
    stroke.state = 1;
    stroke.tool = orca::PaintTool::bucket;
    stroke.starts = true;
    CHECK(orca::paint(stroke, output_path("texture-paint")).hit);
    const orca::PaintingState closed = orca::end_painting();
    REQUIRE(closed.status == orca::SceneStatus::success);
    plate.front().painted = closed.facets;
    const orca::TextureDisplacementState painted = orca::texture_displacement_state(plate.front(), profiles, output_path("texture-painted"));
    REQUIRE(painted.layers.size() == 1);
    CHECK(painted.layers.front().painted);
    CHECK(painted.layers.front().settings.depth == Catch::Approx(1.0));

    // The "Normal" view: the cube displaced as Bake would.
    std::vector<int> told;
    const orca::TextureDisplacementPreview preview =
        orca::preview_texture_displacement(plate.front(), profiles, output_path("texture-preview"), [&told](const int percent) { told.push_back(percent); });
    INFO(preview.message);
    REQUIRE(preview.status == orca::SceneStatus::success);
    REQUIRE(preview.meshes.size() == 1);
    CHECK(preview.volumes.front() == 0);
    CHECK(fs::exists(preview.meshes.front()));

    // Bake: the top rises by the relief, the mask goes and the layer stays.
    const orca::ImportedModels baked = orca::bake_texture_displacement(plate, 0, profiles, import_prefix("texture-baked"));
    INFO(baked.message);
    REQUIRE(baked.status == orca::SceneStatus::success);
    CHECK_FALSE(baked.cancelled);
    REQUIRE(baked.objects.size() == 1);
    REQUIRE_FALSE(baked.objects.front().instances.empty());
    CHECK(baked.objects.front().instances.front().size_z > 20.0 + 0.05);
    CHECK(baked.objects.front().instances.front().size_z <= 21.0 + 1e-3);
    const orca::PlateObject after = plate_object_of(baked.objects.front());
    const orca::TextureDisplacementState left = orca::texture_displacement_state(after, profiles, output_path("texture-after"));
    REQUIRE(left.layers.size() == 1);
    CHECK_FALSE(left.layers.front().painted);

    // remove_texture_layer()
    orca::TextureLayerEdit remove;
    remove.kind = orca::TextureLayerEditKind::remove;
    remove.slot = 0;
    CHECK(orca::edit_texture_displacement(after, remove, profiles, output_path("texture-remove")).layers.empty());
}

TEST_CASE("Texture displacement's Pro mode subdivides the cube and a layer's image is adjusted into a copy", "[Adapter][TextureDisplacement]")
{
    require_engine();
    const orca::ProfileSelection profiles = k2_plus_profiles();
    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path("texture-pro-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    orca::TextureLayerEdit add;
    add.kind = orca::TextureLayerEditKind::add;
    const orca::TextureDisplacementState added = orca::edit_texture_displacement(plate.front(), add, profiles, output_path("texture-pro-add"));
    INFO(added.message);
    REQUIRE(added.layers.size() == 1);
    CHECK(added.base_triangles == 12);
    CHECK(added.mean_edge_mm > 0.0);
    CHECK(added.options.panel_mode == 0);
    plate.front().painted = added.facets;

    // store_panel_state(): Pro keeps its Result; Standard pins it (apply_standard_mode_presets()).
    orca::TextureLayerEdit pro;
    pro.kind = orca::TextureLayerEditKind::set_options;
    pro.options.panel_mode = 1;
    pro.options.displace_border = false;
    pro.options.smooth_enabled = true;
    const orca::TextureDisplacementState in_pro = orca::edit_texture_displacement(plate.front(), pro, profiles, output_path("texture-pro-mode"));
    CHECK(in_pro.options.panel_mode == 1);
    CHECK_FALSE(in_pro.options.displace_border);
    CHECK(in_pro.options.smooth_enabled);
    orca::TextureLayerEdit standard = pro;
    standard.options.panel_mode = 0;
    const orca::TextureDisplacementState in_standard = orca::edit_texture_displacement(plate.front(), standard, profiles, output_path("texture-pro-standard"));
    CHECK(in_standard.options.panel_mode == 0);
    CHECK(in_standard.options.displace_border);
    CHECK_FALSE(in_standard.options.smooth_enabled);

    // select_whole_model(): every face painted with the layer.
    orca::TextureLayerEdit whole;
    whole.kind = orca::TextureLayerEditKind::select_whole_model;
    whole.slot = 0;
    const orca::TextureDisplacementState selected = orca::edit_texture_displacement(plate.front(), whole, profiles, output_path("texture-pro-whole"));
    REQUIRE(selected.layers.size() == 1);
    CHECK(selected.layers.front().painted);
    CHECK(selected.painted_area_mm2 > 0.0);
    plate.front().painted = selected.facets;

    // rebuild_subdivide_preview(): one uniform step splits each triangle into four.
    orca::TextureJob step;
    step.kind = orca::TextureJobKind::subdivide;
    step.subdivide_count = 1;
    const orca::TextureDisplacementPreview previewed = orca::preview_texture_displacement(plate.front(), profiles, output_path("texture-pro-preview"), nullptr, nullptr, step);
    INFO(previewed.message);
    REQUIRE(previewed.status == orca::SceneStatus::success);
    REQUIRE(previewed.meshes.size() == 1);
    CHECK(previewed.triangles == 48);

    // subdivide_model(): the object takes the subdivided mesh; the texture paint, which has no remap, goes.
    const orca::ImportedModels subdivided = orca::bake_texture_displacement(plate, 0, profiles, import_prefix("texture-pro-subdivided"), nullptr, nullptr, step);
    INFO(subdivided.message);
    REQUIRE(subdivided.status == orca::SceneStatus::success);
    REQUIRE(subdivided.objects.size() == 1);
    const orca::PlateObject finer = plate_object_of(subdivided.objects.front());
    const orca::TextureDisplacementState after = orca::texture_displacement_state(finer, profiles, output_path("texture-pro-after"));
    REQUIRE(after.layers.size() == 1);
    CHECK(after.base_triangles == 48);
    CHECK_FALSE(after.layers.front().painted);

    // The image-adjustment panel's picture, then "Save as copy" (commit_image_adjust()).
    orca::TextureJob picture;
    picture.kind = orca::TextureJobKind::adjust_image;
    picture.adjust_slot = 0;
    picture.adjust.brightness = 0.5;
    const orca::TextureDisplacementPreview adjusted_picture =
        orca::preview_texture_displacement(finer, profiles, output_path("texture-pro-picture"), nullptr, nullptr, picture);
    REQUIRE(adjusted_picture.status == orca::SceneStatus::success);
    CHECK(read_file(adjusted_picture.image).compare(1, 3, "PNG") == 0);
    orca::TextureLayerEdit save;
    save.kind = orca::TextureLayerEditKind::adjust_image;
    save.slot = 0;
    save.adjust.brightness = 0.5;
    const orca::TextureDisplacementState saved = orca::edit_texture_displacement(finer, save, profiles, output_path("texture-pro-saved"));
    INFO(saved.message);
    REQUIRE(saved.status == orca::SceneStatus::success);
    REQUIRE(saved.layers.size() == 1);
    const std::vector<orca::TextureLibraryEntry> library = orca::texture_library();
    const auto copy = std::find_if(library.begin(), library.end(), [&saved](const auto& entry) {
        return entry.user && entry.name == saved.layers.front().settings.name;
    });
    REQUIRE(copy != library.end());
    std::string error;
    CHECK(orca::remove_user_texture(copy->path, error));
}

TEST_CASE("Texture displacement colours a layer in the filaments and the mixes its image needs", "[Adapter][TextureDisplacement][Mixed]")
{
    require_engine();
    // Catch runs the cases in random order: the case installs its printer and starts from one red and one
    // blue filament, which the gradient below needs mixes of.
    const orca::PresetState installed = orca::apply_setup({"Bambu Lab A1"}, {"Bambu PLA Basic @BBL A1"});
    INFO(installed.message);
    REQUIRE(installed.status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Bambu Lab A1 0.4 nozzle").status == orca::SceneStatus::success);
    for (std::size_t count = orca::describe_presets().selection.filaments.size(); count > 1; --count) {
        REQUIRE(orca::remove_filament(std::int64_t(count) - 1).status == orca::SceneStatus::success);
    }
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Bambu PLA Basic @BBL A1").status == orca::SceneStatus::success);
    REQUIRE(orca::set_filament_color(0, {"#FF0000"}, false).status == orca::SceneStatus::success);
    REQUIRE(orca::add_filament("#0000FF", "Bambu PLA Basic @BBL A1").status == orca::SceneStatus::success);
    const orca::ProfileSelection profiles = orca::describe_presets().selection;
    REQUIRE(profiles.filaments.size() == 2);

    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path("texture-color-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    // A colour image: red fading across it and blue rising down it, the purples between them no
    // single filament prints. It spreads over many colour bins, as a photograph does: a gradient
    // along one axis only falls in a handful and counts as flat colours (analyze_texture_detail()),
    // which take no mixes.
    const std::string gradient = output_path("texture-color-gradient.png");
    std::vector<uint8_t> rgb;
    for (int y = 0; y < 64; ++y) {
        for (int x = 0; x < 64; ++x) {
            rgb.insert(rgb.end(), {uint8_t(255 - x * 4), 0, uint8_t(y * 4)});
        }
    }
    REQUIRE(Slic3r::png::write_rgb_to_file(gradient, 64, 64, rgb));

    orca::TextureLayerEdit add;
    add.kind = orca::TextureLayerEditKind::add;
    add.texture = gradient;
    const orca::TextureDisplacementState added = orca::edit_texture_displacement(plate.front(), add, profiles, output_path("texture-color-add"));
    INFO(added.message);
    REQUIRE(added.layers.size() == 1);
    CHECK(added.layers.front().has_color);
    // Nothing colours yet: the palette is the filaments.
    CHECK_FALSE(added.colors);
    CHECK(added.color_filaments == 2);
    CHECK(added.max_mixes == int(Slic3r::EnforcerBlockerType::ExtruderMax) - 2);
    CHECK(added.options.color_mix);
    CHECK(added.options.color_mix_count == 8);
    CHECK(added.options.color_despeckle == 2);
    plate.front().painted = added.facets;

    // "Colors" on, and the whole model painted with the layer.
    orca::TextureLayerEdit colored;
    colored.kind = orca::TextureLayerEditKind::set_settings;
    colored.settings = added.layers.front().settings;
    colored.settings.color = true;
    const orca::TextureDisplacementState coloring = orca::edit_texture_displacement(plate.front(), colored, profiles, output_path("texture-color-on"));
    REQUIRE(coloring.layers.front().settings.color);
    plate.front().painted = coloring.facets;
    orca::TextureLayerEdit whole;
    whole.kind = orca::TextureLayerEditKind::select_whole_model;
    whole.slot = 0;
    const orca::TextureDisplacementState painted = orca::edit_texture_displacement(plate.front(), whole, profiles, output_path("texture-color-whole"));
    plate.front().painted = painted.facets;
    // cached_palette(): the two filaments and the purples between them (rank_mixes()), at most "Mixed colors".
    CHECK(painted.colors);
    CHECK(painted.printable_colors > 2);
    CHECK(painted.printable_colors <= 2 + 8);

    // "Mix filaments" off: the filaments alone.
    orca::TextureLayerEdit unmixed;
    unmixed.kind = orca::TextureLayerEditKind::set_options;
    unmixed.options = painted.options;
    unmixed.options.color_mix = false;
    const orca::TextureDisplacementState single = orca::edit_texture_displacement(plate.front(), unmixed, profiles, output_path("texture-color-single"));
    CHECK(single.printable_colors == 2);
    orca::TextureLayerEdit mixed = unmixed;
    mixed.options.color_mix = true;
    mixed.options.color_mix_count = 2;
    const orca::TextureDisplacementState two = orca::edit_texture_displacement(plate.front(), mixed, profiles, output_path("texture-color-two"));
    CHECK(two.printable_colors == 4);
    plate.front().painted = two.facets;

    // The "Normal" view: the triangles of each colour, in the colour they print in.
    const orca::TextureDisplacementPreview preview = orca::preview_texture_displacement(plate.front(), profiles, output_path("texture-color-preview"));
    INFO(preview.message);
    REQUIRE(preview.status == orca::SceneStatus::success);
    REQUIRE_FALSE(preview.color_meshes.empty());
    CHECK(preview.color_meshes.size() == preview.color_values.size());
    CHECK(preview.color_meshes.size() == preview.color_volumes.size());
    CHECK(std::find(preview.color_values.begin(), preview.color_values.end(), "#FF0000") != preview.color_values.end());
    CHECK(std::find(preview.color_values.begin(), preview.color_values.end(), "#0000FF") != preview.color_values.end());

    // Bake: the mixes it painted with are the slots the plate is to add, red and blue blended.
    const orca::ImportedModels baked = orca::bake_texture_displacement(plate, 0, profiles, import_prefix("texture-color-baked"));
    INFO(baked.message);
    REQUIRE(baked.status == orca::SceneStatus::success);
    REQUIRE(baked.objects.size() == 1);
    REQUIRE_FALSE(baked.mixed_filaments.empty());
    CHECK(baked.mixed_filaments.size() <= 2);
    for (const orca::MixedFilament& mix : baked.mixed_filaments) {
        CHECK(mix.components == std::vector<int>{1, 2});
        REQUIRE(mix.ratios.size() == 2);
        CHECK(mix.ratios[0] + mix.ratios[1] == 100);
        CHECK(orca::add_mixed_filament(mix).status == orca::SceneStatus::success);
    }
    // The slots joined where the bake's paint names them: after the two filaments.
    const orca::ProfileSelection with_mixes = orca::describe_presets().selection;
    REQUIRE(with_mixes.filaments.size() == 2 + baked.mixed_filaments.size());
    const orca::PaintingState colors = orca::painted_colors(plate_object_of(baked.objects.front()), with_mixes, output_path("texture-color-painted"));
    REQUIRE(colors.status == orca::SceneStatus::success);
    CHECK(std::find(colors.states.begin(), colors.states.end(), 1) != colors.states.end());
    CHECK(std::find(colors.states.begin(), colors.states.end(), 2) != colors.states.end());
    CHECK(std::find(colors.states.begin(), colors.states.end(), 3) != colors.states.end());

    for (std::size_t count = orca::describe_presets().selection.filaments.size(); count > 1; --count) {
        REQUIRE(orca::remove_filament(std::int64_t(count) - 1).status == orca::SceneStatus::success);
    }
    REQUIRE(orca::set_filament_color(0, {"#808080"}, false).status == orca::SceneStatus::success);
}

TEST_CASE("Texture displacement's Adjust placement anchors on the paint and a dragged layer moves in the stack", "[Adapter][TextureDisplacement]")
{
    require_engine();
    const orca::ProfileSelection profiles = k2_plus_profiles();
    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path("texture-place-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));

    // Three layers, told apart by their depth.
    orca::TextureDisplacementState state;
    for (const double depth : {0.5, 0.6, 0.7}) {
        orca::TextureLayerEdit add;
        add.kind = orca::TextureLayerEditKind::add;
        state = orca::edit_texture_displacement(plate.front(), add, profiles, output_path("texture-place-add"));
        REQUIRE(state.status == orca::SceneStatus::success);
        plate.front().painted = state.facets;
        orca::TextureLayerEdit deeper;
        deeper.kind = orca::TextureLayerEditKind::set_settings;
        deeper.settings = state.layers.back().settings;
        deeper.settings.depth = depth;
        state = orca::edit_texture_displacement(plate.front(), deeper, profiles, output_path("texture-place-depth"));
        plate.front().painted = state.facets;
    }
    REQUIRE(state.layers.size() == 3);
    CHECK(state.layers[0].anchor.empty());

    // The first layer painted on the top face, as the bucket fill paints it.
    orca::PaintPlacement placement;
    placement.texture_slot = 0;
    REQUIRE(orca::begin_painting(plate.front(), orca::PaintKind::texture_displacement, profiles, output_path("texture-place-paint"), placement).status ==
            orca::SceneStatus::success);
    orca::PaintStroke stroke;
    const std::vector<double> center = matrix_of(cube);
    stroke.origin[0] = center[12];
    stroke.origin[1] = center[13];
    stroke.origin[2] = 100.0;
    stroke.direction[2] = -1.0;
    stroke.state = 1;
    stroke.tool = orca::PaintTool::bucket;
    stroke.starts = true;
    CHECK(orca::paint(stroke, output_path("texture-place-paint")).hit);
    plate.front().painted = orca::end_painting().facets;

    // update_adjust_anchor(): the top's centre lifted clear of it, its normal up, and the box axes of an
    // upward face - u along x, v down the image (-y).
    state = orca::texture_displacement_state(plate.front(), profiles, output_path("texture-place-state"));
    REQUIRE(state.layers.size() == 3);
    const std::vector<double>& anchor = state.layers[0].anchor;
    REQUIRE(anchor.size() == 12);
    CHECK(anchor[2] > 10.0 + 0.2);
    CHECK(anchor[9] == Catch::Approx(0.0).margin(1e-5));
    CHECK(anchor[10] == Catch::Approx(0.0).margin(1e-5));
    CHECK(anchor[11] == Catch::Approx(1.0));
    CHECK(anchor[3] == Catch::Approx(1.0));
    CHECK(anchor[7] == Catch::Approx(-1.0));
    CHECK(state.layers[0].aspect == Catch::Approx(1.0));
    CHECK(state.layers[1].anchor.empty());
    CHECK(state.handle_half > 1.0);

    // on_mouse_adjust_texture(): the offset a drag of the handle by d (in the patch's plane) leaves is
    // offset - R(d / tiling_scale), v scaled by the aspect - so the texel that was under p is under p + d.
    Slic3r::TextureDisplacementLayer layer;
    layer.tiling_scale = 10.f;
    layer.rotation_deg = 30.f;
    layer.offset = Slic3r::Vec2f(0.1f, -0.2f);
    const float aspect = 2.f;
    const Slic3r::Vec3f normal(0.f, 0.f, 1.f);
    const Slic3r::Vec3f p(3.f, 4.f, 10.f);
    const Slic3r::Vec2f d(2.5f, -1.5f);
    const Slic3r::Vec2f before = Slic3r::apply_uv_transform(Slic3r::project_planar(p, normal), layer, aspect);
    const float rad = layer.rotation_deg * float(M_PI) / 180.f;
    Slic3r::Vec2f moved((d.x() * std::cos(rad) - d.y() * std::sin(rad)) / layer.tiling_scale,
                        (d.x() * std::sin(rad) + d.y() * std::cos(rad)) / layer.tiling_scale * aspect);
    Slic3r::TextureDisplacementLayer dragged = layer;
    dragged.offset = layer.offset - moved;
    Slic3r::Vec3f u_axis;
    Slic3r::Vec3f v_axis;
    Slic3r::box_projection_axes(normal, u_axis, v_axis);
    const Slic3r::Vec2f after = Slic3r::apply_uv_transform(Slic3r::project_planar(p + u_axis * d.x() + v_axis * d.y(), normal), dragged, aspect);
    CHECK(after.x() == Catch::Approx(before.x()).margin(1e-5));
    CHECK(after.y() == Catch::Approx(before.y()).margin(1e-5));

    // The offset is the layer's, kept with the object.
    orca::TextureLayerEdit offset;
    offset.kind = orca::TextureLayerEditKind::set_settings;
    offset.settings = state.layers[0].settings;
    offset.settings.offset_u = 0.25;
    offset.settings.offset_v = -0.5;
    state = orca::edit_texture_displacement(plate.front(), offset, profiles, output_path("texture-place-offset"));
    REQUIRE(state.layers.size() == 3);
    CHECK(state.layers[0].settings.offset_u == Catch::Approx(0.25));
    CHECK(state.layers[0].settings.offset_v == Catch::Approx(-0.5));
    plate.front().painted = state.facets;

    // move_texture_layer(): the first layer dropped below the last takes its place, the others shift up,
    // and its paint goes with it.
    orca::TextureLayerEdit move;
    move.kind = orca::TextureLayerEditKind::move;
    move.slot = 0;
    move.other_slot = 3;
    state = orca::edit_texture_displacement(plate.front(), move, profiles, output_path("texture-place-move"));
    REQUIRE(state.layers.size() == 3);
    CHECK(state.layers[0].settings.depth == Catch::Approx(0.6));
    CHECK(state.layers[1].settings.depth == Catch::Approx(0.7));
    CHECK(state.layers[2].settings.depth == Catch::Approx(0.5));
    CHECK_FALSE(state.layers[0].painted);
    CHECK(state.layers[2].painted);
    CHECK(state.layers[2].settings.offset_u == Catch::Approx(0.25));
    plate.front().painted = state.facets;

    // Back up to the top: dropped on the first layer it lands above it.
    move.slot = 2;
    move.other_slot = 0;
    state = orca::edit_texture_displacement(plate.front(), move, profiles, output_path("texture-place-back"));
    CHECK(state.layers[0].settings.depth == Catch::Approx(0.5));
    CHECK(state.layers[1].settings.depth == Catch::Approx(0.6));
    CHECK(state.layers[2].settings.depth == Catch::Approx(0.7));
    CHECK(state.layers[0].painted);
}

// The texture view and UV editor files read back, as TextureViewFile and TextureUvFile of :render:scene read them.
struct TextureFileReader {
    std::string data;
    std::size_t at{0};

    template<typename T>
    T get()
    {
        T value{};
        REQUIRE(at + sizeof(T) <= data.size());
        std::memcpy(&value, data.data() + at, sizeof(T));
        at += sizeof(T);
        return value;
    }

    template<typename T>
    std::vector<T> get_all()
    {
        const std::uint32_t count = get<std::uint32_t>();
        std::vector<T> values(count);
        REQUIRE(at + count * sizeof(T) <= data.size());
        std::memcpy(values.data(), data.data() + at, count * sizeof(T));
        at += count * sizeof(T);
        return values;
    }

    std::string get_string()
    {
        const std::uint32_t count = get<std::uint32_t>();
        REQUIRE(at + count <= data.size());
        std::string text = data.substr(at, count);
        at += count;
        return text;
    }
};

struct TextureUvPane {
    bool has_layer{false};
    bool unwrapped{false};
    bool stale{false};
    bool has_seams{false};
    bool has_uv_edits{false};
    bool connect{false};
    float seam_angle{0.f};
    int islands{0};
    int faces{0};
    std::int64_t generation{0};
    int picked{-1};
    // Per island: centroid, offset, rotation and scale.
    std::vector<std::array<float, 6>> placement;
    std::vector<int> groups;
    bool geometry{false};
    std::vector<float> uvs;
    std::vector<float> positions;
    std::vector<std::int32_t> charts;
    std::vector<std::int32_t> triangles;
    std::vector<std::int32_t> edges;
    std::vector<float> seams;
    std::vector<float> ring;
};

TextureUvPane read_uv_pane(const std::string& path)
{
    TextureFileReader in{read_file(path)};
    REQUIRE(in.data.compare(0, 4, "OTDU") == 0);
    in.at = 4;
    REQUIRE(in.get<std::uint32_t>() == 1);
    // Where the part's coordinates lie in the frame the app draws it in: an affine matrix.
    std::array<float, 16> in_object{};
    for (float& value : in_object) {
        value = in.get<float>();
    }
    CHECK(in_object[15] == Catch::Approx(1.0));
    TextureUvPane pane;
    pane.has_layer = in.get<std::int32_t>() != 0;
    pane.unwrapped = in.get<std::int32_t>() != 0;
    pane.stale = in.get<std::int32_t>() != 0;
    pane.has_seams = in.get<std::int32_t>() != 0;
    pane.has_uv_edits = in.get<std::int32_t>() != 0;
    pane.connect = in.get<std::int32_t>() != 0;
    pane.seam_angle = in.get<float>();
    pane.islands = in.get<std::int32_t>();
    pane.faces = in.get<std::int32_t>();
    pane.generation = in.get<std::int64_t>();
    pane.picked = in.get<std::int32_t>();
    for (int i = 0; i < pane.islands; ++i) {
        std::array<float, 6> placement{};
        for (float& value : placement) {
            value = in.get<float>();
        }
        pane.placement.push_back(placement);
        pane.groups.push_back(in.get<std::int32_t>());
        for (int k = 0; k < 4; ++k) {
            in.get<float>();
        }
    }
    pane.geometry = in.get<std::int32_t>() != 0;
    if (pane.geometry) {
        pane.uvs = in.get_all<float>();
        pane.positions = in.get_all<float>();
        pane.charts = in.get_all<std::int32_t>();
        pane.triangles = in.get_all<std::int32_t>();
        pane.edges = in.get_all<std::int32_t>();
    }
    pane.seams = in.get_all<float>();
    pane.ring = in.get_all<float>();
    CHECK(in.at == in.data.size());
    return pane;
}

// A cube whose whole surface is painted with one layer mapped with Unwrap (LSCM).
std::vector<orca::PlateObject> unwrapped_cube(const orca::ProfileSelection& profiles, const std::string& name)
{
    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path(name + ".mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<orca::PlateObject> plate = plate_of({}, matrix_of(cube));
    orca::TextureLayerEdit add;
    add.kind = orca::TextureLayerEditKind::add;
    const orca::TextureDisplacementState added = orca::edit_texture_displacement(plate.front(), add, profiles, output_path(name + "-add"));
    REQUIRE(added.layers.size() == 1);
    plate.front().painted = added.facets;
    orca::TextureLayerEdit unwrap;
    unwrap.kind = orca::TextureLayerEditKind::set_settings;
    unwrap.settings = added.layers.front().settings;
    unwrap.settings.projection = 3;
    plate.front().painted = orca::edit_texture_displacement(plate.front(), unwrap, profiles, output_path(name + "-lscm")).facets;
    orca::TextureLayerEdit whole;
    whole.kind = orca::TextureLayerEditKind::select_whole_model;
    whole.slot = 0;
    const orca::TextureDisplacementState painted = orca::edit_texture_displacement(plate.front(), whole, profiles, output_path(name + "-whole"));
    REQUIRE(painted.layers.size() == 1);
    CHECK(painted.layers.front().settings.projection == 3);
    CHECK(painted.layers.front().painted);
    plate.front().painted = painted.facets;
    return plate;
}

TextureUvPane show_uv_pane(const orca::PlateObject& object, const orca::ProfileSelection& profiles, const std::string& name,
                           const std::int64_t generation = 0, const std::vector<double>& ray = {}, const int anchor = -1)
{
    orca::TextureJob pane;
    pane.kind = orca::TextureJobKind::uv_editor;
    pane.slot = 0;
    pane.uv_pane = true;
    pane.uv_generation = generation;
    pane.uv_ray = ray;
    pane.uv_anchor = anchor;
    const orca::TextureDisplacementPreview shown = orca::preview_texture_displacement(object, profiles, output_path(name), nullptr, nullptr, pane);
    INFO(shown.message);
    REQUIRE(shown.status == orca::SceneStatus::success);
    REQUIRE(shown.meshes.size() == 1);
    CHECK(fs::exists(shown.image));
    return read_uv_pane(shown.meshes.front());
}

orca::TextureDisplacementState uv_command(orca::PlateObject& object, const orca::ProfileSelection& profiles, const std::string& name,
                                          const orca::TextureUvEdit& uv)
{
    orca::TextureLayerEdit edit;
    edit.kind = orca::TextureLayerEditKind::uv;
    edit.slot = 0;
    edit.uv = uv;
    const orca::TextureDisplacementState state = orca::edit_texture_displacement(object, edit, profiles, output_path(name));
    INFO(state.message);
    REQUIRE(state.status == orca::SceneStatus::success);
    object.painted = state.facets;
    return state;
}

TEST_CASE("Texture displacement's UV editor unwraps the cube into islands and lays them out", "[Adapter][TextureDisplacement]")
{
    require_engine();
    const orca::ProfileSelection profiles = k2_plus_profiles();
    std::vector<orca::PlateObject> plate = unwrapped_cube(profiles, "texture-uv-islands");

    // update_uv_editor(): the pane opening on the layer unwraps it - a face of the cube to each island, as its
    // edges are sharper than the seam angle - and sends the islands, which a pane holding them is not sent again.
    const TextureUvPane shown = show_uv_pane(plate.front(), profiles, "texture-uv-islands-pane");
    CHECK(shown.has_layer);
    REQUIRE(shown.unwrapped);
    CHECK_FALSE(shown.stale);
    CHECK(shown.connect);
    CHECK(shown.seam_angle == Catch::Approx(30.0));
    CHECK(shown.islands == 6);
    CHECK(shown.faces == 12);
    REQUIRE(shown.geometry);
    CHECK(shown.uvs.size() == 24 * 2);
    CHECK(shown.positions.size() == 24 * 3);
    CHECK(shown.triangles.size() == 12 * 3);
    CHECK(shown.edges.size() == 6 * 4 * 2);
    CHECK_FALSE(show_uv_pane(plate.front(), profiles, "texture-uv-islands-again", shown.generation).geometry);

    // Unwrap lays the cube out as a connected net.
    orca::TextureUvEdit unwrap;
    unwrap.command = orca::TextureUvCommand::unwrap;
    uv_command(plate.front(), profiles, "texture-uv-islands-unwrap", unwrap);
    TextureUvPane net = show_uv_pane(plate.front(), profiles, "texture-uv-islands-net");
    REQUIRE(net.islands == 6);
    CHECK(net.geometry);
    CHECK(std::any_of(net.placement.begin(), net.placement.end(), [](const auto& p) { return p[2] != 0.f || p[3] != 0.f || p[4] != 0.f; }));

    // on_island_edited(): a move goes to the island alone while nothing is joined to it.
    orca::TextureUvEdit move;
    move.command = orca::TextureUvCommand::move_islands;
    move.island = 0;
    move.selection = {0};
    move.offset_u = 1.5;
    move.offset_v = -2.0;
    uv_command(plate.front(), profiles, "texture-uv-islands-move", move);
    TextureUvPane moved = show_uv_pane(plate.front(), profiles, "texture-uv-islands-moved", net.generation);
    CHECK(moved.placement[0][2] == Catch::Approx(net.placement[0][2] + 1.5));
    CHECK(moved.placement[0][3] == Catch::Approx(net.placement[0][3] - 2.0));
    CHECK(moved.placement[1][2] == Catch::Approx(net.placement[1][2]));

    // Join: the island unfolds onto its nearest neighbour, and a move then carries both.
    orca::TextureUvEdit join;
    join.command = orca::TextureUvCommand::join;
    join.island = 0;
    const orca::TextureDisplacementState joined_state = uv_command(plate.front(), profiles, "texture-uv-islands-join", join);
    CHECK(joined_state.notices.empty());
    const TextureUvPane joined = show_uv_pane(plate.front(), profiles, "texture-uv-islands-joined", net.generation);
    int partner = -1;
    for (int c = 1; c < joined.islands; ++c) {
        if (joined.groups[std::size_t(c)] == joined.groups[0]) {
            partner = c;
        }
    }
    REQUIRE(partner > 0);
    move.offset_u = 1.0;
    move.offset_v = 1.0;
    uv_command(plate.front(), profiles, "texture-uv-islands-move-both", move);
    const TextureUvPane carried = show_uv_pane(plate.front(), profiles, "texture-uv-islands-carried", net.generation);
    CHECK(carried.placement[0][2] == Catch::Approx(joined.placement[0][2] + 1.0));
    CHECK(carried.placement[std::size_t(partner)][2] == Catch::Approx(joined.placement[std::size_t(partner)][2] + 1.0));

    // Unjoin: back to its packed place and a group of its own.
    orca::TextureUvEdit unjoin;
    unjoin.command = orca::TextureUvCommand::unjoin;
    unjoin.island = 0;
    uv_command(plate.front(), profiles, "texture-uv-islands-unjoin", unjoin);
    const TextureUvPane unjoined = show_uv_pane(plate.front(), profiles, "texture-uv-islands-unjoined", net.generation);
    CHECK(unjoined.placement[0][2] == 0.f);
    CHECK(unjoined.placement[0][4] == 0.f);
    CHECK(unjoined.placement[0][5] == 1.f);
    CHECK(unjoined.groups[0] == 0);

    // A scale goes to the island alone; Average scale gives every island the mean.
    orca::TextureUvEdit scale;
    scale.command = orca::TextureUvCommand::move_islands;
    scale.island = 1;
    scale.selection = {1, 2};
    scale.scale = 2.0;
    uv_command(plate.front(), profiles, "texture-uv-islands-scale", scale);
    const TextureUvPane scaled = show_uv_pane(plate.front(), profiles, "texture-uv-islands-scaled", net.generation);
    CHECK(scaled.placement[1][5] == Catch::Approx(2.0));
    CHECK(scaled.placement[2][5] == Catch::Approx(1.0));
    orca::TextureUvEdit average;
    average.command = orca::TextureUvCommand::average_scale;
    uv_command(plate.front(), profiles, "texture-uv-islands-average", average);
    const TextureUvPane averaged = show_uv_pane(plate.front(), profiles, "texture-uv-islands-averaged", net.generation);
    for (const auto& placement : averaged.placement) {
        CHECK(placement[5] == Catch::Approx(7.0 / 6.0));
    }

    // on_uv_vertex_edited(): a moved vertex re-solves the pane with the edit; Clear UV edits drops it.
    orca::TextureUvEdit vertex;
    vertex.command = orca::TextureUvCommand::edit_vertices;
    vertex.vertices = {0};
    vertex.vertex_uvs = {double(net.uvs[0]) + 5.0, double(net.uvs[1])};
    uv_command(plate.front(), profiles, "texture-uv-islands-vertex", vertex);
    const TextureUvPane edited = show_uv_pane(plate.front(), profiles, "texture-uv-islands-edited", net.generation);
    CHECK(edited.has_uv_edits);
    REQUIRE(edited.geometry);
    CHECK(edited.uvs[0] == Catch::Approx(net.uvs[0] + 5.f));
    orca::TextureUvEdit clear;
    clear.command = orca::TextureUvCommand::clear_uv_edits;
    uv_command(plate.front(), profiles, "texture-uv-islands-clear", clear);
    const TextureUvPane cleared = show_uv_pane(plate.front(), profiles, "texture-uv-islands-cleared", edited.generation);
    CHECK_FALSE(cleared.has_uv_edits);
    REQUIRE(cleared.geometry);
    CHECK(cleared.uvs[0] == Catch::Approx(net.uvs[0]));

    // Fast: the whole cube painted, a uv per corner from the unwrap, each triangle's island; Checker the same mesh.
    for (const orca::TextureJobKind kind : {orca::TextureJobKind::fast, orca::TextureJobKind::checker}) {
        orca::TextureJob view;
        view.kind = kind;
        view.slot = 0;
        const orca::TextureDisplacementPreview viewed = orca::preview_texture_displacement(plate.front(), profiles, output_path("texture-uv-islands-view"), nullptr, nullptr, view);
        INFO(viewed.message);
        REQUIRE(viewed.status == orca::SceneStatus::success);
        REQUIRE(viewed.meshes.size() == 1);
        CHECK(viewed.volumes.front() == 0);
        TextureFileReader in{read_file(viewed.meshes.front())};
        REQUIRE(in.data.compare(0, 4, "OTDV") == 0);
        in.at = 4;
        REQUIRE(in.get<std::uint32_t>() == 1);
        for (int i = 0; i < 16; ++i) {
            in.get<float>();
        }
        CHECK(in.get<std::int32_t>() == (kind == orca::TextureJobKind::fast ? 0 : 1));
        CHECK(in.get<std::int32_t>() == 1);
        CHECK(in.get<std::int32_t>() == 0);
        for (int i = 0; i < 6; ++i) {
            in.get<float>();
        }
        CHECK(in.get<float>() == Catch::Approx(1.0));
        CHECK(in.get<std::int32_t>() == 0);
        in.get<std::int32_t>();
        in.get<float>();
        const std::string height = in.get_string();
        CHECK(in.get_string().empty());
        CHECK(fs::exists(height) == (kind == orca::TextureJobKind::fast));
        const std::vector<float> vertices = in.get_all<float>();
        CHECK(vertices.size() == 12 * 3 * 8);
        const std::vector<std::int32_t> charts = in.get_all<std::int32_t>();
        if (kind == orca::TextureJobKind::fast) {
            REQUIRE(charts.size() == 12);
            CHECK(std::all_of(charts.begin(), charts.end(), [](const std::int32_t c) { return c >= 0 && c < 6; }));
        } else {
            CHECK(charts.empty());
        }
        CHECK(in.at == in.data.size());
    }
}

TEST_CASE("Texture displacement's UV editor marks seams on the model and cuts islands", "[Adapter][TextureDisplacement]")
{
    require_engine();
    const orca::ProfileSelection profiles = k2_plus_profiles();
    std::vector<orca::PlateObject> plate = unwrapped_cube(profiles, "texture-uv-seams");
    const TextureUvPane shown = show_uv_pane(plate.front(), profiles, "texture-uv-seams-pane");
    REQUIRE(shown.islands == 6);
    CHECK_FALSE(shown.has_seams);

    // toggle_seam_at(): a finger near the top face's centre marks its diagonal, the edge nearest to it - level, and
    // across the 20 mm face both ways; the pane's unwrap goes out of date.
    const std::vector<double> center = matrix_of(orca::inspect_model({}, profiles, output_path("texture-uv-seams-center.mesh"), {}));
    orca::TextureUvEdit toggle;
    toggle.command = orca::TextureUvCommand::toggle_seam;
    toggle.ray = {center[12] + 0.3, center[13] + 0.1, 100.0, 0.0, 0.0, -1.0};
    uv_command(plate.front(), profiles, "texture-uv-seams-toggle", toggle);
    const TextureUvPane marked = show_uv_pane(plate.front(), profiles, "texture-uv-seams-marked", shown.generation);
    CHECK(marked.has_seams);
    REQUIRE(marked.seams.size() == 6);
    CHECK(marked.seams[2] == Catch::Approx(marked.seams[5]));
    CHECK(std::abs(marked.seams[3] - marked.seams[0]) == Catch::Approx(20.0).margin(0.01));
    CHECK(std::abs(marked.seams[4] - marked.seams[1]) == Catch::Approx(20.0).margin(0.01));
    CHECK(marked.stale);
    // compute_patch_unwrap(): once a seam is marked by hand, the marked seams alone cut - the seam angle drops to
    // 180 degrees, so the cube's sharp edges no longer do. Cut only along the diagonal, the cube is one closed chart,
    // which segment_into_charts() halves (split_chart_sides()) until every piece lies flat: three islands.
    orca::TextureUvEdit unwrap;
    unwrap.command = orca::TextureUvCommand::unwrap;
    uv_command(plate.front(), profiles, "texture-uv-seams-unwrap", unwrap);
    const TextureUvPane split = show_uv_pane(plate.front(), profiles, "texture-uv-seams-split");
    CHECK_FALSE(split.stale);
    CHECK(split.islands == 3);
    // Toggled again, the seam goes, and the next Unwrap cuts by the seam angle again: a face to each island.
    uv_command(plate.front(), profiles, "texture-uv-seams-untoggle", toggle);
    CHECK_FALSE(show_uv_pane(plate.front(), profiles, "texture-uv-seams-unmarked", split.generation).has_seams);
    uv_command(plate.front(), profiles, "texture-uv-seams-unwrap-again", unwrap);
    CHECK(show_uv_pane(plate.front(), profiles, "texture-uv-seams-faces").islands == 6);

    // mark_seam_path(): a finger near a top corner picks it (its edges drawn); the shortest path to the opposite
    // corner becomes seams. Clear seams takes them all off.
    const TextureUvPane anchored =
        show_uv_pane(plate.front(), profiles, "texture-uv-seams-anchor", split.generation, {center[12] + 9.9, center[13] + 9.9, 100.0, 0.0, 0.0, -1.0});
    REQUIRE(anchored.picked >= 0);
    CHECK_FALSE(anchored.ring.empty());
    orca::TextureUvEdit path;
    path.command = orca::TextureUvCommand::seam_path;
    path.anchor = anchored.picked;
    path.ray = {center[12] - 9.9, center[13] - 9.9, 100.0, 0.0, 0.0, -1.0};
    uv_command(plate.front(), profiles, "texture-uv-seams-path", path);
    CHECK(show_uv_pane(plate.front(), profiles, "texture-uv-seams-pathed", split.generation).has_seams);
    orca::TextureUvEdit clear;
    clear.command = orca::TextureUvCommand::clear_seams;
    uv_command(plate.front(), profiles, "texture-uv-seams-clear", clear);
    CHECK_FALSE(show_uv_pane(plate.front(), profiles, "texture-uv-seams-cleared", split.generation).has_seams);

    // cut_island(): the selected island's edges across its middle become seams; without one, Cut says why.
    orca::TextureUvEdit cut;
    cut.command = orca::TextureUvCommand::cut;
    cut.island = 0;
    uv_command(plate.front(), profiles, "texture-uv-seams-cut", cut);
    CHECK(show_uv_pane(plate.front(), profiles, "texture-uv-seams-cut-pane", split.generation).has_seams);
    cut.island = -1;
    CHECK(uv_command(plate.front(), profiles, "texture-uv-seams-no-island", cut).notices.size() == 1);

    // The seam angle and Connect islands are the layer's.
    orca::TextureUvEdit angle;
    angle.command = orca::TextureUvCommand::seam_angle;
    angle.value = 100.0;
    uv_command(plate.front(), profiles, "texture-uv-seams-angle", angle);
    orca::TextureUvEdit connect;
    connect.command = orca::TextureUvCommand::connect_islands;
    connect.value = 0.0;
    uv_command(plate.front(), profiles, "texture-uv-seams-connect", connect);
    const TextureUvPane layer = show_uv_pane(plate.front(), profiles, "texture-uv-seams-set", split.generation);
    CHECK(layer.seam_angle == Catch::Approx(90.0));
    CHECK_FALSE(layer.connect);
}

// An IDEX printer of the Vivedino profiles: the modes its plates take
// (imex_plate_mode_choices()), the zones a mode lays on the plate
// (PartPlate::calc_imex_zones()), the placement check that refuses a slice
// (PartPlate::imex_placement_violation(), Plater's imex_placement_error()) and
// the warnings before one (collect_imex_warnings()).
TEST_CASE("An IDEX plate in a parallel mode keeps its objects in the primary zone", "[Adapter][IMEX]")
{
    require_engine();
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Xplorer IDEX"}, {"Generic PLA @K2 Plus-all", "Generic PLA @System", "Generic PETG @System"}).status
            == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    orca::ProfileSelection xplorer;
    xplorer.printer = "Xplorer IDEX 0.4 nozzle";
    xplorer.process = "0.20mm Standard @Xplorer 0.4";
    xplorer.filament = "Generic PLA @System";
    // One filament per extruder: update_multi_material_filament_presets() gives the
    // two tools of the IDEX a slot each.
    xplorer.filaments = {"Generic PLA @System", "Generic PLA @System"};

    // Primary first, then the table's modes; the table's own "primary" row is left out.
    const orca::PresetState presets = orca::select_preset(orca::PresetChoice::printer, xplorer.printer);
    INFO(presets.message);
    REQUIRE(presets.status == orca::SceneStatus::success);
    CHECK(presets.imex_modes == std::vector<std::string>{"primary", "copy", "mirror"});
    CHECK(presets.imex_mode_kinds == std::vector<std::int32_t>{0, 1, 2});

    // The printable area is 10..410 x 0..400 and imex_nozzle_clearance_x 40: a copy mode gives
    // the second tool the right half; a mirror mode too, with the carriage strip inside the
    // primary zone's right edge. A copy tool travels with the primary, so it has no strip.
    const orca::PlateDescription plate = orca::describe_plate(xplorer, (fs::path(device_dir) / "tmp" / "imex").string());
    INFO(plate.message);
    REQUIRE(plate.status == orca::SceneStatus::success);
    REQUIRE(plate.imex_zone_counts.size() == plate.imex_zone_modes.size());
    std::map<std::pair<std::string, std::int32_t>, std::vector<std::array<double, 4>>> zones;
    std::size_t corner = 0;
    for (std::size_t zone = 0; zone < plate.imex_zone_modes.size(); ++zone) {
        std::array<double, 4> box{1e9, 1e9, -1e9, -1e9};
        for (std::int32_t at = 0; at < plate.imex_zone_counts[zone]; ++at, ++corner) {
            const double x = plate.imex_zone_triangles[corner * 2];
            const double y = plate.imex_zone_triangles[corner * 2 + 1];
            box = {std::min(box[0], x), std::min(box[1], y), std::max(box[2], x), std::max(box[3], y)};
        }
        zones[{plate.imex_zone_modes[zone], plate.imex_zone_kinds[zone]}].push_back(box);
    }
    CHECK(corner * 2 == plate.imex_zone_triangles.size());
    const auto check_box = [](const std::vector<std::array<double, 4>>& boxes, const std::array<double, 4>& expected) {
        REQUIRE(boxes.size() == 1);
        for (std::size_t index = 0; index < 4; ++index) {
            CHECK(boxes.front()[index] == Catch::Approx(expected[index]).margin(0.01));
        }
    };
    check_box(zones[{"copy", std::int32_t(orca::ImexZoneKind::copy)}], {210, 0, 410, 400});
    CHECK(zones.count({"copy", std::int32_t(orca::ImexZoneKind::collision)}) == 0);
    check_box(zones[{"mirror", std::int32_t(orca::ImexZoneKind::mirror)}], {210, 0, 410, 400});
    check_box(zones[{"mirror", std::int32_t(orca::ImexZoneKind::collision)}], {170, 0, 210, 400});
    CHECK(zones.count({"primary", std::int32_t(orca::ImexZoneKind::copy)}) == 0);

    // The 20 mm calibration cube in the primary zone, in the copy tool's zone, and across the mirror strip.
    const orca::ModelInspection cube = orca::inspect_model({}, xplorer, output_path("imex-cube.mesh"), {});
    INFO(cube.message);
    REQUIRE(cube.status == orca::SceneStatus::success);
    const auto at = [&cube](const double x) {
        std::vector<double> placement = matrix_of(cube);
        placement[12] = x;
        placement[13] = 200.0;
        return placement;
    };
    const auto mode = [](const std::string& name) {
        orca::ModelSettings settings;
        settings.keys = {"imex_parallel_mode"};
        settings.values = {name};
        return settings;
    };
    const std::string object_error = Slic3r::I18N::translate(
        "Cannot slice: an object overlaps an area reserved for IDEX/IQEX parallel printing "
        "(a secondary zone, or a carriage clearance strip inside the primary zone).");

    const orca::PlateValidation accepted = orca::validate_plate(plate_of({}, at(100.0)), xplorer, mode("copy"));
    REQUIRE(accepted.read);
    CHECK(accepted.error.text.empty());
    CHECK_FALSE(accepted.imex_conflict);
    const orca::PlateValidation refused = orca::validate_plate(plate_of({}, at(300.0)), xplorer, mode("copy"));
    REQUIRE(refused.read);
    CHECK(refused.error.text == object_error);
    // In Primary the whole bed is the primary tool's.
    CHECK(orca::validate_plate(plate_of({}, at(300.0)), xplorer, {}).error.text.empty());
    CHECK(orca::validate_plate(plate_of({}, at(195.0)), xplorer, mode("mirror")).error.text == object_error);
    CHECK(orca::validate_plate(plate_of({}, at(195.0)), xplorer, mode("copy")).error.text.empty());

    // The slice is refused as the validation is.
    const std::string refused_path = output_path("imex-refused.gcode");
    const orca::SliceResult sliced = orca::slice("imex-refused", plate_of({}, at(300.0)), refused_path, {}, xplorer, mode("copy"), {});
    CHECK(sliced.status == orca::SliceStatus::invalid_print);
    CHECK(sliced.message == object_error);
    CHECK_FALSE(fs::exists(refused_path));

    // collect_imex_warnings(): the copy tool prints the second filament, of another type.
    orca::ProfileSelection two_filaments = xplorer;
    two_filaments.filaments = {"Generic PLA @System", "Generic PETG @System"};
    const std::vector<std::vector<std::string>> warnings =
        orca::imex_pre_slice_warnings(plate_of({}, at(100.0)), two_filaments, {mode("copy")}, {0});
    REQUIRE(warnings.size() == 1);
    const std::string mismatch = (boost::format(Slic3r::I18N::translate(
                                      "Filament type mismatch: T%d uses %s and T%d uses %s. "
                                      "These materials have incompatible requirements and are not designed to print together."))
                                  % 1 % "PLA" % 2 % "PETG").str();
    CHECK(std::find(warnings.front().begin(), warnings.front().end(), mismatch) != warnings.front().end());
    CHECK(orca::imex_pre_slice_warnings(plate_of({}, at(100.0)), two_filaments, {orca::ModelSettings{}}, {0}).front().empty());

    // GCodeViewer::resolve_imex_marker_plan(): the zone centres are 110, 200 and 310, 200. The copy
    // carriage tracks the primary 200 mm to the right; the mirror one reflects it about x = 210
    // (term 420) and its box faces the primary. Both boxes face the front, the primary's the right.
    REQUIRE(plate.imex_marker_modes == std::vector<std::string>{"copy", "mirror"});
    CHECK(plate.imex_marker_primary_heads == std::vector<std::int32_t>{0, 0});
    CHECK(plate.imex_marker_counts == std::vector<std::int32_t>{1, 1});
    CHECK(plate.imex_marker_heads == std::vector<std::int32_t>{1, 1});
    const std::vector<float> marker_boxes{0.f, -30.f, 40.f, 30.f, 0.f, -30.f, 40.f, 30.f};
    REQUIRE(plate.imex_marker_boxes.size() == marker_boxes.size());
    for (std::size_t index = 0; index < marker_boxes.size(); ++index) {
        CHECK(plate.imex_marker_boxes[index] == Catch::Approx(marker_boxes[index]).margin(0.01));
    }
    // mirror_x, mirror_y, x_term, y_term, box_offset_x, box_offset_y of the copy, then of the mirror carriage.
    const std::vector<float> carriages{0.f, 0.f, 200.f, 0.f, 0.f, -30.f, 1.f, 0.f, 420.f, 0.f, -40.f, -30.f};
    REQUIRE(plate.imex_marker_carriages.size() == carriages.size());
    for (std::size_t index = 0; index < carriages.size(); ++index) {
        CHECK(plate.imex_marker_carriages[index] == Catch::Approx(carriages[index]).margin(0.01));
    }

    // PartPlate::calc_imex_ghosts(): the copy head's ghost moves the copy 200 mm right; the mirror
    // head's reflects it about x = 210, so a cube at x = 100 has its mirror ghost at x = 320.
    REQUIRE(plate.imex_ghost_modes == std::vector<std::string>{"copy", "mirror"});
    CHECK(plate.imex_ghost_heads == std::vector<std::int32_t>{1, 1});
    REQUIRE(plate.imex_ghost_transforms.size() == 32);
    const std::vector<double> copy_ghost{1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 200, 0, 0, 1};
    const std::vector<double> mirror_ghost{-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 420, 0, 0, 1};
    for (std::size_t index = 0; index < 16; ++index) {
        CHECK(plate.imex_ghost_transforms[index] == Catch::Approx(copy_ghost[index]).margin(1e-9));
        CHECK(plate.imex_ghost_transforms[16 + index] == Catch::Approx(mirror_ghost[index]).margin(1e-9));
    }
    // The heads' filaments resolve through effective_physical_extruder_map(): one nozzle each.
    CHECK(presets.imex_physical_extruder_map == std::vector<std::int32_t>{0, 1});

    // TabPrinter's "Modes" line (IMEXModesCtrl): the three tables are the line's options, their
    // rows the list values, the saved preset's alongside.
    const auto printer = orca::PresetKind::printer;
    const std::string multimaterial = "Multimaterial";
    const orca::PresetSettings modes = orca::describe_settings(printer, multimaterial, {});
    INFO(modes.message);
    REQUIRE(modes.status == orca::SceneStatus::success);
    const auto modes_setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    const orca::SettingsLine* modes_line = nullptr;
    for (const orca::SettingsPage& page : modes.pages) {
        for (const orca::SettingsGroup& group : page.groups) {
            for (const orca::SettingsLine& line : group.lines) {
                if (line.widget == orca::SettingWidget::imex_modes) {
                    modes_line = &line;
                }
            }
        }
    }
    REQUIRE(modes_line != nullptr);
    CHECK(modes_line->label == "Modes");
    REQUIRE(modes_line->options.size() == 3);
    CHECK(modes_line->options[0].key == "imex_mode_names");
    const std::vector<std::string> names{"primary", "copy", "mirror"};
    CHECK(modes_setting(modes, "imex_mode_names").list_values == names);
    CHECK(modes_setting(modes, "imex_mode_names").saved_list_values == names);
    CHECK(modes_setting(modes, "imex_mode_active_tools").list_values == std::vector<std::string>{"0:P", "0:P,1:C", "0:P,1:M"});
    CHECK(modes_setting(modes, "imex_mode_names").visible);

    // IMEXModesCtrl::on_change of an added row: the table goes into the printer, the saved one stays,
    // and the plates may take the new mode.
    const orca::PresetSettings added = orca::set_imex_modes(
        printer, multimaterial, {"primary", "copy", "mirror", "Mode 2"}, {"0:P", "0:P,1:C", "0:P,1:M", "0:P"},
        {"SET_PRINT_MODE MODE=PRIMARY", "SET_PRINT_MODE MODE=COPY", "SET_PRINT_MODE MODE=MIRROR", ""}, {});
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    CHECK(added.dirty);
    CHECK(modes_setting(added, "imex_mode_names").list_values == std::vector<std::string>{"primary", "copy", "mirror", "Mode 2"});
    CHECK(modes_setting(added, "imex_mode_names").saved_list_values == names);
    CHECK(modes_setting(added, "imex_mode_gcodes").list_values.back().empty());
    const orca::PresetState with_mode = orca::describe_presets();
    CHECK(with_mode.imex_modes == std::vector<std::string>{"primary", "copy", "mirror", "Mode 2"});
    // A mode of the printer tab only: the process tab is refused.
    CHECK(orca::set_imex_modes(orca::PresetKind::print, "Quality", names, {"0:P", "0:P,1:C", "0:P,1:M"}, {"", "", ""}, {}).status
          != orca::SceneStatus::success);
    // EditGCodeDialog of a mode's G-code: the placeholders of no setting, which the dialog is given.
    const orca::GcodePlaceholders mode_gcode = orca::describe_gcode_placeholders(printer, "imex_mode_gcode");
    CHECK(mode_gcode.status == orca::SceneStatus::success);
    CHECK(mode_gcode.value.empty());
    CHECK_FALSE(orca::reset_settings(printer, multimaterial, {}, {}).dirty);

    // Back to the printer the other tests work with.
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}

// The toolhead collision volumes of OrcaSlicer 2.5 (bed_exclude_volumes), which no system
// profile sets, on the K2 Plus: the printer tab's checks of their syntax
// (Field::get_value_by_opt_type(), Tab::on_value_change()), a volume's preview on the plate
// (PartPlate::update_exclusion_volume_preview_models()), the copies it meets (their red
// intersections, the height its prism rises to, check_outside_state()'s Colliding copy), and
// the arrangement that keeps clear of it (PartPlateList::preprocess_exclude_areas()).
TEST_CASE("A collision volume shows on the plate, marks the copies in it and keeps the arrangement clear", "[Adapter][Collision]")
{
    require_engine();
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    const auto printer = orca::PresetKind::printer;
    const std::string basic = "Basic information";
    const auto setting = [](const orca::PresetSettings& settings, const std::string& id) -> const orca::SettingState& {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return *state;
    };
    const auto told = [](const orca::PresetSettings& settings, const std::string& id) {
        return std::any_of(settings.notices.begin(), settings.notices.end(), [&id](const orca::SettingsDialog& dialog) { return dialog.id == id; });
    };
    const std::string plate_dir = (fs::path(device_dir) / "tmp" / "collision").string();

    // Field::get_value_by_opt_type(): a volume of two corners is refused, and the field keeps its value.
    const orca::PresetSettings invalid = orca::change_setting(printer, basic, "bed_exclude_volumes", "0..40;0x0,80x0", {});
    INFO(invalid.message);
    REQUIRE(invalid.status == orca::SceneStatus::success);
    CHECK(told(invalid, "bed_exclude_volumes"));
    CHECK(setting(invalid, "bed_exclude_volumes").value.empty());

    // A volume from the bed up to 40 mm over the plate's front left corner.
    const std::string volume = "0..40;0x0,80x0,80x80,0x80";
    const orca::PresetSettings set = orca::change_setting(printer, basic, "bed_exclude_volumes", volume, {});
    INFO(set.message);
    REQUIRE(set.status == orca::SceneStatus::success);
    CHECK(setting(set, "bed_exclude_volumes").value == volume);
    const orca::ProfileSelection profiles = orca::describe_presets().selection;

    // The preview of the single extruder's volume: its outline and its floor, no ribbon, no nozzle border.
    const orca::PlateDescription plate = orca::describe_plate(profiles, plate_dir);
    INFO(plate.message);
    REQUIRE(plate.status == orca::SceneStatus::success);
    REQUIRE(plate.exclusion_volume_extruders == std::vector<std::int32_t>{0});
    REQUIRE(plate.exclusion_volume_ranges.size() == 2);
    CHECK(plate.exclusion_volume_ranges[0] == Catch::Approx(0.0));
    CHECK(plate.exclusion_volume_ranges[1] == Catch::Approx(40.0));
    REQUIRE(plate.exclusion_volume_counts == std::vector<std::int32_t>{4, 6, 0, 0});
    REQUIRE(plate.exclusion_volume_points.size() == 20);
    for (std::size_t corner = 0; corner < 10; ++corner) {
        CHECK(plate.exclusion_volume_points[corner * 2] >= -0.01f);
        CHECK(plate.exclusion_volume_points[corner * 2] <= 80.01f);
        CHECK(plate.exclusion_volume_points[corner * 2 + 1] >= -0.01f);
        CHECK(plate.exclusion_volume_points[corner * 2 + 1] <= 80.01f);
    }
    CHECK(plate.exclusion_extruder_colors.empty());

    // The 20 mm calibration cube in the volume, and in the plate's centre.
    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path("collision-cube.mesh"), {});
    INFO(cube.message);
    REQUIRE(cube.status == orca::SceneStatus::success);
    const auto at = [&cube](const double x, const double y) {
        std::vector<double> placement = matrix_of(cube);
        placement[12] = x;
        placement[13] = y;
        return placement;
    };

    const orca::PlateValidation inside = orca::validate_plate(plate_of({}, at(40.0, 40.0)), profiles, {});
    REQUIRE(inside.read);
    REQUIRE(inside.exclusion_heights.size() == 1);
    CHECK(inside.exclusion_heights[0] == Catch::Approx(20.0).margin(0.01));
    REQUIRE_FALSE(inside.exclusion_intersections.empty());
    CHECK(inside.exclusion_intersections.size() % 9 == 0);
    for (std::size_t corner = 0; corner * 3 < inside.exclusion_intersections.size(); ++corner) {
        CHECK(inside.exclusion_intersections[corner * 3] >= 30.0f - 0.01f);
        CHECK(inside.exclusion_intersections[corner * 3] <= 50.0f + 0.01f);
        CHECK(inside.exclusion_intersections[corner * 3 + 2] <= 20.0f + 0.01f);
    }
    // One nozzle: the copy is Colliding, and Print::validate() refuses it.
    CHECK(inside.exclusion_colliding_objects == std::vector<std::int32_t>{0});
    CHECK(inside.exclusion_colliding_instances == std::vector<std::int32_t>{0});
    CHECK_FALSE(inside.error.text.empty());

    const orca::PlateValidation clear = orca::validate_plate(plate_of({}, at(175.0, 175.0)), profiles, {});
    REQUIRE(clear.read);
    REQUIRE(clear.exclusion_heights.size() == 1);
    CHECK(clear.exclusion_heights[0] == Catch::Approx(0.0));
    CHECK(clear.exclusion_intersections.empty());
    CHECK(clear.exclusion_colliding_objects.empty());
    CHECK(clear.error.text.empty());

    // A volume above the bed shows its ribbon; the cube under it meets its footprint, which raises
    // the prism to the cube's top, but not the volume itself.
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_volumes", "50..100;0x0,80x0,80x80,0x80", {}).status == orca::SceneStatus::success);
    const orca::PlateDescription raised = orca::describe_plate(profiles, plate_dir);
    REQUIRE(raised.status == orca::SceneStatus::success);
    REQUIRE(raised.exclusion_volume_counts.size() == 4);
    CHECK(raised.exclusion_volume_counts[2] > 0);
    REQUIRE(raised.exclusion_volume_ranges.size() == 2);
    CHECK(raised.exclusion_volume_ranges[0] == Catch::Approx(50.0));
    const orca::PlateValidation under = orca::validate_plate(plate_of({}, at(40.0, 40.0)), profiles, {});
    REQUIRE(under.read);
    CHECK(under.exclusion_heights[0] == Catch::Approx(20.0).margin(0.01));
    CHECK(under.exclusion_intersections.empty());
    CHECK(under.exclusion_colliding_objects.empty());

    // A volume over the whole height of the plate's centre: the arrangement leaves the cube beside it.
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_volumes", "100x100,250x100,250x250,100x250", {}).status == orca::SceneStatus::success);
    const orca::PlateInspection arranged = orca::place_objects(plate_of({}, at(175.0, 175.0)), {}, profiles, orca::PlateManipulation::arrange_plate, {});
    INFO(arranged.message);
    REQUIRE(arranged.status == orca::SceneStatus::success);
    REQUIRE(arranged.objects.size() == 1);
    REQUIRE(arranged.objects[0].instances.size() == 1);
    const double x = arranged.objects[0].instances[0].instance_matrix[12];
    const double y = arranged.objects[0].instances[0].instance_matrix[13];
    INFO("arranged at " << x << ", " << y);
    CHECK((x + 10.0 <= 100.0 || x - 10.0 >= 250.0 || y + 10.0 <= 100.0 || y - 10.0 >= 250.0));
    CHECK(arranged.objects[0].instances[0].volume_state == orca::VolumeState::inside);

    // Tab::on_value_change(): the switch to per-extruder volumes gives every extruder the shared ones.
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_volumes", volume, {}).status == orca::SceneStatus::success);
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_volume_mode", "per_extruder", {}).status == orca::SceneStatus::success);
    CHECK(orca::describe_plate(profiles, plate_dir).exclusion_volume_extruders == std::vector<std::int32_t>{0});
    CHECK_FALSE(orca::reset_settings(printer, basic, {}, {}).dirty);

    // Volume syntax typed into the excluded bed area asks to go to the collision volumes, and the
    // area stays as it was.
    const std::string area = setting(orca::describe_settings(printer, basic, {}), "bed_exclude_area").value;
    const orca::PresetSettings asked = orca::change_setting(printer, basic, "bed_exclude_area", volume, {});
    REQUIRE(asked.has_question);
    CHECK(asked.question.id == "bed_exclude_area_volumes");
    CHECK(setting(orca::describe_settings(printer, basic, {}), "bed_exclude_volumes").value.empty());
    const orca::PresetSettings added = orca::change_setting(printer, basic, "bed_exclude_area", volume, {{"bed_exclude_area_volumes", true}});
    INFO(added.message);
    CHECK_FALSE(added.has_question);
    CHECK(setting(added, "bed_exclude_volumes").value == volume);
    CHECK(setting(added, "bed_exclude_area").value == area);
    // ... and an invalid one is refused there too.
    const orca::PresetSettings refused = orca::change_setting(printer, basic, "bed_exclude_area", "0..40;0x0,80x0", {});
    CHECK(told(refused, "invalid_bed_exclude_volumes"));
    CHECK(setting(refused, "bed_exclude_area").value == area);
    CHECK_FALSE(orca::reset_settings(printer, basic, {}, {}).dirty);

    // The field's undo button (OptionsGroup::back_to_initial_value()) and the preset's
    // (Tab::on_roll_back_value()) take the volumes back to the saved preset's, which for this
    // system printer are the system preset's: none.
    REQUIRE(setting(orca::change_setting(printer, basic, "bed_exclude_volumes", volume, {}), "bed_exclude_volumes").value == volume);
    const orca::PresetSettings undone = orca::reset_settings(printer, basic, {"bed_exclude_volumes"}, {});
    INFO(undone.message);
    REQUIRE(undone.status == orca::SceneStatus::success);
    CHECK(setting(undone, "bed_exclude_volumes").value.empty());
    CHECK_FALSE(setting(undone, "bed_exclude_volumes").modified);
    CHECK_FALSE(undone.dirty);
    CHECK(orca::describe_plate(profiles, plate_dir).exclusion_volume_extruders.empty());
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_volumes", volume, {}).dirty);
    const orca::PresetSettings rolled_back = orca::reset_settings(printer, basic, {}, {});
    REQUIRE(rolled_back.status == orca::SceneStatus::success);
    CHECK(setting(rolled_back, "bed_exclude_volumes").value.empty());
    CHECK_FALSE(rolled_back.dirty);
    // ... as the excluded bed area's undo button takes it back.
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_area", "0x0,20x0,20x20,0x20", {}).dirty);
    const orca::PresetSettings area_undone = orca::reset_settings(printer, basic, {"bed_exclude_area"}, {});
    CHECK(setting(area_undone, "bed_exclude_area").value == area);
    CHECK_FALSE(area_undone.dirty);
}

// GLVolumeCollection::check_outside_state() on a printer of several nozzles: a copy that meets a
// collision volume is Limited, not Colliding, so it stays inside (no red overlay, as GLCanvas3D's
// EWarning::ObjectLimited is left out), and Print::validate() refuses it when the nozzle its
// filament prints with has the volume.
TEST_CASE("A collision volume limits a copy on a printer of two nozzles", "[Adapter][Collision]")
{
    require_engine();
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Xplorer IDEX"}, {"Generic PLA @K2 Plus-all", "Generic PLA @System", "Generic PETG @System"}).status
            == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    const orca::PresetState presets = orca::select_preset(orca::PresetChoice::printer, "Xplorer IDEX 0.4 nozzle");
    INFO(presets.message);
    REQUIRE(presets.status == orca::SceneStatus::success);
    const auto printer = orca::PresetKind::printer;
    const std::string basic = "Basic information";
    // Shared volumes: every nozzle has the one from the bed up to 40 mm at the bed's front left.
    REQUIRE(orca::change_setting(printer, basic, "bed_exclude_volumes", "0..40;10x0,90x0,90x80,10x80", {}).status == orca::SceneStatus::success);
    const orca::ProfileSelection profiles = orca::describe_presets().selection;

    const orca::ModelInspection cube = orca::inspect_model({}, profiles, output_path("limited-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> placement = matrix_of(cube);
    placement[12] = 50.0;
    placement[13] = 40.0;
    const orca::PlateValidation inside = orca::validate_plate(plate_of({}, placement), profiles, {});
    REQUIRE(inside.read);
    REQUIRE_FALSE(inside.exclusion_intersections.empty());
    CHECK(inside.exclusion_colliding_objects.empty());
    CHECK_FALSE(inside.error.text.empty());

    CHECK_FALSE(orca::reset_settings(printer, basic, {}, {}).dirty);
}

// The belt printers of OrcaSlicer 2.5 on the Custom vendor's MyBeltPrinter (rotation about X
// by 45 degrees, G-code axes remapped): a slice raises none of the out-of-bed and over-height
// errors the machine-frame moves would (GCodeViewer::load_as_gcode(),
// GLCanvas3D::_set_warning_notification_if_needed()), its toolpaths carry the designed view
// that lays them back onto the model, the purge prism, an object of its own, replaces the
// wipe tower (ensure_belt_purge_tower()), and the infinite Y axis (belt_printer_infinite_y,
// on by default and left so by the profile) opens the plate along Y (PartPlate::belt_open_y()).
TEST_CASE("A belt printer slices without false errors, shows its designed view and makes its purge prism", "[Adapter][Belt]")
{
    require_engine();
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Generic Belt Printer"}, {"Generic PLA @K2 Plus-all", "Generic PLA @System", "Generic PETG @System"}).status
            == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, "MyBeltPrinter 0.4 nozzle");
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    orca::ProfileSelection belt = orca::describe_presets().selection;
    REQUIRE(belt.printer == "MyBeltPrinter 0.4 nozzle");
    const std::string plate_dir = (fs::path(device_dir) / "tmp" / "belt").string();

    // The bed's gravity arrow leans with build_plate_tilt_x = 45; the plate is open along Y.
    const orca::PlateDescription plate = orca::describe_plate(belt, plate_dir);
    INFO(plate.message);
    REQUIRE(plate.status == orca::SceneStatus::success);
    CHECK(plate.belt_open_y);
    REQUIRE(plate.gravity_up.size() == 3);
    CHECK(plate.gravity_up[0] == Catch::Approx(0.0).margin(1e-6));
    CHECK(plate.gravity_up[1] == Catch::Approx(std::sqrt(0.5)));
    CHECK(plate.gravity_up[2] == Catch::Approx(std::sqrt(0.5)));

    // The 20 mm calibration cube in the middle of the 350 x 350 bed.
    const orca::ModelInspection cube = orca::inspect_model({}, belt, output_path("belt-cube.mesh"), {});
    INFO(cube.message);
    REQUIRE(cube.status == orca::SceneStatus::success);
    const auto at = [&cube](const double x, const double y) {
        std::vector<double> placement = matrix_of(cube);
        placement[12] = x;
        placement[13] = y;
        return placement;
    };
    const std::string output = output_path("belt-cube.gcode");
    const std::string toolpaths = output_path("belt-cube.toolpaths");
    const orca::SliceResult sliced = orca::slice("belt-cube", plate_of({}, at(175.0, 175.0)), output, toolpaths, belt, {}, nullptr);
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);
    for (const orca::SliceNotice& notice : sliced.notices) {
        for (const orca::UiText& text : notice.text) {
            INFO(text.msgid);
            CHECK(text.msgid != "A G-code path goes beyond the max print height.");
            CHECK(text.msgid != "A G-code path goes beyond the plate boundaries.");
        }
    }

    // The toolpaths keep the machine-frame moves and carry the belt view: the designed view's
    // back-transform lays the cube's walls back onto the cube, and the layers are told by their print Z.
    REQUIRE(sliced.toolpaths_written);
    libvgcode::GCodeInputData data;
    orcinus::toolpaths::Statistics statistics;
    orcinus::toolpaths::Belt view;
    REQUIRE(orcinus::toolpaths::read_file(toolpaths, data, statistics, view));
    CHECK(view.enabled);
    CHECK(view.angle == Catch::Approx(45.0f));
    REQUIRE(view.designed);
    REQUIRE_FALSE(view.layer_zs.empty());
    const std::array<double, 16>& m = view.transform;
    std::array<double, 3> low{1e9, 1e9, 1e9};
    std::array<double, 3> high{-1e9, -1e9, -1e9};
    for (const libvgcode::PathVertex& vertex : data.vertices) {
        if (vertex.type != libvgcode::EMoveType::Extrude || vertex.layer_id < 1 ||
            (vertex.role != libvgcode::EGCodeExtrusionRole::ExternalPerimeter && vertex.role != libvgcode::EGCodeExtrusionRole::Perimeter)) {
            continue;
        }
        for (std::size_t row = 0; row < 3; ++row) {
            const double value = m[row] * vertex.position[0] + m[4 + row] * vertex.position[1] + m[8 + row] * vertex.position[2] + m[12 + row];
            low[row] = std::min(low[row], value);
            high[row] = std::max(high[row], value);
        }
    }
    INFO("designed walls " << low[0] << ", " << low[1] << ", " << low[2] << " .. " << high[0] << ", " << high[1] << ", " << high[2]);
    CHECK(low[0] == Catch::Approx(165.0).margin(1.5));
    CHECK(low[1] == Catch::Approx(165.0).margin(1.5));
    CHECK(high[0] == Catch::Approx(185.0).margin(1.5));
    CHECK(high[1] == Catch::Approx(185.0).margin(1.5));
    CHECK(high[2] == Catch::Approx(20.0).margin(1.5));

    // Two cubes of two filaments with the belt purge tower on: no classic wipe tower, but a prism
    // object flush with the bed's far X edge, and the print no longer misses its purge tower object.
    // The second filament joins the plate first (Sidebar::add_custom_filament()): a selection
    // of other filaments is selected anew, which would drop the printer's unsaved change.
    // Catch runs the cases in random order: start from the one PLA filament, whatever the others left.
    for (std::size_t count = orca::describe_presets().selection.filaments.size(); count > 1; --count) {
        REQUIRE(orca::remove_filament(std::int64_t(count) - 1).status == orca::SceneStatus::success);
    }
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @System").status == orca::SceneStatus::success);
    const orca::PresetState added = orca::add_filament({}, "Generic PETG @System");
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    const std::string multimaterial = "Multimaterial";
    const orca::PresetSettings purge = orca::change_setting(orca::PresetKind::printer, multimaterial, "enable_belt_purge_tower", "1", {});
    INFO(purge.message);
    REQUIRE(purge.status == orca::SceneStatus::success);
    REQUIRE(purge.dirty);
    belt = orca::describe_presets().selection;
    REQUIRE(belt.filaments == std::vector<std::string>{"Generic PLA @System", "Generic PETG @System"});
    std::vector<orca::PlateObject> two = plate_of({}, at(150.0, 175.0));
    std::vector<orca::PlateObject> second = plate_of({}, at(200.0, 175.0));
    second.front().settings.keys = {"extruder"};
    second.front().settings.values = {"2"};
    two.push_back(second.front());
    const orca::WipeTowerState tower = orca::describe_wipe_tower(two, belt, {});
    INFO(tower.message);
    REQUIRE(tower.status == orca::SceneStatus::success);
    CHECK_FALSE(tower.shown);
    const orca::BeltPurgeTowers prism = orca::ensure_belt_purge_tower(two, belt, {}, {}, import_prefix("belt-prism"));
    INFO(prism.message);
    REQUIRE(prism.status == orca::SceneStatus::success);
    CHECK(prism.removed.empty());
    REQUIRE(prism.added.objects.size() == 1);
    CHECK(prism.signatures.size() == 16);
    const orca::ImportedObject& made = prism.added.objects.front();
    CHECK(setting_of(made.settings, "belt_purge_tower_object") == "1");
    CHECK(setting_of(made.settings, "flush_into_objects") == "1");
    REQUIRE(made.instances.size() == 1);
    const orca::ModelInspection& bar = made.instances.front();
    CHECK(bar.box_center[0] + 0.5 * bar.size_x == Catch::Approx(349.0).margin(0.01));
    CHECK(bar.box_center[2] - 0.5 * bar.size_z == Catch::Approx(0.0).margin(0.01));
    CHECK(bar.size_z >= 8.0 - 0.01);
    CHECK(bar.box_center[1] - 0.5 * bar.size_y >= -0.01);
    CHECK(bar.box_center[1] + 0.5 * bar.size_y <= 349.0 + 0.01);
    // The print no longer misses its purge tower object.
    std::vector<orca::PlateObject> with_prism = two;
    with_prism.push_back(plate_object_of(made));
    const orca::PlateValidation validated = orca::validate_plate(with_prism, belt, {});
    REQUIRE(validated.read);
    for (const orca::ValidationMessage& warning : validated.warnings) {
        CHECK(warning.option != "enable_belt_purge_tower");
    }
    // The same inputs leave the prism where it stands; without the inputs it was made from
    // (a project just opened) it is made anew.
    const orca::BeltPurgeTowers kept = orca::ensure_belt_purge_tower(with_prism, belt, {}, prism.signatures, import_prefix("belt-prism-kept"));
    REQUIRE(kept.status == orca::SceneStatus::success);
    CHECK(kept.removed.empty());
    CHECK(kept.added.objects.empty());
    CHECK(kept.signatures == prism.signatures);
    const orca::BeltPurgeTowers remade = orca::ensure_belt_purge_tower(with_prism, belt, {}, {}, import_prefix("belt-prism-remade"));
    REQUIRE(remade.status == orca::SceneStatus::success);
    CHECK(remade.removed == std::vector<std::int32_t>{2});
    CHECK(remade.added.objects.size() == 1);
    // A plate of one filament needs none: its prism leaves.
    const orca::BeltPurgeTowers single = orca::ensure_belt_purge_tower({with_prism[0], with_prism[2]}, belt, {}, prism.signatures, import_prefix("belt-prism-single"));
    REQUIRE(single.status == orca::SceneStatus::success);
    CHECK(single.removed == std::vector<std::int32_t>{1});
    CHECK(single.added.objects.empty());

    // The second cube past the plate's far Y edge stands on the plate open along Y, so it
    // counts for the prism; with the infinite Y axis off it lies across the plate's edge, no
    // longer wholly on the plate, which leaves one filament and no prism.
    std::vector<orca::PlateObject> beyond = plate_of({}, at(150.0, 175.0));
    std::vector<orca::PlateObject> far = plate_of({}, at(200.0, 345.0));
    far.front().settings = second.front().settings;
    beyond.push_back(far.front());
    CHECK(orca::ensure_belt_purge_tower(beyond, belt, {}, {}, import_prefix("belt-prism-beyond")).added.objects.size() == 1);
    const orca::PresetSettings closed = orca::change_setting(orca::PresetKind::printer, "Basic information", "belt_printer_infinite_y", "0", {});
    INFO(closed.message);
    REQUIRE(closed.status == orca::SceneStatus::success);
    belt = orca::describe_presets().selection;
    CHECK_FALSE(orca::describe_plate(belt, plate_dir).belt_open_y);
    CHECK(orca::ensure_belt_purge_tower(beyond, belt, {}, {}, import_prefix("belt-prism-closed")).added.objects.empty());

    CHECK_FALSE(orca::reset_settings(orca::PresetKind::printer, "Basic information", {}, {}).dirty);
    CHECK_FALSE(orca::reset_settings(orca::PresetKind::printer, multimaterial, {}, {}).dirty);
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
}

// The belt purge prism is a real object (ensure_belt_purge_tower() of BeltPurgeTower.cpp): it is
// saved in a 3MF file with its marker (belt_purge_tower_object), reads back as an object of the
// plate, is made anew once the project is open, and the plate slices with it as one of its objects.
TEST_CASE("The belt purge prism is an object a project keeps and a slice prints", "[Adapter][Belt]")
{
    require_engine();
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Generic Belt Printer"}, {"Generic PLA @K2 Plus-all", "Generic PLA @System", "Generic PETG @System"}).status
            == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, "MyBeltPrinter 0.4 nozzle");
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    // Catch runs the cases in random order: start from the one PLA filament, whatever the others left.
    for (std::size_t count = orca::describe_presets().selection.filaments.size(); count > 1; --count) {
        REQUIRE(orca::remove_filament(std::int64_t(count) - 1).status == orca::SceneStatus::success);
    }
    REQUIRE(orca::select_preset(orca::PresetChoice::filament, "Generic PLA @System").status == orca::SceneStatus::success);
    // A second PLA: PLA and PETG together fail the mixed nozzle temperature check of the slice.
    const orca::PresetState added = orca::add_filament({}, "Generic PLA @System");
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    const std::string multimaterial = "Multimaterial";
    REQUIRE(orca::change_setting(orca::PresetKind::printer, multimaterial, "enable_belt_purge_tower", "1", {}).status == orca::SceneStatus::success);
    const orca::ProfileSelection belt = orca::describe_presets().selection;
    REQUIRE(belt.filaments.size() == 2);

    // Two cubes of two filaments in the middle of the bed, and the prism ensure_belt_purge_tower() gives them.
    const orca::ModelInspection cube = orca::inspect_model({}, belt, output_path("belt-prism-cube.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    std::vector<double> left = matrix_of(cube);
    left[12] = 150.0;
    left[13] = 175.0;
    std::vector<double> right = left;
    right[12] = 200.0;
    std::vector<orca::PlateObject> plate = plate_of({}, left);
    plate.push_back(plate_of({}, right).front());
    plate[1].settings.keys = {"extruder"};
    plate[1].settings.values = {"2"};
    const orca::BeltPurgeTowers prism = orca::ensure_belt_purge_tower(plate, belt, {}, {}, import_prefix("belt-prism-project"));
    INFO(prism.message);
    REQUIRE(prism.status == orca::SceneStatus::success);
    REQUIRE(prism.added.objects.size() == 1);
    const orca::ImportedObject& made = prism.added.objects.front();
    plate.push_back(plate_object_of(made));

    SECTION("a project keeps it as an object of its own, which an open project makes anew")
    {
        const std::string project = output_path("belt-prism.3mf");
        const orca::ProjectSave saved = orca::save_project(project, plate, belt, {orca::ProjectPlate()});
        INFO(saved.message);
        REQUIRE(saved.status == orca::SceneStatus::success);
        const orca::ImportedModels opened = orca::import_model(project, belt, {}, import_prefix("belt-prism-opened"), {});
        INFO(opened.message);
        REQUIRE(opened.status == orca::SceneStatus::success);
        REQUIRE(opened.objects.size() == 3);
        const orca::ImportedObject& read = opened.objects[2];
        CHECK(read.name == made.name);
        CHECK(setting_of(read.settings, "belt_purge_tower_object") == "1");
        CHECK(setting_of(read.settings, "flush_into_objects") == "1");
        CHECK(setting_of(read.settings, "wall_loops") == "1");
        REQUIRE(read.instances.size() == 1);
        CHECK(read.instances.front().size_x == Catch::Approx(made.instances.front().size_x).margin(0.01));
        CHECK(read.instances.front().size_y == Catch::Approx(made.instances.front().size_y).margin(0.01));
        CHECK(read.instances.front().size_z == Catch::Approx(made.instances.front().size_z).margin(0.01));
        // m_belt_purge_sigs starts empty: the first update after the load makes the prism anew.
        std::vector<orca::PlateObject> reopened;
        for (const orca::ImportedObject& object : opened.objects) {
            reopened.push_back(plate_object_of(object));
        }
        const orca::BeltPurgeTowers remade = orca::ensure_belt_purge_tower(reopened, belt, {}, {}, import_prefix("belt-prism-reopened"));
        INFO(remade.message);
        REQUIRE(remade.status == orca::SceneStatus::success);
        CHECK(remade.removed == std::vector<std::int32_t>{2});
        CHECK(remade.added.objects.size() == 1);
    }
    SECTION("the plate slices with it")
    {
        const orca::PlateValidation validated = orca::validate_plate(plate, belt, {});
        REQUIRE(validated.read);
        for (const orca::ValidationMessage& message : validated.warnings) {
            CHECK(message.option != "enable_belt_purge_tower");
        }
        const std::string output = output_path("belt-prism.gcode");
        const orca::SliceResult sliced = orca::slice("belt-prism", plate, output, output_path("belt-prism.toolpaths"), belt, {}, nullptr);
        INFO(sliced.message);
        REQUIRE(sliced.status == orca::SliceStatus::success);
        CHECK_FALSE(read_file(output).empty());
    }

    CHECK_FALSE(orca::reset_settings(orca::PresetKind::printer, multimaterial, {}, {}).dirty);
    REQUIRE(orca::remove_filament(1).status == orca::SceneStatus::success);
}

// The calibrations on a belt printer (ORCA-Belt of Plater.cpp and calib_dlg.cpp): the printer
// the dialogs read is a tilted belt printer, a test model is counter-rotated by the belt's tilt
// and gets its support wedge (_calib_apply_belt_mode()), PA Line is refused (calib_pa()), and
// the temperature tower is cut into blocks spaced along the belt (_calib_temp_belt_sectioned())
// or, as the "Overhang" model, laid as provini with an M104 on the plate's layers.
TEST_CASE("The calibrations of a belt printer stand as the belt prints them", "[Adapter][Belt]")
{
    require_engine();
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Generic Belt Printer"}, {"Generic PLA @K2 Plus-all", "Generic PLA @System"}).status
            == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, "MyBeltPrinter 0.4 nozzle");
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    const orca::ProfileSelection belt = orca::describe_presets().selection;

    const orca::CalibrationPrinter printer = orca::describe_calibration_printer(belt);
    REQUIRE(printer.status == orca::SceneStatus::success);
    CHECK(printer.belt_printer);
    CHECK(printer.belt_tilted);
    CHECK(printer.belt_temp_towers.size() % 2 == 0);

    // The PA tower stands turned back by the belt's 45 degrees about X, with tree supports of its own.
    orca::CalibrationParams pa;
    pa.mode = orca::CalibrationMode::pa_tower;
    pa.start = 0.0;
    pa.end = 0.1;
    pa.step = 0.002;
    const orca::ImportedModels tower = orca::prepare_calibration(pa, belt, import_prefix("belt-pa-tower"));
    INFO(tower.message);
    REQUIRE(tower.status == orca::SceneStatus::success);
    REQUIRE(tower.objects.size() == 1);
    CHECK(setting_of(tower.objects.front().settings, "enable_support") == "1");
    CHECK(setting_of(tower.objects.front().settings, "support_type") == "tree(manual)");
    REQUIRE(tower.objects.front().instances.size() == 1);
    CHECK(std::abs(tower.objects.front().instances.front().rotation_degrees[0]) == Catch::Approx(45.0).margin(0.1));
    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);

    // PA Line is not enabled on belts yet.
    orca::CalibrationParams line = pa;
    line.mode = orca::CalibrationMode::pa_line;
    const orca::ImportedModels refused = orca::prepare_calibration(line, belt, import_prefix("belt-pa-line"));
    CHECK(refused.status != orca::SceneStatus::success);
    CHECK(refused.objects.empty());
    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);

    // The Standard temperature tower: a block for every 5 degrees, named after its temperature, one after another along the belt.
    orca::CalibrationParams temp;
    temp.mode = orca::CalibrationMode::temp_tower;
    temp.start = 230;
    temp.end = 220;
    const orca::ImportedModels blocks = orca::prepare_calibration(temp, belt, import_prefix("belt-temp-blocks"));
    INFO(blocks.message);
    REQUIRE(blocks.status == orca::SceneStatus::success);
    REQUIRE(blocks.objects.size() == 3);
    CHECK(blocks.objects[0].name == "temp_230");
    CHECK(blocks.objects[2].name == "temp_220");
    CHECK(blocks.objects[1].instances.front().box_center[1] > blocks.objects[0].instances.front().box_center[1]);
    CHECK(blocks.layer_gcodes.empty());
    REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);

    // The Overhang model, where its range has a model: one row of provini, the temperature
    // stepping down by an M104 on the plate's layers, and the print told no calibration.
    temp.end = 190;
    temp.test_model = 1;
    const auto& ranges = printer.belt_temp_towers;
    bool has_range = false;
    for (std::size_t index = 0; index + 1 < ranges.size(); index += 2) {
        has_range = has_range || (ranges[index] == 230 && ranges[index + 1] == 190);
    }
    if (has_range) {
        const orca::ImportedModels provini = orca::prepare_calibration(temp, belt, import_prefix("belt-temp-provini"));
        INFO(provini.message);
        REQUIRE(provini.status == orca::SceneStatus::success);
        CHECK(provini.objects.size() == 1);
        REQUIRE(provini.layer_gcodes.size() == 8);
        CHECK(provini.layer_gcodes.front().extra.rfind("M104 S225", 0) == 0);
        CHECK(provini.layer_gcodes.back().extra.rfind("M104 S190", 0) == 0);
        CHECK(provini.calibration.mode == orca::CalibrationMode::none);
        REQUIRE(orca::discard_preset_changes().status == orca::SceneStatus::success);
    } else {
        WARN("The belt temperature tower of 230 to 190 is not among the resources");
    }
}

TEST_CASE("Precise Seam modifiers join a cube, keep their types in a project and place the seam", "[Adapter][PreciseSeam]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("precise-seam.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> center = matrix_of(cube);
    const double cx = center[12];
    const double cy = center[13];
    const std::vector<orca::PlateObject> alone = plate_of({}, center);

    // ObjectList::load_generic_subobject() of "Add Precise Seam": a 4 x 4 x 20 mm
    // cube stands beside the object, at the right front corner of its box.
    const orca::ModelInspection added = orca::add_object_part(alone.front(), "Cube", orca::VolumeType::precise_seam_center, k2_plus_profiles(),
                                                              output_path("precise-seam-part.mesh"), {4.0, 4.0, 20.0});
    INFO(added.message);
    REQUIRE(added.status == orca::SceneStatus::success);
    CHECK(added.facet_count == 12);
    CHECK(added.size_x == Catch::Approx(4.0).margin(0.01));
    REQUIRE(added.instance_matrix.size() == 16);
    const std::vector<double> beside(added.instance_matrix.begin(), added.instance_matrix.end());
    const auto seam_part = [&](const orca::VolumeType type, const double dx, const double dy) {
        orca::ObjectPart part;
        part.shape = "Cube";
        part.size = {4.0, 4.0, 20.0};
        part.type = type;
        part.name = "Generic-Cube";
        part.matrix = beside;
        part.matrix[12] += dx;
        part.matrix[13] += dy;
        return part;
    };
    const std::vector<orca::VolumeType> types = {orca::VolumeType::precise_seam_center,   orca::VolumeType::precise_seam_left,
                                                 orca::VolumeType::precise_seam_right,    orca::VolumeType::precise_seam_enforced,
                                                 orca::VolumeType::precise_seam_blocked,  orca::VolumeType::precise_seam_neutral};

    SECTION("a project keeps every subtype, in its order, with the settings a modifier had")
    {
        std::vector<orca::PlateObject> plate = alone;
        for (std::size_t index = 0; index < types.size(); ++index) {
            plate.front().parts.push_back(seam_part(types[index], 0.0, 5.0 * double(index)));
        }
        // Seam settings are inactive but must survive changing the helper back into a part/modifier.
        plate.front().parts[1].settings.keys = {"wall_loops"};
        plate.front().parts[1].settings.values = {"3"};
        const std::string project = output_path("precise-seam.3mf");
        const orca::ProjectSave saved = orca::save_project(project, plate, k2_plus_profiles(), {orca::ProjectPlate{}});
        INFO(saved.message);
        REQUIRE(saved.status == orca::SceneStatus::success);

        // _BBS_3MF_Exporter: a modifier subtype older slicers read, the seam
        // mode as precise_seam_type, the settings under precise_seam_config:.
        std::string model_settings;
        mz_zip_archive zip_archive;
        mz_zip_zero_struct(&zip_archive);
        REQUIRE(mz_zip_reader_init_file(&zip_archive, project.c_str(), 0) == MZ_TRUE);
        std::size_t size = 0;
        if (void* data = mz_zip_reader_extract_file_to_heap(&zip_archive, "Metadata/model_settings.config", &size, 0)) {
            model_settings.assign(static_cast<const char*>(data), size);
            mz_free(data);
        }
        mz_zip_reader_end(&zip_archive);
        INFO(model_settings);
        CHECK(model_settings.find("key=\"precise_seam_type\" value=\"precise_seam_left\"") != std::string::npos);
        CHECK(model_settings.find("key=\"precise_seam_type\" value=\"precise_seam_neutral\"") != std::string::npos);
        CHECK(model_settings.find("key=\"precise_seam_config:wall_loops\" value=\"3\"") != std::string::npos);
        CHECK(model_settings.find("subtype=\"precise_seam") == std::string::npos);

        const orca::ImportedModels opened =
            orca::import_model(project, k2_plus_profiles(), {}, import_prefix("precise-seam-project"), {}, orca::ModelLoad::project);
        INFO(opened.message);
        REQUIRE(opened.status == orca::SceneStatus::success);
        REQUIRE(opened.objects.size() == 1);
        const std::vector<orca::ImportedPart>& parts = opened.objects.front().parts;
        REQUIRE(parts.size() == types.size());
        for (std::size_t index = 0; index < types.size(); ++index) {
            CHECK(parts[index].type == types[index]);
        }
        REQUIRE(parts[1].settings.keys == std::vector<std::string>{"wall_loops"});
        CHECK(parts[1].settings.values == std::vector<std::string>{"3"});

        // Saved again from the plate the project opened as, the types stay.
        const std::string again = output_path("precise-seam-again.3mf");
        REQUIRE(orca::save_project(again, {plate_object_of(opened.objects.front())}, k2_plus_profiles(), {orca::ProjectPlate{}}).status ==
                orca::SceneStatus::success);
        const orca::ImportedModels reopened =
            orca::import_model(again, k2_plus_profiles(), {}, import_prefix("precise-seam-again"), {}, orca::ModelLoad::project);
        REQUIRE(reopened.status == orca::SceneStatus::success);
        REQUIRE(reopened.objects.size() == 1);
        REQUIRE(reopened.objects.front().parts.size() == types.size());
        for (std::size_t index = 0; index < types.size(); ++index) {
            CHECK(reopened.objects.front().parts[index].type == types[index]);
        }
    }
    SECTION("a part made a Seam Center goes to the end of the strong group")
    {
        std::vector<orca::PlateObject> plate = alone;
        orca::ObjectPart part = seam_part(orca::VolumeType::part, 0.0, 0.0);
        plate.front().parts.push_back(part);
        plate.front().parts.push_back(seam_part(orca::VolumeType::precise_seam_left, 0.0, 5.0));
        plate.front().parts.push_back(seam_part(orca::VolumeType::precise_seam_enforced, 0.0, 10.0));

        // precise_seam_group_changed(): move_volume_to_end() before the sort.
        const orca::ImportedModels changed =
            orca::set_volume_type(plate, 0, 1, orca::VolumeType::precise_seam_center, k2_plus_profiles(), import_prefix("precise-seam-type"));
        INFO(changed.message);
        REQUIRE(changed.status == orca::SceneStatus::success);
        REQUIRE(changed.objects.size() == 1);
        const std::vector<orca::ImportedPart>& parts = changed.objects.front().parts;
        REQUIRE(parts.size() == 3);
        CHECK(parts[0].type == orca::VolumeType::precise_seam_left);
        CHECK(parts[1].type == orca::VolumeType::precise_seam_center);
        CHECK(parts[2].type == orca::VolumeType::precise_seam_enforced);
        CHECK(changed.selected_volume == 2);
    }
    SECTION("a Seam Center across the +X face starts the outer walls in its middle, and does not print")
    {
        // Where the outer walls start: the point the extruder stands at when
        // the first extrusion of an outer wall begins.
        const auto seam_points = [&](const std::string& name, const std::vector<orca::PlateObject>& plate) {
            const std::string output = output_path(name + ".gcode");
            const orca::SliceResult sliced = orca::slice(name, plate, output, {}, k2_plus_profiles(), {}, {});
            INFO(sliced.message);
            REQUIRE(sliced.status == orca::SliceStatus::success);
            std::istringstream gcode(read_file(output));
            std::vector<std::pair<double, double>> starts;
            double x = 0.0;
            double y = 0.0;
            bool outer = false;
            bool started = false;
            for (std::string line; std::getline(gcode, line);) {
                if (line.rfind(";TYPE:", 0) == 0) {
                    outer = line == ";TYPE:Outer wall";
                    started = false;
                    continue;
                }
                if (line.rfind("G1 ", 0) != 0 && line.rfind("G0 ", 0) != 0) {
                    continue;
                }
                double next_x = x;
                double next_y = y;
                bool extrudes = false;
                std::istringstream words(line);
                for (std::string word; words >> word;) {
                    if (word[0] == ';') break;
                    if (word[0] == 'X') next_x = std::stod(word.substr(1));
                    if (word[0] == 'Y') next_y = std::stod(word.substr(1));
                    if (word[0] == 'E' && std::stod(word.substr(1)) > 0.0) extrudes = true;
                }
                if (outer && extrudes && !started) {
                    starts.emplace_back(x, y);
                    started = true;
                }
                x = next_x;
                y = next_y;
            }
            return starts;
        };
        // The seam on the middle of the +X face.
        const auto on_face = [&](const std::vector<std::pair<double, double>>& starts) {
            return std::count_if(starts.begin(), starts.end(), [&](const std::pair<double, double>& p) {
                return std::abs(p.first - (cx + 10.0)) < 0.6 && std::abs(p.second - cy) < 1.5;
            });
        };
        CHECK(on_face(seam_points("precise-seam-default", alone)) == 0);

        // The modifier's box from the corner of the object's box onto the
        // middle of its +X face: 2 mm in, 2 mm out, the whole height.
        std::vector<orca::PlateObject> plate = alone;
        plate.front().parts.push_back(seam_part(orca::VolumeType::precise_seam_center, -2.0, 8.0));
        CHECK(on_face(seam_points("precise-seam-center", plate)) > 50);
        // The modifier prints nothing: the walls end at the face.
        CHECK(extrusion_bounds((fs::path(device_dir) / "tmp" / "precise-seam-center.gcode").string()).max_x < cx + 10.5);
    }
}

TEST_CASE("The center of mass markers weigh a cube, and an object of two parts body by body", "[Adapter][CenterOfMass]")
{
    require_engine();
    orca::select_plate(0, 1);
    const orca::ModelInspection cube = orca::inspect_model({}, k2_plus_profiles(), output_path("center-of-mass.mesh"), {});
    REQUIRE(cube.status == orca::SceneStatus::success);
    const std::vector<double> placement = matrix_of(cube);
    const std::vector<orca::PlateObject> alone = plate_of({}, placement);
    // The instance's transformation, column-major, carries a point of the object to the plate.
    const auto placed = [&placement](const double x, const double y, const double z) {
        return std::array<double, 3>{placement[0] * x + placement[4] * y + placement[8] * z + placement[12],
                                     placement[1] * x + placement[5] * y + placement[9] * z + placement[13],
                                     placement[2] * x + placement[6] * y + placement[10] * z + placement[14]};
    };

    SECTION("the 20 mm cube weighs its volume times its filament's density, about its box's center")
    {
        const orca::ObjectMasses masses = orca::describe_object_masses(alone, k2_plus_profiles());
        REQUIRE(masses.read);
        REQUIRE(masses.assembly == std::vector<std::int32_t>{0});
        REQUIRE(masses.solid_counts == std::vector<std::int32_t>{1});
        REQUIRE(masses.solids.size() == 14);
        CHECK(masses.hull_counts == std::vector<std::int32_t>{0});
        const double volume = masses.solids[1];
        CHECK(volume == Catch::Approx(8000.0).epsilon(0.001));
        // filament_density of the filament preset, or DEFAULT_FILAMENT_DENSITY.
        const double density = masses.solids[0] / volume;
        CHECK(density > 0.5);
        CHECK(density < 3.0);
        const std::array<double, 3> center = placed(masses.solids[2], masses.solids[3], masses.solids[4]);
        CHECK(center[0] == Catch::Approx(cube.box_center[0]).margin(0.01));
        CHECK(center[1] == Catch::Approx(cube.box_center[1]).margin(0.01));
        CHECK(center[2] == Catch::Approx(cube.box_center[2]).margin(0.01));
        // A cube's mass spreads a^2 / 12 along each axis, and not across them.
        for (int row = 0; row < 3; ++row) {
            for (int column = 0; column < 3; ++column) {
                CHECK(masses.solids[5 + row * 3 + column] == Catch::Approx(row == column ? 400.0 / 12.0 : 0.0).margin(0.01));
            }
        }
    }

    SECTION("a part beside the cube makes an assembly of two bodies, which together weigh what the parts do")
    {
        std::vector<orca::PlateObject> plate = alone;
        orca::ObjectPart part;
        part.shape = "Cube";
        part.size = {4.0, 4.0, 20.0};
        part.type = orca::VolumeType::part;
        part.name = "Generic-Cube";
        // 30 mm right of the cube's center, clear of it, standing as high as the cube.
        part.matrix = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 30, 0, 0, 1};
        plate.front().parts.push_back(part);
        const orca::ObjectMasses masses = orca::describe_object_masses(plate, k2_plus_profiles());
        REQUIRE(masses.read);
        REQUIRE(masses.assembly == std::vector<std::int32_t>{1});
        REQUIRE(masses.solid_counts == std::vector<std::int32_t>{2});
        REQUIRE(masses.z_ranges.size() == 4);
        std::vector<double> volumes = {masses.solids[1], masses.solids[14 + 1]};
        std::sort(volumes.begin(), volumes.end());
        CHECK(volumes[0] == Catch::Approx(320.0).epsilon(0.02));
        CHECK(volumes[1] == Catch::Approx(8000.0).epsilon(0.02));
        for (std::size_t body = 0; body < 2; ++body) {
            const double* solid = masses.solids.data() + body * 14;
            CHECK(masses.hull_counts[body] >= 4);
            // The part's body stands about x = 30, the cube's about the object's origin.
            CHECK(solid[2] == Catch::Approx(solid[1] < 1000.0 ? 30.0 : 0.0).margin(0.1));
            CHECK(solid[3] == Catch::Approx(0.0).margin(0.1));
        }

        // A negative volume makes an assembly of the cube alone, which then weighs less.
        orca::ObjectPart hole = part;
        hole.type = orca::VolumeType::negative;
        hole.matrix[12] = 0.0;
        std::vector<orca::PlateObject> hollow = alone;
        hollow.front().parts.push_back(hole);
        const orca::ObjectMasses cut = orca::describe_object_masses(hollow, k2_plus_profiles());
        REQUIRE(cut.read);
        CHECK(cut.assembly == std::vector<std::int32_t>{1});
        REQUIRE(cut.solid_counts == std::vector<std::int32_t>{1});
        CHECK(cut.solids[1] == Catch::Approx(8000.0 - 320.0).epsilon(0.02));
    }

    SECTION("the toolpaths carry the G-code's masses, the plate's and the cube's, about the cube's center")
    {
        const std::string toolpaths = output_path("center-of-mass.toolpaths");
        const orca::SliceResult result =
            orca::slice("center-of-mass", alone, output_path("center-of-mass.gcode"), toolpaths, k2_plus_profiles(), {}, [](int, const std::string&) {});
        INFO(result.message);
        REQUIRE(result.status == orca::SliceStatus::success);
        REQUIRE(result.toolpaths_written);
        libvgcode::GCodeInputData data;
        orcinus::toolpaths::Statistics statistics;
        orcinus::toolpaths::Belt belt;
        std::vector<orcinus::toolpaths::Mass> masses;
        REQUIRE(orcinus::toolpaths::read_file(toolpaths, data, statistics, belt, masses));
        REQUIRE(!masses.empty());
        CHECK(masses.front().kind == 0);
        const auto object = std::find_if(masses.begin(), masses.end(), [](const orcinus::toolpaths::Mass& mass) { return mass.kind == 1; });
        REQUIRE(object != masses.end());
        // Everything printed up to each layer, the last the finished print, about the cube's center.
        REQUIRE(object->printed_up_to_layer.size() > 1);
        CHECK(object->printed_up_to_layer.size() == std::size_t(result.layer_count));
        const std::array<double, 11>& total = object->printed_up_to_layer.back();
        REQUIRE(total[0] > 0.0);
        CHECK(object->printed_up_to_layer.front()[0] < total[0]);
        CHECK(total[2] / total[0] == Catch::Approx(cube.box_center[0]).margin(0.5));
        CHECK(total[3] / total[0] == Catch::Approx(cube.box_center[1]).margin(0.5));
        CHECK(total[4] / total[0] == Catch::Approx(cube.box_center[2]).margin(1.0));
        CHECK(object->box_defined);
        // The plate's also holds the brim and the supports, so it never weighs less than the cube.
        CHECK(masses.front().printed_up_to_layer.back()[0] >= total[0]);
    }
}

TEST_CASE("A dual Bambu Lab printer's extruder cards set its nozzles apart, select the variant of equal ones and choose each nozzle's flow", "[Adapter][Nozzles]")
{
    require_engine();
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Bambu Lab H2D"}, {"Generic PLA @K2 Plus-all", "Generic PLA @BBL H2D"}).status == orca::SceneStatus::success);
    orca::select_plate(0, 1);
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, "Bambu Lab H2D 0.4 nozzle");
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    REQUIRE(selected.selection.printer == "Bambu Lab H2D 0.4 nozzle");

    // Sidebar::update_presets(): the left card is extruder 0, titled after the
    // deputy extruder, with the H2D's variants and the left nozzle's flows.
    REQUIRE(selected.extruder_cards.size() == 2);
    const orca::ExtruderCard& left = selected.extruder_cards[0];
    const orca::ExtruderCard& right = selected.extruder_cards[1];
    CHECK(left.extruder == 0);
    CHECK(right.extruder == 1);
    CHECK(left.title == "Left Nozzle");
    CHECK(right.title == "Right Nozzle");
    CHECK(left.diameters == std::vector<std::string>{"0.2", "0.4", "0.6", "0.8"});
    CHECK(left.diameter == "0.4");
    CHECK(right.diameter == "0.4");
    CHECK(left.flow_shown);
    CHECK(left.flow_labels == std::vector<std::string>{"Standard", "High Flow", "E3D High Flow"});
    CHECK(right.flow_labels == std::vector<std::string>{"Standard", "High Flow", "TPU High Flow", "E3D High Flow"});
    CHECK(right.flow_types == std::vector<int>{int(Slic3r::nvtStandard), int(Slic3r::nvtHighFlow), int(Slic3r::nvtTPUHighFlow), int(Slic3r::nvtE3DHighFlow)});

    // switch_diameter(false) of different diameters: the printer keeps its
    // preset and has nozzle_diameter [0.4, 0.6] as an unsaved change.
    const orca::PresetState apart = orca::select_preset(orca::PresetChoice::extruder_diameters, "0.4,0.6");
    INFO(apart.message);
    REQUIRE(apart.status == orca::SceneStatus::success);
    CHECK_FALSE(apart.asks_unsaved_changes);
    CHECK(apart.selection.printer == "Bambu Lab H2D 0.4 nozzle");
    REQUIRE(apart.extruder_cards.size() == 2);
    CHECK(apart.extruder_cards[0].diameter == "0.4");
    CHECK(apart.extruder_cards[1].diameter == "0.6");
    const orca::DirtyPresets dirty = orca::dirty_presets();
    const auto printer = std::find_if(dirty.presets.begin(), dirty.presets.end(), [](const orca::DirtyPreset& preset) { return preset.kind == orca::PresetKind::printer; });
    REQUIRE(printer != dirty.presets.end());
    CHECK(printer->name == "Bambu Lab H2D 0.4 nozzle");
    CHECK(std::any_of(printer->changes.begin(), printer->changes.end(), [](const orca::PresetChange& change) { return change.id.rfind("nozzle_diameter", 0) == 0; }));

    // The plate slices with the nozzles apart.
    const std::string output = output_path("nozzles-apart.gcode");
    const orca::SliceResult sliced = orca::slice("nozzles-apart", plate_of({}), output, {}, apart.selection, {}, [](int, const std::string&) {});
    INFO(sliced.message);
    REQUIRE(sliced.status == orca::SliceStatus::success);
    CHECK(read_file(output).find("; nozzle_diameter = 0.4,0.6") != std::string::npos);

    // combo_flow of the right card: set_extruder_volume_type(1, High Flow).
    const orca::PresetState high_flow = orca::select_nozzle_volume_type(1, int(Slic3r::nvtHighFlow));
    INFO(high_flow.message);
    REQUIRE(high_flow.status == orca::SceneStatus::success);
    REQUIRE(high_flow.extruder_cards.size() == 2);
    CHECK(high_flow.extruder_cards[1].flow_type == int(Slic3r::nvtHighFlow));
    CHECK(high_flow.extruder_cards[0].flow_type == left.flow_type);

    // AMSCountPopupWindow::SetAMSCount() of the left nozzle.
    const orca::PresetState ams = orca::set_extruder_ams_count(0, 1, 2);
    REQUIRE(ams.status == orca::SceneStatus::success);
    CHECK(ams.extruder_cards[0].ams4 == 1);
    CHECK(ams.extruder_cards[0].ams1 == 2);
    CHECK(ams.extruder_cards[1].ams4 == 0);

    // switch_diameter_to() of equal diameters: the printer of that variant,
    // once the unsaved nozzles of the 0.4 printer are discarded.
    const orca::PresetState asked = orca::select_preset(orca::PresetChoice::extruder_diameters, "0.6,0.6");
    INFO(asked.message);
    REQUIRE(asked.status == orca::SceneStatus::success);
    REQUIRE(asked.asks_unsaved_changes);
    CHECK(asked.changed_kind == orca::PresetKind::printer);
    const orca::PresetState similar = orca::select_preset(orca::PresetChoice::extruder_diameters, "0.6,0.6", orca::PresetChangeAction::discard);
    INFO(similar.message);
    REQUIRE(similar.status == orca::SceneStatus::success);
    CHECK(similar.selection.printer == "Bambu Lab H2D 0.6 nozzle");
    REQUIRE(similar.extruder_cards.size() == 2);
    CHECK(similar.extruder_cards[0].diameter == "0.6");
    CHECK(similar.extruder_cards[1].diameter == "0.6");
    // The 0.6 printer's variant has no E3D High Flow left out: it is offered for 0.4 and 0.6.
    CHECK(similar.extruder_cards[0].flow_labels == std::vector<std::string>{"Standard", "High Flow", "E3D High Flow"});

    // Back to the standard flow, no AMS and the printer the other tests work with.
    REQUIRE(orca::select_nozzle_volume_type(1, int(Slic3r::nvtStandard)).status == orca::SceneStatus::success);
    REQUIRE(orca::set_extruder_ams_count(0, 0, 0).status == orca::SceneStatus::success);
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    const orca::PresetState k2 = orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle");
    REQUIRE(k2.status == orca::SceneStatus::success);
    // A printer of one extruder without flow variants shows no card.
    CHECK(k2.extruder_cards.empty());
}

TEST_CASE("The unsaved-changes dialog saves and transfers only the changes whose box is ticked", "[Adapter][UnsavedSelection]")
{
    require_engine();
    const std::string standard = "0.20mm Standard @Creality K2 Plus 0.4 nozzle";
    const std::string strength = "0.20mm Strength @Creality K2 Plus 0.4 nozzle";
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    const auto print = orca::PresetKind::print;
    const std::string quality = "Quality";
    const auto value_of = [](const orca::PresetSettings& settings, const std::string& id) {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return state->value;
    };

    const std::string first_layer = value_of(orca::describe_settings(print, quality, {}), "initial_layer_print_height");
    REQUIRE(orca::change_setting(print, quality, "layer_height", "0.16", {}).dirty);
    const orca::PresetSettings changed = orca::change_setting(print, quality, "initial_layer_print_height", "0.28", {});
    REQUIRE(changed.dirty);
    REQUIRE(value_of(changed, "initial_layer_print_height") != first_layer);

    // UnsavedChangesDialog lists both changes, each with its own box.
    const orca::PresetState asked = orca::select_preset(orca::PresetChoice::process, strength);
    REQUIRE(asked.asks_unsaved_changes);
    const auto listed = [&asked](const std::string& id) {
        return std::any_of(asked.unsaved_changes.begin(), asked.unsaved_changes.end(), [&id](const orca::PresetChange& change) { return change.id == id; });
    };
    CHECK(listed("layer_height"));
    CHECK(listed("initial_layer_print_height"));

    SECTION("Save with a change unticked leaves that value as the preset had it")
    {
        const std::string name = "Orcinus selection process";
        // get_unselected_options(): the unticked change goes back to the saved value before the save.
        const orca::PresetSettings saved = orca::save_preset(print, name, false, false, {"initial_layer_print_height"});
        INFO(saved.message);
        REQUIRE(saved.status == orca::SceneStatus::success);
        CHECK(saved.preset == name);
        CHECK_FALSE(saved.dirty);
        CHECK(value_of(saved, "layer_height") == "0.16");
        CHECK(value_of(saved, "initial_layer_print_height") == first_layer);
        // The saved preset has nothing left to ask about.
        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::process, strength);
        CHECK_FALSE(selected.asks_unsaved_changes);
        CHECK(selected.selection.process == strength);

        REQUIRE(orca::select_preset(orca::PresetChoice::process, name).status == orca::SceneStatus::success);
        REQUIRE(orca::delete_preset(print, {{"delete_preset", true}}).status == orca::SceneStatus::success);
    }

    SECTION("Transfer with a change unticked moves only the ticked one")
    {
        // cache_config_diff(get_selected_options()).
        const std::vector<orca::PresetChangeAnswer> answers = {{orca::PresetChangeAction::transfer, {"initial_layer_print_height"}}};
        const orca::PresetState selected = orca::select_preset(orca::PresetChoice::process, strength, answers);
        INFO(selected.message);
        REQUIRE(selected.status == orca::SceneStatus::success);
        CHECK_FALSE(selected.asks_unsaved_changes);
        CHECK(selected.selection.process == strength);
        const orca::PresetSettings moved = orca::describe_settings(print, quality, {});
        CHECK(moved.dirty);
        CHECK(value_of(moved, "layer_height") == "0.16");
        CHECK(value_of(moved, "initial_layer_print_height") != "0.28");
        REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    }

    // The tests that follow work with the unchanged preset.
    REQUIRE(orca::select_preset(orca::PresetChoice::process, standard, orca::PresetChangeAction::discard).status == orca::SceneStatus::success);
    CHECK_FALSE(orca::describe_settings(print, quality, {}).dirty);
}

TEST_CASE("The copy button gives the other tools of a toolchanger the values changed for one", "[Adapter][ToolSync]")
{
    require_engine();
    const std::string u1 = "Snapmaker U1 (0.4 nozzle)";
    REQUIRE(orca::apply_setup({"Creality K2 Plus", "Snapmaker U1"}, {"Generic PLA @K2 Plus-all", "Generic PLA @U1 0.4 nozzle"}).status ==
            orca::SceneStatus::success);
    const orca::PresetState selected = orca::select_preset(orca::PresetChoice::printer, u1);
    INFO(selected.message);
    REQUIRE(selected.status == orca::SceneStatus::success);
    REQUIRE_FALSE(selected.asks_unsaved_changes);
    REQUIRE(selected.selection.printer == u1);
    const auto printer = orca::PresetKind::printer;
    const std::string extruder = "Extruder";
    const auto value_of = [](const orca::PresetSettings& settings, const std::string& id) {
        const auto state = std::find_if(settings.settings.begin(), settings.settings.end(), [&id](const orca::SettingState& candidate) { return candidate.id == id; });
        INFO(id);
        REQUIRE(state != settings.settings.end());
        return state->value;
    };
    const auto row_of = [](const orca::ExtruderSync& sync, const std::string& key) -> const orca::ExtruderSyncRow* {
        const auto row = std::find_if(sync.rows.begin(), sync.rows.end(), [&key](const orca::ExtruderSyncRow& candidate) { return candidate.key == key; });
        return row == sync.rows.end() ? nullptr : &*row;
    };

    // The Extruder page of tool 1: the printer's Extruder page copies between any extruders (extruder_sync_enabled()).
    const orca::PresetSettings tool1 = orca::set_settings_variant(printer, extruder, 0, {});
    INFO(tool1.message);
    REQUIRE(tool1.status == orca::SceneStatus::success);
    REQUIRE(tool1.variants.size() == 4);
    CHECK(tool1.extruder_sync);
    const std::string layer_height_limit = value_of(tool1, "max_layer_height#0");
    REQUIRE(layer_height_limit != "0.28");
    REQUIRE(orca::change_setting(printer, extruder, "retraction_length#0", "2.5", {}).dirty);
    REQUIRE(orca::change_setting(printer, extruder, "max_layer_height#0", "0.28", {}).dirty);

    // Tab::sync_excluder(): a column per tool, tool 1 the source; a box for each tool whose value differs.
    const orca::ExtruderSync sync = orca::extruder_sync(printer, extruder);
    INFO(sync.message);
    REQUIRE(sync.status == orca::SceneStatus::success);
    REQUIRE(sync.columns.size() == 4);
    CHECK(sync.columns == tool1.variants);
    CHECK(sync.source == 0);
    REQUIRE(sync.header.size() == 1);
    CHECK(sync.header.front().msgid == "Do you want to copy the following parameters of %1% to %2%?");
    REQUIRE(sync.title.size() == 1);
    CHECK(sync.title.front().msgid == "Modify parameters of %s");
    const orca::ExtruderSyncRow* retraction = row_of(sync, "retraction_length");
    const orca::ExtruderSyncRow* limit = row_of(sync, "max_layer_height");
    REQUIRE(retraction != nullptr);
    REQUIRE(limit != nullptr);
    REQUIRE(retraction->cells.size() == 4);
    REQUIRE(limit->cells.size() == 4);
    CHECK_FALSE(retraction->cells[0].copies);
    CHECK_FALSE(limit->cells[0].copies);
    std::set<int> variant_columns;
    for (int tool = 1; tool < 4; ++tool) {
        INFO("tool " << tool + 1);
        CHECK(retraction->cells[tool].copies);
        CHECK(limit->cells[tool].copies);
        // A per-variant option keeps the column of the tool's nozzle variant, a per-extruder one the tool's.
        CHECK(retraction->cells[tool].index >= 0);
        variant_columns.insert(retraction->cells[tool].index);
        CHECK(limit->cells[tool].index == tool);
    }
    CHECK(variant_columns.size() == 3);

    // Yes, with tool 3 and 4's layer height left unticked.
    const std::vector<orca::ExtruderCopy> copies = {{"retraction_length", retraction->cells[1].index},
                                                    {"retraction_length", retraction->cells[2].index},
                                                    {"retraction_length", retraction->cells[3].index},
                                                    {"max_layer_height", 1}};
    const orca::PresetSettings copied = orca::sync_extruders(printer, extruder, copies, {});
    INFO(copied.message);
    REQUIRE(copied.status == orca::SceneStatus::success);
    CHECK(copied.dirty);
    const orca::PresetSettings tool2 = orca::set_settings_variant(printer, extruder, 1, {});
    CHECK(value_of(tool2, "retraction_length#0") == "2.5");
    CHECK(value_of(tool2, "max_layer_height#0") == "0.28");
    const orca::PresetSettings tool3 = orca::set_settings_variant(printer, extruder, 2, {});
    CHECK(value_of(tool3, "retraction_length#0") == "2.5");
    CHECK(value_of(tool3, "max_layer_height#0") == layer_height_limit);

    // What is left to copy from tool 1: the layer height of tools 3 and 4.
    REQUIRE(orca::set_settings_variant(printer, extruder, 0, {}).status == orca::SceneStatus::success);
    const orca::ExtruderSync left = orca::extruder_sync(printer, extruder);
    CHECK(row_of(left, "retraction_length") == nullptr);
    const orca::ExtruderSyncRow* left_limit = row_of(left, "max_layer_height");
    REQUIRE(left_limit != nullptr);
    REQUIRE(left_limit->cells.size() == 4);
    CHECK_FALSE(left_limit->cells[1].copies);
    CHECK(left_limit->cells[2].copies);
    CHECK(left_limit->cells[3].copies);

    // Without changes there is nothing to copy ("No modifications need to be copied.").
    REQUIRE_FALSE(orca::reset_settings(printer, extruder, {}, {}).dirty);
    const orca::ExtruderSync none = orca::extruder_sync(printer, extruder);
    REQUIRE(none.status == orca::SceneStatus::success);
    CHECK(none.columns.size() == 4);
    CHECK(none.rows.empty());

    // Back to the printer the other tests work with.
    REQUIRE(orca::apply_setup({"Creality K2 Plus"}, {"Generic PLA @K2 Plus-all"}).status == orca::SceneStatus::success);
    REQUIRE(orca::select_preset(orca::PresetChoice::printer, "Creality K2 Plus 0.4 nozzle").status == orca::SceneStatus::success);
}
