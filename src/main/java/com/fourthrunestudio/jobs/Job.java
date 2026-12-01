package com.fourthrunestudio.jobs;

import java.util.List;

public enum Job {
    MINER("Mineur", "Extraire", 1, 16, List.of(
        ore("Charbon", 1, 3, "coal"), ore("Cuivre", 5, 5, "copper"),
        ore("Fer", 10, 8, "iron"), rule("Quartz du Nether", 15, 12, "nether_quartz_ore"),
        rule("Or", 20, 16, "gold_ore", "deepslate_gold_ore", "nether_gold_ore"),
        ore("Redstone", 25, 20, "redstone"), ore("Lapis-lazuli", 30, 25, "lapis"),
        ore("Diamant", 35, 32, "diamond"), ore("Émeraude", 40, 42, "emerald"),
        rule("Débris antiques", 45, 60, "ancient_debris"))),
    WOODCUTTER("Bûcheron", "Couper", 1, 14, List.of(
        wood("Chêne", 1, 3, "oak"), wood("Bouleau", 5, 5, "birch"),
        wood("Sapin", 10, 7, "spruce"), wood("Acacia", 15, 10, "acacia"),
        wood("Acajou", 20, 13, "jungle"), wood("Chêne noir", 25, 16, "dark_oak"),
        wood("Palétuvier", 30, 20, "mangrove"), wood("Cerisier", 35, 24, "cherry"),
        wood("Chêne pâle", 40, 29, "pale_oak"),
        rule("Tiges du Nether", 45, 36, "crimson_stem", "warped_stem"))),
    FARMER("Paysan", "Récolter", 1, 18, List.of(
        rule("Blé", 1, 3, "wheat"), rule("Carottes", 5, 5, "carrots"),
        rule("Pommes de terre", 10, 7, "potatoes"), rule("Betteraves", 15, 9, "beetroots"),
        rule("Fèves de cacao", 20, 12, "cocoa"), rule("Verrues du Nether", 25, 15, "nether_wart"),
        rule("Pastèques", 30, 18, "melon"), rule("Citrouilles", 35, 22, "pumpkin"),
        rule("Plantes à torche", 40, 28, "torchflower"), rule("Plantes carnivores", 45, 35, "pitcher_crop"))),
    ALCHEMIST("Alchimiste", "Préparer", 10, 2, List.of(
        rule("Potions étranges", 1, 12, "awkward"), rule("Vision nocturne", 5, 18, "night_vision", "long_night_vision"),
        rule("Rapidité", 10, 24, "swiftness", "long_swiftness", "strong_swiftness"),
        rule("Résistance au feu", 15, 30, "fire_resistance", "long_fire_resistance"),
        rule("Respiration aquatique", 20, 38, "water_breathing", "long_water_breathing"),
        rule("Soin", 25, 48, "healing", "strong_healing"),
        rule("Force", 30, 58, "strength", "long_strength", "strong_strength"),
        rule("Invisibilité", 35, 70, "invisibility", "long_invisibility"),
        rule("Régénération", 40, 84, "regeneration", "long_regeneration", "strong_regeneration"),
        rule("Chute lente", 45, 100, "slow_falling", "long_slow_falling"))),
    BREEDER("Éleveur", "Faire naître", 8, 3, List.of(
        rule("Poules", 1, 10, "chicken"), rule("Moutons", 5, 14, "sheep"),
        rule("Cochons", 10, 18, "pig"), rule("Vaches", 15, 23, "cow"),
        rule("Lapins", 20, 29, "rabbit"), rule("Chèvres", 25, 36, "goat"),
        rule("Abeilles", 30, 44, "bee"), rule("Chevaux et ânes", 35, 54, "horse", "donkey"),
        rule("Axolotls", 40, 66, "axolotl"), rule("Pandas", 45, 80, "panda"))),
    HUNTER("Chasseur", "Vaincre", 4, 6, List.of(
        rule("Zombies", 1, 6, "zombie", "husk", "drowned"), rule("Squelettes", 5, 9, "skeleton", "stray", "bogged"),
        rule("Araignées", 10, 13, "spider", "cave_spider"), rule("Creepers", 15, 17, "creeper"),
        rule("Sorcières", 20, 23, "witch"), rule("Endermen", 25, 30, "enderman"),
        rule("Blazes", 30, 38, "blaze"), rule("Squelettes Wither", 35, 48, "wither_skeleton"),
        rule("Gardiens", 40, 60, "guardian"), rule("Shulkers", 45, 80, "shulker")));

    public static final int MAX_LEVEL = 50;
    public static final int DAILY_LIMIT = 10;
    public final String label;
    public final String verb;
    public final int xpScale;
    public final int questSize;
    public final List<Rule> rules;

    Job(String label, String verb, int xpScale, int questSize, List<Rule> rules) {
        this.label = label;
        this.verb = verb;
        this.xpScale = xpScale;
        this.questSize = questSize;
        this.rules = rules;
    }

    private static Rule ore(String label, int level, int xp, String name) {
        return rule(label, level, xp, name + "_ore", "deepslate_" + name + "_ore");
    }

    private static Rule wood(String label, int level, int xp, String name) {
        return rule(label, level, xp, name + "_log");
    }

    private static Rule rule(String label, int level, int xp, String... ids) {
        return new Rule(label, level, xp, List.of(ids));
    }

    public int ruleIndex(String path) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).ids().contains(path)) return i;
        }
        return -1;
    }

    public int xpRequired(int level) {
        return xpScale * (36 + 9 * level + level * level);
    }

    public static int bonusPercent(int level) {
        return 5 * (level / 5);
    }

    public static int milestoneReward(int level) {
        return 20 * level;
    }

    public record Rule(String label, int level, int xp, List<String> ids) {}
}
