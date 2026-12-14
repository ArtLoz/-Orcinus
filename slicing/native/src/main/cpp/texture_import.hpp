#pragma once

// TextureImportDialog of OrcaSlicer 2.5: a model file whose reader kept a
// textured mesh (Model::texture_mesh: an OBJ file with a texture, vertex or
// material colours, or a GLB, GLTF or FBX file) asks how its colours become
// filaments before Plater::priv::load_files() loads it.

#include <string>

#include "libslic3r/Model.hpp"
#include "orca_engine_adapter.hpp"
#include "settings_dialogs.hpp"

namespace orcinus::orca::detail {

// The load stops for the dialog, which opens on this; the file's textured
// mesh is kept for the dialog's computations and for its answer.
struct TexturePending {
    TextureImportQuestion question;
};

// The part of Plater::priv::load_files() that runs the dialog
// (run_textured_mesh_import_dialog() and apply_textured_mesh_import_result())
// for model as load_files() read the file at path: a model with an
// importable texture throws TexturePending while choice has no answer, and
// otherwise is painted as the dialog's OK left it, or loads without colours.
// The question's meshes are written into files whose names start with
// output_prefix.
void import_texture(Slic3r::Model& model, const std::string& path, const TextureImportChoice& choice, const std::string& output_prefix,
                    SettingsDialogs& dialogs);

}  // namespace orcinus::orca::detail
