package net.minestom.server.network;

import com.google.gson.JsonObject;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.resource.ResourcePackStatus;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.minestom.server.advancements.AdvancementAction;
import net.minestom.server.color.TeamColor;
import net.minestom.server.coordinate.Pos;
import net.minestom.server.coordinate.Vec;
import net.minestom.server.crypto.ArgumentSignatures;
import net.minestom.server.crypto.ChatSession;
import net.minestom.server.crypto.FilterMask;
import net.minestom.server.crypto.LastSeenMessages;
import net.minestom.server.crypto.MessageSignature;
import net.minestom.server.crypto.PlayerPublicKey;
import net.minestom.server.crypto.SignedMessageBody;
import net.minestom.server.dialog.Dialog;
import net.minestom.server.dialog.DialogAction;
import net.minestom.server.dialog.DialogActionButton;
import net.minestom.server.dialog.DialogAfterAction;
import net.minestom.server.dialog.DialogInput;
import net.minestom.server.dialog.DialogMetadata;
import net.minestom.server.entity.EntityType;
import net.minestom.server.entity.EquipmentSlot;
import net.minestom.server.entity.GameMode;
import net.minestom.server.entity.MainHand;
import net.minestom.server.entity.Metadata;
import net.minestom.server.entity.PlayerHand;
import net.minestom.server.entity.PlayerSkin;
import net.minestom.server.entity.RelativeFlags;
import net.minestom.server.entity.damage.DamageType;
import net.minestom.server.instance.block.Block;
import net.minestom.server.instance.block.BlockEntityType;
import net.minestom.server.instance.block.BlockFace;
import net.minestom.server.instance.block.SignTextSlot;
import net.minestom.server.instance.gamerule.GameRule;
import net.minestom.server.item.ItemStack;
import net.minestom.server.item.Material;
import net.minestom.server.item.component.SwingAnimation;
import net.minestom.server.message.ChatMessageType;
import net.minestom.server.network.debug.DebugSubscription;
import net.minestom.server.network.debug.info.DebugHiveInfo;
import net.minestom.server.network.debug.info.DebugPathInfo;
import net.minestom.server.network.debug.info.DebugPoiInfo;
import net.minestom.server.network.packet.PacketParser;
import net.minestom.server.network.packet.PacketRegistry;
import net.minestom.server.network.packet.PacketVanilla;
import net.minestom.server.network.packet.client.ClientPacket;
import net.minestom.server.network.packet.client.common.ClientCookieResponsePacket;
import net.minestom.server.network.packet.client.common.ClientCustomClickActionPacket;
import net.minestom.server.network.packet.client.common.ClientKeepAlivePacket;
import net.minestom.server.network.packet.client.common.ClientPingRequestPacket;
import net.minestom.server.network.packet.client.common.ClientPluginMessagePacket;
import net.minestom.server.network.packet.client.common.ClientPongPacket;
import net.minestom.server.network.packet.client.common.ClientResourcePackStatusPacket;
import net.minestom.server.network.packet.client.common.ClientSettingsPacket;
import net.minestom.server.network.packet.client.configuration.ClientAcceptCodeOfConductPacket;
import net.minestom.server.network.packet.client.configuration.ClientFinishConfigurationPacket;
import net.minestom.server.network.packet.client.configuration.ClientSelectKnownPacksPacket;
import net.minestom.server.network.packet.client.handshake.ClientHandshakePacket;
import net.minestom.server.network.packet.client.login.ClientEncryptionResponsePacket;
import net.minestom.server.network.packet.client.login.ClientLoginAcknowledgedPacket;
import net.minestom.server.network.packet.client.login.ClientLoginPluginResponsePacket;
import net.minestom.server.network.packet.client.login.ClientLoginStartPacket;
import net.minestom.server.network.packet.client.login.ClientOptionsAppliedPacket;
import net.minestom.server.network.packet.client.play.ClientAdvancementTabPacket;
import net.minestom.server.network.packet.client.play.ClientAttackPacket;
import net.minestom.server.network.packet.client.play.ClientChangeDifficultyPacket;
import net.minestom.server.network.packet.client.play.ClientChangeGameModePacket;
import net.minestom.server.network.packet.client.play.ClientChatAckPacket;
import net.minestom.server.network.packet.client.play.ClientChatMessagePacket;
import net.minestom.server.network.packet.client.play.ClientChatSessionUpdatePacket;
import net.minestom.server.network.packet.client.play.ClientChunkBatchReceivedPacket;
import net.minestom.server.network.packet.client.play.ClientClickWindowButtonPacket;
import net.minestom.server.network.packet.client.play.ClientClickWindowPacket;
import net.minestom.server.network.packet.client.play.ClientCloseWindowPacket;
import net.minestom.server.network.packet.client.play.ClientCommandChatPacket;
import net.minestom.server.network.packet.client.play.ClientConfigurationAckPacket;
import net.minestom.server.network.packet.client.play.ClientCreativeInventoryActionPacket;
import net.minestom.server.network.packet.client.play.ClientDebugSubscriptionRequestPacket;
import net.minestom.server.network.packet.client.play.ClientEditBookPacket;
import net.minestom.server.network.packet.client.play.ClientEntityActionPacket;
import net.minestom.server.network.packet.client.play.ClientGenerateStructurePacket;
import net.minestom.server.network.packet.client.play.ClientHeldItemChangePacket;
import net.minestom.server.network.packet.client.play.ClientInputPacket;
import net.minestom.server.network.packet.client.play.ClientInteractEntityPacket;
import net.minestom.server.network.packet.client.play.ClientLockDifficultyPacket;
import net.minestom.server.network.packet.client.play.ClientNameItemPacket;
import net.minestom.server.network.packet.client.play.ClientPickItemFromBlockPacket;
import net.minestom.server.network.packet.client.play.ClientPickItemFromEntityPacket;
import net.minestom.server.network.packet.client.play.ClientPlaceRecipePacket;
import net.minestom.server.network.packet.client.play.ClientPlayerAbilitiesPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerActionPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerBlockPlacementPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerLoadedPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionAndRotationPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerPositionStatusPacket;
import net.minestom.server.network.packet.client.play.ClientPlayerRotationPacket;
import net.minestom.server.network.packet.client.play.ClientPunchPacket;
import net.minestom.server.network.packet.client.play.ClientQueryBlockNbtPacket;
import net.minestom.server.network.packet.client.play.ClientQueryEntityNbtPacket;
import net.minestom.server.network.packet.client.play.ClientRecipeBookSeenRecipePacket;
import net.minestom.server.network.packet.client.play.ClientSelectBundleItemPacket;
import net.minestom.server.network.packet.client.play.ClientSelectTradePacket;
import net.minestom.server.network.packet.client.play.ClientSetBeaconEffectPacket;
import net.minestom.server.network.packet.client.play.ClientSetGameRulesPacket;
import net.minestom.server.network.packet.client.play.ClientSetRecipeBookStatePacket;
import net.minestom.server.network.packet.client.play.ClientSetTestBlockPacket;
import net.minestom.server.network.packet.client.play.ClientSignedCommandChatPacket;
import net.minestom.server.network.packet.client.play.ClientSpectatorActionPacket;
import net.minestom.server.network.packet.client.play.ClientStatusPacket;
import net.minestom.server.network.packet.client.play.ClientSteerBoatPacket;
import net.minestom.server.network.packet.client.play.ClientTabCompletePacket;
import net.minestom.server.network.packet.client.play.ClientTeleportConfirmPacket;
import net.minestom.server.network.packet.client.play.ClientTeleportToEntityPacket;
import net.minestom.server.network.packet.client.play.ClientTestInstanceBlockActionPacket;
import net.minestom.server.network.packet.client.play.ClientTickEndPacket;
import net.minestom.server.network.packet.client.play.ClientUpdateCommandBlockMinecartPacket;
import net.minestom.server.network.packet.client.play.ClientUpdateCommandBlockPacket;
import net.minestom.server.network.packet.client.play.ClientUpdateJigsawBlockPacket;
import net.minestom.server.network.packet.client.play.ClientUpdateSignPacket;
import net.minestom.server.network.packet.client.play.ClientUpdateStructureBlockPacket;
import net.minestom.server.network.packet.client.play.ClientUseItemPacket;
import net.minestom.server.network.packet.client.play.ClientVehicleMovePacket;
import net.minestom.server.network.packet.client.play.ClientWindowSlotStatePacket;
import net.minestom.server.network.packet.client.status.StatusRequestPacket;
import net.minestom.server.network.packet.server.ServerPacket;
import net.minestom.server.network.packet.server.common.ClearDialogPacket;
import net.minestom.server.network.packet.server.common.CookieRequestPacket;
import net.minestom.server.network.packet.server.common.CookieStorePacket;
import net.minestom.server.network.packet.server.common.CustomReportDetailsPacket;
import net.minestom.server.network.packet.server.common.DisconnectPacket;
import net.minestom.server.network.packet.server.common.KeepAlivePacket;
import net.minestom.server.network.packet.server.common.PingPacket;
import net.minestom.server.network.packet.server.common.PingResponsePacket;
import net.minestom.server.network.packet.server.common.PluginMessagePacket;
import net.minestom.server.network.packet.server.common.PostEffectsPacket;
import net.minestom.server.network.packet.server.common.ResourcePackPopPacket;
import net.minestom.server.network.packet.server.common.ResourcePackPushPacket;
import net.minestom.server.network.packet.server.common.ServerLinksPacket;
import net.minestom.server.network.packet.server.common.ShowDialogPacket;
import net.minestom.server.network.packet.server.common.TagsPacket;
import net.minestom.server.network.packet.server.common.TransferPacket;
import net.minestom.server.network.packet.server.configuration.CodeOfConductPacket;
import net.minestom.server.network.packet.server.configuration.FinishConfigurationPacket;
import net.minestom.server.network.packet.server.configuration.RegistryDataPacket;
import net.minestom.server.network.packet.server.configuration.ResetChatPacket;
import net.minestom.server.network.packet.server.configuration.SelectKnownPacksPacket;
import net.minestom.server.network.packet.server.configuration.UpdateEnabledFeaturesPacket;
import net.minestom.server.network.packet.server.login.ApplyOptionsPacket;
import net.minestom.server.network.packet.server.login.EncryptionRequestPacket;
import net.minestom.server.network.packet.server.login.LoginDisconnectPacket;
import net.minestom.server.network.packet.server.login.LoginPluginRequestPacket;
import net.minestom.server.network.packet.server.login.LoginSuccessPacket;
import net.minestom.server.network.packet.server.login.SetCompressionPacket;
import net.minestom.server.network.packet.server.play.AcknowledgeBlockChangePacket;
import net.minestom.server.network.packet.server.play.ActionBarPacket;
import net.minestom.server.network.packet.server.play.AdvancementsPacket;
import net.minestom.server.network.packet.server.play.AttachEntityPacket;
import net.minestom.server.network.packet.server.play.BlockActionPacket;
import net.minestom.server.network.packet.server.play.BlockBreakAnimationPacket;
import net.minestom.server.network.packet.server.play.BlockChangePacket;
import net.minestom.server.network.packet.server.play.BlockEntityDataPacket;
import net.minestom.server.network.packet.server.play.BossBarPacket;
import net.minestom.server.network.packet.server.play.BundlePacket;
import net.minestom.server.network.packet.server.play.CameraPacket;
import net.minestom.server.network.packet.server.play.ChangeGameStatePacket;
import net.minestom.server.network.packet.server.play.ChunkBatchFinishedPacket;
import net.minestom.server.network.packet.server.play.ChunkBatchStartPacket;
import net.minestom.server.network.packet.server.play.ChunkBiomesPacket;
import net.minestom.server.network.packet.server.play.ChunkDataPacket;
import net.minestom.server.network.packet.server.play.ClearTitlesPacket;
import net.minestom.server.network.packet.server.play.CloseWindowPacket;
import net.minestom.server.network.packet.server.play.CollectItemPacket;
import net.minestom.server.network.packet.server.play.CustomChatCompletionPacket;
import net.minestom.server.network.packet.server.play.DamageEventPacket;
import net.minestom.server.network.packet.server.play.DeathCombatEventPacket;
import net.minestom.server.network.packet.server.play.DebugBlockValuePacket;
import net.minestom.server.network.packet.server.play.DebugChunkValuePacket;
import net.minestom.server.network.packet.server.play.DebugEntityValuePacket;
import net.minestom.server.network.packet.server.play.DebugEventPacket;
import net.minestom.server.network.packet.server.play.DebugSamplePacket;
import net.minestom.server.network.packet.server.play.DeclareCommandsPacket;
import net.minestom.server.network.packet.server.play.DeclareRecipesPacket;
import net.minestom.server.network.packet.server.play.DeleteChatPacket;
import net.minestom.server.network.packet.server.play.DestroyEntitiesPacket;
import net.minestom.server.network.packet.server.play.DisguisedChatPacket;
import net.minestom.server.network.packet.server.play.DisplayScoreboardPacket;
import net.minestom.server.network.packet.server.play.EndCombatEventPacket;
import net.minestom.server.network.packet.server.play.EnterCombatEventPacket;
import net.minestom.server.network.packet.server.play.EntityAnimationPacket;
import net.minestom.server.network.packet.server.play.EntityAttributesPacket;
import net.minestom.server.network.packet.server.play.EntityEffectPacket;
import net.minestom.server.network.packet.server.play.EntityEquipmentPacket;
import net.minestom.server.network.packet.server.play.EntityHeadLookPacket;
import net.minestom.server.network.packet.server.play.EntityImpulsePacket;
import net.minestom.server.network.packet.server.play.EntityMetaDataPacket;
import net.minestom.server.network.packet.server.play.EntityPositionAndRotationPacket;
import net.minestom.server.network.packet.server.play.EntityPositionPacket;
import net.minestom.server.network.packet.server.play.EntityPositionSyncPacket;
import net.minestom.server.network.packet.server.play.EntityRotationPacket;
import net.minestom.server.network.packet.server.play.EntitySoundEffectPacket;
import net.minestom.server.network.packet.server.play.EntityStatusPacket;
import net.minestom.server.network.packet.server.play.EntityTeleportPacket;
import net.minestom.server.network.packet.server.play.EntityVelocityPacket;
import net.minestom.server.network.packet.server.play.ExplosionPacket;
import net.minestom.server.network.packet.server.play.FacePlayerPacket;
import net.minestom.server.network.packet.server.play.GameRuleValuesPacket;
import net.minestom.server.network.packet.server.play.GameTestHighlightPosPacket;
import net.minestom.server.network.packet.server.play.HeldItemChangePacket;
import net.minestom.server.network.packet.server.play.HitAnimationPacket;
import net.minestom.server.network.packet.server.play.InitializeWorldBorderPacket;
import net.minestom.server.network.packet.server.play.JoinGamePacket;
import net.minestom.server.network.packet.server.play.LowDiskSpaceWarningPacket;
import net.minestom.server.network.packet.server.play.MapDataPacket;
import net.minestom.server.network.packet.server.play.MoveMinecartPacket;
import net.minestom.server.network.packet.server.play.MultiBlockChangePacket;
import net.minestom.server.network.packet.server.play.NbtQueryResponsePacket;
import net.minestom.server.network.packet.server.play.OpenBookPacket;
import net.minestom.server.network.packet.server.play.OpenHorseWindowPacket;
import net.minestom.server.network.packet.server.play.OpenSignEditorPacket;
import net.minestom.server.network.packet.server.play.OpenWindowPacket;
import net.minestom.server.network.packet.server.play.ParticlePacket;
import net.minestom.server.network.packet.server.play.PlaceGhostRecipePacket;
import net.minestom.server.network.packet.server.play.PlayerAbilitiesPacket;
import net.minestom.server.network.packet.server.play.PlayerChatMessagePacket;
import net.minestom.server.network.packet.server.play.PlayerInfoRemovePacket;
import net.minestom.server.network.packet.server.play.PlayerInfoUpdatePacket;
import net.minestom.server.network.packet.server.play.PlayerListHeaderAndFooterPacket;
import net.minestom.server.network.packet.server.play.PlayerPositionAndLookPacket;
import net.minestom.server.network.packet.server.play.PlayerRotationPacket;
import net.minestom.server.network.packet.server.play.ProjectilePowerPacket;
import net.minestom.server.network.packet.server.play.RecipeBookAddPacket;
import net.minestom.server.network.packet.server.play.RecipeBookRemovePacket;
import net.minestom.server.network.packet.server.play.RecipeBookSettingsPacket;
import net.minestom.server.network.packet.server.play.RemoveEntityEffectPacket;
import net.minestom.server.network.packet.server.play.ResetScorePacket;
import net.minestom.server.network.packet.server.play.RespawnPacket;
import net.minestom.server.network.packet.server.play.ScoreboardObjectivePacket;
import net.minestom.server.network.packet.server.play.SelectAdvancementTabPacket;
import net.minestom.server.network.packet.server.play.ServerDataPacket;
import net.minestom.server.network.packet.server.play.ServerDifficultyPacket;
import net.minestom.server.network.packet.server.play.SetCooldownPacket;
import net.minestom.server.network.packet.server.play.SetCursorItemPacket;
import net.minestom.server.network.packet.server.play.SetExperiencePacket;
import net.minestom.server.network.packet.server.play.SetPassengersPacket;
import net.minestom.server.network.packet.server.play.SetPlayerInventorySlotPacket;
import net.minestom.server.network.packet.server.play.SetSlotPacket;
import net.minestom.server.network.packet.server.play.SetTickStatePacket;
import net.minestom.server.network.packet.server.play.SetTimePacket;
import net.minestom.server.network.packet.server.play.SetTitleSubTitlePacket;
import net.minestom.server.network.packet.server.play.SetTitleTextPacket;
import net.minestom.server.network.packet.server.play.SetTitleTimePacket;
import net.minestom.server.network.packet.server.play.SetTransientBlockPacket;
import net.minestom.server.network.packet.server.play.SoundEffectPacket;
import net.minestom.server.network.packet.server.play.SpawnEntityPacket;
import net.minestom.server.network.packet.server.play.SpawnPositionPacket;
import net.minestom.server.network.packet.server.play.StartConfigurationPacket;
import net.minestom.server.network.packet.server.play.StatisticsPacket;
import net.minestom.server.network.packet.server.play.StopSoundPacket;
import net.minestom.server.network.packet.server.play.SwingAnimationPacket;
import net.minestom.server.network.packet.server.play.SystemChatPacket;
import net.minestom.server.network.packet.server.play.TabCompletePacket;
import net.minestom.server.network.packet.server.play.TeamsPacket;
import net.minestom.server.network.packet.server.play.TestInstanceBlockStatus;
import net.minestom.server.network.packet.server.play.TickStepPacket;
import net.minestom.server.network.packet.server.play.TrackedWaypointPacket;
import net.minestom.server.network.packet.server.play.TradeListPacket;
import net.minestom.server.network.packet.server.play.UnloadChunkPacket;
import net.minestom.server.network.packet.server.play.UpdateHealthPacket;
import net.minestom.server.network.packet.server.play.UpdateLightPacket;
import net.minestom.server.network.packet.server.play.UpdateScorePacket;
import net.minestom.server.network.packet.server.play.UpdateSimulationDistancePacket;
import net.minestom.server.network.packet.server.play.UpdateViewDistancePacket;
import net.minestom.server.network.packet.server.play.UpdateViewPositionPacket;
import net.minestom.server.network.packet.server.play.VehicleMovePacket;
import net.minestom.server.network.packet.server.play.WindowItemsPacket;
import net.minestom.server.network.packet.server.play.WindowPropertyPacket;
import net.minestom.server.network.packet.server.play.WorldBorderCenterPacket;
import net.minestom.server.network.packet.server.play.WorldBorderLerpSizePacket;
import net.minestom.server.network.packet.server.play.WorldBorderSizePacket;
import net.minestom.server.network.packet.server.play.WorldBorderWarningDelayPacket;
import net.minestom.server.network.packet.server.play.WorldBorderWarningReachPacket;
import net.minestom.server.network.packet.server.play.WorldEventPacket;
import net.minestom.server.network.packet.server.play.data.ChunkData;
import net.minestom.server.network.packet.server.play.data.LightData;
import net.minestom.server.network.packet.server.play.data.PlayerSpawnInfo;
import net.minestom.server.network.packet.server.play.data.PositionPath;
import net.minestom.server.network.packet.server.play.data.VecDelta;
import net.minestom.server.network.packet.server.play.data.WorldPos;
import net.minestom.server.network.packet.server.status.ResponsePacket;
import net.minestom.server.network.player.ClientSettings;
import net.minestom.server.network.player.GameProfile;
import net.minestom.server.particle.Particle;
import net.minestom.server.potion.Potion;
import net.minestom.server.potion.PotionEffect;
import net.minestom.server.recipe.Ingredient;
import net.minestom.server.recipe.RecipeBookCategory;
import net.minestom.server.recipe.RecipeProperty;
import net.minestom.server.recipe.display.RecipeDisplay;
import net.minestom.server.recipe.display.SlotDisplay;
import net.minestom.server.registry.Registries;
import net.minestom.server.scoreboard.DisplaySlot;
import net.minestom.server.scoreboard.NumberFormat;
import net.minestom.server.scoreboard.RenderType;
import net.minestom.server.sound.SoundEvent;
import net.minestom.server.statistic.StatisticCategory;
import net.minestom.server.utils.Either;
import net.minestom.server.utils.Rotation;
import net.minestom.server.utils.WeightedList;
import net.minestom.server.world.Difficulty;
import net.minestom.server.world.clock.WorldClock;
import net.minestom.testing.RegistriesTest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.BitSet;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ensures that packet can be written and read correctly.
 */
@RegistriesTest
public class PacketWriteReadRegistriesTest {
    private static final Map<Class<? extends ServerPacket>, Set<ServerPacket>> SERVER_PACKETS = new HashMap<>();
    private static final Map<Class<? extends ClientPacket>, Set<ClientPacket>> CLIENT_PACKETS = new HashMap<>();

    private static final String OG = "TheMode911";
    private static final Component COMPONENT = Component.text("Hey");
    private static final Vec VEC = new Vec(5, 5, 5);
    private static final VecDelta VEC_DELTA = new VecDelta.Linear((short) 0, (short) 0, (short) 0);
    private static final VecDelta STEPPED_VEC_DELTA = new VecDelta.Stepped(List.of(
            new VecDelta.Step(0, (short) 1, (short) 2, (short) 3),
            new VecDelta.Step(2, (short) -1, (short) -2, (short) -3)), true);
    private static final Vec BLOCK_VEC = new Vec(5, 5, 5);

    @SafeVarargs
    private static <T extends ServerPacket> void addServerPackets(T... packets) {
        assertNotEquals(0, packets.length);
        var packetClass = packets[0].getClass();
        var set = SERVER_PACKETS.computeIfAbsent(packetClass, _ -> new HashSet<>(packets.length));
        for (var packet : packets)
            assertTrue(set.add(packet), "Found duplicate server packet in %s with `%s`".formatted(packet.getClass().getSimpleName(), packet));
    }

    @SafeVarargs
    private static <T extends ClientPacket> void addClientPackets(T... packets) {
        assertNotEquals(0, packets.length);
        var packetClass = packets[0].getClass();
        var set = CLIENT_PACKETS.computeIfAbsent(packetClass, _ -> new HashSet<>(packets.length));
        for (var packet : packets)
            assertTrue(set.add(packet), "Found duplicate client packet in %s with `%s`".formatted(packet.getClass().getSimpleName(), packet));
    }

    @BeforeAll
    public static void setupServer(Registries registries) {
        // Handshake
        // Status
        addServerPackets(new ResponsePacket(new JsonObject().toString()));
        addServerPackets(new PingResponsePacket(5));
        // Login
        addServerPackets(
                new LoginDisconnectPacket(COMPONENT.append(Component.text(" your Disconnected!", NamedTextColor.BLUE))),
                new LoginDisconnectPacket(COMPONENT.appendNewline().appendSpace().append(Component.text("Disconnected!", NamedTextColor.RED)))
        );
        addServerPackets(
                new EncryptionRequestPacket(Long.MAX_VALUE, "abvcr3ujt324joi32aaa", new byte[128], true), // max test
                new EncryptionRequestPacket(-5L, "server", new byte[44], false),
                new EncryptionRequestPacket(0L, "", new byte[44], true) // default
        );
        addServerPackets(
                new LoginSuccessPacket(new GameProfile(UUID.randomUUID(), OG), UUID.randomUUID(), (byte) 0),
                new LoginSuccessPacket(new GameProfile(UUID.randomUUID(), "APlrWith_LongNam"), UUID.randomUUID(), ApplyOptionsPacket.OPTION_COMPRESSION),
                new LoginSuccessPacket(new GameProfile(new UUID(0, 0), "8", List.of(
                        new GameProfile.Property("textures", "randomtexturethatprobablyshouldbevalidated"),
                        new GameProfile.Property("signature", "supersigned")
                )), UUID.randomUUID(), (byte) 0)
        );
        addServerPackets(new SetCompressionPacket(256), new SetCompressionPacket(0), new SetCompressionPacket(1024));
        addServerPackets(
                new ApplyOptionsPacket(ApplyOptionsPacket.OPTION_ENCRYPTION),
                new ApplyOptionsPacket((byte) (ApplyOptionsPacket.OPTION_ENCRYPTION | ApplyOptionsPacket.OPTION_COMPRESSION))
        );
        addServerPackets(
                new LoginPluginRequestPacket(5, "id", new byte[16]),
                new LoginPluginRequestPacket(0, "", new byte[]{1, 2, 23, 123}),
                new LoginPluginRequestPacket(123, "id", new byte[123]),
                new LoginPluginRequestPacket(6, "somecoolChannel", new byte[]{125, 0x76, 0x32, 0x12, 0b1111}),
                new LoginPluginRequestPacket(Integer.MAX_VALUE, "x", new byte[0])
        );
        addServerPackets(
                new CookieRequestPacket("cookieKey"),
                new CookieRequestPacket(""),
                new CookieRequestPacket("minestom:cookie"),
                new CookieRequestPacket("iam/cookie")
        );
        // Configuration
        addServerPackets(new CookieRequestPacket("cookie/master")); // See above
        addServerPackets(
                new PluginMessagePacket("channel", new byte[]{1, 2, 23, 123}),
                new PluginMessagePacket("empty", new byte[124]),
                new PluginMessagePacket("", new byte[]{1, 2, 23, 123}),
                new PluginMessagePacket("", new byte[0])
        );
        addServerPackets(
                new DisconnectPacket(COMPONENT.append(Component.text(", Your gone!", NamedTextColor.RED))),
                new DisconnectPacket(COMPONENT.appendNewline().appendNewline().appendSpace().append(Component.text("Why", Style.style(NamedTextColor.RED, TextDecoration.UNDERLINED)))),
                new DisconnectPacket(Component.empty())
        );
        addServerPackets(new FinishConfigurationPacket());
        addServerPackets(
                new KeepAlivePacket(Long.MAX_VALUE),
                new KeepAlivePacket(0),
                new KeepAlivePacket(Long.MIN_VALUE),
                new KeepAlivePacket(System.currentTimeMillis())
        );
        addServerPackets(new PingPacket(0), new PingPacket(Integer.MAX_VALUE));
        addServerPackets(new ResetChatPacket());
        addServerPackets(new RegistryDataPacket("minecraft:damage_type", List.of( //TODO maybe use a proper one?
                new RegistryDataPacket.Entry("some_value", CompoundBinaryTag.builder().putString("hey", "john").build()),
                new RegistryDataPacket.Entry("some_value1", CompoundBinaryTag.builder().putInt("he5y", 1).build()),
                new RegistryDataPacket.Entry("some_value2", CompoundBinaryTag.builder().putFloat("hey2", 0.23f).build()),
                new RegistryDataPacket.Entry("some_value3", CompoundBinaryTag.builder().putString("h2ey", "john").build()),
                new RegistryDataPacket.Entry("some_value4", CompoundBinaryTag.builder().putBoolean("", true).build()),
                new RegistryDataPacket.Entry("some_value5", CompoundBinaryTag.builder().putBoolean("", false).build())
        )));
        addServerPackets(new ResourcePackPushPacket(new UUID(Long.MAX_VALUE, 0), "test", "test", false, Component.text("hello").append(COMPONENT)));
        addServerPackets(new PostEffectsPacket(List.of()), new PostEffectsPacket(List.of(Key.key("minestom:blur"), Key.key("minecraft:invert"))));
        addServerPackets(new ResourcePackPopPacket(new UUID(Long.MAX_VALUE, 0)), new ResourcePackPopPacket(new UUID(0, Long.MAX_VALUE)));
        addServerPackets(new CookieStorePacket("somepacket", new byte[]{1, 2, 23, 123}), new CookieStorePacket("somepacket", new byte[5120]));
        addServerPackets(new TransferPacket("test", 20000), new TransferPacket("0", 25565, Map.of("_id", "lobby", "key", "")));
        addServerPackets(new UpdateEnabledFeaturesPacket(List.of("unvalidated", "very")));
        addServerPackets(new TagsPacket(List.of(new TagsPacket.Registry("test", List.of(new TagsPacket.Tag("#cool", new int[]{1, 2, 23, 123}))))), new TagsPacket(List.of()));
        addServerPackets(new SelectKnownPacksPacket(List.of(new SelectKnownPacksPacket.Entry("test", "id", "randomversion"))));
        addServerPackets(new CustomReportDetailsPacket(Map.of("key", "value", "key1", "value1")));
        addServerPackets(new ServerLinksPacket(new ServerLinksPacket.Entry(ServerLinksPacket.KnownLinkType.BUG_REPORT, "https://minestom.net"), new ServerLinksPacket.Entry(ServerLinksPacket.KnownLinkType.ANNOUNCEMENTS, "https://minestom.net")));
        addServerPackets(new ClearDialogPacket());
        addServerPackets(new ShowDialogPacket(
                new Dialog.MultiAction(
                        new DialogMetadata(COMPONENT, COMPONENT, true, false, DialogAfterAction.WAIT_FOR_RESPONSE, List.of(), List.of(new DialogInput.Text("heyt", 12, COMPONENT, true, "", 10, null))),
                        List.of(),
                        null,
                        10
                )));
        addServerPackets(new ShowDialogPacket(
                new Dialog.Confirmation(
                        new DialogMetadata(COMPONENT, COMPONENT.append(Component.text(OG)), true, false, DialogAfterAction.WAIT_FOR_RESPONSE, List.of(), List.of(new DialogInput.Text("heyt", 12, COMPONENT, true, "", 10, null))),
                        new DialogActionButton(COMPONENT.appendNewline(), COMPONENT, DialogActionButton.DEFAULT_WIDTH, new DialogAction.OpenUrl("https://minestom.net")),
                        new DialogActionButton(COMPONENT.appendNewline(), COMPONENT, 10, new DialogAction.CopyToClipboard("https://minestom.net"))
                )));
        addServerPackets(new CodeOfConductPacket("You need to be a nice person, i think?"));
        // Play
        addServerPackets(new AcknowledgeBlockChangePacket(0));
        addServerPackets(new SetTransientBlockPacket(BLOCK_VEC, Block.SAND));
        addServerPackets(new ActionBarPacket(COMPONENT));
        addServerPackets(new AttachEntityPacket(5, 10));
        addServerPackets(new BlockActionPacket(BLOCK_VEC, (byte) 5, (byte) 5, 5));
        addServerPackets(new BlockBreakAnimationPacket(5, BLOCK_VEC, (byte) 5));
        addServerPackets(new BlockChangePacket(BLOCK_VEC, 0));
        addServerPackets(new BlockEntityDataPacket(BLOCK_VEC, BlockEntityType.SIGN, CompoundBinaryTag.builder().putString("key", "value").build()));
        addServerPackets(
                new BossBarPacket(UUID.randomUUID(), new BossBarPacket.AddAction(COMPONENT, 5f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS, (byte) 2)),
                new BossBarPacket(UUID.randomUUID(), new BossBarPacket.RemoveAction()),
                new BossBarPacket(UUID.randomUUID(), new BossBarPacket.UpdateHealthAction(5f)),
                new BossBarPacket(UUID.randomUUID(), new BossBarPacket.UpdateTitleAction(COMPONENT)),
                new BossBarPacket(UUID.randomUUID(), new BossBarPacket.UpdateStyleAction(BossBar.Color.BLUE, BossBar.Overlay.PROGRESS)),
                new BossBarPacket(UUID.randomUUID(), new BossBarPacket.UpdateFlagsAction((byte) 5))
        );
        addServerPackets(new CameraPacket(5));
        addServerPackets(new ChangeGameStatePacket(ChangeGameStatePacket.Reason.RAIN_LEVEL_CHANGE, 2));
        addServerPackets(new SystemChatPacket(COMPONENT, false));
        addServerPackets(new ClearTitlesPacket(false));
        addServerPackets(new CloseWindowPacket((byte) 2));
        addServerPackets(new CollectItemPacket(5, 5, 5));
        var recipeDisplay = new RecipeDisplay.CraftingShapeless(
                List.of(new SlotDisplay.Item(Material.STONE)),
                new SlotDisplay.Item(Material.STONE_BRICKS),
                new SlotDisplay.Item(Material.CRAFTING_TABLE)
        );
        addServerPackets(new PlaceGhostRecipePacket(0, recipeDisplay));
        addServerPackets(new DeathCombatEventPacket(5, COMPONENT));
        addServerPackets(new DeclareRecipesPacket(Map.of(
                RecipeProperty.SMITHING_BASE, List.of(Material.STONE),
                RecipeProperty.SMITHING_TEMPLATE, List.of(Material.STONE),
                RecipeProperty.SMITHING_ADDITION, List.of(Material.STONE),
                RecipeProperty.FURNACE_INPUT, List.of(Material.STONE),
                RecipeProperty.BLAST_FURNACE_INPUT, List.of(Material.IRON_HOE, Material.DANDELION),
                RecipeProperty.SMOKER_INPUT, List.of(Material.STONE),
                RecipeProperty.CAMPFIRE_INPUT, List.of(Material.STONE)),
                List.of(new DeclareRecipesPacket.StonecutterRecipe(new Ingredient(Material.DIAMOND),
                        new SlotDisplay.ItemStack(ItemStack.of(Material.GOLD_BLOCK))))
        ));
        addServerPackets(new RecipeBookAddPacket(List.of(new RecipeBookAddPacket.Entry(1, recipeDisplay, null,
                RecipeBookCategory.CRAFTING_MISC, List.of(new Ingredient(Material.STONE)), true, true)), false));
        addServerPackets(new RecipeBookRemovePacket(List.of(1)));

        addServerPackets(new DestroyEntitiesPacket(List.of(5, 5, 5)));
        addServerPackets(new DisconnectPacket(COMPONENT));
        addServerPackets(new DisplayScoreboardPacket(DisplaySlot.SIDEBAR, "scoreboard"));
        addServerPackets(new WorldEventPacket(5, BLOCK_VEC, 5, false));
        addServerPackets(new EndCombatEventPacket(5));
        addServerPackets(new EnterCombatEventPacket());
        addServerPackets(new EntityAnimationPacket(5, EntityAnimationPacket.Animation.CRITICAL_EFFECT));
        addServerPackets(new SwingAnimationPacket(5, PlayerHand.MAIN, SwingAnimation.DEFAULT),
                new SwingAnimationPacket(7, PlayerHand.OFF, new SwingAnimation(SwingAnimation.Type.STAB, 3)));
        addServerPackets(new EntityEquipmentPacket(6, Map.of(EquipmentSlot.MAIN_HAND, ItemStack.of(Material.DIAMOND_SWORD))));
        addServerPackets(new EntityHeadLookPacket(5, 90f));
        addServerPackets(new EntityMetaDataPacket(5, Map.of()));
        addServerPackets(new EntityMetaDataPacket(5, Map.of(1, Metadata.VarInt(5))));
        addServerPackets(new EntityPositionAndRotationPacket(5, VEC_DELTA, 45f, 45f, false),
                new EntityPositionAndRotationPacket(5, STEPPED_VEC_DELTA, 45f, 45f, true));
        addServerPackets(new EntityPositionPacket(5, VEC_DELTA, true),
                new EntityPositionPacket(5, STEPPED_VEC_DELTA, false));
        addServerPackets(new EntityAttributesPacket(5, List.of()));
        addServerPackets(new EntityRotationPacket(5, 45f, 45f, false));

        final PlayerSkin skin = new PlayerSkin("hh", "hh");
        addServerPackets( // TODO, these test are highly dependent on the default values, which arent great.
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), OG, List.of(new PlayerInfoUpdatePacket.Property("textures", skin.textures(), skin.signature())), false, 0, GameMode.CREATIVE, null, null, 0, true)
                ),
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                                PlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME,
                                PlayerInfoUpdatePacket.Action.UPDATE_HAT
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), "", List.of(), false, 0, GameMode.CREATIVE, Component.text("Not").append(Component.text(OG)), null, 0, false)
                ),
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), "", List.of(), false, 0, GameMode.SPECTATOR, null, null, 0, true)
                ),
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                                PlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
                                PlayerInfoUpdatePacket.Action.UPDATE_HAT
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), "", List.of(), false, 20, GameMode.CREATIVE, null, null, 0, false)
                ),
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_LISTED
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), "", List.of(), true, 0, GameMode.SURVIVAL, null, null, 0, true)
                ),
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE,
                                PlayerInfoUpdatePacket.Action.UPDATE_LIST_ORDER,
                                PlayerInfoUpdatePacket.Action.UPDATE_HAT
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), "", List.of(), false, 0, GameMode.CREATIVE, null, null, 42, false)
                ),
                new PlayerInfoUpdatePacket(
                        EnumSet.of(
                                PlayerInfoUpdatePacket.Action.ADD_PLAYER,
                                PlayerInfoUpdatePacket.Action.UPDATE_HAT
                        ),
                        new PlayerInfoUpdatePacket.Entry(UUID.randomUUID(), "", List.of(), false, 0, GameMode.SURVIVAL, null, null, 0, false)
                )
        );

        addServerPackets(new PlayerInfoRemovePacket(UUID.randomUUID()));
        addServerPackets(new EntitySoundEffectPacket(SoundEvent.ENTITY_PLAYER_HURT, Sound.Source.PLAYER, 5, 1.0f, 1.0f, 0L));
        addServerPackets(new EntityStatusPacket(5, (byte) 2));
        addServerPackets(new EntityTeleportPacket(5, new Pos(0, 64, 0, 0, 0), Vec.ZERO, RelativeFlags.NONE, false));
        addServerPackets(new EntityVelocityPacket(5, Vec.ONE));
        addServerPackets(new EntityImpulsePacket(5, Vec.ONE));
        addServerPackets(new ExplosionPacket(VEC, 4.0f, 3, Particle.FLAME, SoundEvent.ENTITY_GENERIC_EXPLODE, WeightedList.of()),
                new ExplosionPacket(VEC, 4.0f, 3, null, null, WeightedList.of()));
        addServerPackets(new FacePlayerPacket(FacePlayerPacket.FacePosition.EYES, VEC, 0, null), new FacePlayerPacket(FacePlayerPacket.FacePosition.FEET, VEC, 10, FacePlayerPacket.FacePosition.EYES));
        addServerPackets(new HeldItemChangePacket((byte) 0));
        addServerPackets(new HitAnimationPacket(5, 90f));
        addServerPackets(new InitializeWorldBorderPacket(0.0, 0.0, 10.0, 5.0, 0L, 29999984, 5, 15));
        addServerPackets(new JoinGamePacket(
                5, false, List.of("minecraft:overworld"), 0, 10, 10, false, true, false,
                new PlayerSpawnInfo(0, "minecraft:overworld", GameMode.CREATIVE, GameMode.SURVIVAL, false, null, 0, 0),
                false, true));
        addServerPackets(new MapDataPacket(5, (byte) 1, true, true, List.of(), null));
        addServerPackets(new MultiBlockChangePacket(0, 0, 0, new long[0]));
        addServerPackets(new NbtQueryResponsePacket(5, CompoundBinaryTag.builder().putString("key", "value").build()));
        addServerPackets(new OpenBookPacket(PlayerHand.MAIN));
        addServerPackets(new OpenHorseWindowPacket((byte) 5, 5, 5));
        addServerPackets(new OpenWindowPacket(5, 5, COMPONENT));
        addServerPackets(new OpenSignEditorPacket(BLOCK_VEC, SignTextSlot.FRONT), new OpenSignEditorPacket(Vec.ONE, SignTextSlot.BACK), new OpenSignEditorPacket(Vec.ZERO, SignTextSlot.FRONT));
        addServerPackets(new ParticlePacket(Particle.FLAME, VEC, Vec.ZERO, 0.1f, 10));
        addServerPackets(new ParticlePacket(Particle.FLAME, true, true, 1, 2, 3,
                0.5f, 0.25f, 0.125f, 0.1f, 0.2f, 0.3f,
                300, ParticlePacket.Randomization.ALTERNATIVE));
        addServerPackets(new PlayerAbilitiesPacket((byte) 0x0F, 0.05f, 0.1f));
        addServerPackets(new PlayerListHeaderAndFooterPacket(COMPONENT, COMPONENT));
        addServerPackets(new PlayerPositionAndLookPacket(5, VEC, Vec.ZERO, 0f, 0f, 0));
        addServerPackets(new PlayerRotationPacket(45f, false, 90f, false));
        addServerPackets(new ProjectilePowerPacket(5, 1.0));
        addServerPackets(new RespawnPacket(
                new PlayerSpawnInfo(0, "overworld", GameMode.CREATIVE, GameMode.SURVIVAL, false, null, 5, 63),
                (byte) RespawnPacket.COPY_METADATA)
        );
        addServerPackets(
                new ScoreboardObjectivePacket("objective", (byte) 0, COMPONENT, RenderType.HEARTS, NumberFormat.blank()),
                new ScoreboardObjectivePacket("objective", (byte) 0, COMPONENT, RenderType.HEARTS, null),
                new ScoreboardObjectivePacket("objective", (byte) 1, null, null, null),
                new ScoreboardObjectivePacket("objective", (byte) 2, COMPONENT, RenderType.HEARTS, NumberFormat.styled(Component.empty())),
                new ScoreboardObjectivePacket("objective", (byte) 2, COMPONENT, RenderType.HEARTS, null)
        );
        addServerPackets(new SelectAdvancementTabPacket("minecraft:story/root"));
        addServerPackets(new ServerDataPacket(COMPONENT, null));
        addServerPackets(new ServerDifficultyPacket(Difficulty.NORMAL, true));
        addServerPackets(new SetCooldownPacket("minecraft:ender_pearl", 5));
        addServerPackets(new SetCursorItemPacket(ItemStack.of(Material.DIAMOND)));
        addServerPackets(new SetExperiencePacket(0.5f, 10, 5));
        addServerPackets(new SetPassengersPacket(5, List.of(6, 7)));
        addServerPackets(new SetPlayerInventorySlotPacket(36, ItemStack.of(Material.DIAMOND_SWORD)));
        addServerPackets(new SetSlotPacket((byte) 0, 0, (short) 36, ItemStack.of(Material.DIAMOND)));
        addServerPackets(new SetTickStatePacket(20.0f, false));
        addServerPackets(new SetTitleSubTitlePacket(COMPONENT));
        addServerPackets(new SetTitleTextPacket(COMPONENT));
        addServerPackets(new SetTitleTimePacket(10, 70, 20));
        addServerPackets(new SoundEffectPacket(SoundEvent.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_INSIDE, Sound.Source.VOICE, VEC, 1.0f, 1.0f, 0L), new SoundEffectPacket(SoundEvent.ENTITY_PLAYER_HURT, Sound.Source.PLAYER, new Vec(0.25, 0.125, 0.125), 1.0f, 1.0f, 0L));
        addServerPackets(new SpawnEntityPacket(5, UUID.randomUUID(), EntityType.ZOMBIE, new Pos(0, 64, 0, 0, 0), 9.84375f, 0, Vec.ONE));
        addServerPackets(new SpawnPositionPacket(new WorldPos("overworld", BLOCK_VEC), 0f, 1f));
        addServerPackets(new StartConfigurationPacket());
        addServerPackets(new StatisticsPacket(List.of(new StatisticsPacket.Statistic(StatisticCategory.BROKEN, 5, 100))));
        addServerPackets(
                new StopSoundPacket((byte) 0, null, null),
                new StopSoundPacket((byte) 1, Sound.Source.BLOCK, null),
                new StopSoundPacket((byte) 2, null, "minecraft:block.amethyst_block.break"),
                new StopSoundPacket((byte) 3, Sound.Source.BLOCK, "block.amethyst_block.break")
        );
        addServerPackets(new TabCompletePacket(5, 0, 0, List.of()));
        addServerPackets(new TeamsPacket("team", new TeamsPacket.CreateTeamAction(
                new TeamsPacket.Settings(COMPONENT, COMPONENT, COMPONENT, TeamsPacket.NameTagVisibility.ALWAYS, TeamsPacket.CollisionRule.ALWAYS, TeamColor.RED, (byte) 0),
                List.of("player1")
        )));
        addServerPackets(new TickStepPacket(20));
        addServerPackets(
                new SetTimePacket(1000L, Map.of()),
                new SetTimePacket(1000L, Map.of(WorldClock.OVERWORLD, new SetTimePacket.ClockState(1000L, 0.6f, 1f))),
                new SetTimePacket(Long.MIN_VALUE, Map.of(WorldClock.OVERWORLD, new SetTimePacket.ClockState(1000L, 0.6f, 1f),
                        WorldClock.THE_END, new SetTimePacket.ClockState(Long.MAX_VALUE, 0f, 0f)))
        );
        addServerPackets(new TradeListPacket(5, List.of(), 5, 5, true, true));
        addServerPackets(new UnloadChunkPacket(0, 0));
        addServerPackets(new UpdateHealthPacket(20.0f, 20, 5.0f));
        addServerPackets(new UpdateScorePacket("player", "objective", 100, COMPONENT, null));
        addServerPackets(new UpdateSimulationDistancePacket(8));
        addServerPackets(new UpdateViewDistancePacket(10));
        addServerPackets(new UpdateViewPositionPacket(0, 0));
        addServerPackets(new VehicleMovePacket(new Pos(0, 64, 0, 0, 0)));
        addServerPackets(new WindowItemsPacket((byte) 0, 0, List.of(ItemStack.of(Material.DIAMOND)), ItemStack.of(Material.STONE)));
        addServerPackets(new WindowPropertyPacket((byte) 0, (short) 0, (short) 5));
        addServerPackets(new WorldBorderCenterPacket(0.0, 0.0));
        addServerPackets(new WorldBorderLerpSizePacket(10.0, 20.0, 5000L));
        addServerPackets(new WorldBorderSizePacket(10.0));
        addServerPackets(new WorldBorderWarningDelayPacket(5));
        addServerPackets(new WorldBorderWarningReachPacket(5));
        addServerPackets(new AdvancementsPacket(false, List.of(), List.of(), List.of(), true));
        // TODO, these chunk* skips important paths
        addServerPackets(new ChunkBatchStartPacket());
        addServerPackets(new ChunkBatchFinishedPacket(100));
        addServerPackets(new ChunkDataPacket(0, 0, new ChunkData(Map.of(), new byte[0], Map.of()), new LightData(new BitSet(), new BitSet(), new BitSet(), new BitSet(), List.of(), List.of())));
        addServerPackets(new ChunkBiomesPacket(List.of()), new ChunkBiomesPacket(List.of(new ChunkBiomesPacket.ChunkBiomeData(0, 0, new byte[0]))));
        addServerPackets(new CustomChatCompletionPacket(CustomChatCompletionPacket.Action.ADD, List.of("entry1", "entry2")));
        addServerPackets(new DamageEventPacket(5, DamageType.ARROW, 2, 3, VEC),
                new DamageEventPacket(50, DamageType.WITHER, null, null, null),
                new DamageEventPacket(7, DamageType.CACTUS, 0, 0, null));
        addServerPackets(new DeclareCommandsPacket(List.of(), 0));
        addServerPackets(new BundlePacket());
        addServerPackets(new DebugBlockValuePacket(Vec.ONE, new DebugSubscription.Update<>(DebugSubscription.BEE_HIVES, new DebugHiveInfo(Block.BEEHIVE, 1, 0, true))));
        addServerPackets(new DebugChunkValuePacket(1, -2, new DebugSubscription.Update<>(DebugSubscription.POIS, new DebugPoiInfo(BLOCK_VEC, DebugPoiInfo.Type.BUTCHER, 1))));
        addServerPackets(new DebugEntityValuePacket(0, new DebugSubscription.Update<>(DebugSubscription.ENTITY_PATHS, new DebugPathInfo(new DebugPathInfo.Path(true, 0, BLOCK_VEC, List.of(), new DebugPathInfo.Data(Set.of(), List.of(), List.of())), 1, 20))));
        addServerPackets(new DebugEventPacket(new DebugSubscription.Event<>(DebugSubscription.NEIGHBOR_UPDATES, Vec.ZERO)));
        addServerPackets(new DebugSamplePacket(new long[0], DebugSamplePacket.Type.TICK_TIME)); // Legacy debug wrapper, maybe it will change.
        addServerPackets(new DeleteChatPacket(new MessageSignature(new byte[256])), new DeleteChatPacket(new MessageSignature.Packed(5, null)));
        addServerPackets(new DisguisedChatPacket(Component.text("Hey"), 0, Component.text("Message"), null));
        addServerPackets(new EntityPositionSyncPacket(1, new PositionPath.Linear(VEC), 1f, 1f, 2f, false),
                new EntityPositionSyncPacket(1, new PositionPath.Stepped(List.of(new PositionPath.Step(VEC, 1), new PositionPath.Step(Vec.ONE, 3)), true), 1f, 1f, 2f, true));
        addServerPackets(new GameTestHighlightPosPacket(BLOCK_VEC, BLOCK_VEC));
        addServerPackets(new UpdateLightPacket(0, 0, new LightData(new BitSet(), new BitSet(), new BitSet(), new BitSet(), List.of(), List.of())));
        addServerPackets(new MoveMinecartPacket(1, List.of(new MoveMinecartPacket.LerpStep(VEC, Vec.ZERO, 90f, -45f, 1f))));
        addServerPackets(new PlayerChatMessagePacket(0, UUID.randomUUID(), 0, new MessageSignature(new byte[256]), new SignedMessageBody.Packed("hey", Instant.EPOCH, 0L, new LastSeenMessages.Packed(List.of())), null, new FilterMask(FilterMask.Type.FULLY_FILTERED, new BitSet()), 1, Component.text("hey"), null));
        addServerPackets(new RecipeBookSettingsPacket(false, false, true, false, false, false, false, false));
        addServerPackets(new RemoveEntityEffectPacket(0, PotionEffect.BAD_OMEN));
        addServerPackets(new ResetScorePacket("dummy_score", null), new ResetScorePacket("duoka", "testObjective"));
        addServerPackets(new TestInstanceBlockStatus(Component.text("Minestom is cool"), null), new TestInstanceBlockStatus(Component.text("Where is season 5 william?"), BLOCK_VEC));
        addServerPackets(new EntityEffectPacket(0, new Potion(PotionEffect.ABSORPTION, 1, 150)));
        addServerPackets(new TrackedWaypointPacket(TrackedWaypointPacket.Operation.UNTRACK, new TrackedWaypointPacket.Waypoint(Either.right("test"), TrackedWaypointPacket.Icon.DEFAULT, new TrackedWaypointPacket.Target.Empty())));
        addServerPackets(new GameRuleValuesPacket(Map.of()), new GameRuleValuesPacket(Map.of(
                Objects.requireNonNull(registries.gameRule().getKey(GameRule.ADVANCE_TIME)), "false",
                Objects.requireNonNull(registries.gameRule().getKey(GameRule.KEEP_INVENTORY)), "false")));
        addServerPackets(new LowDiskSpaceWarningPacket());
    }

    @BeforeAll
    public static void setupClient(Registries registries) throws GeneralSecurityException {
        // Handshake
        addClientPackets(
                new ClientHandshakePacket(755, "localhost", 25565, ClientHandshakePacket.Intent.LOGIN),
                new ClientHandshakePacket(Integer.MAX_VALUE, "localhost", 25565, ClientHandshakePacket.Intent.LOGIN),
                new ClientHandshakePacket(Integer.MIN_VALUE, "localhost", 25565, ClientHandshakePacket.Intent.LOGIN),
                new ClientHandshakePacket(6321, "localhost", 25565, ClientHandshakePacket.Intent.STATUS),
                new ClientHandshakePacket(12341, "transfer.example.com", 25565, ClientHandshakePacket.Intent.TRANSFER)
        );

        // Status
        addClientPackets(
                new StatusRequestPacket()
        );
        addClientPackets(
                new ClientPingRequestPacket(Long.MIN_VALUE),
                new ClientPingRequestPacket(Long.MAX_VALUE),
                new ClientPingRequestPacket(0)
        );

        addClientPackets(
                new ClientPongPacket(Integer.MAX_VALUE), new ClientPongPacket(Integer.MIN_VALUE), new ClientPongPacket(6500125), new ClientPongPacket(0)
        );

        // Login
        addClientPackets(
                new ClientLoginStartPacket("APlrWith_LongNam", UUID.randomUUID()),
                new ClientLoginStartPacket("", UUID.randomUUID()),
                new ClientLoginStartPacket(OG, UUID.randomUUID()),
                new ClientLoginStartPacket(OG, new UUID(0, 0))
        );
        addClientPackets(
                new ClientEncryptionResponsePacket(new byte[128], new byte[32]),
                new ClientEncryptionResponsePacket(new byte[0], new byte[32]),
                new ClientEncryptionResponsePacket(new byte[]{1, 21, 3, 0x04}, new byte[32])
        );
        addClientPackets(new ClientOptionsAppliedPacket());
        addClientPackets(
                new ClientLoginPluginResponsePacket(1, new byte[]{1, 2, 3, 4}),
                new ClientLoginPluginResponsePacket(0, new byte[0]),
                new ClientLoginPluginResponsePacket(Integer.MAX_VALUE, new byte[]{1, 2, 3, 4, 5, 6}),
                new ClientLoginPluginResponsePacket(Integer.MIN_VALUE, new byte[123])
        );
        addClientPackets(new ClientLoginAcknowledgedPacket());
        addClientPackets(
                new ClientCookieResponsePacket("minestom:cookie", new byte[123]),
                new ClientCookieResponsePacket("cookie", new byte[0]),
                new ClientCookieResponsePacket("cookie/packet", new byte[]{1, 22, 36, 42, -51, 6}),
                new ClientCookieResponsePacket("cookie/max", new byte[5120]) // max length
        );
        // Configuration
        addClientPackets(
                new ClientSettingsPacket(ClientSettings.DEFAULT),
                new ClientSettingsPacket(new ClientSettings(
                        Locale.UK, (byte) 2, ChatMessageType.FULL, false,
                        (byte) 0x01, MainHand.LEFT,
                        false, false,
                        ClientSettings.ParticleSetting.MINIMAL
                )),
                new ClientSettingsPacket(new ClientSettings(
                        Locale.CANADA_FRENCH, (byte) 32,
                        ChatMessageType.SYSTEM, true,
                        (byte) 0x7F, MainHand.RIGHT,
                        true, false,
                        ClientSettings.ParticleSetting.DECREASED
                )),
                new ClientSettingsPacket(new ClientSettings(
                        Locale.GERMANY, (byte) 12,
                        ChatMessageType.FULL, true,
                        (byte) 0x3F, MainHand.LEFT,
                        true, false,
                        ClientSettings.ParticleSetting.ALL
                )),
                new ClientSettingsPacket(new ClientSettings(
                        Locale.JAPAN, (byte) 4,
                        ChatMessageType.NONE, true,
                        (byte) 0x7F, MainHand.RIGHT,
                        true, true,
                        ClientSettings.ParticleSetting.ALL
                )),
                new ClientSettingsPacket(new ClientSettings(
                        Locale.FRANCE, (byte) 8,
                        ChatMessageType.SYSTEM, false,
                        (byte) 0x2A, MainHand.LEFT,
                        false, true,
                        ClientSettings.ParticleSetting.MINIMAL
                ))
        );
        addClientPackets(new ClientCookieResponsePacket("cookie/master", new byte[]{127, -128})); // See above
        addClientPackets(
                new ClientPluginMessagePacket("channel", new byte[]{-128, -128, -128, 0, 127}),
                new ClientPluginMessagePacket("empty", new byte[0]),
                new ClientPluginMessagePacket("", new byte[]{1, 2, 3, 4}),
                new ClientPluginMessagePacket("", new byte[123])
        );
        addClientPackets(new ClientConfigurationAckPacket());
        addClientPackets(new ClientKeepAlivePacket(System.nanoTime())); // Incorrect but should still work.
        addClientPackets(new ClientPingRequestPacket(-1)); // See above.
        for (ResourcePackStatus status : ResourcePackStatus.values()) { // Full enum test
            addClientPackets(new ClientResourcePackStatusPacket(UUID.randomUUID(), status));
        }
        addClientPackets(new ClientSelectKnownPacksPacket(List.of(
                new SelectKnownPacksPacket.Entry("namespaced:entry", "custom_id", "1.0.0"),
                new SelectKnownPacksPacket.Entry("defaultnamespace", "other_id", "12598125")
        )));
        addClientPackets(
                new ClientCustomClickActionPacket(Key.key("wowzers"), CompoundBinaryTag.builder().putInt("key", 0).build()),
                new ClientCustomClickActionPacket(Key.key("asgdf"), CompoundBinaryTag.builder().putString("key", "value").build())
        );
        addClientPackets(new ClientAcceptCodeOfConductPacket());

        // Play
        addClientPackets(new ClientTeleportConfirmPacket(325626, new Pos(5, 5, 5, 45f, 90f)), new ClientTeleportConfirmPacket(Integer.MAX_VALUE, Pos.ZERO), new ClientTeleportConfirmPacket(Integer.MIN_VALUE, new Pos(1, 1, 1, -45f, -90f)));
        addClientPackets(new ClientQueryBlockNbtPacket(1325, BLOCK_VEC), new ClientQueryBlockNbtPacket(-15, Vec.ONE));
        addClientPackets(new ClientSelectBundleItemPacket(32, 65), new ClientSelectBundleItemPacket(Integer.MAX_VALUE, Integer.MAX_VALUE));
        addClientPackets(new ClientChangeDifficultyPacket(Difficulty.EASY), new ClientChangeDifficultyPacket(Difficulty.HARD), new ClientChangeDifficultyPacket(Difficulty.PEACEFUL));
        addClientPackets(new ClientChangeGameModePacket(GameMode.ADVENTURE), new ClientChangeGameModePacket(GameMode.SURVIVAL), new ClientChangeGameModePacket(GameMode.CREATIVE), new ClientChangeGameModePacket(GameMode.SPECTATOR));
        addClientPackets(new ClientChatAckPacket(12549581), new ClientChatAckPacket(Integer.MIN_VALUE), new ClientChatAckPacket(Integer.MAX_VALUE));
        addClientPackets(new ClientCommandChatPacket("l".repeat(256)), new ClientCommandChatPacket("helloworld"));
        //TODO (signed) support signed chat/commands with proper data.
        addClientPackets(new ClientSignedCommandChatPacket("helloworld", Long.MAX_VALUE, 0L, new ArgumentSignatures(List.of(new ArgumentSignatures.Entry("hey", new MessageSignature(new byte[256])))), new LastSeenMessages.Update(100, new BitSet(20)), (byte) 0));
        addClientPackets(new ClientChatMessagePacket("My name is bob", Long.MAX_VALUE, 0L, new MessageSignature(new byte[256]), 100, new BitSet(), (byte) 100), new ClientChatMessagePacket("hello", 0L, 0L, null, 0, new BitSet(), (byte) 42));
        //TODO (signed) use a key for tests
        addClientPackets(new ClientChatSessionUpdatePacket(new ChatSession(UUID.randomUUID(), new PlayerPublicKey(Instant.EPOCH, KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic(), new byte[4096]))));
        addClientPackets(new ClientChunkBatchReceivedPacket(0.5f));
        addClientPackets(new ClientStatusPacket(ClientStatusPacket.Action.PERFORM_RESPAWN), new ClientStatusPacket(ClientStatusPacket.Action.REQUEST_STATS));
        addClientPackets(new ClientTickEndPacket());
        addClientPackets(new ClientTabCompletePacket(15, "/hellloworld"), new ClientTabCompletePacket(Integer.MIN_VALUE, "/hello arg1 arg2 arg3"), new ClientTabCompletePacket(-1000, "//undo"));
        addClientPackets(new ClientFinishConfigurationPacket());
        addClientPackets(new ClientClickWindowButtonPacket(15, 14), new ClientClickWindowButtonPacket(Integer.MIN_VALUE, Integer.MAX_VALUE));
        addClientPackets(new ClientClickWindowPacket(125, 20, (short) -999, (byte) 1, ClientClickWindowPacket.ClickType.SWAP, Map.of(), ItemStack.Hash.AIR), new ClientClickWindowPacket(Integer.MAX_VALUE, Integer.MIN_VALUE, (short) 51, (byte) 1, ClientClickWindowPacket.ClickType.SWAP, Map.of((short) 5, ItemStack.Hash.AIR), ItemStack.Hash.AIR));
        addClientPackets(new ClientCloseWindowPacket(15), new ClientCloseWindowPacket(Integer.MIN_VALUE));
        addClientPackets(new ClientWindowSlotStatePacket(25, 25, true), new ClientWindowSlotStatePacket(Integer.MAX_VALUE, Integer.MAX_VALUE, true), new ClientWindowSlotStatePacket(Integer.MIN_VALUE, Integer.MAX_VALUE, false));
        //Cookie
        //Plugin message
        addClientPackets(new ClientDebugSubscriptionRequestPacket(Set.of(DebugSubscription.DEDICATED_SERVER_TICK_TIME, DebugSubscription.ENTITY_PATHS)));
        addClientPackets(new ClientEditBookPacket(14, List.of("page1", "page2"), "Wrath of nothing"), new ClientEditBookPacket(15, List.of(), null), new ClientEditBookPacket(12, List.of("hi".repeat(99).split("h")), "What is this book?"));
        addClientPackets(new ClientQueryEntityNbtPacket(1325, 25), new ClientQueryEntityNbtPacket(-15, Integer.MAX_VALUE));
        addClientPackets(
                new ClientInteractEntityPacket(10, PlayerHand.MAIN, VEC, true),
                new ClientInteractEntityPacket(124, PlayerHand.OFF, VEC, true),
                new ClientInteractEntityPacket(10, PlayerHand.OFF, Vec.ZERO, false),
                new ClientInteractEntityPacket(Integer.MAX_VALUE, PlayerHand.MAIN, VEC, true),
                new ClientInteractEntityPacket(Integer.MIN_VALUE, PlayerHand.MAIN, VEC, false)
        );
        addClientPackets(new ClientAttackPacket(10), new ClientAttackPacket(Integer.MAX_VALUE), new ClientAttackPacket(Integer.MIN_VALUE), new ClientAttackPacket(0));
        addClientPackets(new ClientGenerateStructurePacket(Vec.ZERO, Integer.MAX_VALUE, true));
        addClientPackets(new ClientLockDifficultyPacket(true), new ClientLockDifficultyPacket(false));
        addClientPackets(new ClientPlayerPositionPacket(Vec.ONE, (byte) ClientPlayerPositionPacket.FLAG_HORIZONTAL_COLLISION), new ClientPlayerPositionPacket(Vec.ZERO, (byte) ClientPlayerPositionPacket.FLAG_ON_GROUND));
        addClientPackets(new ClientPlayerPositionAndRotationPacket(Pos.ZERO, true, true), new ClientPlayerPositionAndRotationPacket(new Pos(10, 10, 10, 0f, 0f), false, true));
        addClientPackets(new ClientPlayerPositionStatusPacket(true, false), new ClientPlayerPositionStatusPacket(false, false), new ClientPlayerPositionStatusPacket(false, true), new ClientPlayerPositionStatusPacket(true, true));
        addClientPackets(new ClientVehicleMovePacket(new Pos(5, 5, 5, 45f, 45f), true));
        addClientPackets(new ClientVehicleMovePacket(new Pos(6, 5, 6, 82f, 12.5f), false));
        addClientPackets(new ClientSteerBoatPacket(true, false), new ClientSteerBoatPacket(false, false), new ClientSteerBoatPacket(true, true), new ClientSteerBoatPacket(false, true));
        addClientPackets(new ClientPickItemFromBlockPacket(Vec.ONE, true), new ClientPickItemFromBlockPacket(Vec.ZERO, false));
        addClientPackets(new ClientPickItemFromEntityPacket(124, true), new ClientPickItemFromEntityPacket(124, false), new ClientPickItemFromEntityPacket(Integer.MAX_VALUE, true), new ClientPickItemFromEntityPacket(Integer.MIN_VALUE, false));
        addClientPackets(new ClientPlaceRecipePacket((byte) 10, 10, true), new ClientPlaceRecipePacket((byte) 51, 14, false));
        addClientPackets(new ClientPlayerAbilitiesPacket((byte) 0x02));
        addClientPackets(new ClientPlayerActionPacket(ClientPlayerActionPacket.Status.STARTED_DIGGING, Vec.ZERO, BlockFace.BOTTOM, Integer.MAX_VALUE), new ClientPlayerActionPacket(ClientPlayerActionPacket.Status.DROP_ITEM_STACK, Vec.ONE, BlockFace.TOP, Integer.MIN_VALUE), new ClientPlayerActionPacket(ClientPlayerActionPacket.Status.CHANGED_DIGGING_DIRECTION, Vec.ZERO, BlockFace.EAST, 3));
        addClientPackets(new ClientEntityActionPacket(10, ClientEntityActionPacket.Action.LEAVE_BED, 0), new ClientEntityActionPacket(15, ClientEntityActionPacket.Action.START_SPRINTING, 0), new ClientEntityActionPacket(321, ClientEntityActionPacket.Action.START_FLYING_ELYTRA, 0));
        addClientPackets(new ClientInputPacket(true, false, true, false, false, false, true), new ClientInputPacket(false, true, true, false, false, false, true));
        addClientPackets(new ClientPlayerLoadedPacket());
        addClientPackets(new ClientPlayerRotationPacket(45f, 90f, true, false), new ClientPlayerRotationPacket(180f, -45f, false, true));
        addClientPackets(new ClientPlayerBlockPlacementPacket(PlayerHand.MAIN, Vec.ONE, BlockFace.TOP, 0.5f, 0.5f, 0.5f, false, false, 0), new ClientPlayerBlockPlacementPacket(PlayerHand.OFF, Vec.ZERO, BlockFace.BOTTOM, 1f, 1f, 1f, true, true, Integer.MAX_VALUE));
        addClientPackets(new ClientUseItemPacket(PlayerHand.MAIN, 0, 45f, 90f), new ClientUseItemPacket(PlayerHand.OFF, Integer.MAX_VALUE, 180f, -45f));
        addClientPackets(new ClientSpectatorActionPacket(1251), new ClientSpectatorActionPacket(Integer.MAX_VALUE), new ClientSpectatorActionPacket(Integer.MIN_VALUE), new ClientSpectatorActionPacket(0));
        addClientPackets(new ClientTeleportToEntityPacket(UUID.randomUUID()), new ClientTeleportToEntityPacket(new UUID(0, 0)));
        addClientPackets(new ClientSetRecipeBookStatePacket(ClientSetRecipeBookStatePacket.BookType.CRAFTING, true, false), new ClientSetRecipeBookStatePacket(ClientSetRecipeBookStatePacket.BookType.FURNACE, false, true), new ClientSetRecipeBookStatePacket(ClientSetRecipeBookStatePacket.BookType.BLAST_FURNACE, true, true), new ClientSetRecipeBookStatePacket(ClientSetRecipeBookStatePacket.BookType.SMOKER, false, false));
        addClientPackets(new ClientNameItemPacket("Diamond Sword"), new ClientNameItemPacket(""), new ClientNameItemPacket("A".repeat(100)));
        addClientPackets(new ClientResourcePackStatusPacket(UUID.randomUUID(), ResourcePackStatus.ACCEPTED), new ClientResourcePackStatusPacket(UUID.randomUUID(), ResourcePackStatus.DECLINED));
        addClientPackets(new ClientAdvancementTabPacket(AdvancementAction.OPENED_TAB, "minecraft:story/root"), new ClientAdvancementTabPacket(AdvancementAction.CLOSED_SCREEN, null));
        addClientPackets(new ClientSelectTradePacket(0), new ClientSelectTradePacket(5), new ClientSelectTradePacket(Integer.MAX_VALUE));
        addClientPackets(new ClientSetBeaconEffectPacket(PotionEffect.SPEED, PotionEffect.REGENERATION), new ClientSetBeaconEffectPacket(null, null), new ClientSetBeaconEffectPacket(PotionEffect.fromKey("strength"), null));
        addClientPackets(new ClientHeldItemChangePacket((short) 0), new ClientHeldItemChangePacket((short) 8), new ClientHeldItemChangePacket((short) 4));
        addClientPackets(new ClientUpdateCommandBlockPacket(Vec.ONE, "/say hello", ClientUpdateCommandBlockPacket.Mode.REDSTONE, (byte) 0), new ClientUpdateCommandBlockPacket(Vec.ZERO, "/tp @p 0 100 0", ClientUpdateCommandBlockPacket.Mode.AUTO, (byte) 0x01));
        addClientPackets(new ClientUpdateCommandBlockMinecartPacket(100, "/say minecart", true), new ClientUpdateCommandBlockMinecartPacket(Integer.MAX_VALUE, "", false));
        addClientPackets(new ClientCreativeInventoryActionPacket((short) 36, ItemStack.of(Material.DIAMOND_SWORD)), new ClientCreativeInventoryActionPacket((short) -1, ItemStack.AIR));
        addClientPackets(new ClientUpdateJigsawBlockPacket(Vec.ONE, "minecraft:village/plains/houses", "minecraft:village/plains/terminators", "minecraft:village/plains/town_centers", "minecraft:air", "rollable", 5, 10));
        addClientPackets(new ClientUpdateStructureBlockPacket(Vec.ZERO, ClientUpdateStructureBlockPacket.Action.UPDATE_DATA, ClientUpdateStructureBlockPacket.Mode.SAVE, "mystructure", Vec.ZERO, new Vec(10, 10, 10), ClientUpdateStructureBlockPacket.Mirror.NONE, Rotation.NONE, "", 1.0f, 0L, (byte) 0), new ClientUpdateStructureBlockPacket(Vec.ONE, ClientUpdateStructureBlockPacket.Action.SAVE, ClientUpdateStructureBlockPacket.Mode.LOAD, "test", new Vec(5, 5, 5), new Vec(20, 20, 20), ClientUpdateStructureBlockPacket.Mirror.LEFT_RIGHT, Rotation.CLOCKWISE, "metadata", 0.5f, 12345L, ClientUpdateStructureBlockPacket.SHOW_BOUNDING_BOX));
        addClientPackets(new ClientUpdateSignPacket(Vec.ZERO, List.of("Line 1", "Line 2", "Line 3", "Line 4"), SignTextSlot.FRONT), new ClientUpdateSignPacket(Vec.ONE, List.of("", "", "", ""), SignTextSlot.BACK));
        addClientPackets(new ClientPunchPacket());
        addClientPackets(new ClientRecipeBookSeenRecipePacket(0), new ClientRecipeBookSeenRecipePacket(100), new ClientRecipeBookSeenRecipePacket(Integer.MAX_VALUE));
        addClientPackets(new ClientSetTestBlockPacket(Vec.ZERO, ClientSetTestBlockPacket.TestBlockMode.START, "test started"), new ClientSetTestBlockPacket(Vec.ONE, ClientSetTestBlockPacket.TestBlockMode.FAIL, "test failed"), new ClientSetTestBlockPacket(Vec.ZERO, ClientSetTestBlockPacket.TestBlockMode.ACCEPT, ""));
        addClientPackets(new ClientTestInstanceBlockActionPacket(Vec.ZERO, ClientTestInstanceBlockActionPacket.Action.INIT, new ClientTestInstanceBlockActionPacket.Data("mytest", new Vec(10, 10, 10), 0, false, ClientTestInstanceBlockActionPacket.Status.CLEARED, null)), new ClientTestInstanceBlockActionPacket(Vec.ONE, ClientTestInstanceBlockActionPacket.Action.RUN, new ClientTestInstanceBlockActionPacket.Data(null, new Vec(5, 5, 5), 1, true, ClientTestInstanceBlockActionPacket.Status.RUNNING, Component.text("Error!"))));
        addClientPackets(new ClientSetGameRulesPacket(List.of()), new ClientSetGameRulesPacket(List.of(
                new ClientSetGameRulesPacket.Entry(
                        Objects.requireNonNull(registries.gameRule().getKey(GameRule.MOB_DROPS)), "false"))));
    }

    private static <T> void testPacket(NetworkBuffer.Type<T> networkType, T packet, Registries registries) {
        byte[] bytes = NetworkBuffer.makeArray(networkType, packet, registries);
        var buffer = NetworkBuffer.wrap(bytes, 0, bytes.length, registries);
        var createdPacket = buffer.read(networkType);
        assertEquals(packet, createdPacket);
    }

    static <T> Stream<Arguments> packets(PacketParser<T> parser, Map<Class<? extends T>, ? extends Collection<T>> map) {
        return Stream.of(
                parser.handshake(),
                parser.status(),
                parser.login(),
                parser.configuration(),
                parser.play()
        ).flatMap(it -> packets(it, map));
    }

    static <T> Stream<Arguments> packets(PacketRegistry<? extends T> registry, Map<Class<? extends T>, ? extends Collection<T>> map) {
        return StreamSupport.stream(registry.spliterator(), false).flatMap(info -> {
            var tests = map.get(info.packetClass());
            var name = info.packetClass().getSimpleName();
            assertNotNull(tests, "No packet tests for %s".formatted(name));
            assertNotEquals(0, tests.size(), "Empty packet tests for %s".formatted(name));

            var serializer = info.serializer();
            return tests.stream().map(packet ->
                    Arguments.of(serializer, packet)
            );
        });
    }

    static Stream<Arguments> serverPacketArguments() {
        return packets(PacketVanilla.SERVER_PACKET_PARSER, SERVER_PACKETS);
    }

    static Stream<Arguments> clientPacketArguments() {
        return packets(PacketVanilla.CLIENT_PACKET_PARSER, CLIENT_PACKETS);
    }

    @ParameterizedTest(name = "Server Packet Test: {1}")
    @MethodSource("serverPacketArguments")
    void serverPacket(NetworkBuffer.Type<ServerPacket> serializer, ServerPacket packet, Registries registries) {
        testPacket(serializer, packet, registries);
    }

    @ParameterizedTest(name = "Client Packet Test: {1}")
    @MethodSource("clientPacketArguments")
    void clientPacket(NetworkBuffer.Type<ClientPacket> serializer, ClientPacket packet, Registries registries) {
        testPacket(serializer, packet, registries);
    }
}
