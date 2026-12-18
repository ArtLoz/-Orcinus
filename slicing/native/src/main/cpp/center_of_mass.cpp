// The center of mass markers of the 3D view, ported from
// GLCanvas3D::CenterOfMass::model_markers() of OrcaSlicer's GUI: what each
// object weighs and where, worked out in the object's own coordinates. The
// canvas gives every copy and every plate a marker from these as its copies
// stand (the app's scene does that part); the mass properties themselves are
// libslic3r's (its_mass_properties() of TriangleMesh.hpp, solid_bodies() of
// ConnectedBodies.hpp).

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <exception>
#include <mutex>
#include <string>
#include <vector>

#include "libslic3r/ConnectedBodies.hpp"
#include "libslic3r/GCode/GCodeProcessor.hpp"
#include "libslic3r/Model.hpp"
#include "libslic3r/Point.hpp"
#include "libslic3r/PresetBundle.hpp"
#include "libslic3r/PrintConfig.hpp"
#include "libslic3r/TriangleMesh.hpp"

#include "engine_context.hpp"
#include "orca_engine_adapter.hpp"

namespace orcinus::orca {
namespace {

// model_markers()' slabs of an assembly while nothing is dragged; the app
// works the bodies out once a change is made, not while a finger moves a part.
constexpr std::size_t assembly_slabs = 500;

void add_solid(ObjectMasses& result, const Slic3r::MassProperties& solid)
{
    result.solids.insert(result.solids.end(), {solid.mass, solid.volume, solid.center.x(), solid.center.y(), solid.center.z()});
    for (int row = 0; row < 3; ++row) {
        for (int column = 0; column < 3; ++column) {
            result.solids.push_back(solid.spread(row, column));
        }
    }
}

}  // namespace

ObjectMasses describe_object_masses(const std::vector<PlateObject>& objects, const ProfileSelection& profiles)
{
    ObjectMasses result;
    const std::lock_guard<std::mutex> engine_lock(detail::engine().mutex);
    if (detail::engine().bundle == nullptr) {
        return result;
    }
    try {
        Slic3r::DynamicPrintConfig config;
        std::string message;
        if (detail::select_profiles(*detail::engine().bundle, profiles, config, message) != SliceStatus::success) {
            return result;
        }
        Slic3r::Model model;
        if (!detail::load_plate(objects, config, model, message) || model.objects.size() != objects.size()) {
            return result;
        }

        // From the filament presets, as the plater config holds the values of the last filament edited only.
        const Slic3r::PresetBundle& preset_bundle = *detail::engine().bundle;
        std::vector<double> filament_densities;
        for (const std::string& name : preset_bundle.filament_presets)
            filament_densities.emplace_back(preset_bundle.filaments.find_preset(name, true)->config.opt_float("filament_density", 0));
        const auto density = [&filament_densities](const Slic3r::ModelVolume& volume) {
            const size_t filament = size_t(std::max(1, volume.extruder_id()));
            const double density  = filament <= filament_densities.size() ? filament_densities[filament - 1] : 0.;
            return density > 0. ? density : double(Slic3r::DEFAULT_FILAMENT_DENSITY);
        };

        for (const Slic3r::ModelObject* object : model.objects) {
            // An assembly is sliced, so that its overlapping parts are united and its negative volumes cut away, in the
            // order of its volumes, as the later one prints where two overlap.
            std::vector<Slic3r::MeshInPlace> solids;
            std::vector<double>              densities;
            std::vector<Slic3r::MeshInPlace> negatives;
            for (const Slic3r::ModelVolume* model_volume : object->volumes) {
                if (!model_volume->is_model_part() && !model_volume->is_negative_volume())
                    continue;
                const Slic3r::Transform3d trafo = model_volume->get_matrix();
                if (model_volume->is_model_part()) {
                    solids.emplace_back(&model_volume->mesh().its, trafo);
                    densities.emplace_back(density(*model_volume));
                } else
                    negatives.emplace_back(&model_volume->mesh().its, trafo);
            }
            const bool assembly = solids.size() > 1 || (!solids.empty() && !negatives.empty());
            const std::size_t before = result.solids.size();
            if (assembly) {
                // The bodies that weigh anything; a copy shows a marker for each of them when there are several.
                for (const Slic3r::SolidBody& body : Slic3r::solid_bodies(solids, densities, negatives, assembly_slabs))
                    if (body.mass > 0.) {
                        add_solid(result, body);
                        result.hull_counts.push_back(std::int32_t(body.hull.points.size()));
                        for (const Slic3r::Point& point : body.hull.points) {
                            result.hulls.push_back(Slic3r::unscaled(point.x()));
                            result.hulls.push_back(Slic3r::unscaled(point.y()));
                        }
                        result.z_ranges.insert(result.z_ranges.end(), {body.z_min, body.z_max});
                    }
            } else
                // The parts the object info's volume sums, at unit density and then weighed.
                for (const Slic3r::ModelVolume* model_volume : object->volumes) {
                    if (!model_volume->is_model_part())
                        continue;
                    Slic3r::MassProperties part = Slic3r::its_mass_properties(model_volume->mesh().its).transformed(model_volume->get_matrix());
                    part.mass *= density(*model_volume);
                    add_solid(result, part);
                    result.hull_counts.push_back(0);
                    result.z_ranges.insert(result.z_ranges.end(), {0., 0.});
                }
            result.assembly.push_back(assembly ? 1 : 0);
            result.solid_counts.push_back(std::int32_t((result.solids.size() - before) / 14));
        }
        result.read = true;
    } catch (const std::exception&) {
        return ObjectMasses{};
    }
    return result;
}

}  // namespace orcinus::orca
