package com.atguigu.hllai.utils;

/**
 * Utility methods for calculating distances between vectors.
 */
public final class VectorDistanceUtils {

    private VectorDistanceUtils() {
    }

    public static double euclideanDistance(double[] vectorA, double[] vectorB) {
        validateVectors(vectorA, vectorB);

        double sum = 0.0;
        for (int i = 0; i < vectorA.length; i++) {
            double difference = vectorA[i] - vectorB[i];
            sum += difference * difference;
        }
        return Math.sqrt(sum);
    }

    public static double euclideanDistance(float[] vectorA, float[] vectorB) {
        validateVectors(vectorA, vectorB);

        double sum = 0.0;
        for (int i = 0; i < vectorA.length; i++) {
            double difference = vectorA[i] - vectorB[i];
            sum += difference * difference;
        }
        return Math.sqrt(sum);
    }

    public static double cosineDistance(double[] vectorA, double[] vectorB) {
        validateVectors(vectorA, vectorB);

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < vectorA.length; i++) {
            dotProduct += vectorA[i] * vectorB[i];
            normA += vectorA[i] * vectorA[i];
            normB += vectorB[i] * vectorB[i];
        }

        validateNonZeroVector(normA, normB);
        return 1.0 - dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    public static double cosineDistance(float[] vectorA, float[] vectorB) {
        validateVectors(vectorA, vectorB);

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < vectorA.length; i++) {
            dotProduct += vectorA[i] * vectorB[i];
            normA += vectorA[i] * vectorA[i];
            normB += vectorB[i] * vectorB[i];
        }

        validateNonZeroVector(normA, normB);
        return 1.0 - dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private static void validateVectors(double[] vectorA, double[] vectorB) {
        if (vectorA == null || vectorB == null) {
            throw new IllegalArgumentException("Vectors must not be null");
        }
        validateVectorLength(vectorA.length, vectorB.length);
    }

    private static void validateVectors(float[] vectorA, float[] vectorB) {
        if (vectorA == null || vectorB == null) {
            throw new IllegalArgumentException("Vectors must not be null");
        }
        validateVectorLength(vectorA.length, vectorB.length);
    }

    private static void validateVectorLength(int lengthA, int lengthB) {
        if (lengthA == 0 || lengthB == 0) {
            throw new IllegalArgumentException("Vectors must not be empty");
        }
        if (lengthA != lengthB) {
            throw new IllegalArgumentException("Vectors must have the same length");
        }
    }

    private static void validateNonZeroVector(double normA, double normB) {
        if (normA == 0.0 || normB == 0.0) {
            throw new IllegalArgumentException("Cosine distance is undefined for zero vectors");
        }
    }
}
