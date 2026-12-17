package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.ColorDecomposeResultParcel;

/** ColorDecomposition */
parcelable ColorDecompositionParcel {
    @nullable String target;
    @nullable String[] colors;
    @nullable String[] names;
    @nullable String[] types;
    @nullable boolean[] official;
    int source;
    int filamentCount;
    @nullable String preferredType;
    @nullable ColorDecomposeResultParcel[] results;
}
