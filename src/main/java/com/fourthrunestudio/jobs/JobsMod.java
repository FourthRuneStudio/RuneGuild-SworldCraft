package com.fourthrunestudio.jobs;

import com.google.gson.Gson;
import com.mojang.serialization.Codec;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.brewing.PlayerBrewedPotionEvent;
import net.neoforged.neoforge.event.brewing.PotionBrewEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;

@Mod(JobsMod.ID)
public final class JobsMod {
    public static final String ID = "sworldcraftjobs";
    static final Gson JSON = new Gson();
    private static final String BREWED = ID + ":brewed";
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
        DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ID);
    private static final Supplier<AttachmentType<JobsProgress>> PROGRESS = ATTACHMENTS.register("progress",
        () -> AttachmentType.builder(JobsProgress::new)
            .serialize(Codec.STRING.xmap(s -> JSON.fromJson(s, JobsProgress.class), JSON::toJson).fieldOf("json"))
            .copyOnDeath().build());
    private static final Supplier<AttachmentType<Set<Long>>> PLACED = ATTACHMENTS.register("placed_blocks",
        () -> AttachmentType.<Set<Long>>builder(() -> new HashSet<>())
            .serialize(Codec.LONG.listOf().<Set<Long>>xmap(HashSet::new, List::copyOf).fieldOf("positions")).build());

    // The pre/post hooks run synchronously during a brewing stand tick.
    private static final ThreadLocal<List<ItemStack>> BEFORE_BREW = new ThreadLocal<>();
    private static final ThreadLocal<PistonMove> BEFORE_PISTON = new ThreadLocal<>();

    private record MovedBlock(BlockPos source, BlockPos destination, BlockState state) {}
    private record PistonMove(ServerLevel level, BlockPos piston, List<MovedBlock> blocks) {}

    public JobsMod(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener(JobsPackets::register);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(JobsMod::commands);
        bus.addListener(EventPriority.LOWEST, JobsMod::onBreak);
        bus.addListener(EventPriority.LOWEST, JobsMod::onPlace);
        bus.addListener(EventPriority.LOWEST, JobsMod::beforePiston);
        bus.addListener(EventPriority.HIGHEST, JobsMod::afterPiston);
        bus.addListener(EventPriority.LOWEST, JobsMod::onDeath);
        bus.addListener(EventPriority.LOWEST, JobsMod::onBirth);
        bus.addListener(EventPriority.HIGHEST, true, JobsMod::beforeBrew);
        bus.addListener(EventPriority.LOWEST, JobsMod::afterBrew);
        bus.addListener(JobsMod::onPotionTaken);
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("jobs").executes(context -> {
            JobsPackets.send(context.getSource().getPlayerOrException(), true);
            return 1;
        }));
    }

    static JobsProgress progress(ServerPlayer player) {
        JobsProgress state = player.getData(PROGRESS);
        state.rollDay(player.getUUID(), LocalDate.now(JobsProgress.QUEST_ZONE));
        return state;
    }

    @SuppressWarnings("unchecked")
    private static AttachmentType<Long> balanceType() {
        // This is the attachment that RunePurse 0.1.1 uses for /money and coin deposits.
        return (AttachmentType<Long>) NeoForgeRegistries.ATTACHMENT_TYPES
            .getValue(Identifier.fromNamespaceAndPath("runepurse", "balance"));
    }

    static long balance(ServerPlayer player) {
        var type = balanceType();
        return type == null ? 0 : player.getData(type);
    }

    private static boolean credit(ServerPlayer player, long amount) {
        var type = balanceType();
        if (type == null) return false;
        long balance = player.getData(type);
        if (balance > Long.MAX_VALUE - amount) return false;
        player.setData(type, balance + amount);
        return true;
    }

    static void settleMilestones(ServerPlayer player, JobsProgress state) {
        long amount = state.unpaid;
        if (amount > 0 && credit(player, amount)) {
            state.unpaid = 0;
            player.sendSystemMessage(Component.literal("Palier de métier · +" + amount + " $ RunePurse"));
        }
    }

    static void claim(ServerPlayer player, String date, int index) {
        JobsProgress state = progress(player);
        if (!state.date.equals(date) || index < 0 || index >= state.quests.size()) return;
        var quest = state.quests.get(index);
        if (quest.claimed || quest.done < quest.target) return;
        if (credit(player, quest.reward)) quest.claimed = true;
        else player.sendSystemMessage(Component.literal("Versement RunePurse indisponible. Réessaie plus tard."));
    }

    private static void record(ServerPlayer player, Job job, int index) {
        if (index < 0 || player.isCreative() || player.isSpectator()) return;
        JobsProgress state = progress(player);
        var rule = job.rules.get(index);
        var progress = state.get(job);
        int before = progress.level;
        if (before < rule.level()) {
            player.sendOverlayMessage(Component.literal(job.label + " · " + rule.label()
                + " débloqué au niveau " + rule.level()));
            return;
        }
        int gained = state.award(job, index);
        if (gained > 0) {
            String xp = java.math.BigDecimal.valueOf(gained, 2).stripTrailingZeros().toPlainString().replace('.', ',');
            String levelUp = progress.level > before ? " · Niveau " + progress.level : "";
            player.sendOverlayMessage(Component.literal(job.label + " · +" + xp + " XP" + levelUp));
        }
        settleMilestones(player, state);
    }

    private static String vanillaPath(Identifier id) {
        return id.getNamespace().equals("minecraft") ? id.getPath() : "";
    }

    private static String blockPath(BlockState state) {
        return vanillaPath(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    private static Job trackedBlock(String path) {
        if (Job.MINER.ruleIndex(path) >= 0) return Job.MINER;
        if (Job.WOODCUTTER.ruleIndex(path) >= 0) return Job.WOODCUTTER;
        if (path.equals("melon") || path.equals("pumpkin")) return Job.FARMER;
        return null;
    }

    private static void markPlaced(ServerLevel level, BlockPos pos, BlockState state) {
        var chunk = level.getChunkAt(pos);
        if (trackedBlock(blockPath(state)) != null) {
            if (chunk.getData(PLACED).add(pos.asLong())) chunk.markUnsaved();
        } else {
            unmarkPlaced(level, pos);
        }
    }

    private static boolean unmarkPlaced(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        if (!chunk.hasData(PLACED) || !chunk.getData(PLACED).remove(pos.asLong())) return false;
        chunk.markUnsaved();
        return true;
    }

    private static void beforePiston(PistonEvent.Pre event) {
        BEFORE_PISTON.remove();
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var resolver = event.getStructureHelper();
        if (resolver == null || !resolver.resolve()) return;
        var direction = event.getPistonMoveType().isExtend ? event.getDirection() : event.getDirection().getOpposite();
        List<MovedBlock> blocks = new ArrayList<>();
        for (BlockPos source : resolver.getToPush()) {
            var chunk = level.getChunkAt(source);
            if (chunk.hasData(PLACED) && chunk.getData(PLACED).contains(source.asLong())) {
                blocks.add(new MovedBlock(source, source.relative(direction), level.getBlockState(source)));
            }
        }
        if (!blocks.isEmpty()) BEFORE_PISTON.set(new PistonMove(level, event.getPos(), blocks));
    }

    private static void afterPiston(PistonEvent.Post event) {
        var move = BEFORE_PISTON.get();
        BEFORE_PISTON.remove();
        if (move == null || move.level() != event.getLevel() || !move.piston().equals(event.getPos())) return;
        var moved = move.blocks().stream().filter(block ->
            move.level().getBlockEntity(block.destination()) instanceof PistonMovingBlockEntity piston
                && piston.getMovedState().equals(block.state())).toList();
        moved.forEach(block -> unmarkPlaced(move.level(), block.source()));
        moved.forEach(block -> markPlaced(move.level(), block.destination(), block.state()));
    }

    private static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots()) {
                markPlaced(level, snapshot.getPos(), snapshot.getCurrentState());
            }
        } else {
            markPlaced(level, event.getPos(), event.getPlacedBlock());
        }
    }

    private static void onBreak(BreakBlockEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockState state = event.getState();
        String path = blockPath(state);
        Job tracked = trackedBlock(path);
        if (tracked != null && unmarkPlaced(level, event.getPos())) return;
        if (tracked == Job.MINER || tracked == Job.WOODCUTTER) {
            if (state.canHarvestBlock(level, event.getPos(), player)) record(player, tracked, tracked.ruleIndex(path));
        } else if (ripe(state)) {
            record(player, Job.FARMER, Job.FARMER.ruleIndex(path));
        }
    }

    private static boolean ripe(BlockState state) {
        if (state.getBlock() instanceof PitcherCropBlock) {
            return state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                && state.getValue(BlockStateProperties.AGE_4) == 4;
        }
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        if (state.is(Blocks.COCOA)) return state.getValue(CocoaBlock.AGE) == 2;
        if (state.is(Blocks.NETHER_WART)) return state.getValue(NetherWartBlock.AGE) == 3;
        return state.is(Blocks.MELON) || state.is(Blocks.PUMPKIN) || state.is(Blocks.TORCHFLOWER);
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            String path = vanillaPath(BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType()));
            record(player, Job.HUNTER, Job.HUNTER.ruleIndex(path));
        }
    }

    private static void onBirth(BabyEntitySpawnEvent event) {
        if (event.getCausedByPlayer() instanceof ServerPlayer player && event.getChild() != null) {
            String path = vanillaPath(BuiltInRegistries.ENTITY_TYPE.getKey(event.getParentA().getType()));
            record(player, Job.BREEDER, Job.BREEDER.ruleIndex(path));
        }
    }

    private static void beforeBrew(PotionBrewEvent.Pre event) {
        BEFORE_BREW.set(List.of(event.getItem(0).copy(), event.getItem(1).copy(), event.getItem(2).copy()));
    }

    private static void afterBrew(PotionBrewEvent.Post event) {
        var before = BEFORE_BREW.get();
        BEFORE_BREW.remove();
        if (before == null) return;
        for (int i = 0; i < before.size(); i++) {
            ItemStack output = event.getItem(i);
            if (potionRule(output) >= 0 && !ItemStack.isSameItemSameComponents(before.get(i), output)) {
                String token = UUID.randomUUID().toString();
                CustomData.update(DataComponents.CUSTOM_DATA, output, tag -> tag.putString(BREWED, token));
            }
        }
    }

    private static int potionRule(ItemStack stack) {
        var contents = stack.get(DataComponents.POTION_CONTENTS);
        if (contents == null) return -1;
        return contents.potion().flatMap(holder -> holder.unwrapKey())
            .map(key -> Job.ALCHEMIST.ruleIndex(vanillaPath(key.identifier()))).orElse(-1);
    }

    private static void onPotionTaken(PlayerBrewedPotionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var stack = event.getStack();
        String token = brewToken(stack);
        if (token.isEmpty()) return;
        clearBrewToken(stack);
        // Shift-click passes a copy to onTake after transferring the marked potion.
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var item = inventory.getItem(i);
            if (token.equals(brewToken(item))) clearBrewToken(item);
        }
        var carried = player.containerMenu.getCarried();
        if (token.equals(brewToken(carried))) clearBrewToken(carried);
        inventory.setChanged();
        record(player, Job.ALCHEMIST, potionRule(stack));
    }

    private static String brewToken(ItemStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr(BREWED, "");
    }

    private static void clearBrewToken(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        tag.remove(BREWED);
        if (tag.isEmpty()) stack.remove(DataComponents.CUSTOM_DATA);
        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }
}
