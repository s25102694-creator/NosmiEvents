package ru.nosmiworld.nosmievents;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class NShopLootBridge {

    public static List<ItemStack> generateLoot(NosmiEvents.Rarity rarity) {
        List<ItemStack> items = new ArrayList<>();
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        switch (rarity) {
            case GOVNO -> {
                // Обычные и полезные ресурсы (всего ~45 предметов для постепенного спавна)
                items.add(new ItemStack(Material.DIAMOND, rnd.nextInt(3, 8)));
                items.add(new ItemStack(Material.GOLD_INGOT, rnd.nextInt(8, 20)));
                items.add(new ItemStack(Material.IRON_INGOT, rnd.nextInt(12, 28)));
                items.add(new ItemStack(Material.EMERALD, rnd.nextInt(5, 14)));
                items.add(new ItemStack(Material.GOLDEN_APPLE, rnd.nextInt(2, 5)));
                items.add(new ItemStack(Material.EXPERIENCE_BOTTLE, rnd.nextInt(16, 36)));
                items.add(new ItemStack(Material.OBSIDIAN, rnd.nextInt(8, 20)));
                items.add(new ItemStack(Material.ENDER_PEARL, rnd.nextInt(4, 10)));
                items.add(new ItemStack(Material.COOKED_BEEF, rnd.nextInt(16, 32)));
                items.add(new ItemStack(Material.ARROW, rnd.nextInt(16, 40)));
                items.add(makePotion(PotionType.STRONG_HEALING));
                items.add(makePotion(PotionType.STRONG_SWIFTNESS));

                // Немного предметов из NShop (3-5 штук)
                addShopItems(items, List.of("sphere_miner", "pickaxe_3x3", "sphere_farmer"), rnd.nextInt(3, 6));
            }
            case SREDNYACHOK -> {
                // Средний тир (~50 предметов)
                items.add(new ItemStack(Material.DIAMOND, rnd.nextInt(10, 22)));
                items.add(new ItemStack(Material.DIAMOND_BLOCK, rnd.nextInt(1, 3)));
                items.add(new ItemStack(Material.NETHERITE_SCRAP, rnd.nextInt(1, 3)));
                items.add(new ItemStack(Material.EMERALD_BLOCK, rnd.nextInt(2, 5)));
                items.add(new ItemStack(Material.GOLDEN_APPLE, rnd.nextInt(5, 12)));
                items.add(new ItemStack(Material.TOTEM_OF_UNDYING, 1));
                items.add(new ItemStack(Material.EXPERIENCE_BOTTLE, rnd.nextInt(32, 64)));
                items.add(new ItemStack(Material.ENDER_PEARL, rnd.nextInt(8, 16)));
                items.add(new ItemStack(Material.TNT, rnd.nextInt(8, 20)));
                items.add(new ItemStack(Material.FIREWORK_ROCKET, rnd.nextInt(16, 32)));
                items.add(makePotion(PotionType.STRONG_STRENGTH));
                items.add(makePotion(PotionType.STRONG_SWIFTNESS));
                items.add(makePotion(PotionType.LONG_FIRE_RESISTANCE));

                // Предметы из NShop (5-8 штук)
                addShopItems(items, List.of("sphere_warrior", "pickaxe_3x3", "trap_sphere", "desorient", "fire_storm"), rnd.nextInt(5, 9));
            }
            case TOPCHIK -> {
                // Топовый тир (~55 предметов)
                items.add(new ItemStack(Material.DIAMOND_BLOCK, rnd.nextInt(3, 7)));
                items.add(new ItemStack(Material.NETHERITE_INGOT, rnd.nextInt(1, 3)));
                items.add(new ItemStack(Material.ANCIENT_DEBRIS, rnd.nextInt(2, 5)));
                items.add(new ItemStack(Material.ENCHANTED_GOLDEN_APPLE, rnd.nextInt(1, 3)));
                items.add(new ItemStack(Material.GOLDEN_APPLE, rnd.nextInt(10, 20)));
                items.add(new ItemStack(Material.TOTEM_OF_UNDYING, rnd.nextInt(1, 3)));
                items.add(new ItemStack(Material.EXPERIENCE_BOTTLE, 64));
                items.add(new ItemStack(Material.END_CRYSTAL, rnd.nextInt(4, 10)));
                items.add(new ItemStack(Material.RESPAWN_ANCHOR, rnd.nextInt(1, 3)));
                items.add(new ItemStack(Material.GLOWSTONE, rnd.nextInt(8, 16)));
                items.add(new ItemStack(Material.FIREWORK_ROCKET, rnd.nextInt(32, 64)));
                items.add(makePotion(PotionType.STRONG_STRENGTH));
                items.add(makePotion(PotionType.STRONG_TURTLE_MASTER));

                ItemStack eliteSword = new ItemStack(Material.DIAMOND_SWORD);
                eliteSword.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
                eliteSword.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
                items.add(eliteSword);

                // Редкие предметы из NShop (7-10 штук)
                addShopItems(items, List.of("sphere_god", "sphere_titan", "trap_sphere", "plast_wall", "desorient", "tnt_tier2"), rnd.nextInt(7, 11));
            }
        }

        // Дробим крупные стаки на мелкие порции, чтобы красиво спавнились по 1-2 слота каждую секунду
        List<ItemStack> splitPool = new ArrayList<>();
        for (ItemStack stack : items) {
            if (stack == null || stack.getType().isAir()) continue;
            int amount = stack.getAmount();
            if (amount > 8 && stack.getMaxStackSize() > 1) {
                int parts = Math.min(4, Math.max(2, amount / 6));
                int perPart = amount / parts;
                int rem = amount % parts;
                for (int i = 0; i < parts; i++) {
                    ItemStack clone = stack.clone();
                    clone.setAmount(perPart + (i == 0 ? rem : 0));
                    splitPool.add(clone);
                }
            } else {
                splitPool.add(stack);
            }
        }

        Collections.shuffle(splitPool);
        return splitPool;
    }

    private static ItemStack makePotion(PotionType type) {
        ItemStack potion = new ItemStack(Material.SPLASH_POTION);
        if (potion.getItemMeta() instanceof PotionMeta meta) {
            meta.setBasePotionType(type);
            potion.setItemMeta(meta);
        }
        return potion;
    }

    private static void addShopItems(List<ItemStack> target, List<String> keys, int count) {
        if (keys.isEmpty()) return;
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            String key = keys.get(rnd.nextInt(keys.size()));
            ItemStack item = callShop(key);
            if (item != null && !item.getType().isAir()) {
                target.add(item);
            }
        }
    }

    private static ItemStack callShop(String key) {
        try {
            Class<?> clazz = Class.forName("ru.nosmiworld.nosminshop.ShopItems");
            for (Method m : clazz.getMethods()) {
                if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == String.class
                        && ItemStack.class.isAssignableFrom(m.getReturnType())) {
                    Object res = m.invoke(null, key);
                    if (res instanceof ItemStack is) return is.clone();
                }
            }
            for (Method m : clazz.getMethods()) {
                if (m.getName().equalsIgnoreCase(key) && m.getParameterCount() == 0
                        && ItemStack.class.isAssignableFrom(m.getReturnType())) {
                    Object res = m.invoke(null);
                    if (res instanceof ItemStack is) return is.clone();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }
}
