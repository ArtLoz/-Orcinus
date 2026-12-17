package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.MixedFilamentParcel;

/** ColorDecomposeResult; its components and missing base colours as parallel arrays, mix null when none is made. */
parcelable ColorDecomposeResultParcel {
    int mode;
    @nullable String matchedColor;
    @nullable String[] componentColors;
    @nullable int[] componentRatios;
    @nullable int[] componentFilaments;
    @nullable int[] componentBases;
    int newPhysical;
    @nullable MixedFilamentParcel mix;
    @nullable int[] missingComponents;
    @nullable String[] missingColors;
    @nullable String[] missingPresets;
    @nullable int[] missingBases;
    @nullable String[] missingTypes;
}
