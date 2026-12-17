package app.orcinus.shadow.slicing.service;

/**
 * TextureJob flattened: kind is "BAKE", "REMESH", "SUBDIVIDE",
 * "SUBDIVIDE_ADAPTIVE", "SMOOTH" or "ADJUST_IMAGE", with the values that job
 * has; adjust is the image adjustment's five values.
 */
parcelable TextureJobParcel {
    String kind;
    double remeshEdgeMm;
    double remeshSharpDeg;
    int subdivideCount = 1;
    double subdivTargetMm;
    double subdivDetailMm;
    double subdivMinEdgeMm;
    double subdivBorderMm;
    boolean subdivFeature;
    int subdivBudgetK = 750;
    int adjustSlot = -1;
    @nullable double[] adjust;
}
