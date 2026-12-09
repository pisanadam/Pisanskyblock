package com.pisan.arcade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

final class SkywarsLoot {
   private SkywarsLoot() {
   }

   static void fill(Inventory inv, boolean middle, Random random) {
      inv.clear();
      List<Integer> slots = new ArrayList<>();

      for (int i = 0; i < inv.getSize(); i++) {
         slots.add(i);
      }

      Collections.shuffle(slots, random);
      int cursor = 0;

      for (ItemStack item : roll(middle, random)) {
         if (cursor < slots.size()) {
            inv.setItem(slots.get(cursor++), item);
         }
      }
   }

   static List<ItemStack> roll(boolean middle, Random random) {
      List<ItemStack> loot = new ArrayList<>();
      int weapons = random.nextInt(10) < (middle ? 4 : 2) ? 2 : (random.nextInt(10) == 0 ? 0 : 1);

      for (int i = 0; i < weapons; i++) {
         loot.add(weapon(middle, random));
      }

      List<String> parts = new ArrayList<>(Arrays.asList("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS"));
      Collections.shuffle(parts, random);
      int pieces = 1 + random.nextInt(middle ? 3 : 2) + (random.nextInt(4) == 0 ? 1 : 0);

      for (int i = 0; i < Math.min(pieces, 4); i++) {
         loot.add(armor(parts.get(i), middle, random));
      }

      String[][] blocks = new String[][]{{"COBBLESTONE"}, {"OAK_PLANKS", "WOOD"}, {"STONE"}, {"WHITE_WOOL", "WOOL"}, {"SANDSTONE"}};
      int stacks = 1 + random.nextInt(2);

      for (int i = 0; i < stacks; i++) {
         loot.add(stack(blocks[random.nextInt(blocks.length)], 8 + random.nextInt(5) * 8));
      }

      String[][] food = new String[][]{{"COOKED_BEEF"}, {"COOKED_PORKCHOP", "GRILLED_PORK"}, {"GOLDEN_CARROT"}, {"BREAD"}, {"APPLE"}, {"BAKED_POTATO"}};
      loot.add(stack(food[random.nextInt(food.length)], 3 + random.nextInt(10)));
      List<Integer> utilities = new ArrayList<>(Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 8, 9));
      Collections.shuffle(utilities, random);
      int extra = 1 + random.nextInt(middle ? 3 : 2) + (middle ? 1 : 0);

      for (int i = 0; i < extra; i++) {
         switch (utilities.get(i)) {
            case 0:
               loot.add(bow(middle, random));
               loot.add(stack(new String[]{"ARROW"}, 6 + random.nextInt(4) * 6));
               break;
            case 1:
               loot.add(stack(new String[]{"SNOWBALL", "SNOW_BALL"}, 4 + random.nextInt(13)));
               break;
            case 2:
               loot.add(stack(new String[]{"EGG"}, 4 + random.nextInt(13)));
               break;
            case 3:
               loot.add(enchanted(stack(new String[]{"FISHING_ROD"}, 1), random, middle, new String[][]{{"unbreaking", "DURABILITY", "3"}}));
               break;
            case 4:
               loot.add(stack(new String[]{"WATER_BUCKET"}, 1));
               break;
            case 5:
               loot.add(stack(new String[]{"LAVA_BUCKET"}, 1));
               break;
            case 6:
               loot.add(stack(new String[]{"ENDER_PEARL"}, 1 + random.nextInt(middle ? 3 : 2)));
               break;
            case 7:
               loot.add(stack(new String[]{"GOLDEN_APPLE"}, 1 + random.nextInt(middle ? 3 : 2)));
               break;
            case 8:
               loot.add(tool(middle, random));
               break;
            default:
               loot.add(stack(new String[]{"EXPERIENCE_BOTTLE", "EXP_BOTTLE"}, 4 + random.nextInt(9)));
         }
      }

      Collections.shuffle(loot, random);
      return loot;
   }

   private static ItemStack weapon(boolean middle, Random random) {
      String tier = pick(
         random,
         middle ? new String[]{"IRON", "IRON", "DIAMOND", "DIAMOND", "STONE"} : new String[]{"WOOD", "STONE", "STONE", "IRON", "IRON", "GOLD", "DIAMOND"}
      );
      boolean axe = random.nextInt(4) == 0;
      ItemStack item = stack(names(tier, axe ? "_AXE" : "_SWORD"), 1);
      return enchanted(
         item,
         random,
         middle,
         new String[][]{
            {"sharpness", "DAMAGE_ALL", "4"}, {"fire_aspect", "FIRE_ASPECT", "2"}, {"knockback", "KNOCKBACK", "2"}, {"unbreaking", "DURABILITY", "3"}
         }
      );
   }

   private static ItemStack armor(String part, boolean middle, Random random) {
      String tier = pick(
         random,
         middle
            ? new String[]{"IRON", "IRON", "DIAMOND", "DIAMOND", "CHAINMAIL"}
            : new String[]{"LEATHER", "CHAINMAIL", "CHAINMAIL", "GOLD", "IRON", "IRON", "DIAMOND"}
      );
      List<String[]> options = new ArrayList<>(
         Arrays.asList(
            new String[]{"protection", "PROTECTION_ENVIRONMENTAL", "4"},
            new String[]{"projectile_protection", "PROTECTION_PROJECTILE", "4"},
            new String[]{"blast_protection", "PROTECTION_EXPLOSIONS", "3"},
            new String[]{"fire_protection", "PROTECTION_FIRE", "3"},
            new String[]{"thorns", "THORNS", "2"},
            new String[]{"unbreaking", "DURABILITY", "3"}
         )
      );
      if (part.equals("BOOTS")) {
         options.add(new String[]{"feather_falling", "PROTECTION_FALL", "4"});
         options.add(new String[]{"depth_strider", "DEPTH_STRIDER", "3"});
      }

      return enchanted(stack(names(tier, "_" + part), 1), random, middle, options.toArray(new String[0][]));
   }

   private static ItemStack bow(boolean middle, Random random) {
      return enchanted(
         stack(new String[]{"BOW"}, 1),
         random,
         middle,
         new String[][]{{"power", "ARROW_DAMAGE", "4"}, {"punch", "ARROW_KNOCKBACK", "2"}, {"flame", "ARROW_FIRE", "1"}, {"unbreaking", "DURABILITY", "3"}}
      );
   }

   private static ItemStack tool(boolean middle, Random random) {
      String tier = pick(random, middle ? new String[]{"IRON", "DIAMOND"} : new String[]{"STONE", "IRON", "IRON", "DIAMOND"});
      return enchanted(stack(names(tier, "_PICKAXE"), 1), random, middle, new String[][]{{"efficiency", "DIG_SPEED", "4"}, {"unbreaking", "DURABILITY", "3"}});
   }

   private static ItemStack enchanted(ItemStack item, Random random, boolean middle, String[][] options) {
      double chance = middle ? 0.45 : 0.22;
      List<String[]> order = new ArrayList<>(Arrays.asList(options));
      Collections.shuffle(order, random);
      int added = 0;

      for (String[] option : order) {
         if (added < 3 && random.nextDouble() < chance) {
            Enchantment e = enchantment(option[0], option[1]);
            if (e != null) {
               int cap = Integer.parseInt(option[2]);
               int level = 1 + random.nextInt(Math.max(1, middle ? cap : (cap + 1) / 2));
               item.addUnsafeEnchantment(e, level);
               added++;
            }
         }
      }

      return item;
   }

   private static Enchantment enchantment(String key, String legacy) {
      try {
         Class<?> type = Class.forName("org.bukkit.NamespacedKey");
         Object k = type.getMethod("minecraft", String.class).invoke(null, key);
         return (Enchantment)Enchantment.class.getMethod("getByKey", type).invoke(null, k);
      } catch (ClassNotFoundException var4) {
         return Enchantment.getByName(legacy);
      } catch (RuntimeException | ReflectiveOperationException var51) {
         return null;
      }
   }

   private static String[] names(String tier, String suffix) {
      if (tier.equals("WOOD")) {
         return new String[]{"WOODEN" + suffix, "WOOD" + suffix};
      } else {
         return tier.equals("GOLD") ? new String[]{"GOLDEN" + suffix, "GOLD" + suffix} : new String[]{tier + suffix};
      }
   }

   private static ItemStack stack(String[] names, int amount) {
      Material m = Material.STONE;
      for (String n : names) {
         Material found = Material.matchMaterial(n);
         if (found != null) {
            m = found;
            break;
         }
      }
      return new ItemStack(m, Math.min(amount, m.getMaxStackSize()));
   }

   private static String pick(Random random, String[] values) {
      return values[random.nextInt(values.length)];
   }
}
