package com.sgr792.gwo.client.render;

import java.util.Set;
import java.util.List;

public final class TransparentNodeMatcher {
    private TransparentNodeMatcher() {}

    public static boolean matches(String boneName, String meshName, List<String> nodeNames,
                                  Set<String> matchedMeshNames, boolean compiled) {
        if (meshName != null && !meshName.isBlank() && matchedMeshNames.contains(meshName)) return true;
        for (String nodeName : nodeNames) {
            if (nodeName == null || nodeName.isBlank()) continue;
            if (boneName != null && !boneName.isBlank() && boneName.equals(nodeName)) return true;
            if (!compiled && matchesPathSegment(meshName, nodeName)) return true;
        }
        return false;
    }

    public static boolean matchesPathSegment(String meshName, String nodeName) {
        if (meshName == null || meshName.isBlank() || nodeName == null || nodeName.isBlank()) return false;
        int nodeLength = nodeName.length();
        int from = 0;
        while (from <= meshName.length() - nodeLength) {
            int found = meshName.indexOf(nodeName, from);
            if (found < 0) return false;
            int end = found + nodeLength;
            boolean startsSegment = found == 0 || meshName.charAt(found - 1) == '/';
            boolean endsSegment = end == meshName.length() || meshName.charAt(end) == '/';
            if (startsSegment && endsSegment) return true;
            from = found + 1;
        }
        return false;
    }
}
