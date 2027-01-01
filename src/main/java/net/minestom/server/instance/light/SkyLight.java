package net.minestom.server.instance.light;

import it.unimi.dsi.fastutil.shorts.ShortArrayFIFOQueue;
import net.minestom.server.instance.palette.Palette;

import static net.minestom.server.instance.light.LightCompute.CONTENT_FULLY_LIT;
import static net.minestom.server.instance.light.LightCompute.EMPTY_CONTENT;
import static net.minestom.server.instance.light.LightCompute.LIGHT_LENGTH;
import static net.minestom.server.instance.light.LightCompute.SECTION_SIZE;

final class SkyLight extends SectionLight {
    @Override
    byte[] computeInternal(Palette blockPalette, int sectionY, int[] heightmap) {
        final int minY = sectionY * SECTION_SIZE;
        int lowest = Integer.MAX_VALUE, highest = Integer.MIN_VALUE;
        for (int height : heightmap) {
            lowest = Math.min(lowest, height);
            highest = Math.max(highest, height);
        }
        if (highest <= minY) return CONTENT_FULLY_LIT;
        if (lowest >= minY + SECTION_SIZE) return EMPTY_CONTENT;

        final byte[] light = new byte[LIGHT_LENGTH];
        final ShortArrayFIFOQueue queue = new ShortArrayFIFOQueue();
        for (int z = 0; z < SECTION_SIZE; z++) {
            for (int x = 0; x < SECTION_SIZE; x++) {
                final int column = z << 4 | x;
                final int height = heightmap[column] - minY;
                // Light only spreads from the bottom of the column, and where an adjacent column is still in the shade
                int shade = height + 1;
                if (x > 0) shade = Math.max(shade, heightmap[column - 1] - minY);
                if (x < 15) shade = Math.max(shade, heightmap[column + 1] - minY);
                if (z > 0) shade = Math.max(shade, heightmap[column - 16] - minY);
                if (z < 15) shade = Math.max(shade, heightmap[column + 16] - minY);
                for (int y = Math.max(height, 0); y < SECTION_SIZE; y++) {
                    final int index = column | (y << 8);
                    LightCompute.placeLight(light, index, 15);
                    if (y < shade) queue.enqueue((short) (index | (15 << 12)));
                }
            }
        }
        LightCompute.propagate(blockPalette, light, queue);
        return light;
    }
}
