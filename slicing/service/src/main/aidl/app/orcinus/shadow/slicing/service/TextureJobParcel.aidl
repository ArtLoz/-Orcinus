package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureLayerSettingsParcel;
import app.orcinus.shadow.slicing.service.TextureStackOptionsParcel;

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
    double subdivColorMm;
    /** The settings a bake's view shows a layer with before they are kept; null for those kept. */
    @nullable TextureLayerSettingsParcel layer;
    /** The stack's options and the quality a bake's view shows; null and false for those kept. */
    @nullable TextureStackOptionsParcel options;
    boolean hasQuality;
    double refineMm;
    int budgetK = -1;
}
