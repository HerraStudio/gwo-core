package com.sgr792.gwo.client.render.context;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public final class RenderMarkerIndex {
    public static final RenderMarkerIndex EMPTY = new RenderMarkerIndex(BoneIndexTable.EMPTY, Map.of());

    private final BoneIndexTable boneIndex;
    private final Map<String, Integer> markerIndices;

    private RenderMarkerIndex(BoneIndexTable boneIndex, Map<String, Integer> markerIndices) {
        this.boneIndex = boneIndex == null ? BoneIndexTable.EMPTY : boneIndex;
        this.markerIndices = markerIndices == null ? Map.of() : markerIndices;
    }

    public static RenderMarkerIndex from(BoneIndexTable boneIndex) {
        if (boneIndex == null || boneIndex.empty()) {
            return EMPTY;
        }
        Map<String, Integer> markers = new LinkedHashMap<>();
        putMarker(markers, boneIndex, boneIndex.tagFlashIndex());
        putMarker(markers, boneIndex, boneIndex.tagBrassIndex());
        putMarker(markers, boneIndex, boneIndex.tagCameraIndex());
        putMarker(markers, boneIndex, boneIndex.tagViewIndex());
        putMarkers(markers, boneIndex, boneIndex.markerIndices());
        putMarkers(markers, boneIndex, boneIndex.attachmentIndices());
        putMarkers(markers, boneIndex, boneIndex.lensGlassIndices());
        putMarkers(markers, boneIndex, boneIndex.translucentIndices());
        putMarkers(markers, boneIndex, boneIndex.ammoIndices());
        return markers.isEmpty() ? new RenderMarkerIndex(boneIndex, Map.of())
                : new RenderMarkerIndex(boneIndex, Map.copyOf(markers));
    }

    private static void putMarkers(Map<String, Integer> markers, BoneIndexTable boneIndex, int[] indices) {
        for (int index : indices) {
            putMarker(markers, boneIndex, index);
        }
    }

    private static void putMarker(Map<String, Integer> markers, BoneIndexTable boneIndex, int index) {
        if (markers == null || boneIndex == null || index < 0) return;
        String name = boneIndex.name(index);
        if (name == null || name.isBlank()) return;
        markers.put(name, index);
        markers.put(normalize(name), index);
    }

    public BoneIndexTable boneIndex() {
        return boneIndex;
    }

    public boolean has(String markerName) {
        return indexOf(markerName) >= 0;
    }

    public int indexOf(String markerName) {
        if (markerName == null || markerName.isBlank()) return -1;
        Integer index = markerIndices.get(markerName);
        if (index != null) return index;
        return markerIndices.getOrDefault(normalize(markerName), -1);
    }

    public Map<String, Integer> markers() {
        return markerIndices;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
