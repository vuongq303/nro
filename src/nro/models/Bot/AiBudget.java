package nro.models.Bot;

import nro.models.player.Player;

/** Discretionary spending leaves funds available for other native game actions. */
final class AiBudget {

    private AiBudget() {
    }

    static boolean canSpendGold(Player actor, long price) {
        long gold = actor.inventory.gold;
        return price == 0 || price > 0 && price <= gold - Math.max(500L, gold / 10);
    }

    static boolean canSpendGems(Player actor, long price) {
        return price == 0 || price > 0 && price <= actor.inventory.gem - 100L;
    }
}
