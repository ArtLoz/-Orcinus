package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.ModelLoadParcel;

/** BeltPurgeTowerOutcome flattened; a non-null error means failure. */
parcelable BeltPurgeTowerParcel {
    @nullable String error;
    /** The prisms deleted, by their indices in the plate, highest first. */
    @nullable int[] removed;
    /** The prisms made, which join the end of the plate's list. */
    @nullable ModelLoadParcel added;
    /** BeltPurgeSignature of every plate, 16 values each. */
    @nullable long[] signatures;
}
