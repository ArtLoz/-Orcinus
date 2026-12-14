#pragma once

// ObjColorDialog of the desktop app: an OBJ file with colours, of its vertices
// or of the materials of its MTL file, asks which filaments print them before
// Plater::priv::load_files() loads it.

#include <cassert>
#include <functional>
#include <string>
#include <vector>

// Format/OBJ.hpp counts on what Model.hpp includes before it.
#include "libslic3r/Model.hpp"
#include "orca_engine_adapter.hpp"

namespace orcinus::orca::detail {

// The load stops for the dialog, which opens on this; the file's colours are
// kept for the dialog's numbers of colours and for its answer.
struct ObjColorPending {
    ObjColorQuestion question;
};

// ObjDialogInOut and ObjImportColorFn of OrcaSlicer 2.4.2 (Format/OBJ.hpp):
// what its Model::read_from_file() gave ObjColorDialog. OrcaSlicer 2.5 sends
// a file with colours to TextureImportDialog instead and dropped both; until
// the app has that dialog, read_obj_colors() keeps the 2.4.2 one.
struct ObjDialogInOut {
    // input: colours array
    std::vector<Slic3r::RGBA> input_colors;
    bool is_single_color{false};
    // colours array output:
    std::vector<unsigned char> filament_ids;
    unsigned char first_extruder_id{1};
    bool deal_vertex_color{false};
    Slic3r::Model* model{nullptr};
    std::string lost_material_name;
};
using ObjImportColorFn = std::function<void(ObjDialogInOut& in_out)>;

// The obj_color_fun of Plater::priv::load_files() for the file at path, whose
// colours missing from it print with the first filament (filament_color, "#RRGGBB"):
// throws ObjColorPending while the dialog is not answered, and otherwise paints
// the model as the dialog's OK left it (ObjColorPanel::deal_thumbnail()), or as
// its Cancel does (cancel_paint_color()).
ObjImportColorFn obj_color_function(const std::string& path, const std::string& filament_color, const ObjColorChoice& choice);

// The OBJ branch of OrcaSlicer 2.4.2's Model::read_from_file() after
// load_obj(), for model as Model::read_from_file() read the file at path: a
// file with vertex colours, or with material colours and no texture, goes to
// obj_color_fun. The colours OrcaSlicer 2.5 keeps in model.texture_mesh for
// TextureImportDialog are dropped either way.
void read_obj_colors(const std::string& path, Slic3r::Model& model, const ObjImportColorFn& obj_color_fun);

}  // namespace orcinus::orca::detail
