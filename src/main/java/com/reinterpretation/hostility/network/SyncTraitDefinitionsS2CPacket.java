package com.reinterpretation.hostility.network;

import com.reinterpretation.hostility.api.trait.TraitBehavior;
import com.reinterpretation.hostility.api.trait.TraitDefinition;
import com.reinterpretation.hostility.api.trait.TraitRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Synchronizes runtime trait definitions (from addons, datapacks, and KubeJS)
 * from server to remote clients so GUIs, tooltips, and Jade display accurate metadata.
 */
public class SyncTraitDefinitionsS2CPacket {

    public record Entry(
            String id,
            int cost,
            int weight,
            int color,
            boolean enabled,
            @Nullable String displayName,
            @Nullable String description
    ) {
    }

    private final List<Entry> entries;

    public SyncTraitDefinitionsS2CPacket(List<Entry> entries) {
        this.entries = entries;
    }

    public static SyncTraitDefinitionsS2CPacket fromRegistry() {
        List<Entry> list = new ArrayList<>();
        for (TraitDefinition def : TraitRegistry.getAll()) {
            list.add(new Entry(
                    def.getId(),
                    def.getCost(),
                    def.getWeight(),
                    def.getColor(),
                    def.isEnabled(),
                    def.getCustomDisplayName(),
                    def.getCustomDescription()
            ));
        }
        return new SyncTraitDefinitionsS2CPacket(list);
    }

    public static void sendToPlayer(ServerPlayer player) {
        NetworkHandler.sendToPlayer(player, fromRegistry());
    }

    public static void sendToAll() {
        NetworkHandler.CHANNEL.send(PacketDistributor.ALL.noArg(), fromRegistry());
    }

    public static void encode(SyncTraitDefinitionsS2CPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entries.size());
        for (Entry e : msg.entries) {
            buf.writeUtf(e.id());
            buf.writeVarInt(e.cost());
            buf.writeVarInt(e.weight());
            buf.writeInt(e.color());
            buf.writeBoolean(e.enabled());
            buf.writeBoolean(e.displayName() != null);
            if (e.displayName() != null) {
                buf.writeUtf(e.displayName());
            }
            buf.writeBoolean(e.description() != null);
            if (e.description() != null) {
                buf.writeUtf(e.description());
            }
        }
    }

    public static SyncTraitDefinitionsS2CPacket decode(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<Entry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String id = buf.readUtf();
            int cost = buf.readVarInt();
            int weight = buf.readVarInt();
            int color = buf.readInt();
            boolean enabled = buf.readBoolean();
            String displayName = buf.readBoolean() ? buf.readUtf() : null;
            String description = buf.readBoolean() ? buf.readUtf() : null;
            list.add(new Entry(id, cost, weight, color, enabled, displayName, description));
        }
        return new SyncTraitDefinitionsS2CPacket(list);
    }

    public static void handle(SyncTraitDefinitionsS2CPacket msg, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientHandler.handleClient(msg)));
        ctx.setPacketHandled(true);
    }

    private static final class ClientHandler {
        private static void handleClient(SyncTraitDefinitionsS2CPacket msg) {
            TraitRegistry.clearLayer(TraitDefinition.LayerSource.REMOTE_SYNC);
            Minecraft mc = Minecraft.getInstance();
            if (mc.isLocalServer()) {
                // Singleplayer shares the JVM registry with the integrated server.
                return;
            }
            TraitRegistry.clearLayer(TraitDefinition.LayerSource.DATAPACK);
            TraitRegistry.clearLayer(TraitDefinition.LayerSource.KUBEJS_SERVER);
            for (Entry e : msg.entries) {
                TraitDefinition existing = TraitRegistry.get(e.id());
                if (existing == null) {
                    TraitRegistry.register(new TraitDefinition(
                            e.id(),
                            TraitDefinition.LayerSource.REMOTE_SYNC,
                            null,
                            e.cost(),
                            e.weight(),
                            e.color(),
                            e.enabled(),
                            e.displayName(),
                            e.description(),
                            TraitBehavior.EMPTY
                    ));
                } else {
                    TraitDefinition.OverrideLayer layer = existing.getOrCreateLayer(TraitDefinition.LayerSource.REMOTE_SYNC);
                    layer.cost = e.cost();
                    layer.weight = e.weight();
                    layer.color = e.color();
                    layer.enabled = e.enabled();
                    layer.displayName = e.displayName();
                    layer.description = e.description();
                }
            }
        }
    }
}
