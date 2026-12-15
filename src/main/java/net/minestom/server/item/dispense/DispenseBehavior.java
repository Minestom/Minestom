package net.minestom.server.item.dispense;

import net.kyori.adventure.key.Key;
import net.minestom.server.codec.Codec;
import net.minestom.server.codec.StructCodec;
import net.minestom.server.coordinate.Point;
import net.minestom.server.instance.block.transformer.BlockTransformer;
import net.minestom.server.registry.BuiltinRegistries;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Holder;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.Registry;
import net.minestom.server.registry.RegistryKey;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.utils.FloatProvider;
import net.minestom.server.utils.validate.Check;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What a dispenser does with an item, set with {@link net.minestom.server.component.DataComponents#DISPENSE_BEHAVIOR}.
 * <p>
 * The dispenser tries each action in order until one succeeds.
 */
public sealed interface DispenseBehavior extends Holder.Direct<DispenseBehavior>, DispenseBehaviors
        permits DispenseBehaviorImpl {
    Codec<DispenseBehavior> REGISTRY_CODEC = Action.CODEC.list()
            .transform(DispenseBehavior::create, DispenseBehavior::actions);

    Codec<Holder<DispenseBehavior>> CODEC = Holder.codec(Registries::dispenseBehavior, REGISTRY_CODEC);

    /**
     * Creates a dispense behavior.
     *
     * @param actions the actions in the order they are tried
     * @return the dispense behavior
     */
    static DispenseBehavior create(List<Action> actions) {
        return new DispenseBehaviorImpl(actions);
    }

    /**
     * Creates a builder for a dispense behavior with no actions.
     *
     * @return the builder
     */
    static Builder builder() {
        return new Builder();
    }

    /**
     * Creates a new registry for dispense behaviors, loading the vanilla behaviors.
     *
     * @see net.minestom.server.MinecraftServer to get an existing instance of the registry
     */
    @ApiStatus.Internal
    static DynamicRegistry<DispenseBehavior> createDefaultRegistry(Registries registries) {
        return DynamicRegistry.create(BuiltinRegistries.DISPENSE_BEHAVIOR, REGISTRY_CODEC, registries);
    }

    @Unmodifiable List<Action> actions();

    final class Builder {
        private final List<Action> actions = new ArrayList<>();

        private Builder() {
        }

        /**
         * Adds an action, tried after the actions already added.
         *
         * @param action the action to add
         * @return this builder
         */
        public Builder action(Action action) {
            actions.add(action);
            return this;
        }

        /**
         * Adds actions in order, tried after the actions already added.
         *
         * @param actions the actions to add
         * @return this builder
         */
        public Builder actions(List<Action> actions) {
            this.actions.addAll(actions);
            return this;
        }

        public DispenseBehavior build() {
            return new DispenseBehaviorImpl(actions);
        }
    }

    /**
     * One action a dispenser may take with an item.
     */
    sealed interface Action permits Basic, ShootProjectile, TransformBlock {
        Registry<StructCodec<? extends Action>> REGISTRY = DynamicRegistry.fromMap(Key.key("dispense_behavior_type"),
                Map.entry(Key.key("brush_armadillo"), Basic.BRUSH_ARMADILLO.codec()),
                Map.entry(Key.key("charge_respawn_anchor"), Basic.CHARGE_RESPAWN_ANCHOR.codec()),
                Map.entry(Key.key("convert_to_mud"), Basic.CONVERT_TO_MUD.codec()),
                Map.entry(Key.key("drop_item"), Basic.DROP_ITEM.codec()),
                Map.entry(Key.key("empty_bucket"), Basic.EMPTY_BUCKET.codec()),
                Map.entry(Key.key("equip"), Basic.EQUIP.codec()),
                Map.entry(Key.key("equip_chest"), Basic.EQUIP_CHEST.codec()),
                Map.entry(Key.key("equip_sulfur_cube"), Basic.EQUIP_SULFUR_CUBE.codec()),
                Map.entry(Key.key("fill_bottle"), Basic.FILL_BOTTLE.codec()),
                Map.entry(Key.key("fill_bucket"), Basic.FILL_BUCKET.codec()),
                Map.entry(Key.key("grow_plant"), Basic.GROW_PLANT.codec()),
                Map.entry(Key.key("ignite"), Basic.IGNITE.codec()),
                Map.entry(Key.key("insert_into_container"), Basic.INSERT_INTO_CONTAINER.codec()),
                Map.entry(Key.key("place_armor_stand"), Basic.PLACE_ARMOR_STAND.codec()),
                Map.entry(Key.key("place_boat"), Basic.PLACE_BOAT.codec()),
                Map.entry(Key.key("place_minecart"), Basic.PLACE_MINECART.codec()),
                Map.entry(Key.key("place_block"), Basic.PLACE_BLOCK.codec()),
                Map.entry(Key.key("shear"), Basic.SHEAR.codec()),
                Map.entry(Key.key("spawn_golem_from_carved_pumpkin"), Basic.SPAWN_GOLEM_FROM_CARVED_PUMPKIN.codec()),
                Map.entry(Key.key("spawn_mob"), Basic.SPAWN_MOB.codec()),
                Map.entry(Key.key("spawn_tnt"), Basic.SPAWN_TNT.codec()),
                Map.entry(Key.key("spawn_wither_from_wither_skeleton_skull"), Basic.SPAWN_WITHER_FROM_WITHER_SKELETON_SKULL.codec()),
                Map.entry(Key.key("shoot_projectile"), ShootProjectile.CODEC),
                Map.entry(Key.key("transform_block"), TransformBlock.CODEC)
        );

        Codec<Action> CODEC = Codec.RegistryTaggedUnion(REGISTRY, Action::codec);

        StructCodec<? extends Action> codec();
    }

    /**
     * Actions that take no settings. Each one is named after what the dispenser does with the item.
     */
    enum Basic implements Action {
        BRUSH_ARMADILLO,
        CHARGE_RESPAWN_ANCHOR,
        CONVERT_TO_MUD,
        DROP_ITEM,
        EMPTY_BUCKET,
        EQUIP,
        EQUIP_CHEST,
        EQUIP_SULFUR_CUBE,
        FILL_BOTTLE,
        FILL_BUCKET,
        GROW_PLANT,
        IGNITE,
        INSERT_INTO_CONTAINER,
        PLACE_ARMOR_STAND,
        PLACE_BOAT,
        PLACE_MINECART,
        PLACE_BLOCK,
        SHEAR,
        SPAWN_GOLEM_FROM_CARVED_PUMPKIN,
        SPAWN_MOB,
        SPAWN_TNT,
        SPAWN_WITHER_FROM_WITHER_SKELETON_SKULL;

        private final StructCodec<Basic> codec = StructCodec.struct(this);

        @Override
        public StructCodec<Basic> codec() {
            return codec;
        }
    }

    /**
     * Shoots the item as a projectile, failing when the item is not a projectile.
     *
     * @param offset      the offset of the spawn position from the center of the dispenser
     * @param scale       how far from the offset the projectile spawns, along the facing of the dispenser
     * @param uncertainty the inaccuracy of the shot, between 0 and 128
     * @param power       the velocity of the shot, between 0 and 128
     * @param sound       the sound played when shooting, or null for the default dispenser launch sound
     */
    record ShootProjectile(Point offset, double scale, float uncertainty, float power,
                           @Nullable Sound sound) implements Action {
        private static final float MAX_VALUE = 128f;

        public static final StructCodec<ShootProjectile> CODEC = StructCodec.struct(
                "offset", Codec.VECTOR3D, ShootProjectile::offset,
                "scale", Codec.DOUBLE, ShootProjectile::scale,
                "uncertainty", Codec.FLOAT, ShootProjectile::uncertainty,
                "power", Codec.FLOAT, ShootProjectile::power,
                "sound", Sound.CODEC.optional(), ShootProjectile::sound,
                ShootProjectile::new);

        public ShootProjectile {
            Check.argCondition(uncertainty < 0 || uncertainty > MAX_VALUE, "Uncertainty must be between 0 and {0}", MAX_VALUE);
            Check.argCondition(power < 0 || power > MAX_VALUE, "Power must be between 0 and {0}", MAX_VALUE);
        }

        @Override
        public StructCodec<ShootProjectile> codec() {
            return CODEC;
        }

        /**
         * The sound played when a projectile is shot.
         *
         * @param sound  the sound to play
         * @param volume the volume, sampled for every shot
         * @param pitch  the pitch, sampled for every shot
         */
        public record Sound(SoundEvent sound, FloatProvider volume, FloatProvider pitch) {
            public static final Codec<Sound> CODEC = StructCodec.struct(
                    "sound", SoundEvent.CODEC, Sound::sound,
                    "volume", FloatProvider.CODEC, Sound::volume,
                    "pitch", FloatProvider.CODEC, Sound::pitch,
                    Sound::new);
        }
    }

    /**
     * Transforms the block in front of the dispenser.
     *
     * @param transformer the key of the block transformer to apply
     */
    record TransformBlock(RegistryKey<BlockTransformer> transformer) implements Action {
        public static final StructCodec<TransformBlock> CODEC = StructCodec.struct(
                "transformer", BlockTransformer.CODEC, TransformBlock::transformer,
                TransformBlock::new);

        @Override
        public StructCodec<TransformBlock> codec() {
            return CODEC;
        }
    }
}
