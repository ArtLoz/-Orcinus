package app.orcinus.shadow.slicing.service;

/** PlateDescriptionOutcome flattened; a non-null error means failure. Points are x, y pairs. */
parcelable PlateDescriptionParcel {
    @nullable String error;
    @nullable double[] printableArea;
    double printableHeight;
    @nullable double[] plateTriangles;
    @nullable double[] excludeTriangles;
    @nullable double[] thinGridLines;
    @nullable double[] boldGridLines;
    @nullable String bedModel;
    @nullable String bedTexture;
    /** Red, green, blue, alpha. */
    @nullable float[] filamentColor;
    /** BuildVolumeShape name, and the circle of a circular bed: x, y, radius. */
    @nullable String buildVolumeShape;
    @nullable double[] circle;
    /** The mesh of the printer's hotend, the preview's tool marker. */
    @nullable String hotendModel;
    /** The bed is drawn grey for want of a model (Bed3D::render_default()). */
    boolean defaultBed;
    /** A Bambu Lab plate shows the pictures of its plate type, each its BedLogoKind name, plate type, rectangle (x, y, width, height) and PNG. */
    boolean bedTypeLogo;
    @nullable String[] logoKinds;
    @nullable String[] logoBedTypes;
    @nullable double[] logoRects;
    @nullable String[] logoTextures;
    /** The IDEX/IQEX zones: each one's mode, ImexZoneKind name and corner count; the corners, x and y; and the ImexVizTheme name. */
    @nullable String[] imexZoneModes;
    @nullable String[] imexZoneKinds;
    @nullable int[] imexZoneCounts;
    @nullable double[] imexZoneTriangles;
    @nullable String imexTheme;
    /**
     * The IDEX/IQEX marker plans: each one's mode, primary head, box (four values) and
     * carriage count; every carriage's head and six values.
     */
    @nullable String[] imexMarkerModes;
    @nullable int[] imexMarkerPrimaryHeads;
    @nullable double[] imexMarkerBoxes;
    @nullable int[] imexMarkerCounts;
    @nullable int[] imexMarkerHeads;
    @nullable double[] imexMarkerCarriages;
    /** The IDEX/IQEX ghost heads: each one's mode, head and transform (16 values, column-major). */
    @nullable String[] imexGhostModes;
    @nullable int[] imexGhostHeads;
    @nullable double[] imexGhostTransforms;
    /**
     * The collision volumes: each one's extruder, z range (two values) and the
     * corner counts of its outline, cap, ribbon and owner border; the corners,
     * x and y; and every extruder's border colour, r, g, b, a.
     */
    @nullable int[] exclusionVolumeExtruders;
    @nullable double[] exclusionVolumeRanges;
    @nullable int[] exclusionVolumeCounts;
    @nullable double[] exclusionVolumePoints;
    @nullable float[] exclusionColors;
    /** PartPlate::belt_open_y(). */
    boolean beltOpenY;
    /** build_plate_tilt_up_direction() of a tilted plate, x, y, z; null for a level one. */
    @nullable double[] gravityUp;
}
