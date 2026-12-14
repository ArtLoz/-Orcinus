package app.orcinus.shadow.slicing.service;

/**
 * TexturePaintingOutcome flattened: outcome is "PAINTED", "REPAIR_REQUIRED",
 * "CANCELLED" or "FAILED"; a painting has its colours and files.
 */
parcelable TexturePaintingParcel {
    String outcome;
    @nullable String[] clusterColors;
    @nullable String mesh;
    @nullable String colors;
}
