package net.minestom.server.instance.anvil;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.BinaryTagIO;
import net.kyori.adventure.nbt.BinaryTagTypes;
import net.kyori.adventure.nbt.ByteArrayBinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.kyori.adventure.nbt.StringBinaryTag;
import net.minestom.server.MinecraftServer;
import net.minestom.server.adventure.MinestomAdventure;
import net.minestom.server.instance.Chunk;
import net.minestom.server.instance.ChunkLoader;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.Section;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockHandler;
import net.minestom.server.instance.palette.Palettes;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.utils.MathUtils;
import net.minestom.server.utils.validate.Check;
import net.minestom.server.world.DimensionType;
import net.minestom.server.world.biome.Biome;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

import static net.minestom.server.coordinate.CoordConversion.SECTION_BLOCK_COUNT;
import static net.minestom.server.coordinate.CoordConversion.chunkIndex;
import static net.minestom.server.coordinate.CoordConversion.chunkToRegion;
import static net.minestom.server.coordinate.CoordConversion.globalToSectionRelative;
import static net.minestom.server.coordinate.CoordConversion.regionIndex;
import static net.minestom.server.instance.Chunk.CHUNK_SIZE_X;
import static net.minestom.server.instance.Chunk.CHUNK_SIZE_Z;

public class AnvilLoader implements ChunkLoader {
    private final static Logger LOGGER = LoggerFactory.getLogger(AnvilLoader.class);
    private static final CompoundBinaryTag[] BLOCK_STATE_ID_2_OBJECT_CACHE = new CompoundBinaryTag[Block.statesCount()];

    private final ReentrantLock fileCreationLock = new ReentrantLock();
    private final Map<String, RegionFile> alreadyLoaded = new ConcurrentHashMap<>();
    private final Path path;
    private final Path levelPath;
    private final Path regionPath;

    /**
     * Represents the chunks currently loaded per region. Used to determine when a region file can be unloaded.
     * <p>
     * RegionIndex = Set<ChunkIndex>
     */
    private final Long2ObjectOpenHashMap<LongSet> perRegionLoadedChunks = new Long2ObjectOpenHashMap<>();
    private final ReentrantLock perRegionLoadedChunksLock = new ReentrantLock();

    /**
     * Creates a new AnvilLoader for the given world path and dimension.
     * @param path The path to the world
     * @param dimension The key for the dimension. Use {@link DimensionType} for getting vanilla keys for dimensions.
     */
    public AnvilLoader(Path path, Key dimension) {
        this.path = path;
        this.levelPath = path.resolve("level.dat");
        this.regionPath = path.resolve("dimensions").resolve(dimension.namespace()).resolve(dimension.value()).resolve("region");
    }

    /**
     * @deprecated This creates the AnvilLoader for worlds created before 26.1. Use {@link #AnvilLoader(Path, Key)} instead.
     * @param path The path to the world
     */
    @Deprecated(forRemoval = true)
    public AnvilLoader(Path path) {
        this.path = path;
        this.levelPath = path.resolve("level.dat");
        this.regionPath = path.resolve("region");
    }

    /**
     * @deprecated This creates the AnvilLoader for worlds created before 26.1. Use {@link #AnvilLoader(Path, Key)} instead.
     * @param path The path to the world
     */
    @Deprecated(forRemoval = true)
    public AnvilLoader(String path) {
        this(Path.of(path));
    }

    @Override
    public void loadInstance(Instance instance) {
        if (!Files.exists(levelPath)) {
            return;
        }
        try (InputStream is = Files.newInputStream(levelPath)) {
            final CompoundBinaryTag tag = BinaryTagIO.reader().readNamed(is, BinaryTagIO.Compression.GZIP).getValue();
            Files.copy(levelPath, path.resolve("level.dat_old"), StandardCopyOption.REPLACE_EXISTING);
            instance.tagHandler().updateContent(tag);
        } catch (IOException e) {
            MinecraftServer.getExceptionManager().handleException(e);
        }
    }

    @Override
    public @Nullable Chunk loadChunk(Instance instance, int chunkX, int chunkZ) {
        if (!Files.exists(path)) {
            // No world folder
            return null;
        }
        try {
            return loadMCA(instance, chunkX, chunkZ);
        } catch (Exception e) {
            MinecraftServer.getExceptionManager().handleException(e);
            return null;
        }
    }

    private @Nullable Chunk loadMCA(Instance instance, int chunkX, int chunkZ) throws IOException {
        final RegionFile mcaFile = getMCAFile(chunkX, chunkZ);
        if (mcaFile == null) return null;
        final CompoundBinaryTag chunkData = mcaFile.readChunkData(chunkX, chunkZ);
        if (chunkData == null) return null;

        // Load the chunk data (assuming it is fully generated)
        final Chunk chunk = instance.getChunkSupplier().createChunk(instance, chunkX, chunkZ);
        chunk.lockWriteLock();
        try {
            final String status = chunkData.getString("status");
            // TODO: Should we handle other statuses?
            if (status.isEmpty() || "minecraft:full".equals(status)) {
                // Blocks + Biomes
                loadSections(chunk, chunkData);
                // Block entities
                loadBlockEntities(chunk, chunkData);
                chunk.loadHeightmapsFromNBT(chunkData.getCompound("Heightmaps"));
            } else {
                LOGGER.warn("Skipping partially generated chunk at {}, {} with status {}", chunkX, chunkZ, status);
            }
            CompoundBinaryTag handlerData = CompoundBinaryTag.builder()
                    .put(chunkData)
                    .remove("Heightmaps")
                    .remove("sections")
                    .remove("sections")
                    .remove("block_entities")
                    .build();
            chunk.tagHandler().updateContent(handlerData);
        } finally {
            chunk.unlockWriteLock();
        }

        // Cache the index of the loaded chunk
        perRegionLoadedChunksLock.lock();
        try {
            final int regionX = chunkToRegion(chunkX), regionZ = chunkToRegion(chunkZ);
            final long regionIndex = regionIndex(regionX, regionZ);
            var chunks = perRegionLoadedChunks.computeIfAbsent(regionIndex, _ -> new LongOpenHashSet()); // region cache may have been removed on another thread due to unloadChunk
            final long chunkIndex = chunkIndex(chunkX, chunkZ);
            chunks.add(chunkIndex);
        } finally {
            perRegionLoadedChunksLock.unlock();
        }
        return chunk;
    }

    private @Nullable RegionFile getMCAFile(int chunkX, int chunkZ) {
        final int regionX = chunkToRegion(chunkX), regionZ = chunkToRegion(chunkZ);
        final String fileName = RegionFile.getFileName(regionX, regionZ);

        final RegionFile loadedFile = alreadyLoaded.get(fileName);
        if (loadedFile != null) return loadedFile;

        perRegionLoadedChunksLock.lock();
        try {
            return alreadyLoaded.computeIfAbsent(fileName, n -> {
                final Path regionPath = this.regionPath.resolve(n);
                if (!Files.exists(regionPath)) {
                    return null;
                }

                try {
                    final long regionIndex = regionIndex(regionX, regionZ);
                    LongSet previousVersion = perRegionLoadedChunks.put(regionIndex, new LongOpenHashSet());
                    assert previousVersion == null : "The AnvilLoader cache should not already have data for this region.";
                    return new RegionFile(regionPath);
                } catch (IOException e) {
                    MinecraftServer.getExceptionManager().handleException(e);
                    return null;
                }
            });
        } finally {
            perRegionLoadedChunksLock.unlock();
        }
    }

    private static void loadSections(Chunk chunk, CompoundBinaryTag chunkData) {
        for (BinaryTag sectionTag : chunkData.getList("sections", BinaryTagTypes.COMPOUND)) {
            if (!(sectionTag instanceof CompoundBinaryTag sectionData)) {
                LOGGER.warn("Invalid section tag in chunk data: {}", sectionTag);
                continue;
            }

            final int sectionY = sectionData.getInt("Y", Integer.MIN_VALUE);
            Check.stateCondition(sectionY == Integer.MIN_VALUE, "Missing section Y value");
            if (sectionY < chunk.getMinSection() || sectionY >= chunk.getMaxSection()) {
                // Vanilla stores a section below and above the world for lighting, throw it out.
                continue;
            }

            final Section section = chunk.getSection(sectionY);

            // Lighting
            if (sectionData.get("SkyLight") instanceof ByteArrayBinaryTag skyLightTag && skyLightTag.size() == 2048) {
                section.skyLight().set(skyLightTag.value());
            }
            if (sectionData.get("BlockLight") instanceof ByteArrayBinaryTag blockLightTag && blockLightTag.size() == 2048) {
                section.blockLight().set(blockLightTag.value());
            }

            {   // Biomes
                final CompoundBinaryTag biomesTag = sectionData.getCompound("biomes");
                final ListBinaryTag biomePaletteTag = biomesTag.getList("palette", BinaryTagTypes.STRING);
                int[] convertedBiomePalette = loadBiomePalette(chunk.getInstance().registries().biome(), biomePaletteTag);
                if (convertedBiomePalette.length == 1) {
                    // One solid block, no need to check the data
                    section.biomePalette().fill(convertedBiomePalette[0]);
                } else if (convertedBiomePalette.length > 1) {
                    final long[] packedIndices = biomesTag.getLongArray("data");
                    Check.stateCondition(packedIndices.length == 0, "Missing packed biomes data");
                    final int bitsPerEntry = MathUtils.bitsToRepresent(convertedBiomePalette.length - 1);
                    if (packedIndices.length == Palettes.arrayLength(4, bitsPerEntry)) {
                        // TODO remove with 26.3 world support, those sections store one biome per 4x4x4 cell
                        final int[] cellIndices = new int[64];
                        Palettes.unpack(cellIndices, packedIndices, bitsPerEntry);
                        section.biomePalette().setAll((x, y, z) ->
                                convertedBiomePalette[cellIndices[(y >> 2) << 4 | (z >> 2) << 2 | x >> 2]]);
                    } else {
                        section.biomePalette().load(convertedBiomePalette, packedIndices);
                    }
                }
            }

            {   // Blocks
                final CompoundBinaryTag blockStatesTag = sectionData.getCompound("block_states");
                final ListBinaryTag blockPaletteTag = blockStatesTag.getList("palette").unwrapHeterogeneity();
                final int[] convertedPalette = loadBlockPalette(blockPaletteTag);
                if (blockPaletteTag.size() == 1) {
                    // One solid block, no need to check the data
                    section.blockPalette().fill(convertedPalette[0]);
                } else if (blockPaletteTag.size() > 1) {
                    final long[] packedStates = blockStatesTag.getLongArray("data");
                    Check.stateCondition(packedStates.length == 0, "Missing packed states data");
                    section.blockPalette().load(convertedPalette, packedStates);
                }
            }
        }
    }

    private static int[] loadBlockPalette(ListBinaryTag paletteTag) {
        final int length = paletteTag.size();
        int[] convertedPalette = new int[length];
        for (int i = 0; i < length; i++) {
            final String blockName;
            CompoundBinaryTag propertiesNBT = CompoundBinaryTag.empty();
            switch (paletteTag.get(i)) {
                case StringBinaryTag nameTag -> blockName = nameTag.value();
                case CompoundBinaryTag paletteEntry -> {
                    // TODO: Drop the Name and Properties fallbacks with 26.2 world support.
                    blockName = paletteEntry.getString("id", paletteEntry.getString("Name"));
                    propertiesNBT = paletteEntry.getCompound("properties");
                    if (propertiesNBT.isEmpty()) propertiesNBT = paletteEntry.getCompound("Properties");
                }
                case BinaryTag tag -> throw new IllegalStateException("Invalid block state " + tag);
            }
            if (blockName.equals("minecraft:air")) {
                convertedPalette[i] = Block.AIR.stateId();
            } else {
                Block block = Objects.requireNonNull(Block.fromKey(blockName), "Unknown block " + blockName);
                // Properties
                if (!propertiesNBT.isEmpty()) {
                    final Map<String, String> properties = HashMap.newHashMap(propertiesNBT.size());
                    for (var property : propertiesNBT) {
                        if (property.getValue() instanceof StringBinaryTag propertyValue) {
                            properties.put(property.getKey(), propertyValue.value());
                        } else {
                            try {
                                LOGGER.warn("Fail to parse block state properties {}, expected a string tag for {}, but contents were {}",
                                        propertiesNBT, property.getKey(), MinestomAdventure.tagStringIO().asString(property.getValue()));
                            } catch (IOException _) {
                                LOGGER.warn("Fail to parse block state properties {}, expected a string tag for {}, but contents were a {} tag", propertiesNBT, property.getKey(), property.getValue());
                            }
                        }
                    }
                    block = block.withProperties(properties);
                }

                convertedPalette[i] = block.stateId();
            }
        }
        return convertedPalette;
    }

    private static int[] loadBiomePalette(DynamicRegistry<Biome> biomeRegistry, ListBinaryTag paletteTag) {
        final int length = paletteTag.size();
        int[] convertedPalette = new int[length];
        for (int i = 0; i < length; i++) {
            final String name = paletteTag.getString(i);
            int biomeId = biomeRegistry.getId(RegistryKey.of(name));
            if (biomeId == -1) biomeId = biomeRegistry.getId(Biome.PLAINS);
            convertedPalette[i] = biomeId;
        }
        return convertedPalette;
    }

    private static void loadBlockEntities(Chunk loadedChunk, CompoundBinaryTag chunkData) {
        for (BinaryTag blockEntityTag : chunkData.getList("block_entities", BinaryTagTypes.COMPOUND)) {
            if (!(blockEntityTag instanceof CompoundBinaryTag blockEntity)) {
                LOGGER.warn("Invalid block entity tag in chunk data: {}", blockEntityTag);
                continue;
            }
            final int x = blockEntity.getInt("x"), y = blockEntity.getInt("y"), z = blockEntity.getInt("z");
            final int localX = globalToSectionRelative(x), localY = globalToSectionRelative(y), localZ = globalToSectionRelative(z);
            Section section = loadedChunk.getSectionAt(y);
            final int stateId = section.blockPalette().get(localX, localY, localZ);
            Block block = Block.fromStateId(stateId);
            assert block != null;
            // Load the block handler if the id is present
            if (blockEntity.get("id") instanceof StringBinaryTag blockEntityId) {
                final BlockHandler handler = MinecraftServer.getBlockManager().getHandlerOrDummy(blockEntityId.value());
                block = block.withHandler(handler);
            }
            // Remove anvil tags
            CompoundBinaryTag trimmedTag = CompoundBinaryTag.builder()
                    .put(blockEntity)
                    .remove("id").remove("keepPacked")
                    .remove("x").remove("y").remove("z")
                    .build();

            // Place block
            final Block finalBlock = !trimmedTag.isEmpty() ? block.withNbt(trimmedTag) : block;
            loadedChunk.setBlock(x, y, z, finalBlock);
        }
    }

    @Override
    public void saveInstance(Instance instance) {
        final CompoundBinaryTag nbt = instance.tagHandler().asCompound();
        if (nbt.isEmpty()) {
            // Instance has no data
            return;
        }
        try (OutputStream os = Files.newOutputStream(levelPath, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            BinaryTagIO.writer().writeNamed(Map.entry("", nbt), os, BinaryTagIO.Compression.GZIP);
        } catch (IOException e) {
            MinecraftServer.getExceptionManager().handleException(e);
        }
    }

    @Override
    public void saveChunk(Chunk chunk) {
        final int chunkX = chunk.getChunkX(), chunkZ = chunk.getChunkZ();
        final int regionX = chunkToRegion(chunkX), regionZ = chunkToRegion(chunkZ);
        final long chunkIndex = chunkIndex(chunkX, chunkZ);
        final long regionIndex = regionIndex(regionX, regionZ);

        // Find the region file or create an empty one if missing
        RegionFile mcaFile;
        fileCreationLock.lock();
        try {
            mcaFile = getMCAFile(chunkX, chunkZ);

            if (mcaFile == null) {
                final String regionFileName = RegionFile.getFileName(regionX, regionZ);
                try {
                    Path regionFile = regionPath.resolve(regionFileName);
                    if (!Files.exists(regionFile)) {
                        Files.createDirectories(regionFile.getParent());
                        Files.createFile(regionFile);
                    }

                    mcaFile = new RegionFile(regionFile);
                    alreadyLoaded.put(regionFileName, mcaFile);
                } catch (IOException e) {
                    LOGGER.error("Failed to create region file for {}, {}", chunkX, chunkZ, e);
                    MinecraftServer.getExceptionManager().handleException(e);
                    return;
                }
            }
        } finally {
            fileCreationLock.unlock();

            this.perRegionLoadedChunksLock.lock();
            try {
                this.perRegionLoadedChunks.computeIfAbsent(regionIndex, _ -> new LongOpenHashSet())
                        .add(chunkIndex);
            } finally {
                this.perRegionLoadedChunksLock.unlock();
            }
        }

        try {
            final CompoundBinaryTag.Builder chunkData = CompoundBinaryTag.builder();

            chunkData.put(chunk.tagHandler().asCompound());

            chunkData.putInt("DataVersion", MinecraftServer.DATA_VERSION);
            chunkData.putInt("xPos", chunkX);
            chunkData.putInt("zPos", chunkZ);
            chunkData.putInt("yPos", chunk.getMinSection());
            chunkData.putString("status", "minecraft:full");
            chunkData.putLong("LastUpdate", chunk.getInstance().getWorldAge());

            saveSectionData(chunk, chunkData);

            mcaFile.writeChunkData(chunkX, chunkZ, chunkData.build());
        } catch (IOException e) {
            LOGGER.error("Failed to save chunk {}, {}", chunkX, chunkZ, e);
            MinecraftServer.getExceptionManager().handleException(e);
        }
    }

    private static void saveSectionData(Chunk chunk, CompoundBinaryTag.Builder chunkData) {
        final DynamicRegistry<Biome> biomeRegistry = chunk.getInstance().registries().biome();
        final ListBinaryTag.Builder<CompoundBinaryTag> sections = ListBinaryTag.builder(BinaryTagTypes.COMPOUND);
        final ListBinaryTag.Builder<CompoundBinaryTag> blockEntities = ListBinaryTag.builder(BinaryTagTypes.COMPOUND);

        // Block & Biome arrays reused for each chunk
        List<BinaryTag> biomePalette = new ArrayList<>();
        IntList biomePaletteIndices = new IntArrayList();
        int[] biomeIndices = new int[SECTION_BLOCK_COUNT];

        List<BinaryTag> blockPaletteEntries = new ArrayList<>();
        IntList blockPaletteIndices = new IntArrayList(); // Map block indices by state id to avoid doing a deep comparison on every block tag
        int[] blockIndices = new int[SECTION_BLOCK_COUNT];

        chunk.lockWriteLock();
        try {
            for (int sectionY = chunk.getMinSection(); sectionY < chunk.getMaxSection(); sectionY++) {
                final Section section = chunk.getSection(sectionY);

                final CompoundBinaryTag.Builder sectionData = CompoundBinaryTag.builder();
                sectionData.putByte("Y", (byte) sectionY);

                // Lighting
                byte[] skyLight = section.skyLight().array();
                if (skyLight != null && skyLight.length > 0) sectionData.putByteArray("SkyLight", skyLight);
                byte[] blockLight = section.blockLight().array();
                if (blockLight != null && blockLight.length > 0) sectionData.putByteArray("BlockLight", blockLight);

                final int globalSectionY = sectionY * 16;
                // Retrieve block data
                if (section.blockPalette().singleValue() != -1) {
                    final Block block = Block.fromStateId(section.blockPalette().singleValue());
                    assert block != null;
                    final CompoundBinaryTag blockState = blockStateNbt(block);
                    blockPaletteEntries.add(blockState);
                } else {
                    section.blockPalette().getAll((x, y, z, value) -> {
                        Block block = chunk.getBlock(x, globalSectionY + y, z, Block.Getter.Condition.CACHED);
                        if (block == null) block = Block.fromStateId(value);
                        assert block != null;
                        final CompoundBinaryTag blockState = blockStateNbt(block);
                        int blockPaletteIndex = blockPaletteIndices.indexOf(value);
                        if (blockPaletteIndex == -1) {
                            blockPaletteIndex = blockPaletteEntries.size();
                            blockPaletteEntries.add(blockState);
                            blockPaletteIndices.add(value);
                        }
                        final int blockIndex = x + y * 16 * 16 + z * 16;
                        blockIndices[blockIndex] = blockPaletteIndex;

                        // Add block entity if present
                        final BlockHandler handler = block.handler();
                        final CompoundBinaryTag originalNBT = block.nbt();
                        if (originalNBT != null || handler != null) {
                            CompoundBinaryTag.Builder blockEntityTag = CompoundBinaryTag.builder();
                            if (originalNBT != null) blockEntityTag.put(originalNBT);
                            if (handler != null) blockEntityTag.putString("id", handler.getKey().asString());
                            blockEntityTag.putInt("x", x + CHUNK_SIZE_X * chunk.getChunkX());
                            blockEntityTag.putInt("y", y + globalSectionY);
                            blockEntityTag.putInt("z", z + CHUNK_SIZE_Z * chunk.getChunkZ());
                            blockEntityTag.putByte("keepPacked", (byte) 0);
                            blockEntities.add(blockEntityTag.build());
                        }
                    });
                }
                // Retrieve biome data
                if (section.biomePalette().singleValue() != -1) {
                    final RegistryKey<Biome> biomeKey = biomeRegistry
                            .getKey(section.biomePalette().singleValue());
                    assert biomeKey != null;
                    final BinaryTag biomeName = StringBinaryTag.stringBinaryTag(biomeKey.key().asString());
                    biomePalette.add(biomeName);
                } else {
                    section.biomePalette().getAll((x, y, z, value) -> {
                        int biomePaletteIndex = biomePaletteIndices.indexOf(value);
                        if (biomePaletteIndex == -1) {
                            final RegistryKey<Biome> biomeKey = biomeRegistry.getKey(value);
                            assert biomeKey != null;
                            biomePaletteIndex = biomePalette.size();
                            biomePalette.add(StringBinaryTag.stringBinaryTag(biomeKey.key().asString()));
                            biomePaletteIndices.add(value);
                        }
                        final int biomeIndex = x + y * 16 * 16 + z * 16;
                        biomeIndices[biomeIndex] = biomePaletteIndex;
                    });
                }

                // Save the block and biome palettes
                final CompoundBinaryTag.Builder blockStates = CompoundBinaryTag.builder();
                blockStates.put("palette", ListBinaryTag.listBinaryTag(BinaryTagTypes.COMPOUND, blockPaletteEntries));
                if (blockPaletteEntries.size() > 1) {
                    // If there is only one entry we do not need to write the packed indices
                    final int bitsPerEntry = Math.max(4, MathUtils.bitsToRepresent(blockPaletteEntries.size() - 1));
                    blockStates.putLongArray("data", Palettes.pack(blockIndices, bitsPerEntry));
                }
                sectionData.put("block_states", blockStates.build());

                final CompoundBinaryTag.Builder biomes = CompoundBinaryTag.builder();
                biomes.put("palette", ListBinaryTag.listBinaryTag(BinaryTagTypes.STRING, biomePalette));
                if (biomePalette.size() > 1) {
                    // If there is only one entry we do not need to write the packed indices
                    final int bitsPerEntry = MathUtils.bitsToRepresent(biomePalette.size() - 1);
                    biomes.putLongArray("data", Palettes.pack(biomeIndices, bitsPerEntry));
                }
                sectionData.put("biomes", biomes.build());

                biomePalette.clear();
                biomePaletteIndices.clear();
                blockPaletteEntries.clear();
                blockPaletteIndices.clear();

                sections.add(sectionData.build());
            }
        } finally {
            chunk.unlockWriteLock();
        }

        chunkData.put("sections", sections.build());
        chunkData.put("block_entities", blockEntities.build());
    }

    private static CompoundBinaryTag blockStateNbt(final Block block) {
        final int stateId = block.stateId();
        CompoundBinaryTag result = BLOCK_STATE_ID_2_OBJECT_CACHE[stateId];
        if (result == null) result = BLOCK_STATE_ID_2_OBJECT_CACHE[stateId] = blockStateNbtCompute(block);
        return result;
    }

    private static CompoundBinaryTag blockStateNbtCompute(final Block block) {
        final CompoundBinaryTag.Builder tag = CompoundBinaryTag.builder();
        tag.putString("id", block.name());
        final Map<String, String> blockProperties = block.properties();
        if (!blockProperties.isEmpty()) {
            final Map<String, String> defaultProperties = block.defaultState().properties();
            final CompoundBinaryTag.Builder propertiesTag = CompoundBinaryTag.builder();
            for (Map.Entry<String, String> entry : blockProperties.entrySet()) {
                final String key = entry.getKey(), value = entry.getValue();
                if (defaultProperties.get(key).equals(value))
                    continue; // Skip default values
                propertiesTag.putString(key, value);
            }
            CompoundBinaryTag properties = propertiesTag.build();
            if (!properties.isEmpty()) tag.put("properties", properties);
        }
        return tag.build();
    }

    /**
     * Unload a given chunk. Also unloads a region when no chunk from that region is loaded.
     *
     * @param chunk the chunk to unload
     */
    @Override
    public void unloadChunk(Chunk chunk) {
        final int regionX = chunkToRegion(chunk.getChunkX()), regionZ = chunkToRegion(chunk.getChunkZ());
        final long regionIndex = regionIndex(regionX, regionZ);

        perRegionLoadedChunksLock.lock();
        try {
            LongSet chunks = perRegionLoadedChunks.get(regionIndex);
            if (chunks != null) { // if null, trying to unload a chunk from a region that was not created by the AnvilLoader
                // don't check return value, trying to unload a chunk not created by the AnvilLoader is valid
                final long chunkIndex = chunkIndex(chunk.getChunkX(), chunk.getChunkZ());
                chunks.remove(chunkIndex);

                if (chunks.isEmpty()) {
                    perRegionLoadedChunks.remove(regionIndex);
                    RegionFile regionFile = alreadyLoaded.remove(RegionFile.getFileName(regionX, regionZ));
                    if (regionFile != null) {
                        try {
                            regionFile.close();
                        } catch (IOException e) {
                            MinecraftServer.getExceptionManager().handleException(e);
                        }
                    }
                }
            }
        } finally {
            perRegionLoadedChunksLock.unlock();
        }
    }

    @Override
    public boolean supportsParallelLoading() {
        return true;
    }

    @Override
    public boolean supportsParallelSaving() {
        return true;
    }
}
