package app.orcinus.shadow.slicing.service;

/** TextureDisplacementPreviewOutcome flattened: an error, a cancel, or a mesh file per volume. */
parcelable TextureDisplacementPreviewParcel {
    @nullable String error;
    boolean cancelled;
    @nullable String[] meshes;
    @nullable int[] volumes;
}
