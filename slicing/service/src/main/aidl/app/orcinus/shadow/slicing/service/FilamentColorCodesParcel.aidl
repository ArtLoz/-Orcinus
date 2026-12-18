package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.FilamentColorCodeParcel;

/** FilamentColorCodesOutcome flattened; a non-null error means failure. */
parcelable FilamentColorCodesParcel {
    @nullable String error;
    @nullable String filamentType;
    boolean official;
    @nullable String[] currentColors;
    @nullable String currentType;
    @nullable FilamentColorCodeParcel[] codes;
    int currentCode;
}
