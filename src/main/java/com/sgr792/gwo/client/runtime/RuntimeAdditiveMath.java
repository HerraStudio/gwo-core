package com.sgr792.gwo.client.runtime;

final class RuntimeAdditiveMath {
    private RuntimeAdditiveMath() {
    }

    static float component(float current, float reference, float overlay, float weight) {
        return current + (overlay - reference) * weight;
    }
}
