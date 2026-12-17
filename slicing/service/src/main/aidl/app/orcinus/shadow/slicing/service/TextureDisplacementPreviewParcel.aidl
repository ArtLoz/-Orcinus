package app.orcinus.shadow.slicing.service;

/**
 * TextureDisplacementPreviewOutcome flattened: an error, a cancel, or a mesh
 * file per volume, a subdivision's triangles and an adjusted picture.
 */
parcelable TextureDisplacementPreviewParcel {
    @nullable String error;
    boolean cancelled;
    @nullable String[] meshes;
    @nullable int[] volumes;
    int triangles = -1;
    @nullable String image;
}
