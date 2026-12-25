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
import net.minestom.server.entity.Player;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.event.EventFilter;
import net.minestom.server.event.item.PlayerCancelItemUseEvent;
import net.minestom.server.event.player.PlayerChangeDiggingDirectionEvent;
import net.minestom.server.event.player.PlayerStabEvent;
import net.minestom.server.event.player.PlayerStartDiggingEvent;
import net.minestom.server.event.player.PlayerSwapItemEvent;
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
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import net.minestom.server.network.packet.server.play.AcknowledgeBlockChangePacket;
import net.minestom.server.registry.DynamicRegistry;
import net.minestom.server.registry.Registries;
import net.minestom.server.registry.RegistryTranscoder;
import net.minestom.server.world.DimensionType;
import net.minestom.testing.Env;
import net.minestom.testing.EnvTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @ParameterizedTest
    @EnumSource(PlayerHand.class)
    public void swapItemHandStopsItemUse(PlayerHand hand, Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        startUsingShield(player, hand);

        var cancelUses = env.trackEvent(PlayerCancelItemUseEvent.class, EventFilter.PLAYER, player);
        sendAction(player, ClientPlayerActionPacket.Status.SWAP_ITEM_HAND);

        assertEquals(Material.SHIELD, player.getItemInHand(hand == PlayerHand.MAIN ? PlayerHand.OFF : PlayerHand.MAIN).material());
        assertFalse(player.isUsingItem());
        assertFalse(player.getPlayerMeta().isHandActive());
        cancelUses.assertEmpty();
    }

    @Test
    public void cancelledSwapItemHandKeepsItemUse(Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        startUsingShield(player, PlayerHand.MAIN);

        player.eventNode().addListener(PlayerSwapItemEvent.class, event -> event.setCancelled(true));
        sendAction(player, ClientPlayerActionPacket.Status.SWAP_ITEM_HAND);

        assertEquals(PlayerHand.MAIN, player.getItemUseHand());
        assertTrue(player.getPlayerMeta().isHandActive());
    }

    @ParameterizedTest
    @EnumSource(value = ClientPlayerActionPacket.Status.class, names = {"UPDATE_ITEM_STATE", "CANCEL_USE_ITEM"})
    public void itemUseIsClearedWhenHandIsAlreadyInactive(ClientPlayerActionPacket.Status status, Env env) {
        var player = env.createPlayer(env.createFlatInstance(), new Pos(0, 40, 0));
        startUsingShield(player, PlayerHand.MAIN);

        player.getPlayerMeta().setHandActive(false);
        assertTrue(player.isUsingItem());
        sendAction(player, status);

        assertFalse(player.isUsingItem());
        assertFalse(player.getPlayerMeta().isHandActive());
    }

    private static void startUsingShield(Player player, PlayerHand hand) {
        player.setItemInHand(hand, ItemStack.of(Material.SHIELD));
        UseItemListener.useItemListener(new ClientUseItemPacket(hand, 0, 0f, 0f), player);
        assertEquals(hand, player.getItemUseHand());
        assertTrue(player.getPlayerMeta().isHandActive());
    }

    private static void sendAction(Player player, ClientPlayerActionPacket.Status status) {
        PlayerActionListener.playerActionListener(new ClientPlayerActionPacket(status, Vec.ZERO, BlockFace.NORTH, 0), player);
    }

}
