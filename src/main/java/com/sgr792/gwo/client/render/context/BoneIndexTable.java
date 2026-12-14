package com.sgr792.gwo.client.render.context;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class BoneIndexTable {
    public static final BoneIndexTable EMPTY = new BoneIndexTable(List.of());
    private final List<String> names;
    private final Map<String, Integer> indices;
    private final int tagFlashIndex;
    private final int tagBrassIndex;
    private final int tagCameraIndex;
    private final int tagViewIndex;
    private final int tagAlignGunIndex;
    private final int tagWeaponFocusIndex;
    private final int[] attachmentIndices;
    private final int[] markerIndices;
    private final int[] lensGlassIndices;
    private final int[] translucentIndices;
    private final int[] ammoIndices;
    private final boolean[] attachmentFlags;
    private final boolean[] lensGlassFlags;
    private final boolean[] translucentFlags;
    private final boolean[] ammoFlags;

    private BoneIndexTable(List<String> names) {
        this.names = List.copyOf(names);
        this.indices = new HashMap<>();
        for (int i = 0; i < this.names.size(); i++) {
            String name = this.names.get(i);
            if (name != null && !name.isBlank()) {
                this.indices.putIfAbsent(name, i);
            }
        }
        this.tagFlashIndex = indexOf("tag_flash");
        this.tagBrassIndex = indexOf("tag_brass");
        this.tagCameraIndex = indexOf("tag_camera");
        this.tagViewIndex = indexOf("tag_view");
        this.tagAlignGunIndex = indexOf("tag_align_gun");
        this.tagWeaponFocusIndex = indexOf("tag_weapon_focus");
        this.attachmentIndices = collectIndices(name -> name.startsWith("tag_") && name.endsWith("_attach"));
        this.markerIndices = collectIndices(name -> name.startsWith("tag_"));
        this.lensGlassIndices = collectIndices(name -> name.startsWith("lens_glass"));
        this.translucentIndices = collectIndices(name -> name.startsWith("translucentModel"));
        this.ammoIndices = collectIndices(name -> name.startsWith("j_ammo_"));
        this.attachmentFlags = flags(attachmentIndices);
        this.lensGlassFlags = flags(lensGlassIndices);
        this.translucentFlags = flags(translucentIndices);
        this.ammoFlags = flags(ammoIndices);
    }

    public static BoneIndexTable from(Iterable<String> names) {
        if (names == null) return EMPTY;
        List<String> resolved = new ArrayList<>();
        for (String name : names) {
            if (name != null && !name.isBlank()) {
                resolved.add(name);
            }
        }
        return resolved.isEmpty() ? EMPTY : new BoneIndexTable(resolved);
    }

    public int indexOf(String name) {
        if (name == null || name.isBlank()) return -1;
        return indices.getOrDefault(name, -1);
    }

    public boolean contains(String name) {
        return indexOf(name) >= 0;
    }

    public String name(int index) {
        return index >= 0 && index < names.size() ? names.get(index) : null;
    }

    public List<String> names() {
        return names;
    }

    public int tagFlashIndex() {
        return tagFlashIndex;
    }

    public int tagBrassIndex() {
        return tagBrassIndex;
    }

    public int tagCameraIndex() {
        return tagCameraIndex;
    }

    public int tagViewIndex() {
        return tagViewIndex;
    }

    public int tagAlignGunIndex() {
        return tagAlignGunIndex;
    }

    public int tagWeaponFocusIndex() {
        return tagWeaponFocusIndex;
    }

    public int[] attachmentIndices() {
        return attachmentIndices.clone();
    }

    public int[] markerIndices() {
        return markerIndices.clone();
    }

    public int[] lensGlassIndices() {
        return lensGlassIndices.clone();
    }

    public int[] translucentIndices() {
        return translucentIndices.clone();
    }

    public int[] ammoIndices() {
        return ammoIndices.clone();
    }

    public boolean attachment(int index) {
        return flagged(attachmentFlags, index);
    }

    public boolean lensGlass(int index) {
        return flagged(lensGlassFlags, index);
    }

    public boolean translucent(int index) {
        return flagged(translucentFlags, index);
    }

    public boolean ammo(int index) {
        return flagged(ammoFlags, index);
    }

    public int size() {
        return names.size();
    }

    public boolean empty() {
        return names.isEmpty();
    }

    private int[] collectIndices(Predicate<String> predicate) {
        List<Integer> matched = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            if (name != null && predicate.test(name)) {
                matched.add(i);
            }
        }
        int[] result = new int[matched.size()];
        for (int i = 0; i < matched.size(); i++) {
            result[i] = matched.get(i);
        }
        return result;
    }

    private boolean[] flags(int[] roleIndices) {
        boolean[] flags = new boolean[names.size()];
        for (int index : roleIndices) {
            if (index >= 0 && index < flags.length) {
                flags[index] = true;
            }
        }
        return flags;
    }

    private static boolean flagged(boolean[] flags, int index) {
        return index >= 0 && index < flags.length && flags[index];
    }
}
