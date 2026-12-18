#include "libslic3r/Color.hpp"

#include <algorithm>

// adjust_color_for_rendering() of the desktop 3D scene (slic3r/GUI/3DScene.cpp),
// which LibVGCodeWrapper.cpp gives the preview's filament colours to. The rest
// of 3DScene.cpp draws with wxWidgets' OpenGL and is not built here, so the
// function and its two thresholds are copied as they are upstream.
namespace {

// FullyTransparentMaterialThreshold of 3DScene.cpp.
constexpr float fully_transparent_material_threshold = 0.1f;
// FULL_BLACK_THRESHOLD of 3DScene.cpp.
constexpr float full_black_threshold = 0.2f;

}  // namespace

Slic3r::ColorRGBA adjust_color_for_rendering(const Slic3r::ColorRGBA& colors)
{
    // a clear color keeps its hue, at the least opacity that still shows it
    const float alpha = std::max(colors.a(), fully_transparent_material_threshold);
    if (colors.r() < full_black_threshold && colors.g() < full_black_threshold && colors.b() < full_black_threshold) {
        // black, lifted so that the shading shows, the more the more translucent: a dark translucent
        // surface shows nothing through itself
        const float grey = full_black_threshold + 0.3f * (1.0f - alpha);
        return {grey, grey, grey, alpha};
    }
    return {colors.r(), colors.g(), colors.b(), alpha};
}
