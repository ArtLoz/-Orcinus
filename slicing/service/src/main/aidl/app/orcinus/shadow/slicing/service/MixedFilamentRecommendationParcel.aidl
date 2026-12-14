package app.orcinus.shadow.slicing.service;

/** MixedFilamentRecommendation, or a group of mismatched components (type in names). */
parcelable MixedFilamentRecommendationParcel {
    @nullable int[] components;
    @nullable int[] ratios;
    @nullable String color;
    @nullable String names;
}
