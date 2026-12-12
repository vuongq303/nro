package nro.models.Bot;

import java.util.List;
import nro.models.item.Item;
import nro.models.player.Player;
import nro.models.services.InventoryService;

/** Chooses from equipment and supplies the character already owns. */
final class AiInventory {

    boolean equip(Player actor, String profile) {
        if (equipFor(actor, actor, profile)) {
            return true;
        }
        return canEquipPet(actor) && equipFor(actor, actor.pet, profile);
    }

    static long upgradeOverOwned(Player actor, Item candidate, String profile) {
        long upgrade = upgradeOverOwned(actor, actor, candidate, profile);
        if (canEquipPet(actor)) {
            upgrade = Math.max(upgrade, upgradeOverOwned(actor, actor.pet, candidate, profile));
        }
        return upgrade;
    }

    private static long upgradeOverOwned(Player owner, Player wearer, Item candidate, String profile) {
        if (!canWear(wearer, candidate)) {
            return 0;
        }
        int slot = candidate.template.type;
        long best = score(wearer, equipped(wearer, slot), profile);
        for (Item owned : owner.inventory.itemsBag) {
            if (canWear(wearer, owned) && owned.template.type == slot) {
                best = Math.max(best, score(wearer, owned, profile));
            }
        }
        return Math.max(0L, score(wearer, candidate, profile) - best);
    }

    private boolean equipFor(Player owner, Player wearer, String profile) {
        List<Item> bag = owner.inventory.itemsBag;
        List<Item> body = wearer.inventory.itemsBody;
        int bestIndex = -1;
        long bestUpgrade = 0;
        for (int i = 0; i < bag.size(); i++) {
            Item item = bag.get(i);
            if (!canWear(wearer, item)) {
                continue;
            }
            Item current = equipped(wearer, item.template.type);
            long upgrade = score(wearer, item, profile) - score(wearer, current, profile);
            if (upgrade > bestUpgrade) {
                bestUpgrade = upgrade;
                bestIndex = i;
            }
        }
        if (bestIndex < 0) {
            return false;
        }
        Item selected = bag.get(bestIndex);
        if (owner == wearer) {
            InventoryService.gI().itemBagToBody(owner, bestIndex);
        } else {
            InventoryService.gI().itemBagToPetBody(owner, bestIndex);
        }
        return body.contains(selected);
    }

    private static Item equipped(Player wearer, int slot) {
        List<Item> body = wearer.inventory.itemsBody;
        return slot < body.size() ? body.get(slot) : null;
    }

    private static boolean canEquipPet(Player actor) {
        return actor.pet != null && actor.pet.nPoint.power >= 1_500_000L;
    }

    private static boolean canWear(Player wearer, Item item) {
        // Standard armor, accessories and costumes use body slots 0–5.
        if (!usable(item) || item.template.type < 0 || item.template.type > 5
                || item.template.gender < 3 && item.template.gender != wearer.gender
                || wearer.nPoint.power < requiredPower(item)) {
            return false;
        }
        int id = item.template.id;
        return id < 691 || id > 693 || !usable(equipped(wearer, 0)) || !usable(equipped(wearer, 5));
    }

    private static boolean usable(Item item) {
        return item != null && item.isNotNullItem() && item.quantity > 0;
    }

    private static long requiredPower(Item item) {
        for (Item.ItemOption option : item.itemOptions) {
            if (option != null && option.optionTemplate != null && option.optionTemplate.id == 21) {
                return option.param * 1_000_000_000L;
            }
        }
        return item.template.strRequire;
    }

    private static long score(Player actor, Item item, String profile) {
        if (!usable(item)) {
            return 0;
        }
        int offence = "fighter".equals(profile) ? 7 : 4;
        int survival = "support".equals(profile) ? 3 : 2;
        long result = 1;
        for (Item.ItemOption option : item.itemOptions) {
            if (option == null || option.optionTemplate == null) {
                continue;
            }
            int amount = option.param;
            result += switch (option.optionTemplate.id) {
                case 0 -> amount * (long) offence;
                case 2 -> amount * 1_500L;
                case 6 -> amount * (long) survival;
                case 7 -> amount;
                case 14, 18, 95, 96, 192 -> amount * 30L;
                case 19, 49, 50 -> amount * (long) actor.nPoint.dameg * offence / 100L;
                case 22 -> amount * 1_000L * survival;
                case 23 -> amount * 1_000L;
                case 47 -> amount * 6L * survival;
                case 48 -> amount * (1L + survival);
                case 77 -> amount * (long) actor.nPoint.hpg * survival / 100L;
                case 82 -> 100L * survival;
                case 94 -> amount * 5L * survival;
                case 88 -> amount * 10L;
                default -> 0L;
            };
        }
        return result;
    }
}
