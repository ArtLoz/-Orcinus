package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureFilamentParcel;

/** TextureImportQuestion: what TextureImportDialog opens on. */
parcelable TextureImportQuestionParcel {
    TextureFilamentParcel[] filaments;
    String defaultPreset;
    @nullable String originalMesh;
    @nullable String originalColors;
    @nullable String originalTexture;
}
