package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.SettingsDialogParcel;
import app.orcinus.shadow.slicing.service.TextureLayerStateParcel;
import app.orcinus.shadow.slicing.service.TextureStackOptionsParcel;

/** TextureDisplacementOutcome flattened; a non-null error means failure. */
parcelable TextureDisplacementStateParcel {
    @nullable String error;
    @nullable TextureLayerStateParcel[] layers;
    double refineMm;
    int budgetK = -1;
    double recommendedRefineMm;
    int recommendedBudgetK;
    int baseTriangles;
    /** The painted facets of the object's own mesh and of each part, written anew by an edit. */
    @nullable String facets;
    @nullable String[] partFacets;
    @nullable TextureStackOptionsParcel options;
    double meanEdgeMm;
    double paintedAreaMm2;
    boolean hasModelUv;
    @nullable SettingsDialogParcel[] notices;
    boolean colors;
    int printableColors;
    int colorFilaments;
    int maxMixes = 1;
    int ownerVolume;
    double handleHalf = 1.0;
}
