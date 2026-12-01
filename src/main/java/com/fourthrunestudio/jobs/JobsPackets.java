package com.fourthrunestudio.jobs;

import java.util.Arrays;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class JobsPackets {
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToClient(ViewPacket.TYPE, ViewPacket.CODEC);
        registrar.playToServer(Request.TYPE, Request.CODEC, (request, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                if (request.index() >= 0) JobsMod.claim(player, request.date(), request.index());
                send(player, false);
            }
        });
    }

    static void send(ServerPlayer player, boolean open) {
        var state = JobsMod.progress(player);
        JobsMod.settleMilestones(player, state);
        List<LevelView> levels = Arrays.stream(Job.values()).map(job -> {
            var progress = state.get(job);
            return new LevelView(progress.level, progress.xp);
        }).toList();
        List<QuestView> quests = state.quests.stream()
            .map(q -> new QuestView(q.job, q.rule, q.target, q.done, q.reward, q.claimed)).toList();
        var view = new View(state.date, JobsMod.balance(player), state.unpaid, levels, quests);
        PacketDistributor.sendToPlayer(player, new ViewPacket(open, JobsMod.JSON.toJson(view)));
    }

    record View(String date, long balance, long unpaid, List<LevelView> levels, List<QuestView> quests) {}
    record LevelView(int level, int xp) {}
    record QuestView(Job job, int rule, int target, int done, int reward, boolean claimed) {}

    record ViewPacket(boolean open, String json) implements CustomPacketPayload {
        static final Type<ViewPacket> TYPE = new Type<>(Identifier.fromNamespaceAndPath(JobsMod.ID, "view"));
        static final StreamCodec<FriendlyByteBuf, ViewPacket> CODEC = StreamCodec.of(
            (buf, packet) -> { buf.writeBoolean(packet.open); buf.writeUtf(packet.json, 4096); },
            buf -> new ViewPacket(buf.readBoolean(), buf.readUtf(4096))
        );
        @Override public Type<ViewPacket> type() { return TYPE; }
    }

    record Request(String date, int index) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Identifier.fromNamespaceAndPath(JobsMod.ID, "request"));
        static final StreamCodec<FriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (buf, packet) -> { buf.writeUtf(packet.date, 10); buf.writeVarInt(packet.index); },
            buf -> new Request(buf.readUtf(10), buf.readVarInt())
        );
        @Override public Type<Request> type() { return TYPE; }
    }
}
