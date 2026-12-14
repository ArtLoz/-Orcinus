package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureLayerSettingsParcel;

/** TextureLayerState: a layer, its height map's file (null for none), and whether it is painted and has colours. */
parcelable TextureLayerStateParcel {
    TextureLayerSettingsParcel settings;
    @nullable String image;
    boolean painted;
    boolean hasColor;
}
