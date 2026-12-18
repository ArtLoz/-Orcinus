#pragma once

#include <cstddef>
#include <string>
#include <vector>

#include "orca_engine_adapter.hpp"

namespace Slic3r {
class DynamicPrintConfig;
class PresetBundle;
}  // namespace Slic3r

// The mixed filaments of OrcaSlicer 2.5's sidebar and MixedFilamentDialog: two or
// three physical filaments printed in alternating sublayers, kept in
// project_config as filament slots after the physical ones.
namespace orcinus::orca::detail {

// Sidebar::collect_physical_filament_info(): the physical filaments in slot
// order, with the colour, the name the sidebar shows and the coarse type.
struct PhysicalFilaments {
    std::vector<std::size_t> slots;
    std::vector<std::string> colors;
    std::vector<std::string> names;
    std::vector<std::string> types;
};
PhysicalFilaments physical_filaments(const Slic3r::PresetBundle& bundle);

// Plater::mixed_filament_config_indices()
std::vector<std::size_t> mixed_slots(const Slic3r::DynamicPrintConfig& project_config);

// The mix a slot holds, as Sidebar::edit_mixed_filament() reads it for the dialog.
MixedFilament read_mixed_filament(const Slic3r::DynamicPrintConfig& project_config, std::size_t slot);

// What Sidebar::edit_mixed_filament() and create_mixed_filament_from_result()
// write for the dialog's result: the components, ratios, gradient settings, and
// the blended colour as the slot's colour.
void write_mixed_filament(Slic3r::DynamicPrintConfig& project_config, std::size_t slot, const MixedFilament& mix,
                          const std::vector<std::string>& physical_colors);

// blend_mixed_color() of Plater.cpp: the components' colours blended by their ratios.
std::string blend_mixed_color(const std::vector<int>& components, const std::vector<int>& ratios,
                              const std::vector<std::string>& physical_colors);

// Sidebar::update_mixed_filament_list(): every mixed slot with its mix, whether
// it is broken, and the ramp of a gradient.
std::vector<MixedFilamentSlot> describe_mixed_filaments(const Slic3r::PresetBundle& bundle);

// MixedFilamentDialog's preview, OK state and recommendations for the mix.
MixedFilamentPreview preview_mixed_filament(const Slic3r::PresetBundle& bundle, const MixedFilament& mix);

// Whether a mix can be confirmed: two or three components, every one chosen
// among the physical filaments, ratios of the same count summing above zero.
bool valid_mix(const MixedFilament& mix, std::size_t physical);

}  // namespace orcinus::orca::detail
