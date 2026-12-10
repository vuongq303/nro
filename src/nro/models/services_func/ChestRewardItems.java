package nro.models.services_func;

import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.services.ItemService;
import nro.models.services.RewardService;
import nro.models.utils.Util;

import java.util.Arrays;

public enum ChestRewardItems {
    DIVINE("divine-box", "Hộp Thần Linh", 0, 0, 0,
            555, 556, 562, 563, 561, 557, 558, 564, 565, 561, 559, 560, 566, 567, 561),
    NORMAL("chest-1776", "Hộp Quà Thường", 10, 14, 10, 1772, 1773),
    VIP("chest-1777", "Hộp Quà VIP", 25, 236, 10, 1761, 1731, 1732),
    GOKU("chest-1592", "Hộp Quà Goku Day", 25, 210, 4, 1588, 1589, 1595, 1587, 1593, 1590),
    GOKU_CURRENCY("chest-1594", "Hộp Quà Goku Day Vàng/Ngọc", 20, 210, 2, 1588, 1589, 1595, 1587, 1593, 1590),
    GOKU_VIP("chest-1840", "Hộp Quà Goku Day VIP", 27, 210, 4, 1588, 1589, 1595, 1587, 1593, 1590),
    CADIC("chest-1757", "Hộp Quà Ca Đích", 27, 210, 4, 1741, 1742, 1743, 1744, 1745, 1746),
    BLACK_GOKU_NOEL("chest-1170", "Hộp quà Black Goku Noel", 0, 0, 0,
            746, 1018, 1019, 1020, 1087, 1088, 1089, 1090, 1091, 1155, 1156, 1157),
    EGG("chest-egg", "Trứng Rồng Nhí", 0, 0, 0, 1765, 1766, 1767, 1768, 1769, 1770, 1771);

    private final String id;
    private final String label;
    private final int base;
    private final int bonusOption;
    private final int bonusValue;
    private final int[] items;

    ChestRewardItems(String id, String label, int base, int bonusOption, int bonusValue, int... items) {
        this.id = id;
        this.label = label;
        this.base = base;
        this.bonusOption = bonusOption;
        this.bonusValue = bonusValue;
        this.items = items;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String detail() {
        return switch (this) {
            case DIVINE -> "Chỉ số gốc ngẫu nhiên theo loại trang bị và khóa giao dịch.";
            case EGG -> "Các dòng tăng chỉ số được quay theo bảng của Trứng Rồng Nhí.";
            case GOKU_VIP -> "Sức đánh, HP và KI +" + base + "%, thời hạn theo bảng gốc.";
            case BLACK_GOKU_NOEL -> "Hạn 7–30 ngày cho xe trượt tuyết hoặc 1–3 ngày cho cải trang. Có thể nhận bản vĩnh viễn.";
            default -> "Sức đánh, HP và KI +" + base + "%; đa số phần thưởng có hạn 3 ngày.";
        };
    }

    public boolean contains(int itemId) {
        return Arrays.stream(items).anyMatch(id -> id == itemId);
    }

    Item roll() {
        return create(items[Util.nextInt(items.length)]);
    }

    public Item create(int itemId) {
        Item reward = ItemService.gI().createNewItem((short) itemId);
        if (this == BLACK_GOKU_NOEL) {
            addBlackGokuNoelOptions(reward);
            return reward;
        }
        RewardService.gI().initChiSoItem(reward);
        switch (this) {
            case DIVINE -> reward.itemOptions.add(new ItemOption(30, 1));
            case EGG -> {
                reward.itemOptions.add(new ItemOption(50, Util.nextInt(10, 18)));
                reward.itemOptions.add(new ItemOption(5, Util.nextInt(5, 10)));
                reward.itemOptions.add(new ItemOption(14, Util.nextInt(5, 10)));
                reward.itemOptions.add(new ItemOption(30, Util.nextInt(0, 1)));
                reward.itemOptions.add(new ItemOption(93, Util.isTrue(1, 100) ? 0 : 15));
            }
            default -> {
                reward.itemOptions.add(new ItemOption(50, base));
                reward.itemOptions.add(new ItemOption(77, base));
                reward.itemOptions.add(new ItemOption(103, base));
                reward.itemOptions.add(new ItemOption(bonusOption, bonusValue));
                reward.itemOptions.add(new ItemOption(93, this == GOKU_VIP || Util.isTrue(1, 100) ? 0 : 3));
            }
        }
        return reward;
    }

    private static void addBlackGokuNoelOptions(Item reward) {
        int itemId = reward.template.id;
        if (itemId == 746) {
            reward.itemOptions.add(Util.isTrue(1, 100)
                    ? new ItemOption(73, 0) : new ItemOption(93, Util.nextInt(7, 30)));
            return;
        }
        boolean demonSlayer = itemId >= 1087 && itemId <= 1091;
        reward.itemOptions.add(new ItemOption(50, demonSlayer ? 22 : 23));
        reward.itemOptions.add(new ItemOption(77, demonSlayer ? 21 : 23));
        reward.itemOptions.add(new ItemOption(103, demonSlayer ? 21 : 23));
        reward.itemOptions.add(Util.isTrue(95, 100)
                ? new ItemOption(93, Util.nextInt(1, 3)) : new ItemOption(73, 0));
    }
}
