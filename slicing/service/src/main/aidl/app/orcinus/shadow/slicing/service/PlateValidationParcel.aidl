package app.orcinus.shadow.slicing.service;

/** PlateValidation: the current plate applied to its print and validated. */
parcelable PlateValidationParcel {
    /** The error's text, null for none; its object and copy indexes, and its setting. */
    @nullable String errorText;
    int errorObject;
    int errorInstance;
    @nullable String errorOption;
    /** Every warning: its text, object and copy indexes, and setting. */
    @nullable String[] warningTexts;
    @nullable int[] warningObjects;
    @nullable int[] warningInstances;
    @nullable String[] warningOptions;
    /** The clearance outlines: each one's point count, then x and y of every point. */
    @nullable int[] clearanceCounts;
    @nullable double[] clearance;
    /** The outlines' union as triangles, x and y of every corner. */
    @nullable double[] clearanceFill;
    /** The height limits as triangles, x, y and z of every corner. */
    @nullable double[] heightFill;
    @nullable int[] sequence;
    /** The objects the print holds, by their index on the plate, and the height each stands at. */
    @nullable int[] printObjects;
    @nullable double[] printZMin;
    /** The warnings of the plate's filaments: their PlateNoticeKind names and texts. */
    @nullable String[] noticeKinds;
    @nullable String[] noticeTexts;
    /** Every copy's clearance outline about its offset: each one's point count, then x and y of every point; and its top. */
    @nullable int[] copyHullCounts;
    @nullable double[] copyHulls;
    @nullable double[] copyTops;
    /** PartPlate::has_imex_multimaterial_conflict() */
    boolean imexConflict;
    /** The collision volumes' prism height of every plate. */
    @nullable double[] exclusionHeights;
    /** The copies' parts inside the volumes as triangles, x, y and z of every corner. */
    @nullable double[] exclusionIntersections;
    /** The copies the volumes turn Colliding: their object and copy indexes. */
    @nullable int[] exclusionCollidingObjects;
    @nullable int[] exclusionCollidingInstances;
    /** Every extruder's border colour, r, g, b, a. */
    @nullable float[] exclusionColors;
}
