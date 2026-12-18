package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.TextureLayerSettingsParcel;
import app.orcinus.shadow.slicing.service.TextureStackOptionsParcel;

/**
 * TextureLayerEdit flattened: kind is "ADD", "REMOVE", "SWAP", "SET_TEXTURE",
 * "SET_SETTINGS", "SET_QUALITY", "SET_OPTIONS", "SELECT_WHOLE_MODEL",
 * "PROJECT_VIEW", "ADJUST_IMAGE", "MOVE" (otherSlot the place the layer
 * goes to) or "UV" (uvCommand a TextureUvCommand), with the values that edit
 * has: the camera's matrices and viewport, the frame's rectangle (null for
 * none), the image adjustment's five values, and the UV editor's island,
 * selection, gesture, vertices, value, finger's ray and seam path start.
 */
parcelable TextureLayerEditParcel {
    String kind;
    int slot = -1;
    int otherSlot = -1;
    @nullable String texture;
    @nullable TextureLayerSettingsParcel settings;
    double refineMm;
    int budgetK = -1;
    @nullable TextureStackOptionsParcel options;
    @nullable double[] viewMatrix;
    @nullable double[] projectionMatrix;
    @nullable double[] viewport;
    @nullable double[] frameRect;
    boolean capture;
    boolean visibleOnly;
    int instance;
    @nullable double[] adjust;
    @nullable String uvCommand;
    int uvIsland = -1;
    @nullable int[] uvSelection;
    double uvOffsetU;
    double uvOffsetV;
    double uvRotation;
    double uvScale = 1.0;
    @nullable int[] uvVertices;
    @nullable double[] uvVertexUvs;
    double uvValue;
    @nullable double[] uvRay;
    int uvAnchor = -1;
}
