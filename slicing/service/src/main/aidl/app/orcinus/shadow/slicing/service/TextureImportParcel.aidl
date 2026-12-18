package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureLibraryEntryParcel;

/** TextureImportOutcome: the texture saved, or the error. */
parcelable TextureImportParcel {
    @nullable String error;
    @nullable TextureLibraryEntryParcel entry;
}
