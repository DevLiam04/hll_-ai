package com.atguigu.hllai.utils;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VectorDistanceUtilsTest {

    @Test
    void calculatesEuclideanDistance() {
        double distance = VectorDistanceUtils.euclideanDistance(
                new double[]{1.0, 2.0, 3.0},
                new double[]{4.0, 6.0, 3.0}
        );

        assertEquals(5.0, distance, 1e-10);
        assertEquals(5.0, VectorDistanceUtils.euclideanDistance(
                new float[]{1.0F, 2.0F, 3.0F},
                new float[]{4.0F, 6.0F, 3.0F}
        ), 1e-10);
    }

    @Test
    void calculatesCosineDistance() {
        assertEquals(1.0, VectorDistanceUtils.cosineDistance(
                new double[]{1.0, 0.0},
                new double[]{0.0, 1.0}
        ), 1e-10);

        assertEquals(0.0, VectorDistanceUtils.cosineDistance(
                new double[]{1.0, 2.0},
                new double[]{2.0, 4.0}
        ), 1e-10);

        assertEquals(1.0, VectorDistanceUtils.cosineDistance(
                new float[]{1.0F, 0.0F},
                new float[]{0.0F, 1.0F}
        ), 1e-10);
    }

    @Test
    void rejectsInvalidVectors() {
        assertThrows(IllegalArgumentException.class, () -> VectorDistanceUtils.euclideanDistance(
                new double[]{1.0, 2.0},
                new double[]{1.0}
        ));

        assertThrows(IllegalArgumentException.class, () -> VectorDistanceUtils.cosineDistance(
                new double[]{0.0, 0.0},
                new double[]{1.0, 1.0}
        ));

        assertThrows(IllegalArgumentException.class, () -> VectorDistanceUtils.euclideanDistance(
                new float[]{1.0F, 2.0F},
                new float[]{1.0F}
        ));
    }
}
