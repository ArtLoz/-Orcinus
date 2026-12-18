package app.orcinus.shadow.slicing.service;

/** MixedFilament; the curve flattened to x, y and the two tangents of each point. */
parcelable MixedFilamentParcel {
    @nullable int[] components;
    @nullable int[] ratios;
    boolean gradient;
    int gradientDirection;
    boolean perPartGradient;
    @nullable double[] curve;
}
