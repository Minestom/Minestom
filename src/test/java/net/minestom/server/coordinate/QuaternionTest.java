package net.minestom.server.coordinate;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static net.minestom.server.coordinate.Quaternion.IDENTITY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class QuaternionTest {
    private static final Vec POINT = new Vec(1, 2, 3);

    @ParameterizedTest
    @CsvSource({
            "1, 0, 0",
            "0, 1, 0",
            "0, 0, 1",
            "2, -3, 1"
    })
    public void testFromAxisAngle(double x, double y, double z) {
        Vec axis = new Vec(x, y, z);
        Quaternion q = Quaternion.fromAxisAngle(axis, 1.2);
        assertPoint(POINT.rotateAroundAxis(axis, 1.2), q.rotate(POINT));
    }

    @Test
    public void testFromSingleAxisRotation() {
        assertRotation(Quaternion.fromAxisAngle(new Vec(1, 0, 0), 1.2), Quaternion.fromXRotation(1.2));
        assertRotation(Quaternion.fromAxisAngle(new Vec(0, 1, 0), 1.2), Quaternion.fromYRotation(1.2));
        assertRotation(Quaternion.fromAxisAngle(new Vec(0, 0, 1), 1.2), Quaternion.fromZRotation(1.2));
    }

    @Test
    public void testFromEulerAngles() {
        Quaternion expected = Quaternion.fromYRotation(0.7)
                .mul(Quaternion.fromXRotation(0.4))
                .mul(Quaternion.fromZRotation(-1.1));
        assertRotation(expected, Quaternion.fromEulerAngles(0.7, 0.4, -1.1));
    }

    @ParameterizedTest
    @CsvSource({
            "0, 0",
            "90, 0",
            "0, 45",
            "30, 20",
            "-120, -35",
            "180, 90"
    })
    public void testFromView(float yaw, float pitch) {
        Pos pos = new Pos(0, 0, 0, yaw, pitch);
        assertPoint(pos.direction(), Quaternion.fromView(pos).rotate(new Vec(0, 0, 1)));
    }

    @ParameterizedTest
    @CsvSource({
            "1, 0, 0, 1, 0, 0",
            "1, 0, 0, 1, 0.001, 0",
            "2, 0, 0, 0, 3, 0",
            "1, 2, 3, -3, 1, 2",
            "1, 0, 0, -1, 0, 0",
            "0, 1, 0, 0, -1, 0"
    })
    public void testFromDirections(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
        Vec from = new Vec(fromX, fromY, fromZ);
        Vec to = new Vec(toX, toY, toZ);
        assertPoint(to.normalize(), Quaternion.fromDirections(from, to).rotate(from.normalize()));
    }

    @Test
    public void testMul() {
        Quaternion q1 = Quaternion.fromEulerAngles(0.7, 0.4, -1.1);
        Quaternion q2 = Quaternion.fromEulerAngles(-0.2, 1.3, 0.5);
        assertPoint(q1.rotate(q2.rotate(POINT)), q1.mul(q2).rotate(POINT));
    }

    @Test
    public void testInverse() {
        Quaternion unit = Quaternion.fromEulerAngles(0.7, 0.4, -1.1);
        assertRotation(IDENTITY, unit.mul(unit.inverse()));

        Quaternion nonUnit = new Quaternion(1, 2, 3, 4);
        assertRotation(IDENTITY, nonUnit.mul(nonUnit.inverse()));
    }

    @Test
    public void testNormalize() {
        Quaternion q = new Quaternion(1, 2, 3, 4).normalize();
        assertEquals(1, q.dot(q), Point.EPSILON);
        assertEquals(IDENTITY, new Quaternion(0, 0, 0, 0).normalize());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-0.25, 0, 0.25, 0.5, 1, 1.25})
    public void testSlerp(double alpha) {
        Quaternion expected = Quaternion.fromYRotation(2 * alpha);
        assertRotation(expected, IDENTITY.slerp(Quaternion.fromYRotation(2), alpha));
        assertRotation(expected, IDENTITY.slerp(Quaternion.fromYRotation(2 + 2 * Math.PI), alpha));
    }

    @Test
    public void testSimilarRotation() {
        Quaternion q = Quaternion.fromXRotation(1.2);
        assertTrue(q.similarRotation(Quaternion.fromXRotation(1.2 + 2 * Math.PI)));
        assertFalse(q.similarRotation(Quaternion.fromYRotation(1.2)));
        assertTrue(q.similarRotation(Quaternion.fromXRotation(1.3), 0.1));
        assertFalse(q.similarRotation(Quaternion.fromXRotation(1.3), 0.01));
        assertThrows(IllegalArgumentException.class, () -> q.similarRotation(IDENTITY, 0));
    }

    private static void assertPoint(Vec expected, Vec actual) {
        assertTrue(expected.samePoint(actual, 1e-5), () -> "Expected " + expected + " but got " + actual);
    }

    private static void assertRotation(Quaternion expected, Quaternion actual) {
        assertTrue(expected.similarRotation(actual), () -> "Expected " + expected + " but got " + actual);
    }
}
