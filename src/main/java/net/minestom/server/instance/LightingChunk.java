package net.minestom.server.instance;

import net.minestom.server.MinecraftServer;
import net.minestom.server.coordinate.CoordConversion;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockHandler;
import net.minestom.server.instance.heightmap.Heightmap;
import net.minestom.server.instance.light.Light;
import net.minestom.server.instance.light.LightCompute;
import net.minestom.server.instance.palette.Palette;
import net.minestom.server.network.packet.server.CachedPacket;
import net.minestom.server.network.packet.server.play.data.LightData;
import net.minestom.server.property.ServerProperties;
import net.minestom.server.utils.Direction;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/**
 * A chunk which supports lighting computation.
 * <p>
 * Light is computed lazily: changing a block invalidates the sections its light could reach (at most 15 blocks away,
 * plus the full height of the column if sky light is affected). Invalid sections are computed together once any of
 * them is needed, by starting from their own light sources and pulling in light from their neighbors until
 * nothing changes anymore.
 */
public class LightingChunk extends DynamicChunk {
    private static final ExecutorService POOL = Executors.newWorkStealingPool();
    private static final Direction[] DIRECTIONS = Direction.values();

    // Lowest y reached by direct sky light in each column. Never modified, replaced on change.
    private volatile int @Nullable [] occlusionMap;
    @SuppressWarnings("this-escape") // deliberate self registration during construction
    final CachedPacket partialLightCache = new CachedPacket(this::createLightPacket);
    // Sections are only part of a single partial update, so it must be kept to be able to create the packet again
    private volatile @Nullable LightData partialLightData;

    private boolean freezeInvalidation = false;

    private final ReentrantLock packetGenerationLock = new ReentrantLock();
    private final AtomicInteger resendTimer = new AtomicInteger(-1);

    private boolean doneInit = false;

    enum LightType {
        SKY,
        BLOCK
    }

    public LightingChunk(Instance instance, int chunkX, int chunkZ) {
        super(instance, chunkX, chunkZ);
    }

    protected LightingChunk(Instance instance, int chunkX, int chunkZ, List<Section> sections) {
        super(instance, chunkX, chunkZ, sections);
    }

    @Override
    public void invalidate() {
        this.partialLightCache.invalidate();
        this.chunkCache.invalidate();
        this.partialLightData = null;
    }

    private void invalidateAllLight() {
        this.occlusionMap = null;
        this.sections.forEach(Section::invalidate);
        invalidate();
    }

    public void setFreezeInvalidation(boolean freezeInvalidation) {
        this.freezeInvalidation = freezeInvalidation;
    }

    public void invalidateNeighborsSection(int coordinate) {
        if (freezeInvalidation) return;
        invalidateNeighbors(coordinate, coordinate, coordinate);
    }

    /**
     * Invalidates everything that could be reached by light from the given sections of this chunk.
     */
    private void invalidateNeighbors(int blockSection, int lowestSkySection, int highestSkySection) {
        synchronized (instance.lightInvalidationLock) {
            for (LightingChunk chunk : nearbyChunks()) {
                final int lowest = Math.max(lowestSkySection - 1, chunk.minSection);
                final int highest = Math.min(highestSkySection + 1, chunk.maxSection - 1);
                for (int sectionY = lowest; sectionY <= highest; sectionY++) {
                    final Section section = chunk.getSection(sectionY);
                    section.skyLight().invalidate();
                    if (Math.abs(sectionY - blockSection) <= 1) section.blockLight().invalidate();
                }
                chunk.invalidate();
            }
        }
    }

    public void invalidateResendDelay() {
        if (!doneInit || freezeInvalidation) return;
        final int delay = ServerProperties.SEND_LIGHT_AFTER_BLOCK_PLACEMENT_DELAY.get();
        for (LightingChunk chunk : nearbyChunks()) chunk.resendTimer.set(delay);
    }

    /**
     * Returns the loaded chunks in a 3x3 area around this chunk, including itself.
     */
    private List<LightingChunk> nearbyChunks() {
        List<LightingChunk> chunks = new ArrayList<>(9);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (instance.getChunk(chunkX + x, chunkZ + z) instanceof LightingChunk chunk) chunks.add(chunk);
            }
        }
        return chunks;
    }

    @Override
    public void setBlock(int x, int y, int z, Block block,
                         @Nullable BlockHandler.Placement placement,
                         @Nullable BlockHandler.Destroy destroy) {
        if (!doneInit || freezeInvalidation) {
            super.setBlock(x, y, z, block, placement, destroy);
            this.occlusionMap = null;
            return;
        }

        final int localX = CoordConversion.globalToSectionRelative(x);
        final int localZ = CoordConversion.globalToSectionRelative(z);
        final int column = localZ << 4 | localX;
        final int previousHeight = getOcclusionMap()[column];
        super.setBlock(x, y, z, block, placement, destroy);
        final int height = computeOcclusionHeight(localX, localZ, Heightmap.getHighestBlockSection(this) - 1);

        final int[] occlusionMap = getOcclusionMap();
        if (occlusionMap[column] != height) {
            final int[] updated = occlusionMap.clone();
            updated[column] = height;
            this.occlusionMap = updated;
        }

        // Direct sky light changed for every block between the two heights
        int lowestSky = y, highestSky = y;
        if (height != previousHeight) {
            lowestSky = Math.min(y, Math.min(height, previousHeight));
            highestSky = Math.max(y, Math.max(height, previousHeight) - 1);
        }
        invalidateNeighbors(CoordConversion.globalToChunk(y),
                CoordConversion.globalToChunk(lowestSky), CoordConversion.globalToChunk(highestSky));
        invalidateResendDelay();
    }

    public void sendLighting() {
        if (!isLoaded()) return;
        sendPacketToViewers(partialLightCache);
    }

    @Override
    protected void onLoad() {
        doneInit = true;
    }

    @Override
    public void onGenerate() {
        super.onGenerate();
        synchronized (instance.lightInvalidationLock) {
            invalidateAllLight();
            for (LightingChunk chunk : nearbyChunks()) {
                if (!chunk.doneInit) continue;
                chunk.resendTimer.set(20);
                chunk.invalidateAllLight();
            }
        }
    }

    /**
     * Returns the lowest y reached by direct sky light in each column, indexed by {@code z << 4 | x}.
     */
    public int[] getOcclusionMap() {
        assertReadLock();
        final int[] current = this.occlusionMap;
        if (current != null) return current;

        final int[] occlusionMap = new int[CHUNK_SIZE_X * CHUNK_SIZE_Z];
        final int startY = Heightmap.getHighestBlockSection(this) - 1;
        for (int z = 0; z < CHUNK_SIZE_Z; z++) {
            for (int x = 0; x < CHUNK_SIZE_X; x++) {
                occlusionMap[z << 4 | x] = computeOcclusionHeight(x, z, startY);
            }
        }
        // Concurrent readers may compute this twice, but with the same result
        this.occlusionMap = occlusionMap;
        return occlusionMap;
    }

    private int computeOcclusionHeight(int x, int z, int startY) {
        Block above = Block.AIR;
        for (int sectionY = CoordConversion.globalToChunk(startY); sectionY >= minSection; sectionY--) {
            final Palette palette = getSection(sectionY).blockPalette();
            if (palette.isEmpty()) {
                above = Block.AIR;
                continue;
            }
            for (int y = CHUNK_SECTION_SIZE - 1; y >= 0; y--) {
                final Block block = LightCompute.getBlock(palette.get(x, y, z));
                if (LightCompute.blocksSky(above, block)) return sectionY * CHUNK_SECTION_SIZE + y + 1;
                above = block;
            }
        }
        return minSection * CHUNK_SECTION_SIZE;
    }

    @Override
    protected LightData createLightData(boolean requiredFullChunk) {
        packetGenerationLock.lock();
        try {
            final LightData partialLightData = this.partialLightData;
            if (!requiredFullChunk && partialLightData != null) return partialLightData;

            final boolean hasSkylight = instance.getCachedDimensionType().hasSkylight();
            List<LightSection> lightSections = new ArrayList<>(sections.size());
            for (int sectionY = minSection; sectionY < maxSection; sectionY++) {
                lightSections.add(new LightSection(this, sectionY));
            }
            relightInvalid(instance, lightSections, LightType.BLOCK);
            if (hasSkylight) relightInvalid(instance, lightSections, LightType.SKY);

            // The client assumes full sky light above the last section
            int skySections = 0;
            if (hasSkylight) {
                int highestY = minSection * CHUNK_SECTION_SIZE + CHUNK_SECTION_SIZE;
                for (LightingChunk chunk : nearbyChunks()) {
                    chunk.lockReadLock();
                    try {
                        highestY = Math.max(highestY, Heightmap.getHighestBlockSection(chunk));
                    } finally {
                        chunk.unlockReadLock();
                    }
                }
                skySections = CoordConversion.globalToChunk(highestY) + 1 - minSection;
            }

            BitSet skyMask = new BitSet();
            BitSet blockMask = new BitSet();
            BitSet emptySkyMask = new BitSet();
            BitSet emptyBlockMask = new BitSet();
            List<byte[]> skyLights = new ArrayList<>();
            List<byte[]> blockLights = new ArrayList<>();
            for (int i = 0; i < sections.size(); i++) {
                final Section section = sections.get(i);
                // The packet starts with the section below the world
                if (i < skySections && (requiredFullChunk || section.skyLight().requiresSend()))
                    addLight(section.skyLight(), i + 1, skyMask, emptySkyMask, skyLights);
                if (requiredFullChunk || section.blockLight().requiresSend())
                    addLight(section.blockLight(), i + 1, blockMask, emptyBlockMask, blockLights);
            }

            final LightData lightData = new LightData(skyMask, blockMask,
                    emptySkyMask, emptyBlockMask,
                    skyLights, blockLights);
            if (!requiredFullChunk) this.partialLightData = lightData;
            return lightData;
        } finally {
            packetGenerationLock.unlock();
        }
    }

    private static void addLight(Light light, int index, BitSet mask, BitSet emptyMask, List<byte[]> lights) {
        final byte[] array = light.array();
        if (array.length != 0) {
            mask.set(index);
            lights.add(array);
        } else {
            emptyMask.set(index);
        }
    }

    @Override
    public void tick(long time) {
        super.tick(time);

        if (doneInit && resendTimer.get() > 0) {
            if (resendTimer.decrementAndGet() == 0) {
                sendLighting();
            }
        }
    }

    /**
     * Forces a relight of the specified chunks, and of the chunks around them which their light can reach.
     * <p>
     * This method is thread-safe and can be called from any thread.
     *
     * @param instance the instance
     * @param chunks   the chunks to relight
     * @return the chunks which have been relighted
     */
    public static List<Chunk> relight(Instance instance, Collection<Chunk> chunks) {
        // Chunks belong to the container, which is what calculations synchronize on
        if (instance instanceof SharedInstance shared) return relight(shared.getInstanceContainer(), chunks);
        synchronized (instance) {
            Set<LightingChunk> affected = new HashSet<>();
            for (Chunk chunk : chunks) {
                if (chunk instanceof LightingChunk lighting) affected.addAll(lighting.nearbyChunks());
            }
            List<LightSection> sections = new ArrayList<>();
            synchronized (instance.lightInvalidationLock) {
                affected.forEach(LightingChunk::invalidateAllLight);
            }
            for (LightingChunk chunk : affected) {
                for (int sectionY = chunk.minSection; sectionY < chunk.maxSection; sectionY++) {
                    sections.add(new LightSection(chunk, sectionY));
                }
            }
            Set<Chunk> relighted = new HashSet<>(affected);
            relighted.addAll(relightInvalid(instance, sections, LightType.BLOCK));
            relighted.addAll(relightInvalid(instance, sections, LightType.SKY));
            return new ArrayList<>(relighted);
        }
    }

    static void relightSection(Instance instance, int chunkX, int sectionY, int chunkZ) {
        relightSection(instance, chunkX, sectionY, chunkZ, LightType.BLOCK);
        relightSection(instance, chunkX, sectionY, chunkZ, LightType.SKY);
    }

    static void relightSection(Instance instance, int chunkX, int sectionY, int chunkZ, LightType type) {
        if (instance.getChunk(chunkX, chunkZ) instanceof LightingChunk chunk)
            relightInvalid(instance, List.of(new LightSection(chunk, sectionY)), type);
    }

    /**
     * Computes the light of the given sections if they are invalid, together with all invalid sections connected to them.
     *
     * @return the chunks whose light changed
     */
    private static Set<Chunk> relightInvalid(Instance instance, Collection<LightSection> sections, LightType type) {
        synchronized (instance) {
            final Set<LightSection> invalid = claimInvalid(instance, sections, type);
            final Set<LightSection> visited = new HashSet<>(invalid);
            forEachParallel(invalid, section -> section.calculateInternal(type));

            Set<LightSection> queue = invalid;
            while (!queue.isEmpty()) {
                final Set<LightSection> next = ConcurrentHashMap.newKeySet();
                forEachParallel(queue, section -> section.calculateExternal(type, next));
                visited.addAll(next);
                queue = next;
            }

            final Set<Chunk> chunks = new HashSet<>();
            for (LightSection section : visited) {
                section.light(type).publish();
                chunks.add(section.chunk);
            }
            return chunks;
        }
    }

    private static Set<LightSection> claimInvalid(Instance instance, Collection<LightSection> sections, LightType type) {
        final Set<LightSection> found = new HashSet<>();
        final ArrayDeque<LightSection> queue = new ArrayDeque<>(sections);
        synchronized (instance.lightInvalidationLock) {
            while (!queue.isEmpty()) {
                final LightSection section = queue.poll();
                if (!section.light(type).startUpdate()) continue;
                found.add(section);
                for (Direction direction : DIRECTIONS) {
                    final LightSection neighbor = section.neighbor(direction);
                    if (neighbor != null) queue.add(neighbor);
                }
            }
        }
        return found;
    }

    private static void forEachParallel(Collection<LightSection> sections, Consumer<LightSection> action) {
        final List<CompletableFuture<Void>> tasks = new ArrayList<>(sections.size());
        for (LightSection section : sections) {
            tasks.add(CompletableFuture.runAsync(() -> {
                section.chunk.lockReadLock();
                try {
                    action.accept(section);
                } catch (Exception e) {
                    MinecraftServer.getExceptionManager().handleException(e);
                } finally {
                    section.chunk.unlockReadLock();
                }
            }, POOL));
        }
        tasks.forEach(CompletableFuture::join);
    }

    private record LightSection(LightingChunk chunk, int sectionY) {
        Palette blockPalette() {
            return chunk.getSection(sectionY).blockPalette();
        }

        Light light(LightType type) {
            final Section section = chunk.getSection(sectionY);
            return switch (type) {
                case SKY -> section.skyLight();
                case BLOCK -> section.blockLight();
            };
        }

        @Nullable LightSection neighbor(Direction direction) {
            final int neighborY = sectionY + direction.normalY();
            if (neighborY < chunk.minSection || neighborY >= chunk.maxSection) return null;
            if (direction.normalY() != 0) return new LightSection(chunk, neighborY);
            final Chunk neighbor = chunk.instance.getChunk(chunk.chunkX + direction.normalX(), chunk.chunkZ + direction.normalZ());
            return neighbor instanceof LightingChunk lighting ? new LightSection(lighting, neighborY) : null;
        }

        void calculateInternal(LightType type) {
            light(type).calculateInternal(blockPalette(), sectionY, chunk.getOcclusionMap());
        }

        void calculateExternal(LightType type, Set<LightSection> next) {
            // Directions and block faces share their order
            final @Nullable LightSection[] neighbors = new LightSection[DIRECTIONS.length];
            final @Nullable Light[] lights = new Light[DIRECTIONS.length];
            final @Nullable Palette[] palettes = new Palette[DIRECTIONS.length];
            for (Direction direction : DIRECTIONS) {
                final int i = direction.ordinal();
                final LightSection neighbor = neighbor(direction);
                if (neighbor == null) continue;
                neighbors[i] = neighbor;
                lights[i] = neighbor.light(type);
                palettes[i] = neighbor.blockPalette();
            }
            final int brighter = light(type).calculateExternal(blockPalette(), lights, palettes);
            for (int i = 0; i < neighbors.length; i++) {
                final LightSection neighbor = neighbors[i];
                if (neighbor != null && (brighter & (1 << i)) != 0) next.add(neighbor);
            }
        }
    }

    @Override
    public Chunk copy(Instance instance, int chunkX, int chunkZ) {
        assertReadLock();
        var sections = this.sections.stream().map(Section::clone).toList();
        LightingChunk lightingChunk = new LightingChunk(instance, chunkX, chunkZ, sections);
        lightingChunk.entries.putAll(entries);
        return lightingChunk;
    }

    @Override
    public boolean isLoaded() {
        return super.isLoaded() && doneInit;
    }
}
