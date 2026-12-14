package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.MixedFilamentRecommendationParcel;

/** MixedFilamentPreview; mismatched holds the components of each type, the type in names. */
parcelable MixedFilamentPreviewParcel {
    @nullable String color;
    @nullable String[] ramp;
    boolean hasUnselected;
    @nullable MixedFilamentRecommendationParcel[] mismatched;
    @nullable MixedFilamentRecommendationParcel[] recommendations;
}
