package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.MixedFilamentParcel;

/** MixedFilamentSlot */
parcelable MixedFilamentSlotParcel {
    int slot;
    @nullable MixedFilamentParcel mix;
    boolean broken;
    @nullable String[] ramp;
}
