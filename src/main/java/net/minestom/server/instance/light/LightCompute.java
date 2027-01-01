package net.minestom.server.instance.light;

import it.unimi.dsi.fastutil.shorts.ShortArrayFIFOQueue;
import net.minestom.server.collision.Shape;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.palette.Palette;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Objects;

import static net.minestom.server.coordinate.CoordConversion.SECTION_BLOCK_COUNT;

/**
 * Light is stored as 4 bits per block. Blocks are indexed by {@code [4bit y][4bit z][4bit x]},
 * and queued as {@code [4bit light level][12bit index]}.
 */
public final class LightCompute {
    private static final BlockFace[] FACES = BlockFace.values();
    static final int LIGHT_LENGTH = SECTION_BLOCK_COUNT / 2;
    static final int SECTION_SIZE = 16;

    public static final byte[] UNSET_CONTENT = new byte[0];
    // Shared sentinel arrays compared by identity
    @SuppressWarnings("MutablePublicArray")
    public static final byte[] EMPTY_CONTENT = new byte[LIGHT_LENGTH];
    @SuppressWarnings("MutablePublicArray")
    public static final byte[] CONTENT_FULLY_LIT = new byte[LIGHT_LENGTH];

    static {
        Arrays.fill(CONTENT_FULLY_LIT, (byte) -1);
    }

    static byte[] lazyArray(byte[] content) {
        if (content.length == 0 || Arrays.equals(content, EMPTY_CONTENT)) return EMPTY_CONTENT;
        if (Arrays.equals(content, CONTENT_FULLY_LIT)) return CONTENT_FULLY_LIT;
        return content.clone();
    }

    /**
     * Collects the blocks at the border of a section which receive more light from a neighbor than they have.
     */
    static ShortArrayFIFOQueue buildExternalQueue(Palette blockPalette, byte[] light,
                                                  @Nullable Light[] neighbors, @Nullable Palette[] neighborPalettes) {
        final ShortArrayFIFOQueue queue = new ShortArrayFIFOQueue();
        final int singleValue = blockPalette.singleValue();
        if (singleValue != -1 && opacity(singleValue) >= 15) return queue;

        for (BlockFace face : FACES) {
            final Palette neighborPalette = neighborPalettes[face.ordinal()];
            if (neighborPalette == null || !(neighbors[face.ordinal()] instanceof SectionLight neighbor)) continue;
            final byte[] neighborLight = neighbor.latest();
            if (neighborLight == EMPTY_CONTENT) continue;

            final BlockFace opposite = face.getOppositeFace();
            for (int a = 0; a < SECTION_SIZE; a++) {
                for (int b = 0; b < SECTION_SIZE; b++) {
                    final int from = borderIndex(opposite, a, b);
                    final int to = borderIndex(face, a, b);
                    final int neighborLevel = getLight(neighborLight, from);
                    final int currentLevel = getLight(light, to);
                    // Every block costs at least one level, skip the block lookups when that already can't help
                    if (neighborLevel - 1 <= currentLevel) continue;

                    final int stateTo = stateId(blockPalette, to);
                    final int level = neighborLevel - opacity(stateTo);
                    if (level <= currentLevel) continue;
                    if (occludes(stateId(neighborPalette, from), stateTo, opposite)) continue;
                    queue.enqueue((short) (to | (level << 12)));
                }
            }
        }
        return queue;
    }

    /**
     * Computes the light of a section from the given light sources only.
     */
    static byte[] compute(Palette blockPalette, ShortArrayFIFOQueue queue) {
        if (queue.isEmpty()) return EMPTY_CONTENT;
        final byte[] light = new byte[LIGHT_LENGTH];
        propagate(blockPalette, light, queue);
        return light;
    }

    /**
     * Spreads light within a section using a breadth-first search.
     *
     * @param blockPalette the blocks of the section
     * @param light        the current light, increased by this method
     * @param queue        the light sources, emptied by this method
     * @return a bitmask of the faces through which the added light leaves the section
     */
    static int propagate(Palette blockPalette, byte[] light, ShortArrayFIFOQueue queue) {
        for (int i = queue.size(); i > 0; i--) {
            final short source = queue.dequeueShort();
            final int index = source & 0xFFF, level = (source >> 12) & 15;
            if (getLight(light, index) > level) continue;
            placeLight(light, index, level);
            queue.enqueue(source);
        }

        int leaving = 0;
        while (!queue.isEmpty()) {
            final short source = queue.dequeueShort();
            final int from = source & 0xFFF, level = (source >> 12) & 15;
            // Nothing left to spread, or replaced by a brighter source in the meantime
            if (level <= 1 || getLight(light, from) != level) continue;

            for (BlockFace face : FACES) {
                final int to = neighborIndex(from, face);
                if (to == -1) {
                    leaving |= 1 << face.ordinal();
                    continue;
                }
                final int currentLevel = getLight(light, to);
                // Every block costs at least one level, skip the block lookups when that already can't help
                if (level - 1 <= currentLevel) continue;

                final int stateTo = stateId(blockPalette, to);
                final int newLevel = level - opacity(stateTo);
                if (newLevel <= currentLevel) continue;
                if (occludes(stateId(blockPalette, from), stateTo, face)) continue;
                placeLight(light, to, newLevel);
                queue.enqueue((short) (to | (newLevel << 12)));
            }
        }
        return leaving;
    }

    /**
     * Returns the index of the block behind a face, or -1 if it is in another section.
     */
    private static int neighborIndex(int index, BlockFace face) {
        return switch (face) {
            case BOTTOM -> index < 0x100 ? -1 : index - 0x100;
            case TOP -> index >= 0xF00 ? -1 : index + 0x100;
            case NORTH -> (index & 0xF0) == 0 ? -1 : index - 0x10;
            case SOUTH -> (index & 0xF0) == 0xF0 ? -1 : index + 0x10;
            case WEST -> (index & 0xF) == 0 ? -1 : index - 1;
            case EAST -> (index & 0xF) == 0xF ? -1 : index + 1;
        };
    }

    /**
     * Returns the index of a block touching the given face of the section.
     */
    private static int borderIndex(BlockFace face, int a, int b) {
        return switch (face) {
            case BOTTOM -> a | (b << 4);
            case TOP -> a | (b << 4) | 0xF00;
            case NORTH -> a | (b << 8);
            case SOUTH -> a | (b << 8) | 0xF0;
            case WEST -> (a << 4) | (b << 8);
            case EAST -> (a << 4) | (b << 8) | 0xF;
        };
    }

    static void placeLight(byte[] light, int index, int value) {
        final int shift = (index & 1) << 2;
        final int i = index >>> 1;
        light[i] = (byte) ((light[i] & (0xF0 >>> shift)) | (value << shift));
    }

    static int getLight(byte[] light, int x, int y, int z) {
        return getLight(light, x | (z << 4) | (y << 8));
    }

    static int getLight(byte[] light, int index) {
        if (index >>> 1 >= light.length) return 0;
        final int value = light[index >>> 1];
        return ((value >>> ((index & 1) << 2)) & 0xF);
    }

    private static int stateId(Palette palette, int index) {
        return palette.get(index & 15, index >> 8, (index >> 4) & 15);
    }

    static Block getBlock(int stateId) {
        return Objects.requireNonNull(Block.fromStateId(stateId));
    }

    private static int opacity(int stateId) {
        return Math.max(1, LightProperties.blocked(stateId));
    }

    /**
     * Returns whether sky light stops instead of going straight down from a block into the one below.
     */
    @ApiStatus.Internal
    public static boolean blocksSky(int stateAbove, int stateId) {
        return LightProperties.blocked(stateId) != 0 || occludes(stateAbove, stateId, BlockFace.BOTTOM);
    }

    private static boolean occludes(int stateFrom, int stateTo, BlockFace face) {
        return (LightProperties.usesShape(stateFrom) || LightProperties.usesShape(stateTo))
                && shapeOccludes(getBlock(stateFrom), getBlock(stateTo), face);
    }

    public static boolean shapeOccludes(Block from, Block to, BlockFace face) {
        final boolean fromShape = from.lightUsesShape(), toShape = to.lightUsesShape();
        if (!fromShape && !toShape) return false;
        final Shape fromOcclusion = fromShape ? from.occlusionShape() : Block.AIR.occlusionShape();
        final Shape toOcclusion = toShape ? to.occlusionShape() : Block.AIR.occlusionShape();
        return fromOcclusion.isOccluded(toOcclusion, face);
    }

    /**
     * Caches the properties needed for every block that light passes through, in one byte per block state.
     * Separate class, so that it is only loaded once light is computed.
     */
    private static final class LightProperties {
        private static final int BLOCKED_MASK = 0xF;
        private static final int USES_SHAPE = 0x10;
        private static final byte[] PROPERTIES = new byte[Block.statesCount()];

        static {
            for (int stateId = 0; stateId < PROPERTIES.length; stateId++) {
                final Block block = getBlock(stateId);
                PROPERTIES[stateId] = (byte) (block.lightBlocked() | (block.lightUsesShape() ? USES_SHAPE : 0));
            }
        }

        static int blocked(int stateId) {
            return PROPERTIES[stateId] & BLOCKED_MASK;
        }

        static boolean usesShape(int stateId) {
            return (PROPERTIES[stateId] & USES_SHAPE) != 0;
        }
    }
}
