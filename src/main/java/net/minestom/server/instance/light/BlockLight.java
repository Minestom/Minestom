package net.minestom.server.instance.light;

import it.unimi.dsi.fastutil.shorts.ShortArrayFIFOQueue;
import net.minestom.server.instance.palette.Palette;

import static net.minestom.server.coordinate.CoordConversion.SECTION_BLOCK_COUNT;

final class BlockLight extends SectionLight {
    @Override
    byte[] computeInternal(Palette blockPalette, int sectionY, int[] heightmap) {
        return LightCompute.compute(blockPalette, buildInternalQueue(blockPalette));
    }

    static ShortArrayFIFOQueue buildInternalQueue(Palette blockPalette) {
        final int singleValue = blockPalette.singleValue();
        if (singleValue != -1) {
            final int emission = LightCompute.getBlock(singleValue).lightEmission();
            if (emission == 0) return new ShortArrayFIFOQueue(0);
            ShortArrayFIFOQueue lightSources = new ShortArrayFIFOQueue(SECTION_BLOCK_COUNT + 1);
            for (int index = 0; index < SECTION_BLOCK_COUNT; index++) {
                lightSources.enqueue((short) (index | (emission << 12)));
            }
            return lightSources;
        }
        ShortArrayFIFOQueue lightSources = new ShortArrayFIFOQueue();
        blockPalette.getAllPresent((x, y, z, stateId) -> {
            final int emission = LightCompute.getBlock(stateId).lightEmission();
            if (emission != 0) lightSources.enqueue((short) (x | (z << 4) | (y << 8) | (emission << 12)));
        });
        return lightSources;
    }
}
