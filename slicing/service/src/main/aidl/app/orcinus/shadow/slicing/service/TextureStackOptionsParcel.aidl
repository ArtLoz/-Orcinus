package app.orcinus.shadow.slicing.service;

/** TextureStackOptions: the stack's Result options, its pipeline and where the panel was left. */
parcelable TextureStackOptionsParcel {
    boolean displaceBorder = true;
    boolean smoothEnabled;
    double smoothStrength = 0.3;
    int smoothIterations = 2;
    boolean smoothSkipBorder = true;
    boolean pipelineV2 = true;
    int panelMode;
    int activeSlot;
    boolean colorMix = true;
    int colorMixCount = 8;
    int colorDespeckle = 2;
}
