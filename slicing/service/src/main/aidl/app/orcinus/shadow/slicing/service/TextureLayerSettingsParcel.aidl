package app.orcinus.shadow.slicing.service;

/** TextureLayerSettings: tileMethod, projection and blend are the TextureTileMethod's, TextureProjection's and TextureBlend's names. */
parcelable TextureLayerSettingsParcel {
    int slot;
    String name;
    double depth;
    double tileSize;
    double rotation;
    double midlevel;
    double smoothing;
    boolean edgeFade;
    double edgeFadeAmount;
    boolean invert;
    boolean tile;
    String tileMethod;
    String projection;
    String blend;
    boolean viewProjective;
    boolean color;
    double offsetU;
    double offsetV;
}
