package ru.nosmiworld.nosmievents;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class NShopLootBridge {

    public static List<ItemStack> generateLoot(NosmiEvents.Rarity rarity) {
        List<ItemStack> pool = new ArrayList<>();

        switch (rarity) {
            case GOVNO -> {
                addSafe(pool, callShop("potionGodHelp"));
                addSafe(pool, callShop("potionWinner"));
                addSafe(pool, callShop("specialItem", "plast", 8));
                addSafe(pool, callShop("specialItem", "desor", 4));
                addSafe(pool, callShop("eggItem", Material.ZOMBIE_SPAWN_EGG));
                addSafe(pool, callShop("eggItem", Material.SKELETON_SPAWN_EGG));
                pool.add(new ItemStack(Material.GOLDEN_APPLE, 8));
                pool.add(new ItemStack(Material.DIAMOND_BLOCK, 4));
                pool.add(new ItemStack(Material.NETHERITE_INGOT, 2));
                return pickRandom(pool, 5);
            }
            case SREDNYACHOK -> {
                addSafe(pool, callShop("armorZ4", Material.NETHERITE_HELMET));
                addSafe(pool, callShop("armorZ4", Material.NETHERITE_CHESTPLATE));
                addSafe(pool, callShop("armorZ4", Material.NETHERITE_LEGGINGS));
                addSafe(pool, callShop("armorZ4", Material.NETHERITE_BOOTS));
                addSafe(pool, callShop("talismanAir"));
                addSafe(pool, callShop("talismanLife"));
                addSafe(pool, callShop("punisherPickaxe"));
                addSafe(pool, callShop("potionKiller"));
                addSafe(pool, callShop("potionStink"));
                addSafe(pool, callShop("specialItem", "freeze_snowball", 16));
                addSafe(pool, callShop("spawnerItem", 1));
                addSafe(pool, callShop("eggItem", Material.SHULKER_SPAWN_EGG));
                pool.add(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, 2));
                return pickRandom(pool, 7);
            }
            case TOPCHIK -> {
                addSafe(pool, callShop("heraclesSword"));
                addSafe(pool, callShop("godSword"));
                addSafe(pool, callShop("armorZ5Max", Material.NETHERITE_HELMET));
                addSafe(pool, callShop("armorZ5Max", Material.NETHERITE_CHESTPLATE));
                addSafe(pool, callShop("armorZ5Max", Material.NETHERITE_LEGGINGS));
                addSafe(pool, callShop("armorZ5Max", Material.NETHERITE_BOOTS));
                addSafe(pool, callShop("heraclesPickaxe"));
                addSafe(pool, callShop("talismanAres"));
                addSafe(pool, callShop("talismanHeracles"));
                addSafe(pool, callShop("potionCorruption"));
                addSafe(pool, callShop("specialItem", "damager", 1));
                addSafe(pool, callShop("specialItem", "loader_2x2", 1));
                addSafe(pool, callShop("specialItem", "loader_3x3", 1));
                addSafe(pool, callShop("spawnerItem", 8));
                addSafe(pool, callShop("eggItem", Material.CREEPER_SPAWN_EGG));
                return pickRandom(pool, 9);
            }
        }
        return pool;
    }

    private static List<ItemStack> pickRandom(List<ItemStack> source, int count) {
        if (source.isEmpty()) return source;
        Collections.shuffle(source);
        return new ArrayList<>(source.subList(0, Math.min(count, source.size())));
    }

    private static void addSafe(List<ItemStack> list, ItemStack item) {
        if (item != null && item.getType() != Material.AIR) {
            list.add(item);
        }
    }

    private static ItemStack callShop(String methodName, Object... args) {
        try {
            Class<?> clazz = Class.forName("ru.nosmiworld.nosminshop.ShopItems");
            for (Method m : clazz.getDeclaredMethods()) {
                if (m.getName().equals(methodName) && m.getParameterCount() == args.length) {
                    m.setAccessible(true);
                    Object res = m.invoke(null, args);
                    if (res instanceof ItemStack is) return is.clone();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
