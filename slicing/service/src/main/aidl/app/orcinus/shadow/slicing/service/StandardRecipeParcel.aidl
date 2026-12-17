package app.orcinus.shadow.slicing.service;

/** StandardRecipe; matchedColor is null for a colour without one. */
parcelable StandardRecipeParcel {
    @nullable String matchedColor;
    @nullable String[] colors;
    @nullable int[] ratios;
}
