package nro.models.services;

import java.util.ArrayList;
import java.util.List;
import nro.models.item.Item.ItemOption;

public final class EventItemOptions {

    private EventItemOptions() {
    }

    public static List<ItemOption> vip(int itemId, int tier) {
        return switch (tier) {
            case 1 -> switch (itemId) {
                case 1248, 1252, 1256 -> vipCombatOptions(10, 30);
                default -> List.of();
            };
            case 2 -> switch (itemId) {
                case 1248, 1252, 1254 -> vipCombatOptions(12, 30);
                case 584 -> List.of(new ItemOption(50, 24), new ItemOption(77, 24),
                        new ItemOption(117, 15), new ItemOption(93, 30));
                default -> List.of();
            };
            case 3 -> switch (itemId) {
                case 1248, 1252, 1254 -> vipCombatOptions(12, 0);
                case 584 -> List.of(new ItemOption(50, 24), new ItemOption(77, 24), new ItemOption(117, 15));
                case 1655 -> List.of(new ItemOption(30, 0));
                default -> List.of();
            };
            case 4 -> switch (itemId) {
                case 1554 -> List.of(new ItemOption(50, 15), new ItemOption(77, 15),
                        new ItemOption(103, 15), new ItemOption(14, 10));
                case 1557 -> List.of(new ItemOption(50, 25), new ItemOption(77, 25),
                        new ItemOption(117, 25), new ItemOption(236, 25));
                case 1655 -> List.of(new ItemOption(30, 0));
                case 1771 -> List.of(new ItemOption(50, 18), new ItemOption(77, 18),
                        new ItemOption(5, 18), new ItemOption(14, 10), new ItemOption(236, 15));
                case 1772 -> List.of(new ItemOption(50, 15), new ItemOption(77, 15),
                        new ItemOption(103, 15), new ItemOption(236, 15));
                default -> List.of();
            };
            default -> List.of();
        };
    }

    public static List<ItemOption> kol(int itemId) {
        return switch (itemId) {
            case 1360 -> List.of(new ItemOption(73, 0), new ItemOption(77, 13), new ItemOption(103, 13),
                    new ItemOption(50, 13), new ItemOption(101, 20), new ItemOption(30, 1), new ItemOption(93, 90));
            case 1654 -> List.of(new ItemOption(73, 0), new ItemOption(50, 16), new ItemOption(77, 15),
                    new ItemOption(103, 15), new ItemOption(106, 0), new ItemOption(30, 1), new ItemOption(93, 30));
            case 1797 -> List.of(new ItemOption(73, 0), new ItemOption(50, 25),
                    new ItemOption(103, 30), new ItemOption(30, 1), new ItemOption(93, 90));
            default -> List.of();
        };
    }

    private static List<ItemOption> vipCombatOptions(int percent, int duration) {
        List<ItemOption> options = new ArrayList<>(List.of(
                new ItemOption(50, percent), new ItemOption(77, percent), new ItemOption(103, percent)));
        if (duration > 0) {
            options.add(new ItemOption(93, duration));
        }
        return options;
    }
}
