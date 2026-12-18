package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureLayerSettingsParcel;
import app.orcinus.shadow.slicing.service.TextureStackOptionsParcel;

/**
 * TextureJob flattened: kind is "BAKE", "REMESH", "SUBDIVIDE",
 * "SUBDIVIDE_ADAPTIVE", "SMOOTH", "ADJUST_IMAGE", "FAST", "CHECKER",
 * "DISTORTION" or "UV_EDITOR", with the values that job has; adjust is the
 * image adjustment's five values, uvRay a finger's origin and direction.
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
    /** The layer a view or the UV editor shows, and the UV editor's pane, unwrap, finger and seam path start. */
    int slot = -1;
    boolean uvPane;
    long uvGeneration;
    @nullable double[] uvRay;
    int uvInstance;
    int uvAnchor = -1;
}
