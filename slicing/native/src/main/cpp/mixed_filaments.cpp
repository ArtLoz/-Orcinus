#include "mixed_filaments.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdio>
#include <map>
#include <set>
#include <sstream>

#include "libslic3r/FilamentMixer.hpp"
#include "libslic3r/LocalesUtils.hpp"
#include "libslic3r/Preset.hpp"
#include "libslic3r/PresetBundle.hpp"

// The mixed filament logic of OrcaSlicer 2.5's desktop GUI (Plater.cpp's Sidebar,
// MixedFilamentDialog.cpp and FilamentBitmapUtils.cpp), without wxWidgets: the
// colours are "#RRGGBB" strings, blended by libslic3r's FilamentMixer as the
// desktop's wxColour helpers blend them.

namespace orcinus::orca::detail {

using namespace Slic3r;

namespace {

// The colour of a component the desktop paints when its filament is missing.
constexpr const char* missing_component_colour = "#808080";

// blend_n_colors() of FilamentBitmapUtils.cpp: the weights scaled to integers,
// as blend_color_multi() takes them.
std::string blend_weighted(const std::vector<std::string>& colors, const std::vector<double>& weights)
{
    std::vector<int> int_weights;
    int_weights.reserve(weights.size());
    for (const double weight : weights) {
        int_weights.push_back(static_cast<int>(std::lround(weight * 10000.0)));
    }
    return blend_color_multi(colors, int_weights);
}

// blend_colors() of MixedFilamentDialog.cpp: two colours, the first at ratio_a.
std::string blend_two(const std::string& a, const std::string& b, const double ratio_a)
{
    const auto channels = [](const std::string& hex) {
        unsigned int r = 128;
        unsigned int g = 128;
        unsigned int bl = 128;
        if (hex.size() == 7 && hex[0] == '#') {
            std::sscanf(hex.c_str() + 1, "%02x%02x%02x", &r, &g, &bl);
        }
        return std::array<unsigned char, 3>{static_cast<unsigned char>(r), static_cast<unsigned char>(g), static_cast<unsigned char>(bl)};
    };
    const auto ca = channels(a);
    const auto cb = channels(b);
    unsigned char r = 0;
    unsigned char g = 0;
    unsigned char bl = 0;
    filament_mixer_lerp(ca[0], ca[1], ca[2], cb[0], cb[1], cb[2], static_cast<float>(1.0 - ratio_a), &r, &g, &bl);
    char buf[8];
    std::snprintf(buf, sizeof(buf), "#%02X%02X%02X", r, g, bl);
    return buf;
}

// sample_gradient_ramp() of FilamentBitmapUtils.cpp
std::vector<std::string> sample_gradient_ramp(const std::string& first, const std::string& second, const GradientCurve& curve, const int steps)
{
    std::vector<std::string> ramp;
    if (steps <= 0 || curve.points.size() < 2) {
        return ramp;
    }
    ramp.reserve(std::size_t(steps));
    for (int i = 0; i < steps; ++i) {
        const double t = steps > 1 ? (i + 0.5) / steps : 0.5;
        const double r1 = sample_gradient_curve(curve, t);
        ramp.push_back(blend_weighted({first, second}, {r1, 1.0 - r1}));
    }
    return ramp;
}

// The curve the dialog's preview samples: the custom one, or the straight line
// gradient_direction gives.
GradientCurve curve_of(const MixedFilament& mix)
{
    GradientCurve curve;
    if (!mix.gradient_curve.empty()) {
        for (const GradientPoint& point : mix.gradient_curve) {
            curve.points.push_back({point.x, point.y, point.m_in, point.m_out});
        }
        return curve;
    }
    const double start = mix.gradient_direction == 0 ? kGradientMaxRatio : kGradientMinRatio;
    const double end = mix.gradient_direction == 0 ? kGradientMinRatio : kGradientMaxRatio;
    curve.points = {{0.0, start, NAN, NAN}, {1.0, end, NAN, NAN}};
    return curve;
}

// mixed_gradient_curve() of FilamentBitmapUtils.cpp: the curve a gradient slot
// is sampled with, as the slicer resolves it (ToolOrdering): a custom curve,
// else a straight line between gradient_range's ends, else 0.10 to 0.90.
GradientCurve slot_curve(const DynamicPrintConfig& cfg, const std::size_t slot)
{
    const auto* curve_opt = cfg.option<ConfigOptionStrings>("filament_mixed_gradient_curve");
    if (curve_opt != nullptr && slot < curve_opt->values.size() && !curve_opt->values[slot].empty()) {
        GradientCurve custom = parse_gradient_curve(curve_opt->values[slot]);
        if (custom.points.size() >= 2) {
            return custom;
        }
    }
    double start = kGradientMinRatio;
    double end = kGradientMaxRatio;
    const auto* range_opt = cfg.option<ConfigOptionStrings>("filament_mixed_gradient_range");
    if (range_opt != nullptr && slot < range_opt->values.size() && !range_opt->values[slot].empty()) {
        CNumericLocalesSetter c_locale_setter;
        float v0 = 0;
        float v1 = 0;
        if (std::sscanf(range_opt->values[slot].c_str(), "%f,%f", &v0, &v1) == 2 && v0 > 0 && v0 < 1.0 && v1 > 0 && v1 < 1.0) {
            start = v0;
            end = v1;
        }
    }
    GradientCurve curve;
    curve.points = {{0.0, start, NAN, NAN}, {1.0, end, NAN, NAN}};
    return curve;
}

// The swatches of the sidebar and the dialog are sampled at this many steps
// (the dialog's 80 pixels of preview).
constexpr int ramp_steps = 80;

// mixed_gradient_ramp() of FilamentBitmapUtils.cpp: only two-component
// gradients fade; anything else shows its plain blend.
std::vector<std::string> slot_ramp(const DynamicPrintConfig& cfg, const std::size_t slot)
{
    const auto* is_mixed_opt = cfg.option<ConfigOptionBools>("filament_is_mixed");
    const auto* grad_opt = cfg.option<ConfigOptionBools>("filament_mixed_gradient");
    const auto* comp_opt = cfg.option<ConfigOptionStrings>("filament_mixed_components");
    const auto* colour_opt = cfg.option<ConfigOptionStrings>("filament_colour");
    if (is_mixed_opt == nullptr || grad_opt == nullptr || comp_opt == nullptr || colour_opt == nullptr) {
        return {};
    }
    if (slot >= is_mixed_opt->values.size() || !is_mixed_opt->values[slot] || slot >= grad_opt->values.size() || !grad_opt->values[slot] ||
        slot >= comp_opt->values.size()) {
        return {};
    }
    const std::vector<unsigned int> comp_ids = parse_mixed_components(comp_opt->values[slot]);
    if (comp_ids.size() != 2) {
        return {};
    }
    const auto component_colour = [&colour_opt](const unsigned int id) {
        return id >= 1 && id <= colour_opt->values.size() ? colour_opt->values[id - 1] : std::string("#D9D9D9");
    };
    return sample_gradient_ramp(component_colour(comp_ids[0]), component_colour(comp_ids[1]), slot_curve(cfg, slot), ramp_steps);
}

template<typename Option, typename Value> Option* grown(DynamicPrintConfig& config, const char* key, const std::size_t slot, const Value& fill)
{
    // The gradient keys may be missing from an older project's config.
    if (config.option(key) == nullptr) {
        config.set_key_value(key, new Option({fill}));
    }
    auto* option = config.option<Option>(key);
    while (option->values.size() <= slot) {
        option->values.push_back(fill);
    }
    return option;
}

// serialize_mixed_gradient_curve_if_custom() of Plater.cpp: the curve is stored
// only when it is not the straight line the direction implies, so a project with
// the default shape keeps the two-field format.
std::string serialize_curve_if_custom(const MixedFilament& mix)
{
    if (!(mix.components.size() == 2 && !mix.gradient_curve.empty())) {
        return {};
    }
    const double y0 = mix.gradient_direction == 0 ? kGradientMaxRatio : kGradientMinRatio;
    const double y1 = mix.gradient_direction == 0 ? kGradientMinRatio : kGradientMaxRatio;
    const double eps = 1e-4;
    if (mix.gradient_curve.size() == 2) {
        const GradientPoint& a0 = mix.gradient_curve[0];
        const GradientPoint& a1 = mix.gradient_curve[1];
        // Default curve also requires no tangent overrides; any finite tangent
        // means the user bent the segment, so we must serialize it.
        const bool is_default = std::abs(a0.x - 0.0) < eps && std::abs(a1.x - 1.0) < eps && std::abs(a0.y - y0) < eps &&
                                std::abs(a1.y - y1) < eps && !std::isfinite(a0.m_in) && !std::isfinite(a0.m_out) && !std::isfinite(a1.m_in) &&
                                !std::isfinite(a1.m_out);
        if (is_default) {
            return {};
        }
    }
    return serialize_gradient_curve(curve_of(mix));
}

}  // namespace

PhysicalFilaments physical_filaments(const PresetBundle& bundle)
{
    PhysicalFilaments physical;
    const DynamicPrintConfig& project_config = bundle.project_config;
    const auto* colours_opt = project_config.option<ConfigOptionStrings>("filament_colour");
    for (const std::size_t slot : bundle.physical_filament_config_indices()) {
        physical.slots.push_back(slot);
        physical.colors.push_back(colours_opt != nullptr && slot < colours_opt->values.size() ? colours_opt->values[slot] : missing_component_colour);
        const Preset* preset = slot < bundle.filament_presets.size() ? bundle.filaments.find_preset(bundle.filament_presets[slot]) : nullptr;
        // The combo box's value: the preset's name as the sidebar shows it.
        physical.names.push_back(preset != nullptr ? preset->label(false) : "Filament " + std::to_string(physical.slots.size()));
        std::string type;
        if (preset != nullptr) {
            // get_filament_type() is not const; the bundle's preset stays as it is.
            DynamicPrintConfig config = preset->config;
            std::string display_type;
            type = config.get_filament_type(display_type);
        }
        physical.types.push_back(type.empty() ? "PLA" : type);
    }
    return physical;
}

std::vector<std::size_t> mixed_slots(const DynamicPrintConfig& project_config)
{
    std::vector<std::size_t> indices;
    const auto* opt = project_config.option<ConfigOptionBools>("filament_is_mixed");
    if (opt == nullptr) {
        return indices;
    }
    for (std::size_t i = 0; i < opt->values.size(); ++i) {
        if (opt->values[i]) {
            indices.push_back(i);
        }
    }
    return indices;
}

MixedFilament read_mixed_filament(const DynamicPrintConfig& project_config, const std::size_t slot)
{
    MixedFilament existing;
    const auto* components_opt = project_config.option<ConfigOptionStrings>("filament_mixed_components");
    const auto* ratios_opt = project_config.option<ConfigOptionStrings>("filament_mixed_sublayer_ratios");
    if (components_opt != nullptr && slot < components_opt->values.size()) {
        for (const unsigned int component : parse_mixed_components(components_opt->values[slot])) {
            existing.components.push_back(int(component));
        }
    }
    if (ratios_opt != nullptr && slot < ratios_opt->values.size()) {
        CNumericLocalesSetter c_locale_setter;
        std::istringstream iss(ratios_opt->values[slot]);
        std::string tok;
        while (std::getline(iss, tok, ',')) {
            float v = 0;
            if (std::sscanf(tok.c_str(), "%f", &v) == 1) {
                existing.ratios.push_back(int(v * 100 + 0.5f));
            }
        }
    }
    if (existing.components.size() < 2) {
        existing.components = {1, 2};
        existing.ratios = {50, 50};
    } else if (existing.ratios.size() != existing.components.size()) {
        // "resetting to even distribution"
        const int n = int(existing.components.size());
        existing.ratios.assign(std::size_t(n), 100 / n);
        existing.ratios[0] += 100 - (100 / n) * n;
    }

    const auto* grad_opt = project_config.option<ConfigOptionBools>("filament_mixed_gradient");
    if (grad_opt != nullptr && slot < grad_opt->values.size()) {
        existing.gradient = grad_opt->values[slot];
    }
    const auto* grad_range_opt = project_config.option<ConfigOptionStrings>("filament_mixed_gradient_range");
    if (existing.gradient && grad_range_opt != nullptr && slot < grad_range_opt->values.size()) {
        CNumericLocalesSetter c_locale_setter;
        float v0 = 0;
        float v1 = 0;
        if (std::sscanf(grad_range_opt->values[slot].c_str(), "%f,%f", &v0, &v1) == 2) {
            existing.gradient_direction = v0 > v1 ? 0 : 1;
        }
    }
    const auto* grad_curve_opt = project_config.option<ConfigOptionStrings>("filament_mixed_gradient_curve");
    if (existing.gradient && grad_curve_opt != nullptr && slot < grad_curve_opt->values.size()) {
        for (const GradientAnchor& anchor : parse_gradient_curve(grad_curve_opt->values[slot]).points) {
            existing.gradient_curve.push_back({anchor.x, anchor.y, anchor.m_in, anchor.m_out});
        }
    }
    const auto* per_part_opt = project_config.option<ConfigOptionBools>("filament_mixed_gradient_per_part");
    if (existing.gradient && per_part_opt != nullptr && slot < per_part_opt->values.size()) {
        existing.per_part_gradient = per_part_opt->values[slot];
    }
    return existing;
}

void write_mixed_filament(DynamicPrintConfig& project_config, const std::size_t slot, const MixedFilament& mix,
                          const std::vector<std::string>& physical_colors)
{
    std::vector<unsigned int> components;
    for (const int component : mix.components) {
        components.push_back(unsigned(component));
    }
    grown<ConfigOptionBools>(project_config, "filament_is_mixed", slot, false)->values[slot] = true;
    grown<ConfigOptionStrings>(project_config, "filament_mixed_components", slot, std::string())->values[slot] = format_mixed_components(components);
    grown<ConfigOptionStrings>(project_config, "filament_mixed_sublayer_ratios", slot, std::string())->values[slot] = format_mixed_ratios(mix.ratios);
    grown<ConfigOptionBools>(project_config, "filament_mixed_gradient", slot, false)->values[slot] = mix.gradient;
    // Only a two-colour gradient has a range: its first component's share at the bottom and the top.
    grown<ConfigOptionStrings>(project_config, "filament_mixed_gradient_range", slot, std::string())->values[slot] =
        mix.gradient && mix.components.size() == 2 ? (mix.gradient_direction == 0 ? "0.9000,0.1000" : "0.1000,0.9000") : "";
    grown<ConfigOptionStrings>(project_config, "filament_mixed_gradient_curve", slot, std::string())->values[slot] = serialize_curve_if_custom(mix);
    grown<ConfigOptionBools>(project_config, "filament_mixed_gradient_per_part", slot, false)->values[slot] = mix.gradient && mix.per_part_gradient;

    const std::string blended = blend_mixed_color(mix.components, mix.ratios, physical_colors);
    auto* colours_opt = project_config.option<ConfigOptionStrings>("filament_colour");
    if (colours_opt != nullptr && slot < colours_opt->values.size()) {
        colours_opt->values[slot] = blended;
    }
    auto* multi_colour_opt = project_config.option<ConfigOptionStrings>("filament_multi_colour");
    if (multi_colour_opt != nullptr && slot < multi_colour_opt->values.size()) {
        multi_colour_opt->values[slot] = blended;
    }
}

std::string blend_mixed_color(const std::vector<int>& components, const std::vector<int>& ratios, const std::vector<std::string>& physical_colors)
{
    std::vector<std::string> hex_colors;
    hex_colors.reserve(components.size());
    for (const int id : components) {
        hex_colors.push_back(id >= 1 && std::size_t(id) <= physical_colors.size() ? physical_colors[std::size_t(id) - 1] : missing_component_colour);
    }
    return blend_color_multi(hex_colors, ratios);
}

std::vector<MixedFilamentSlot> describe_mixed_filaments(const PresetBundle& bundle)
{
    std::vector<MixedFilamentSlot> slots;
    const DynamicPrintConfig& project_config = bundle.project_config;
    const auto* is_mixed_opt = project_config.option<ConfigOptionBools>("filament_is_mixed");
    const auto* components_opt = project_config.option<ConfigOptionStrings>("filament_mixed_components");
    if (is_mixed_opt == nullptr || components_opt == nullptr) {
        return slots;
    }
    const PhysicalFilaments physical = physical_filaments(bundle);
    // Sidebar::update_mixed_filament_list(): components deleted or of another type.
    std::set<std::size_t> broken;
    for (const std::size_t slot : check_mixed_filament_integrity(is_mixed_opt->values, components_opt->values, physical.slots.size())) {
        broken.insert(slot);
    }
    for (const std::size_t slot : check_mixed_filament_type_consistency(is_mixed_opt->values, components_opt->values, physical.types)) {
        broken.insert(slot);
    }
    for (const std::size_t slot : mixed_slots(project_config)) {
        MixedFilamentSlot& described = slots.emplace_back();
        described.slot = slot;
        described.mix = read_mixed_filament(project_config, slot);
        described.broken = broken.count(slot) > 0;
        described.ramp = slot_ramp(project_config, slot);
    }
    return slots;
}

bool valid_mix(const MixedFilament& mix, const std::size_t physical)
{
    if (mix.components.size() < 2 || mix.components.size() > 3 || mix.ratios.size() != mix.components.size()) {
        return false;
    }
    for (const int component : mix.components) {
        if (component < 1 || std::size_t(component) > physical) {
            return false;
        }
    }
    int sum = 0;
    for (const int ratio : mix.ratios) {
        sum += ratio;
    }
    return sum > 0;
}

MixedFilamentPreview preview_mixed_filament(const PresetBundle& bundle, const MixedFilament& mix)
{
    MixedFilamentPreview preview;
    preview.status = SceneStatus::success;
    const PhysicalFilaments physical = physical_filaments(bundle);
    const std::size_t n = mix.components.size();

    // create_preview_panel(): a two-colour gradient shows its ramp, anything else its blend.
    const auto colour_of = [&physical](const int id) {
        return id >= 1 && std::size_t(id) <= physical.colors.size() ? physical.colors[std::size_t(id) - 1] : std::string(missing_component_colour);
    };
    std::vector<std::string> colors;
    std::vector<double> weights;
    for (std::size_t i = 0; i < n; ++i) {
        colors.push_back(colour_of(mix.components[i]));
        weights.push_back(i < mix.ratios.size() ? mix.ratios[i] / 100.0 : 0.0);
    }
    preview.color = n == 0 ? std::string() : blend_weighted(colors, weights);
    if (mix.gradient && n == 2) {
        preview.ramp = sample_gradient_ramp(colors[0], colors[1], curve_of(mix), ramp_steps);
    }

    // update_ok_button_state()
    std::map<std::string, std::vector<int>> type_groups;
    for (const int component : mix.components) {
        if (component < 1 || std::size_t(component) > physical.types.size()) {
            continue;
        }
        type_groups[physical.types[std::size_t(component) - 1]].push_back(component);
    }
    if (n >= 2 && type_groups.size() > 1) {
        for (const auto& [type, slots] : type_groups) {
            preview.mismatched_types.push_back(type);
            preview.mismatched_slots.push_back(slots);
        }
    }
    preview.has_unselected = std::any_of(mix.components.begin(), mix.components.end(), [](const int component) { return component == 0; });

    // rebuild_recommendation_items(): same-type pairs, or triples with each
    // filament taking the half in turn; support filaments ("-S") left out.
    constexpr int max_recommendations = 100;
    std::map<std::string, std::vector<std::size_t>> groups;
    for (std::size_t i = 0; i < physical.types.size(); ++i) {
        const std::string& t = physical.types[i];
        if (t.size() >= 2 && t.compare(t.size() - 2, 2, "-S") == 0) {
            continue;
        }
        groups[t].push_back(i);
    }
    int count = 0;
    const auto recommend = [&](const std::vector<std::size_t>& indices, const std::vector<int>& ratios) {
        MixedFilamentRecommendation& recommendation = preview.recommendations.emplace_back();
        std::vector<std::string> component_colors;
        std::vector<double> component_weights;
        for (std::size_t k = 0; k < indices.size(); ++k) {
            recommendation.components.push_back(int(indices[k] + 1));
            component_colors.push_back(physical.colors[indices[k]]);
            component_weights.push_back(ratios[k] / 100.0);
            recommendation.names += (k == 0 ? "" : " + ") + physical.names[indices[k]];
        }
        recommendation.ratios = ratios;
        // A pair is blended as blend_colors() does, a triple as blend_n_colors().
        recommendation.color = indices.size() == 2 ? blend_two(component_colors[0], component_colors[1], 0.5)
                                                   : blend_weighted(component_colors, component_weights);
        ++count;
    };
    if (n >= 3) {
        for (const auto& [type, indices] : groups) {
            const std::size_t g = indices.size();
            for (std::size_t ai = 0; ai < g && count < max_recommendations; ++ai) {
                for (std::size_t bi = ai + 1; bi < g && count < max_recommendations; ++bi) {
                    for (std::size_t ci = bi + 1; ci < g && count < max_recommendations; ++ci) {
                        const std::size_t idx[3] = {indices[ai], indices[bi], indices[ci]};
                        // 3 variants: each filament takes the 50% role in turn
                        for (int dominant = 0; dominant < 3 && count < max_recommendations; ++dominant) {
                            recommend({idx[(dominant + 1) % 3], idx[(dominant + 2) % 3], idx[dominant]}, {25, 25, 50});
                        }
                    }
                }
            }
        }
    } else {
        for (const auto& [type, indices] : groups) {
            const std::size_t g = indices.size();
            for (std::size_t ai = 0; ai < g && count < max_recommendations; ++ai) {
                for (std::size_t bi = ai + 1; bi < g && count < max_recommendations; ++bi) {
                    recommend({indices[ai], indices[bi]}, {50, 50});
                }
            }
        }
    }
    return preview;
}

}  // namespace orcinus::orca::detail
