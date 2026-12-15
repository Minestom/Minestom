package net.minestom.server.listener;

import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.minestom.server.codec.Transcoder;
import net.minestom.server.component.DataComponent;
import net.minestom.server.component.DataComponentMap;
import net.minestom.server.component.DataComponents;
import net.minestom.server.coordinate.BlockVec;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.entity.GameMode;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.player.PlayerChangeDiggingDirectionEvent;
import net.minestom.server.event.player.PlayerStabEvent;
import net.minestom.server.event.player.PlayerStartDiggingEvent;
import net.minestom.server.instance.Instance;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.predicate.BlockPredicate;
import net.minestom.server.instance.block.predicate.ComponentPredicateSet;
import net.minestom.server.instance.block.predicate.DataComponentPredicate;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.BlockPredicates;
import net.minestom.server.item.component.EnchantmentList;
import net.minestom.server.item.enchant.Enchantment;
import net.minestom.server.item.enchant.EnchantmentTags;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.network.packet.server.play.AcknowledgeBlockChangePacket;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.RegistryTranscoder;
import net.minestom.server.world.DimensionType;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

@EnvTest
public class PlayerActionListenerIntegrationTest {

    @Test
    public void testStabInvalidWeapon(Env env) {
        var instance = env.createFlatInstance();
        var player = env.createPlayer(instance, new Pos(0, 0, 0));

        var tracker = env.trackEvent(PlayerStabEvent.class, EventFilter.PLAYER, player);

        PlayerActionListener.playerActionListener(new ClientPlayerActionPacket(
                ClientPlayerActionPacket.Status.STAB,
                Vec.ZERO, BlockFace.NORTH, 0
        ), player);
        tracker.assertEmpty();
    }

    @Test
    public void testStabWithWeapon(Env env) {
        var instance = env.createFlatInstance();
        var player = env.createPlayer(instance, new Pos(0, 0, 0));
        player.setItemInMainHand(ItemStack.of(Material.NETHERITE_SPEAR));

        var tracker = env.trackEvent(PlayerStabEvent.class, EventFilter.PLAYER, player);
        PlayerActionListener.playerActionListener(new ClientPlayerActionPacket(
                ClientPlayerActionPacket.Status.STAB,
                Vec.ZERO, BlockFace.NORTH, 0
        ), player);

        tracker.assertSingle();
    }

    @Test
    public void changedDiggingDirectionIsAcknowledged(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var acks = connection.trackIncoming(AcknowledgeBlockChangePacket.class);
        var events = env.trackEvent(PlayerChangeDiggingDirectionEvent.class, EventFilter.PLAYER, player);
        player.addPacketToQueue(new ClientPlayerActionPacket(
                ClientPlayerActionPacket.Status.CHANGED_DIGGING_DIRECTION,
                new Pos(0, 39, 0), BlockFace.EAST, 7
        ));
        player.interpretPacketQueue();

        acks.assertSingle(ack -> assertEquals(7, ack.sequence()));
        events.assertSingle(event -> {
            assertEquals(new BlockVec(0, 39, 0), event.getBlockPosition());
            assertEquals(BlockFace.EAST, event.getBlockFace());
            assertEquals(Block.STONE, event.getBlock());
        });
    }

    @Test
    public void changedDiggingDirectionInUnloadedChunkIsIgnored(Env env) {
        var instance = env.createFlatInstance();
        var connection = env.createConnection();
        var player = connection.connect(instance, new Pos(0, 42, 0));

        var acks = connection.trackIncoming(AcknowledgeBlockChangePacket.class);
        var events = env.trackEvent(PlayerChangeDiggingDirectionEvent.class, EventFilter.PLAYER, player);
        player.addPacketToQueue(new ClientPlayerActionPacket(
                ClientPlayerActionPacket.Status.CHANGED_DIGGING_DIRECTION,
                new Pos(10_000, 39, 10_000), BlockFace.EAST, 7
        ));
        player.interpretPacketQueue();

        acks.assertEmpty();
        events.assertEmpty();
    }

    @Test
    public void canBreakUsesInstanceRegistries(Env env) {
        final Registries registries = env.process().registries();
        // The instance knows sharpness but not the tag that lists it
        record Untagged(Registries registries, DynamicRegistry<Enchantment> enchantment) implements Registries.Delegating {
        }
        final Registries untagged = new Untagged(registries, DynamicRegistry.fromMap(registries.enchantment().key(),
                Map.entry(Enchantment.SHARPNESS.key(), Objects.requireNonNull(registries.enchantment().get(Enchantment.SHARPNESS)))));
        final Instance instance = env.process().instance().createInstanceContainer(untagged, DimensionType.OVERWORLD);
        final var player = env.createPlayer(instance, new Pos(0, 41, 0));
        player.setGameMode(GameMode.ADVENTURE);

        final DataComponentMap components = DataComponentMap.builder()
                .set(DataComponents.ENCHANTMENTS, new EnchantmentList(Enchantment.SHARPNESS, 1))
                .build();
        final BinaryTag componentsTag = DataComponent.MAP_NBT_TYPE
                .encode(new RegistryTranscoder<>(Transcoder.NBT, registries), components).orElseThrow();
        instance.setBlock(0, 40, 0, Block.CHEST.withNbt(CompoundBinaryTag.builder().put("components", componentsTag).build()));
        final BlockPredicate predicate = new BlockPredicate(new ComponentPredicateSet(List.of(
                new DataComponentPredicate.Enchantments(List.of(
                        new DataComponentPredicate.EnchantmentListPredicate(EnchantmentTags.EXCLUSIVE_SET_DAMAGE, null))))));
        player.setItemInMainHand(ItemStack.builder(Material.DIAMOND_PICKAXE)
                .set(DataComponents.CAN_BREAK, new BlockPredicates(predicate))
                .build());

        var tracker = env.trackEvent(PlayerStartDiggingEvent.class, EventFilter.PLAYER, player);
        PlayerActionListener.playerActionListener(new ClientPlayerActionPacket(
                ClientPlayerActionPacket.Status.STARTED_DIGGING,
                new Vec(0, 40, 0), BlockFace.TOP, 0
        ), player);

        tracker.assertEmpty();
    }

}
