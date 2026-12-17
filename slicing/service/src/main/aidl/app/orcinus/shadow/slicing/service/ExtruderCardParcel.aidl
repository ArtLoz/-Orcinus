package app.orcinus.shadow.slicing.service;

/** ExtruderCard; its flow types as values and labels side by side. */
parcelable ExtruderCardParcel {
    int extruder;
    @nullable String title;
    @nullable String[] diameters;
    @nullable String diameter;
    @nullable int[] flowTypes;
    @nullable String[] flowLabels;
    int flowType;
    boolean flowShown;
    int ams4;
    int ams1;
}
