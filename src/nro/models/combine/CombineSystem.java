package nro.models.combine;

import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player.Player;
import nro.models.utils.Util;

/**
 *
 * @author By Mr Blue
 */
public class CombineSystem {

    private static final int[] SOCKET_GOLD = {
        2_500_000, 5_000_000, 10_000_000, 20_000_000, 30_000_000,
        45_000_000, 60_000_000, 100_000_000, 150_000_000, 200_000_000
    };
    private static final int[] SOCKET_GEMS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 280};
    private static final int[] SOCKET_CHANCES = {100, 80, 60, 40, 30, 20, 10, 5, 4, 3};

    public static boolean isTrangBiPhaLeHoa(Item item) {
        if (item != null && item.isNotNullItem()) {
            return item.template.type < 5 || item.template.type == 32;
        } else {
            return false;
        }
    }

    public static boolean isDaPhaLe(Item item) {
        return item != null && item.template != null && (item.template.type == 30 || (item.template.id >= 14 && item.template.id <= 20));
    }

    public static int getGemEpSao(int star) {
        return star >= 0 && star < CombineService.MAX_STAR_ITEM ? 10 : 0;
    }

    public static ItemOption getCrystalOption(Item crystal) {
        if (crystal.template.type == 30) {
            for (ItemOption option : crystal.itemOptions) {
                if (option != null && option.optionTemplate != null && option.optionTemplate.id != 73 && option.param > 0) {
                    return option;
                }
            }
        }
        return getBaseCrystalOption(crystal.template.id);
    }

    public static ItemOption getBaseCrystalOption(int itemId) {
        int color;
        int bonus = 0;
        if (itemId >= 441 && itemId <= 447) {
            color = itemId - 441;
        } else if (itemId >= 1416 && itemId <= 1422) {
            color = itemId - 1416;
        } else if (itemId >= 1426 && itemId <= 1432) {
            color = itemId - 1426;
            bonus = 1;
        } else {
            return switch (itemId) {
                case 14 -> new ItemOption(108, 2);
                case 15 -> new ItemOption(94, 2);
                case 16 -> new ItemOption(50, 3);
                case 17 -> new ItemOption(81, 5);
                case 18 -> new ItemOption(80, 5);
                case 19 -> new ItemOption(103, 5);
                case 20 -> new ItemOption(77, 5);
                case 964, 1433 -> new ItemOption(153, 5);
                case 965, 1434 -> new ItemOption(160, 5);
                default -> null;
            };
        }
        int optionId = switch (color) {
            case 3 -> 99;
            case 4 -> 98;
            default -> 95 + color;
        };
        return new ItemOption(optionId, (color == 3 || color == 4 ? 3 : 5) + bonus);
    }

    public static int getGoldPhaLeHoa(int star) {
        return star >= 0 && star < SOCKET_GOLD.length ? SOCKET_GOLD[star] : 0;
    }

    public static int getRatioPhaLeHoa(int star) {
        return star >= 0 && star < SOCKET_CHANCES.length ? SOCKET_CHANCES[star] : 0;
    }

    public static int getGemPhaLeHoa(int star) {
        return star >= 0 && star < SOCKET_GEMS.length ? SOCKET_GEMS[star] : 0;
    }

    public static boolean isCoupleItemNangCapCheck(Item trangBi, Item daNangCap) {
        if (trangBi != null && daNangCap != null) {
            if (trangBi.template.type == 0 && daNangCap.template.id == 223) {
                return true;
            } else if (trangBi.template.type == 1 && daNangCap.template.id == 222) {
                return true;
            } else if (trangBi.template.type == 2 && daNangCap.template.id == 224) {
                return true;
            } else if (trangBi.template.type == 3 && daNangCap.template.id == 221) {
                return true;
            } else {
                return trangBi.template.type == 4 && daNangCap.template.id == 220;
            }
        } else {
            return false;
        }
    }

    public static int getCountDaNangCapDo(int level) {
        switch (level) {
            case 0:
                return 3;
            case 1:
                return 7;
            case 2:
                return 11;
            case 3:
                return 17;
            case 4:
                return 23;
            case 5:
                return 35;
            case 6:
                return 50;
            case 7:
                return 70;
        }
        return 0;
    }

    public static int getCountDaBaoVe(int level) {
        return 1;
    }

    public static int getGoldNangCapDo(int level) {
        return switch (level) {
            case 0 -> 5_000;
            case 1 -> 35_000;
            case 2 -> 150_000;
            case 3 -> 750_000;
            case 4 -> 3_500_000;
            case 5 -> 11_500_000;
            case 6 -> 50_000_000;
            case 7 -> 125_000_000;
            default -> 0;
        };
    }

    public static double getTileNangCapDo(int level) {
        return switch (level) {
            case 0 -> 90;
            case 1 -> 75;
            case 2 -> 50;
            case 3 -> 35;
            case 4 -> 25;
            case 5 -> 15;
            case 6 -> 8;
            case 7 -> 3;
            default -> 0;
        };
    }

    private static boolean rollSuccess(Player player, Item.ItemOption optionStar) {
        int ratio = 1;
        boolean successCondition = true;

        if (optionStar != null) {
            switch (optionStar.param) {
                case 6 ->
                    ratio *= 1;
                case 7 ->
                    ratio *= 1;
                case 8 ->
                    ratio *= 1;
                case 9 ->
                    ratio *= 1;
                case 10 ->
                    ratio *= 1;
                case 11 ->
                    ratio *= 1;
                case 12 ->
                    ratio *= 1;
            }
            if (optionStar.param > 10) {
                successCondition = Util.isTrue(1, 100000000);
            }
        }

        return Util.isTrue(player.combineNew.ratioCombine, 100 * ratio) && successCondition;
    }

}
