package net.minestom.server.instance.light;

import net.minestom.server.instance.palette.Palette;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/**
 * Light of a single section, either from the sky or from blocks.
 */
public sealed interface Light permits SectionLight {
    static Light sky() {
        return new SkyLight();
    }

    static Light block() {
        return new BlockLight();
    }

    /**
     * Returns whether the light changed since this method was last called.
     */
    boolean requiresSend();

    /**
     * Returns the light levels, or an empty array if there is no light. Must not be modified.
     */
    @ApiStatus.Internal
    byte[] array();

    int getLevel(int x, int y, int z);

    void invalidate();

    /**
     * Returns whether the visible light is outdated, including while it is being calculated.
     */
    boolean requiresUpdate();

    /**
     * Claims this section for a calculation if it is outdated. Must be followed by {@link #publish()}.
     *
     * @return false if there is nothing to update
     */
    @ApiStatus.Internal
    boolean startUpdate();

    void set(byte[] copyArray);

    /**
     * Restarts the calculation with only the light originating from this section.
     *
     * @param blockPalette the blocks of this section
     * @param sectionY     the section coordinate
     * @param heightmap    the lowest y reached by direct sky light in each column
     */
    @ApiStatus.Internal
    void calculateInternal(Palette blockPalette, int sectionY, int[] heightmap);

    /**
     * Pulls in light from the neighbors.
     *
     * @param blockPalette     the blocks of this section
     * @param neighbors        the light of the neighbors, indexed by face
     * @param neighborPalettes the blocks of the neighbors, indexed by face
     * @return a bitmask of the faces behind which the neighbor may now receive more light
     */
    @ApiStatus.Internal
    int calculateExternal(Palette blockPalette, @Nullable Light[] neighbors, @Nullable Palette[] neighborPalettes);

    /**
     * Makes the calculated light visible.
     */
    @ApiStatus.Internal
    void publish();
}
