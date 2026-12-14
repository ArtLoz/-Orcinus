package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureLayerSettingsParcel;

/**
 * TextureLayerEdit flattened: kind is "ADD", "REMOVE", "SWAP", "SET_TEXTURE",
 * "SET_SETTINGS" or "SET_QUALITY", with the values that edit has.
 */
parcelable TextureLayerEditParcel {
    String kind;
    int slot = -1;
    int otherSlot = -1;
    @nullable String texture;
    @nullable TextureLayerSettingsParcel settings;
    double refineMm;
    int budgetK = -1;
}
