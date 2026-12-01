package com.fourthrunestudio.jobs;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = JobsMod.ID, value = Dist.CLIENT)
public final class JobsScreen extends Screen {
    private static final Identifier OVERVIEW = Identifier.fromNamespaceAndPath(JobsMod.ID, "textures/gui/jobs_overview.png");
    private static final Identifier PANEL = Identifier.fromNamespaceAndPath(JobsMod.ID, "textures/gui/jobs_panel.png");
    private static final List<Identifier> CARD_HIGHLIGHTS = IntStream.range(0, Job.values().length)
        .mapToObj(index -> Identifier.fromNamespaceAndPath(JobsMod.ID, "textures/gui/job_hover_" + index + ".png"))
        .toList();
    private static final int PANEL_W = 310;
    private static final int PANEL_H = 226;
    private static final int INK = 0xffeee4d0;
    private static final int SOFT = 0xffaebac3;
    private static final int CYAN = 0xff85e9e9;
    private static final int GOLD = 0xffefc985;
    private static final int MUTED = 0xff9a9aa0;
    private static final List<Identifier> ICONS = List.of(
        icon("iron_pickaxe"), icon("iron_axe"), icon("wheat"),
        icon("brewing_stand"), icon("egg"), icon("bow"));

    private static Identifier icon(String name) {
        return Identifier.fromNamespaceAndPath("minecraft", "textures/item/" + name + ".png");
    }

    private static void drawIcon(GuiGraphicsExtractor graphics, Job job, int left, int top) {
        graphics.blit(ICONS.get(job.ordinal()), left, top, left + 16, top + 16, 0, 1, 0, 1);
    }

    private JobsPackets.View view;
    private Job selected;
    private boolean quests;
    private final List<RunicButton> claims = new ArrayList<>();
    private int x;
    private int y;
    private int ticks;

    private boolean overview() {
        return !quests && selected == null;
    }

    private JobsScreen(JobsPackets.View view) {
        super(Component.literal("Métiers de SworldCraft"));
        this.view = view;
    }

    @SubscribeEvent
    public static void registerClient(RegisterClientPayloadHandlersEvent event) {
        event.register(JobsPackets.ViewPacket.TYPE, (packet, context) -> {
            var client = Minecraft.getInstance();
            var view = JobsMod.JSON.fromJson(packet.json(), JobsPackets.View.class);
            if (packet.open()) client.gui.setScreen(new JobsScreen(view));
            else if (client.gui.screen() instanceof JobsScreen screen) screen.update(view);
        });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        x = (width - PANEL_W) / 2;
        y = (height - PANEL_H) / 2;
        rebuild();
    }

    @Override
    public void tick() {
        if (++ticks % 20 == 0) request(-1);
    }

    private void request(int index) {
        if (minecraft.getConnection() != null) {
            ClientPacketDistributor.sendToServer(new JobsPackets.Request(view.date(), index));
        }
    }

    private void show(Job job, boolean showQuests) {
        selected = job;
        quests = showQuests;
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        claims.clear();
        RunicButton jobsTab = button(67, 30, 80, 14, "Métiers", () -> show(null, false));
        jobsTab.selected = !quests;
        jobsTab.art = true;
        RunicButton questTab = button(154, 30, 89, 14, "Quêtes du jour", () -> show(null, true));
        questTab.selected = quests;
        questTab.art = true;
        RunicButton close = button(295, 1, 15, 15, "Fermer", this::onClose);
        close.art = true;
        close.setTooltip(Tooltip.create(Component.literal("Fermer")));
        if (quests) {
            for (int i = 0; i < view.quests().size(); i++) {
                int index = i;
                int column = i / 5;
                int row = i % 5;
                claims.add(button(92 + column * 142, 81 + row * 28, 62, 16, "", () -> request(index)));
            }
            updateClaims();
        } else if (selected == null) {
            for (Job job : Job.values()) {
                int i = job.ordinal();
                RunicButton card = button(54 + i % 3 * 71, 48 + i / 3 * 58, 60, 59, job.label,
                    () -> show(job, false));
                card.art = true;
                card.job = job;
                card.setTooltip(Tooltip.create(Component.literal(job.label + " · Voir la progression")));
            }
            button(4, 182, 302, 40, "Voir toutes les quêtes", () -> show(null, true)).art = true;
        } else {
            button(14, 202, 115, 16, "Retour aux métiers", () -> show(null, false));
        }
    }

    private void update(JobsPackets.View updated) {
        view = updated;
        if (quests) updateClaims();
    }

    private void updateClaims() {
        for (int i = 0; i < claims.size(); i++) {
            var quest = view.quests().get(i);
            var claim = claims.get(i);
            claim.active = !quest.claimed() && quest.done() >= quest.target();
            claim.setMessage(Component.literal(quest.claimed() ? "Reçue" : "Réclamer"));
        }
    }

    private RunicButton button(int left, int top, int wide, int tall, String text, Runnable click) {
        return addRenderableWidget(new RunicButton(x + left, y + top, wide, tall,
            Component.literal(text), ignored -> click.run()));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xc4070b12);
        graphics.blit(overview() ? OVERVIEW : PANEL, x, y, x + PANEL_W, y + PANEL_H, 0, 1, 0, 1);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (quests) drawQuests(graphics, mouseX, mouseY);
        else if (selected != null) drawDetail(graphics);
        else drawOverviewQuests(graphics);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawOverviewQuests(GuiGraphicsExtractor graphics) {
        for (int i = 0; i < Math.min(3, view.quests().size()); i++) {
            var quest = view.quests().get(i);
            int left = x + 9 + i * 102;
            var rule = quest.job().rules.get(quest.rule());
            String reward = "+" + quest.reward() + " $";
            drawIcon(graphics, quest.job(), left, y + 191);
            graphics.text(font, fit(rule.label(), 69), left + 18, y + 189, INK);
            graphics.text(font, quest.done() + "/" + quest.target(), left + 18, y + 200, SOFT);
            graphics.text(font, reward, left + 89 - font.width(reward), y + 200, GOLD);
            bar(graphics, left, y + 212, 90, (double) quest.done() / quest.target(), CYAN);
        }
    }

    private String fit(String text, int limit) {
        return font.width(text) <= limit ? text : font.plainSubstrByWidth(text, limit - font.width("…")) + "…";
    }

    private void drawDetail(GuiGraphicsExtractor graphics) {
        var level = view.levels().get(selected.ordinal());
        drawIcon(graphics, selected, x + 16, y + 57);
        graphics.text(font, selected.label + " · Niveau " + level.level(), x + 38, y + 58, INK);
        int next = (level.level() / 5 + 1) * 5;
        int required = selected.xpRequired(level.level());
        boolean max = level.level() == Job.MAX_LEVEL;
        String xp = max ? "Niveau maximum" : (level.xp() / 100) + " / " + required + " XP";
        graphics.text(font, xp, x + 38, y + 69, SOFT);
        graphics.text(font, "+" + Job.bonusPercent(level.level()) + " % XP métier", x + 202, y + 61, CYAN);
        bar(graphics, x + 16, y + 81, 278, max ? 1 : (double) level.xp() / (required * 100), 0xff63c5c6);
        for (int i = 0; i < selected.rules.size(); i++) {
            var rule = selected.rules.get(i);
            int left = x + 15 + i / 5 * 142;
            int top = y + 92 + i % 5 * 18;
            boolean unlocked = rule.level() <= level.level();
            graphics.fill(left, top, left + 137, top + 16, 0xbb10171e);
            String value = unlocked ? rule.xp() + " XP" : "Nv. " + rule.level();
            String name = font.plainSubstrByWidth(rule.label(), 123 - font.width(value));
            if (!name.equals(rule.label())) name = font.plainSubstrByWidth(name, font.width(name) - 6) + "…";
            graphics.text(font, name, left + 4, top + 4, unlocked ? INK : MUTED);
            graphics.text(font, value, left + 132 - font.width(value), top + 4, unlocked ? CYAN : MUTED);
        }
        if (!max) {
            graphics.text(font, "Palier " + next + "  ·  +" + Job.milestoneReward(next)
                + " $ RunePurse  ·  +" + Job.bonusPercent(next) + " % XP", x + 15, y + 186, GOLD);
        }
    }

    private void drawQuests(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        long done = view.quests().stream().filter(JobsPackets.QuestView::claimed).count();
        graphics.text(font, done + "/" + view.quests().size() + " récupérées", x + 15, y + 58, SOFT);
        String purse = String.format(Locale.FRANCE, "RunePurse : %,d $", view.balance());
        graphics.text(font, purse, x + 294 - font.width(purse), y + 58, GOLD);
        for (int i = 0; i < view.quests().size(); i++) {
            var quest = view.quests().get(i);
            int left = x + 14 + i / 5 * 142;
            int top = y + 70 + i % 5 * 28;
            String name = quest.job().rules.get(quest.rule()).label();
            graphics.fill(left, top, left + 142, top + 27, 0xb9141c24);
            String label = font.plainSubstrByWidth(name, 104);
            if (!label.equals(name)) label = font.plainSubstrByWidth(name, 96) + "…";
            graphics.text(font, label, left + 4, top + 2, INK);
            String reward = "+" + quest.reward() + " $";
            graphics.text(font, reward, left + 138 - font.width(reward), top + 2, GOLD);
            graphics.text(font, quest.done() + "/" + quest.target(), left + 4, top + 13, SOFT);
            bar(graphics, left + 4, top + 23, 68, (double) quest.done() / quest.target(), 0xff63c5c6);
            if (mouseX >= left && mouseX < left + 77 && mouseY >= top && mouseY < top + 27) {
                graphics.setTooltipForNextFrame(font, Component.literal(quest.job().label + " · "
                    + quest.job().verb + " " + quest.target() + " × " + name), mouseX, mouseY);
            }
        }
        graphics.text(font, "Renouvellement à minuit (heure de Paris)", x + 15, y + 212, SOFT);
    }

    private static void bar(GuiGraphicsExtractor graphics, int x, int y, int width, double fraction, int color) {
        graphics.fill(x, y, x + width, y + 3, 0xff0a1016);
        int filled = (int) Math.round(width * fraction);
        if (filled > 0) graphics.fill(x, y, x + filled, y + 3, color);
    }

    private final class RunicButton extends Button {
        Job job;
        boolean selected;
        boolean art;

        RunicButton(int x, int y, int width, int height, Component label, OnPress onPress) {
            super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            int left = getX();
            int top = getY();
            int right = left + getWidth();
            int bottom = top + getHeight();
            boolean bright = active && (isHoveredOrFocused() || selected);
            int center = (left + right) / 2;
            if (job != null) {
                if (bright) {
                    graphics.blit(CARD_HIGHLIGHTS.get(job.ordinal()), x, y, x + PANEL_W, y + PANEL_H, 0, 1, 0, 1);
                }
                var level = view.levels().get(job.ordinal());
                graphics.centeredText(font, Integer.toString(level.level()), center, top + 48, bright ? CYAN : GOLD);
                double fraction = level.level() == Job.MAX_LEVEL ? 1 : level.xp() / (job.xpRequired(level.level()) * 100.0);
                if (bright || fraction > 0) {
                    bar(graphics, center - 13, bottom - 2, 26, fraction, CYAN);
                }
                return;
            }
            if (art) {
                if (getHeight() == 14 && !overview()) {
                    graphics.centeredText(font, getMessage(), center, top + 3, bright ? CYAN : INK);
                }
                if (bright && getHeight() <= 15) graphics.fill(left + 2, bottom - 2, right - 2, bottom - 1, CYAN);
                return;
            }
            graphics.fill(left, top, right, bottom, bright ? 0xff80dada : 0xff59636c);
            graphics.fill(left + 1, top + 1, right - 1, bottom - 1, bright ? 0xff285050 : 0xff222c35);
            graphics.fill(left + 2, top + 2, right - 2, top + 3, bright ? 0xff4b8688 : 0xff39454e);
            graphics.centeredText(font, getMessage(), center, top + (getHeight() - 8) / 2, active ? INK : MUTED);
        }
    }
}
