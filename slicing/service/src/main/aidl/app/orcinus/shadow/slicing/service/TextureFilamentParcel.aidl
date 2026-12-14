package app.orcinus.shadow.slicing.service;

/** TextureFilamentEntry: kind is the TextureFilamentKind's name. */
parcelable TextureFilamentParcel {
    String kind;
    int projectIndex = -1;
    String color;
    String name;
    String type;
    String presetName;
    int[] mixedComponents;
    int[] mixedRatios;
}
