package net.minestom.server.coordinate;

import org.jetbrains.annotations.Contract;

/**
 * A rotation in 3D space, stored as a quaternion.
 * <p>
 * The x, y, and z components are the imaginary vector part, and w is the scalar (real) part.
 * <p>
 * Quaternions represent 3D rotations without gimbal lock.
 * They are particularly useful for smooth interpolation between rotations (SLERP).
 * <p>
 * The factory methods return quaternions of unit length. The constructor accepts any components and
 * does not normalize them, so call {@link #normalize()} on a quaternion that may have another length.
 * <p>
 * This record is immutable and may become a value type.
 *
 * @param x the x component (i)
 * @param y the y component (j)
 * @param z the z component (k)
 * @param w the scalar (real) component
 */
public record Quaternion(float x, float y, float z, float w) {
    /**
     * The identity quaternion representing no rotation.
     */
    public static final Quaternion IDENTITY = new Quaternion(0, 0, 0, 1);

    // Private constants for axis vectors (To be removed when value types)
    private static final Vec AXIS_X = new Vec(1, 0, 0);
    private static final Vec AXIS_Y = new Vec(0, 1, 0);

    /**
     * Creates a quaternion from an axis and angle.
     *
     * @param axis  the axis of rotation (will be normalized)
     * @param angle the angle of rotation in radians
     * @return a new quaternion representing the rotation
     * @throws IllegalArgumentException if the axis has a length of zero
     */
    @Contract(pure = true, value = "_, _ -> new")
    public static Quaternion fromAxisAngle(Point axis, double angle) {
        if (axis.lengthSquared() == 0) {
            throw new IllegalArgumentException("Axis must not have a length of zero");
        }
        final double halfAngle = angle / 2.0;
        final double sin = Math.sin(halfAngle);
        final Point normalized = axis.normalize();
        return new Quaternion(
                (float) (normalized.x() * sin),
                (float) (normalized.y() * sin),
                (float) (normalized.z() * sin),
                (float) Math.cos(halfAngle)
        );
    }

    /**
     * Creates a quaternion from Euler angles (in radians).
     * <p>
     * The rotation order is YXZ, which means that the roll is applied first, then the pitch, then the yaw.
     * A positive yaw turns in the opposite direction to {@link Pos#yaw()}, so use {@link #fromView(Pos)}
     * for the view of a position.
     *
     * @param yaw   rotation around Y axis in radians
     * @param pitch rotation around X axis in radians
     * @param roll  rotation around Z axis in radians
     * @return a new quaternion representing the rotation
     */
    @Contract(pure = true, value = "_, _, _ -> new")
    public static Quaternion fromEulerAngles(double yaw, double pitch, double roll) {
        final double cy = Math.cos(yaw * 0.5);
        final double sy = Math.sin(yaw * 0.5);
        final double cp = Math.cos(pitch * 0.5);
        final double sp = Math.sin(pitch * 0.5);
        final double cr = Math.cos(roll * 0.5);
        final double sr = Math.sin(roll * 0.5);

        return new Quaternion(
                (float) (cy * sp * cr + sy * cp * sr),
                (float) (sy * cp * cr - cy * sp * sr),
                (float) (cy * cp * sr - sy * sp * cr),
                (float) (cy * cp * cr + sy * sp * sr)
        );
    }

    /**
     * Creates a quaternion from a position's view direction (yaw and pitch).
     * <p>
     * Rotating the positive Z axis by the result gives {@link Pos#direction()}.
     *
     * @param pos the position containing yaw and pitch in degrees
     * @return a new quaternion representing the view rotation
     */
    @Contract(pure = true, value = "_ -> new")
    public static Quaternion fromView(Pos pos) {
        return fromView(pos.yaw(), pos.pitch());
    }

    /**
     * Creates a quaternion from yaw and pitch angles (in degrees).
     * <p>
     * Rotating the positive Z axis by the result gives the direction that the view is facing.
     *
     * @param yawDegrees   the yaw in degrees
     * @param pitchDegrees the pitch in degrees
     * @return a new quaternion representing the rotation
     */
    @Contract(pure = true, value = "_, _ -> new")
    public static Quaternion fromView(float yawDegrees, float pitchDegrees) {
        return fromEulerAngles(
                Math.toRadians(-yawDegrees),
                Math.toRadians(pitchDegrees),
                0.0
        );
    }

    /**
     * Creates a quaternion representing a rotation around the X axis.
     *
     * @param angle the angle in radians
     * @return a new quaternion
     */
    @Contract(pure = true, value = "_ -> new")
    public static Quaternion fromXRotation(double angle) {
        final double halfAngle = angle / 2.0;
        return new Quaternion((float) Math.sin(halfAngle), 0, 0, (float) Math.cos(halfAngle));
    }

    /**
     * Creates a quaternion representing a rotation around the Y axis.
     *
     * @param angle the angle in radians
     * @return a new quaternion
     */
    @Contract(pure = true, value = "_ -> new")
    public static Quaternion fromYRotation(double angle) {
        final double halfAngle = angle / 2.0;
        return new Quaternion(0, (float) Math.sin(halfAngle), 0, (float) Math.cos(halfAngle));
    }

    /**
     * Creates a quaternion representing a rotation around the Z axis.
     *
     * @param angle the angle in radians
     * @return a new quaternion
     */
    @Contract(pure = true, value = "_ -> new")
    public static Quaternion fromZRotation(double angle) {
        final double halfAngle = angle / 2.0;
        return new Quaternion(0, 0, (float) Math.sin(halfAngle), (float) Math.cos(halfAngle));
    }

    /**
     * Creates a quaternion that rotates from one direction to another.
     * <p>
     * Directions that are within about 0.08 degrees of being opposite are treated as exactly opposite.
     *
     * @param from the starting direction (will be normalized)
     * @param to   the target direction (will be normalized)
     * @return a new quaternion representing the rotation
     * @throws IllegalArgumentException if either direction has a length of zero
     */
    @Contract(pure = true, value = "_, _ -> new")
    public static Quaternion fromDirections(Point from, Point to) {
        if (from.lengthSquared() == 0 || to.lengthSquared() == 0) {
            throw new IllegalArgumentException("Directions must not have a length of zero");
        }
        final Point f = from.normalize();
        final Point t = to.normalize();
        final double dot = f.dot(t);

        // Check if vectors are opposite
        if (dot <= -1.0 + Point.EPSILON) {
            // Find an orthogonal axis
            Vec axis = AXIS_X.cross(f);
            if (axis.lengthSquared() < Point.EPSILON) {
                axis = AXIS_Y.cross(f);
            }
            return fromAxisAngle(axis, Math.PI);
        }

        final Point axis = f.cross(t);
        final double s = Math.sqrt((1.0 + dot) * 2.0);
        final double invS = 1.0 / s;

        return new Quaternion(
                (float) (axis.x() * invS),
                (float) (axis.y() * invS),
                (float) (axis.z() * invS),
                (float) (s * 0.5)
        ).normalize();
    }

    /**
     * Multiplies this quaternion by another (concatenates rotations).
     * <p>
     * The resulting quaternion represents applying the other rotation first, then this rotation.
     * In other words, {@code q1.mul(q2)} produces the same result as {@code q1.rotate(q2.rotate(v))}.
     *
     * @param other the quaternion to multiply by
     * @return a new quaternion representing the combined rotation
     */
    @Contract(pure = true, value = "_ -> new")
    public Quaternion mul(Quaternion other) {
        final double ox = other.x, oy = other.y, oz = other.z, ow = other.w;
        return new Quaternion(
                (float) (w * ox + x * ow + y * oz - z * oy),
                (float) (w * oy - x * oz + y * ow + z * ox),
                (float) (w * oz + x * oy - y * ox + z * ow),
                (float) (w * ow - x * ox - y * oy - z * oz)
        );
    }

    /**
     * Rotates a point by this quaternion.
     * <p>
     * If this quaternion is not of unit length, the result is also scaled by its squared length.
     *
     * @param point the point to rotate
     * @return the rotated point as a Vec
     */
    @Contract(pure = true, value = "_ -> new")
    public Vec rotate(Point point) {
        final double px = point.x(), py = point.y(), pz = point.z();
        final double ix = w * px + y * pz - z * py;
        final double iy = w * py + z * px - x * pz;
        final double iz = w * pz + x * py - y * px;
        final double iw = -x * px - y * py - z * pz;

        return new Vec(
                ix * w + iw * -x + iy * -z - iz * -y,
                iy * w + iw * -y + iz * -x - ix * -z,
                iz * w + iw * -z + ix * -y - iy * -x
        );
    }

    /**
     * Gets the inverse of this quaternion.
     * <p>
     * A quaternion with a length of zero has no inverse, and the result will contain NaN components.
     *
     * @return the inverse quaternion
     */
    @Contract(pure = true, value = "-> new")
    public Quaternion inverse() {
        final double lengthSquared = dot(this);
        return new Quaternion(
                (float) (-x / lengthSquared),
                (float) (-y / lengthSquared),
                (float) (-z / lengthSquared),
                (float) (w / lengthSquared)
        );
    }

    /**
     * Normalizes this quaternion to unit length.
     *
     * @return the normalized quaternion, or {@link #IDENTITY} if the length is less than {@link Point#EPSILON}
     */
    @Contract(pure = true)
    public Quaternion normalize() {
        final double len = Math.sqrt(dot(this));
        if (len < Point.EPSILON) {
            return IDENTITY;
        }
        return new Quaternion((float) (x / len), (float) (y / len), (float) (z / len), (float) (w / len));
    }

    /**
     * Calculates the dot product of this quaternion with another.
     *
     * @param other the other quaternion
     * @return the dot product
     */
    @Contract(pure = true)
    public double dot(Quaternion other) {
        final double ox = other.x, oy = other.y, oz = other.z, ow = other.w;
        return x * ox + y * oy + z * oz + w * ow;
    }

    /**
     * Performs spherical linear interpolation (SLERP) between this quaternion and another.
     * <p>
     * The result takes the shorter path and turns at a constant speed as alpha increases.
     * Both quaternions must be of unit length.
     *
     * @param target the target quaternion
     * @param alpha  the interpolation factor, where 0 gives this rotation and 1 gives the target rotation.
     *               Values outside that range continue the turn past either end
     * @return the interpolated quaternion
     */
    @Contract(pure = true)
    public Quaternion slerp(Quaternion target, double alpha) {
        double dot = dot(target);

        // If the dot product is negative, slerp won't take the shorter path
        // Fix by reversing one quaternion
        Quaternion correctedTarget = target;
        if (dot < 0.0) {
            correctedTarget = new Quaternion(-target.x, -target.y, -target.z, -target.w);
            dot = -dot;
        }

        // If quaternions are very close, use linear interpolation
        if (dot > 1.0 - Point.EPSILON) {
            return new Quaternion(
                    (float) (x + alpha * (correctedTarget.x - x)),
                    (float) (y + alpha * (correctedTarget.y - y)),
                    (float) (z + alpha * (correctedTarget.z - z)),
                    (float) (w + alpha * (correctedTarget.w - w))
            ).normalize();
        }

        final double theta = Math.acos(Math.clamp(dot, -1.0, 1.0));
        final double sinTheta = Math.sin(theta);
        final double a = Math.sin((1.0 - alpha) * theta) / sinTheta;
        final double b = Math.sin(alpha * theta) / sinTheta;

        return new Quaternion(
                (float) (a * x + b * correctedTarget.x),
                (float) (a * y + b * correctedTarget.y),
                (float) (a * z + b * correctedTarget.z),
                (float) (a * w + b * correctedTarget.w)
        );
    }

    /**
     * Checks if this quaternion represents approximately the same rotation as another within {@link Point#EPSILON}.
     * <p>
     * Both quaternions must be of unit length. Note that q and -q represent the same rotation.
     *
     * @param other the other quaternion
     * @return true if the quaternions represent approximately the same rotation
     */
    @Contract(pure = true)
    public boolean similarRotation(Quaternion other) {
        return similarRotation(other, Point.EPSILON);
    }

    /**
     * Checks if this quaternion represents approximately the same rotation as another within the given epsilon.
     * <p>
     * Both quaternions must be of unit length. Note that q and -q represent the same rotation.
     *
     * @param other   the other quaternion
     * @param epsilon the maximum difference allowed for each component (exclusive)
     * @return true if the quaternions represent approximately the same rotation
     * @throws IllegalArgumentException if epsilon is less than or equal to 0
     */
    @Contract(pure = true)
    public boolean similarRotation(Quaternion other, double epsilon) {
        if (epsilon <= 0) {
            throw new IllegalArgumentException("Epsilon must be greater than 0 but found " + epsilon);
        }
        final double sign = dot(other) < 0 ? -1 : 1;
        return Math.abs(x - sign * other.x) < epsilon &&
                Math.abs(y - sign * other.y) < epsilon &&
                Math.abs(z - sign * other.z) < epsilon &&
                Math.abs(w - sign * other.w) < epsilon;
    }
}
