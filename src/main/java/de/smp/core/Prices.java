package de.smp.core;

import org.bukkit.Material;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Automatische Verkaufspreise fuer (fast) alle Items. Einzelne Preise ueberschreibst du in sell.yml. */
public final class Prices {
    private Prices() {
    }

    private record Rule(String pat, boolean suffix, double price) {
        boolean match(String n) {
            return suffix ? n.endsWith(pat) : n.contains(pat);
        }
    }

    private static Rule s(String pat, double price) {
        return new Rule(pat, true, price);
    }

    private static Rule c(String pat, double price) {
        return new Rule(pat, false, price);
    }

    /** Items, die nie verkauft werden koennen (Admin-/Technik-Items). */
    private static final Set<String> BLOCKED = Set.of(
            "AIR", "CAVE_AIR", "VOID_AIR", "BEDROCK", "BARRIER", "LIGHT", "STRUCTURE_VOID", "STRUCTURE_BLOCK",
            "JIGSAW", "COMMAND_BLOCK", "CHAIN_COMMAND_BLOCK", "REPEATING_COMMAND_BLOCK", "COMMAND_BLOCK_MINECART",
            "DEBUG_STICK", "KNOWLEDGE_BOOK", "SPAWNER", "TRIAL_SPAWNER", "VAULT", "REINFORCED_DEEPSLATE",
            "PLAYER_HEAD", "PETRIFIED_OAK_SLAB", "FARMLAND", "BUDDING_AMETHYST", "CHORUS_PLANT",
            "END_PORTAL_FRAME", "TEST_BLOCK", "TEST_INSTANCE_BLOCK", "WRITTEN_BOOK", "FILLED_MAP");

    private static final Map<String, Double> EXACT = new HashMap<>();

    private static void put(double v, String... names) {
        for (String n : names) EXACT.put(n, v);
    }

    /** Reihenfolge ist wichtig: die erste passende Regel gewinnt. */
    private static final List<Rule> RULES = List.of(
            s("_GLAZED_TERRACOTTA", 3), s("TERRACOTTA", 1.2),
            s("_CONCRETE_POWDER", 1), s("_CONCRETE", 1),
            s("_STAINED_GLASS_PANE", 0.8), s("_STAINED_GLASS", 2.5), s("GLASS_PANE", 0.8), s("GLASS", 2),
            s("_WOOL", 1.5), s("_CARPET", 0.8), s("_BED", 8), s("_BANNER", 5), s("_BANNER_PATTERN", 40),
            s("CANDLE", 2), s("_DYE", 1.5), s("_SHULKER_BOX", 320), s("_SMITHING_TEMPLATE", 150),
            c("MUSIC_DISC_", 100), s("_POTTERY_SHERD", 40), s("_BUCKET", 50),
            s("_CHEST_BOAT", 15), s("_CHEST_RAFT", 15), s("_BOAT", 3), s("_RAFT", 3),
            s("_HANGING_SIGN", 8), s("_SIGN", 1.5),
            s("_DOOR", 1.5), s("_TRAPDOOR", 1.5), s("_FENCE_GATE", 2), s("_FENCE", 1),
            s("_BUTTON", 0.6), s("_PRESSURE_PLATE", 1.2),
            s("_STAIRS", 1), s("_SLAB", 0.5), s("_WALL", 1),
            s("_PLANKS", 0.6), s("_LOG", 2), s("_STEM", 2), s("_WOOD", 2), s("_HYPHAE", 2),
            s("_LEAVES", 0.3), s("_SAPLING", 1.5), s("_BRICKS", 1.5), s("_BRICK", 1.5),
            c("LANTERN", 6), c("CORAL", 3), c("SPONGE", 25), c("AMETHYST", 8), c("SCULK", 6),
            c("PRISMARINE", 2), c("PURPUR", 3), c("QUARTZ", 8), c("COPPER", 20),
            c("MOSSY", 1), c("SANDSTONE", 1), c("DEEPSLATE", 1), c("BLACKSTONE", 1), c("MUD", 1), c("STONE", 1));

    static {
        put(0.5, "DIRT", "COBBLESTONE", "COBBLED_DEEPSLATE", "NETHERRACK", "COARSE_DIRT", "ROOTED_DIRT", "PODZOL",
                "MYCELIUM", "GRASS_BLOCK", "SAND", "RED_SAND", "GRAVEL", "TUFF", "ANDESITE", "DIORITE", "GRANITE",
                "CALCITE", "DRIPSTONE_BLOCK", "POINTED_DRIPSTONE", "MOSS_BLOCK", "SOUL_SAND", "SOUL_SOIL", "BASALT",
                "SMOOTH_BASALT", "SNOW_BLOCK", "SNOWBALL", "ICE", "DIRT_PATH", "CRIMSON_NYLIUM", "WARPED_NYLIUM",
                "SEAGRASS", "SHORT_GRASS", "TALL_GRASS", "FERN", "LARGE_FERN", "DEAD_BUSH", "VINE", "TORCH",
                "ROTTEN_FLESH", "BAMBOO", "KELP", "BONE_MEAL", "POISONOUS_POTATO");
        put(1, "STONE", "CLAY_BALL", "CLAY", "FLINT", "PAPER", "EGG", "FEATHER", "INK_SAC", "WHEAT_SEEDS",
                "BEETROOT_SEEDS", "PUMPKIN_SEEDS", "MELON_SEEDS", "BOWL", "SUGAR", "STICK", "COOKIE", "MELON_SLICE",
                "SWEET_BERRIES", "DRIED_KELP", "SOUL_TORCH", "LEVER", "ARROW", "RABBIT_HIDE", "NETHER_BRICK");
        put(1.5, "CARROT", "POTATO", "BEETROOT", "SUGAR_CANE", "CACTUS", "SPECTRAL_ARROW", "STONE_BUTTON");
        put(2, "STRING", "BONE", "GLASS_BOTTLE", "WHEAT", "BROWN_MUSHROOM", "RED_MUSHROOM", "COCOA_BEANS",
                "GLOW_INK_SAC", "GLOW_BERRIES", "BAKED_POTATO", "PORKCHOP", "MUTTON", "CHICKEN", "RABBIT", "COD",
                "TIPPED_ARROW");
        put(3, "CHARCOAL", "GLOWSTONE_DUST", "REDSTONE", "LAPIS_LAZULI", "GUNPOWDER", "SPIDER_EYE", "LEATHER",
                "BREAD", "PUMPKIN", "NETHER_WART", "BEEF", "SALMON", "TROPICAL_FISH", "COOKED_COD", "IRON_BARS",
                "RAW_COPPER");
        put(4, "COAL", "COOKED_BEEF", "COOKED_PORKCHOP", "COOKED_MUTTON", "COOKED_SALMON", "PUFFERFISH",
                "CHORUS_FRUIT", "COOKED_CHICKEN", "COOKED_RABBIT", "REDSTONE_TORCH", "TRIPWIRE_HOOK");
        put(5, "COPPER_INGOT", "SLIME_BALL", "POPPED_CHORUS_FRUIT", "FISHING_ROD", "CARROT_ON_A_STICK",
                "WARPED_FUNGUS_ON_A_STICK");
        put(6, "QUARTZ", "BLAZE_POWDER", "PRISMARINE_CRYSTALS", "SHROOMLIGHT", "BEETROOT_SOUP", "PRISMARINE_SHARD");
        put(8, "RAW_IRON", "AMETHYST_SHARD", "BOOK", "PUMPKIN_PIE", "HONEY_BOTTLE", "MAGMA_CREAM", "WIND_CHARGE",
                "NOTE_BLOCK", "FIREWORK_STAR", "DROPPER", "FIREWORK_ROCKET", "LEAD", "BOW", "BRUSH");
        put(10, "MUSHROOM_STEW", "RABBIT_STEW", "SUSPICIOUS_STEW", "DISPENSER", "TARGET");
        put(12, "BLAZE_ROD", "OBSIDIAN", "GLOWSTONE", "PISTON", "LIGHTNING_ROD", "GLISTERING_MELON_SLICE");
        put(15, "IRON_INGOT", "RAW_GOLD", "EXPERIENCE_BOTTLE", "PHANTOM_MEMBRANE", "GOLDEN_CARROT");
        put(16, "FLINT_AND_STEEL");
        put(18, "REPEATER", "SEA_LANTERN", "HAY_BLOCK", "COMPASS", "MAP");
        put(20, "RABBIT_FOOT", "OBSERVER", "STICKY_PISTON", "TNT", "TINTED_GLASS", "ENDER_PEARL", "SHIELD");
        put(24, "QUARTZ_BLOCK");
        put(25, "DAYLIGHT_DETECTOR", "REDSTONE_LAMP", "CRYING_OBSIDIAN", "CROSSBOW", "SPYGLASS", "CAKE",
                "TURTLE_SCUTE", "ARMADILLO_SCUTE");
        put(27, "LAPIS_BLOCK", "REDSTONE_BLOCK", "RAW_COPPER_BLOCK");
        put(30, "GOLD_INGOT", "COMPARATOR", "SHEARS", "ENDER_EYE", "BOOKSHELF", "DISC_FRAGMENT_5");
        put(32, "AMETHYST_BLOCK", "HONEY_BLOCK");
        put(35, "CLOCK", "IRON_DOOR");
        put(36, "COAL_BLOCK");
        put(40, "BREWING_STAND", "CAULDRON", "HOPPER", "SCULK_SENSOR", "CRAFTER", "BREEZE_ROD", "WOLF_ARMOR");
        put(45, "BUCKET", "SLIME_BLOCK", "COPPER_BLOCK");
        put(60, "GHAST_TEAR", "EMERALD", "IRON_TRAPDOOR", "NAUTILUS_SHELL", "CALIBRATED_SCULK_SENSOR",
                "GOLDEN_APPLE");
        put(72, "RAW_IRON_BLOCK");
        put(80, "SHULKER_SHELL");
        put(100, "DIAMOND", "NAME_TAG", "SADDLE", "DRAGON_BREATH", "ECHO_SHARD", "RECOVERY_COMPASS", "JUKEBOX",
                "SKELETON_SKULL", "ZOMBIE_HEAD", "CREEPER_HEAD", "PIGLIN_HEAD", "END_CRYSTAL", "TRIAL_KEY");
        put(120, "ANVIL");
        put(135, "IRON_BLOCK", "RAW_GOLD_BLOCK");
        put(250, "NETHERITE_SCRAP", "ANCIENT_DEBRIS");
        put(270, "GOLD_BLOCK");
        put(300, "ENDER_CHEST", "SHULKER_BOX");
        put(400, "ENCHANTING_TABLE", "WITHER_SKELETON_SKULL", "OMINOUS_TRIAL_KEY");
        put(500, "HEART_OF_THE_SEA", "NETHERITE_UPGRADE_SMITHING_TEMPLATE");
        put(540, "EMERALD_BLOCK");
        put(900, "DIAMOND_BLOCK");
        put(1000, "DRAGON_HEAD");
        put(1200, "NETHERITE_INGOT", "CONDUIT");
        put(1400, "LODESTONE");
        put(1500, "TOTEM_OF_UNDYING", "TRIDENT", "HEAVY_CORE");
        put(2500, "NETHER_STAR");
        put(3000, "ELYTRA", "ENCHANTED_GOLDEN_APPLE", "MACE");
        put(5000, "BEACON");
        put(10000, "DRAGON_EGG");
        put(10800, "NETHERITE_BLOCK");
    }

    public static boolean blocked(Material m) {
        String n = m.name();
        return BLOCKED.contains(n) || n.endsWith("_SPAWN_EGG") || n.startsWith("INFESTED_") || n.startsWith("LEGACY_");
    }

    /** Automatischer Preis. Jedes nicht gesperrte Item bekommt mindestens einen Fallback-Preis. */
    public static double auto(Material m) {
        String n = m.name();
        Double ex = EXACT.get(n);
        if (ex != null) return ex;
        if (n.endsWith("_ORE")) return ore(n);
        Double t = tool(n);
        if (t != null) return t;
        for (Rule r : RULES) if (r.match(n)) return r.price();
        return m.isBlock() ? 1.5 : 3.0;
    }

    private static double ore(String n) {
        if (n.contains("NETHER_GOLD")) return 8;
        if (n.contains("NETHER_QUARTZ")) return 6;
        if (n.contains("COAL")) return 3;
        if (n.contains("IRON")) return 10;
        if (n.contains("COPPER")) return 4;
        if (n.contains("GOLD")) return 20;
        if (n.contains("REDSTONE")) return 12;
        if (n.contains("LAPIS")) return 12;
        if (n.contains("DIAMOND")) return 80;
        if (n.contains("EMERALD")) return 50;
        return 5;
    }

    /** Werkzeuge und Ruestung: Materialwert mal Anzahl der Barren. */
    private static Double tool(String n) {
        double base;
        String t;
        boolean netherite = false;
        if (n.startsWith("WOODEN_")) { base = 0.6; t = n.substring(7); }
        else if (n.startsWith("STONE_")) { base = 0.5; t = n.substring(6); }
        else if (n.startsWith("COPPER_")) { base = 5; t = n.substring(7); }
        else if (n.startsWith("IRON_")) { base = 15; t = n.substring(5); }
        else if (n.startsWith("GOLDEN_")) { base = 30; t = n.substring(7); }
        else if (n.startsWith("DIAMOND_")) { base = 100; t = n.substring(8); }
        else if (n.startsWith("NETHERITE_")) { base = 100; t = n.substring(10); netherite = true; }
        else if (n.startsWith("CHAINMAIL_")) { base = 8; t = n.substring(10); }
        else if (n.startsWith("LEATHER_")) { base = 3; t = n.substring(8); }
        else if (n.startsWith("TURTLE_")) { base = 25; t = n.substring(7); }
        else return null;
        int k = switch (t) {
            case "SWORD", "HOE", "SPEAR" -> 2;
            case "PICKAXE", "AXE" -> 3;
            case "SHOVEL" -> 1;
            case "HELMET" -> 5;
            case "CHESTPLATE" -> 8;
            case "LEGGINGS" -> 7;
            case "BOOTS" -> 4;
            case "HORSE_ARMOR" -> 6;
            default -> 0;
        };
        if (k == 0) return null;
        return netherite ? base * k + 1200 : base * k;
    }
}
