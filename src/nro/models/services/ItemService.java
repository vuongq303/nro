package nro.models.services;

import nro.models.combine.AdminEquipmentEdit;
import nro.models.combine.CombineService;
import nro.models.combine.CombineSystem;
import nro.models.consts.ConstItem;
import nro.models.consts.ConstPlayer;
import nro.models.player_system.Template;
import nro.models.player_system.Template.ItemOptionTemplate;
import nro.models.item.Item;
import nro.models.map.ItemMap;
import nro.models.npc.MagicTree;
import nro.models.player.Player;
import nro.models.shop.ItemShop;
import nro.models.shop.Shop;
import nro.models.shop.TabShop;
import nro.models.server.Manager;
import nro.models.utils.TimeUtil;
import nro.models.utils.Util;
import nro.models.item.Item.ItemOption;
import java.util.*;
import java.util.stream.Collectors;
import nro.models.map.Zone;

/**
 *
 * @author By Mr Blue
 *
 */
public class ItemService {

    private static final int ANGEL_ARMOR_MIN = 2_800;
    private static final int ANGEL_HP_MIN = 120;
    private static final int ANGEL_DAMAGE_MIN = 10_350;
    private static final int ANGEL_MP_MIN = 90;
    private static final int ANGEL_CRIT_MIN = 18;
    private static final int ENERGY_JAR_ID = 1795;
    private static final int KILIS_OPTION_ID = 250;
    private static final int[][] BOSS_STARRED_TEMPLATES = {
        {230, 231, 232, 234, 235, 236, 238, 239, 240, 242, 243, 244, 246, 247, 248, 250, 251, 252,
            266, 267, 268, 270, 271, 272, 274, 275, 276},
        {254, 255, 256, 258, 259, 260, 262, 263, 264, 278, 279, 280}
    };
    private static final int[][][] MOB_ACTIVATION_TEMPLATES = {
        {{0, 33}, {1, 41}, {2, 49}}, {{6, 35}, {7, 43}, {8, 51}}, {{27, 30}, {28, 47}, {29, 55}},
        {{21, 24}, {22, 46}, {23, 53}}, {{12, 57}, {12, 57}, {12, 57}}
    };
    private static final int[][] MOB_CLASSIC_ACTIVATION_SETS = {
        {128, 127, 233, 129}, {130, 131, 233, 132}, {134, 135, 233, 133}
    };
    private static final int[] MOB_ADVANCED_ACTIVATION_SETS = {245, 237, 241};
    private static final int[][][] MOB_STARRED_TEMPLATES = {
        {{3, 34, 136, 137, 138, 139}, {4, 42, 152, 153, 154, 155}, {5, 50, 168, 169, 170, 171}},
        {{37, 38, 144, 145, 146, 147}, {25, 45, 160, 161, 162, 163}, {26, 54, 176, 177, 178, 179}},
        {{9, 36, 140, 141, 142, 143}, {10, 44, 156, 157, 158, 159}, {11, 52, 172, 173, 174, 175}},
        {{39, 40, 148, 149, 150, 151}, {31, 48, 164, 165, 166, 167}, {32, 56, 180, 181, 182, 183}},
        {{58, 59, 184, 185, 186, 187}, {58, 59, 184, 185, 186, 187}, {58, 59, 184, 185, 186, 187}}
    };

    private static ItemService i;

    public record TemplateOption(int id, int param) {}

    public record TemplateDefaults(List<TemplateOption> options, Integer activationId) {
        public TemplateDefaults {
            options = List.copyOf(options);
        }

        public boolean isEmpty() {
            return options.isEmpty() && activationId == null;
        }
    }

    private static final TemplateDefaults NATIVE_DEFAULTS = new TemplateDefaults(List.of(), null);
    private static volatile Map<Integer, TemplateDefaults> templateDefaults = Map.of();

    public static synchronized void setTemplateDefaults(int itemId, TemplateDefaults defaults) {
        Map<Integer, TemplateDefaults> next = new HashMap<>(templateDefaults);
        if (defaults.isEmpty()) {
            next.remove(itemId);
        } else {
            next.put(itemId, defaults);
        }
        templateDefaults = Map.copyOf(next);
    }

    public static TemplateDefaults templateDefaults(int itemId) {
        return templateDefaults.getOrDefault(itemId, NATIVE_DEFAULTS);
    }

    public List<ItemOption> applyTemplateDefaults(int itemId, List<ItemOption> nativeOptions) {
        TemplateDefaults defaults = templateDefaults(itemId);
        if (defaults.isEmpty()) {
            return nativeOptions;
        }
        return applyTemplateDefaults(getTemplate(itemId), nativeOptions, defaults);
    }

    public List<ItemOption> applyTemplateDefaults(Template.ItemTemplate template, List<ItemOption> nativeOptions,
                                                 TemplateDefaults defaults) {
        List<ItemOption> options = defaults.options().isEmpty() ? nativeOptions
                : applyDefaultOptions(nativeOptions, defaults.options());
        if (defaults.activationId() != null) {
            List<ItemOption> adjusted = AdminEquipmentEdit.withActivation(template, options, defaults.activationId());
            if (adjusted.size() <= Byte.MAX_VALUE) {
                return adjusted;
            }
            options = AdminEquipmentEdit.withActivation(template, nativeOptions, defaults.activationId());
        }
        return options.size() <= Byte.MAX_VALUE ? options : nativeOptions;
    }

    private List<ItemOption> applyDefaultOptions(List<ItemOption> nativeOptions, List<TemplateOption> overrides) {
        Map<Integer, List<TemplateOption>> selected = new LinkedHashMap<>();
        for (TemplateOption override : overrides) {
            selected.computeIfAbsent(override.id(), id -> new ArrayList<>()).add(override);
        }
        List<ItemOption> options = new ArrayList<>(nativeOptions.size() + overrides.size());
        Set<Integer> emitted = new HashSet<>();
        for (ItemOption option : nativeOptions) {
            int id = option == null || option.optionTemplate == null ? -1 : option.optionTemplate.id;
            List<TemplateOption> replacements = selected.get(id);
            if (replacements == null) {
                options.add(option);
            } else if (emitted.add(id)) {
                for (TemplateOption replacement : replacements) {
                    options.add(new ItemOption(id, replacement.param()));
                }
            }
        }
        for (TemplateOption override : overrides) {
            if (!emitted.contains(override.id())) {
                options.add(new ItemOption(override.id(), override.param()));
            }
        }
        return options;
    }

    public void finalizeNewItem(Item item) {
        if (item == null || !item.templateDefaultsPending || !item.isNotNullItem()) {
            return;
        }
        item.templateDefaultsPending = false;
        List<ItemOption> options = applyTemplateDefaults(item.template.id, item.itemOptions);
        if (options != item.itemOptions) {
            if (item.options == item.itemOptions) {
                item.options = options;
            }
            item.itemOptions = options;
            item.info = item.getInfo();
        }
    }

    public static ItemService gI() {
        if (i == null) {
            i = new ItemService();
        }
        return i;
    }

    public short getItemIdByIcon(short IconID) {
        for (int i = 0; i < Manager.ITEM_TEMPLATES.size(); i++) {
            if (Manager.ITEM_TEMPLATES.get(i).iconID == IconID) {
                return Manager.ITEM_TEMPLATES.get(i).id;
            }
        }
        return -1;
    }

    public Item createItemNull() {
        Item item = new Item();
        return item;
    }

    public Item createItemFromItemShop(ItemShop itemShop) {
        Item item = new Item();
        item.template = itemShop.temp;
        item.templateDefaultsPending = true;
        item.quantity = 1;
        item.content = item.getContent();
        item.info = item.getInfo();
        for (Item.ItemOption io : itemShop.options) {
            item.itemOptions.add(new Item.ItemOption(io));
        }
        return item;
    }

    public Item copyItem(Item item) {
        Item it = new Item();
        it.itemOptions = new ArrayList<>();
        it.template = item.template;
        it.info = item.info;
        it.content = item.content;
        it.quantity = item.quantity;
        it.createTime = item.createTime;
        it.templateDefaultsPending = item.templateDefaultsPending;
        for (Item.ItemOption io : item.itemOptions) {
            it.itemOptions.add(new Item.ItemOption(io));
        }
        return it;
    }

    public Item createNewItem(short tempId) {
        return createNewItem(tempId, 1);
    }

    public Item createNewItem(short tempId, int quantity) {
        Item item = createStoredItem(tempId, quantity);
        item.templateDefaultsPending = true;
        return item;
    }

    public Item createStoredItem(short tempId, int quantity) {
        Item item = new Item();
        item.template = getTemplate(tempId);
        item.quantity = quantity;
        item.createTime = System.currentTimeMillis();

        item.content = item.getContent();
        item.info = item.getInfo();
        return item;
    }

    public Item otpts(short tempId, int quantity) {
        Item item = new Item();
        item.template = getTemplate(tempId);
        item.templateDefaultsPending = true;
        item.quantity = quantity;
        item.createTime = System.currentTimeMillis();
        if (item.template.type == 0) {
            item.itemOptions.add(new ItemOption(21, 80));
            item.itemOptions.add(new ItemOption(47, Util.nextInt(2000, 2500)));
        }
        if (item.template.type == 1) {
            item.itemOptions.add(new ItemOption(21, 80));
            item.itemOptions.add(new ItemOption(22, Util.nextInt(150, 200)));
        }
        if (item.template.type == 2) {
            item.itemOptions.add(new ItemOption(21, 80));
            item.itemOptions.add(new ItemOption(0, Util.nextInt(18000, 20000)));
        }
        if (item.template.type == 3) {
            item.itemOptions.add(new ItemOption(21, 80));
            item.itemOptions.add(new ItemOption(23, Util.nextInt(150, 200)));
        }
        if (item.template.type == 4) {
            item.itemOptions.add(new ItemOption(21, 80));
            item.itemOptions.add(new ItemOption(14, Util.nextInt(20, 25)));
        }
        item.content = item.getContent();
        item.info = item.getInfo();
        return item;
    }

    public Item createItemSetKichHoat(int tempId, int quantity) {
        Item item = new Item();
        item.template = getTemplate(tempId);
        item.templateDefaultsPending = true;
        item.quantity = quantity;
        item.itemOptions = createItemNull().itemOptions;
        item.createTime = System.currentTimeMillis();
        item.content = item.getContent();
        item.info = item.getInfo();
        return item;
    }

    public void OpenSKH(Player player, int itemUseId, int select) throws Exception {
        if (select < 0 || select > 4) {
            return;
        }
        if (InventoryService.gI().getCountEmptyBag(player) <= 0) {
            Service.gI().sendThongBao(player, "Bạn phải có ít nhất 1 ô trống trong hành trang!");
            return;
        }

        Item itemUse = InventoryService.gI().findItem(player.inventory.itemsBag, itemUseId);
        if (itemUse == null) {
            return;
        }

        int gender = player.gender;
        if (gender > 2) {
            gender = 2;
        }
        int[][][] itemIds = {
            { // Trái đất
                {0, 3, 33, 34, 136, 137, 138, 139, 230, 231, 232, 233}, // Áo
                {6, 9, 35, 36, 140, 141, 142, 143, 242, 243, 244, 245}, // Quần
                {21, 24, 37, 38, 144, 145, 146, 147, 254, 256, 257}, // Găng
                {27, 30, 39, 40, 148, 149, 150, 151, 266, 267, 268, 269}, // Giày
                {12, 57, 58, 59, 184, 185, 186, 187, 278, 279, 280, 281} // Rada
            },
            { // Namek
                {1, 4, 41, 42, 152, 153, 154, 155, 235, 236, 237}, // Áo
                {7, 10, 43, 44, 156, 157, 158, 159, 246, 247, 248, 249}, // Quần
                {22, 25, 45, 46, 160, 161, 162, 163, 259, 260, 261}, // Găng
                {28, 31, 47, 48, 164, 165, 166, 167, 270, 271, 272, 273}, // Giày
                {12, 57, 58, 59, 184, 185, 186, 187, 278, 279, 280, 281} // Rada
            },
            { // Xayda
                {2, 5, 49, 50, 168, 169, 170, 171, 238, 239, 240, 241}, // Áo
                {8, 11, 51, 52, 172, 173, 174, 175, 250, 251, 252, 253}, // Quần
                {23, 26, 53, 54, 176, 177, 178, 179, 262, 263, 264, 265}, // Găng
                {29, 32, 55, 56, 180, 181, 182, 183, 274, 275, 276, 277}, // Giày
                {12, 57, 58, 59, 184, 185, 186, 187, 278, 279, 280, 281} // Rada
            }
        };

        int[][] optionIds = {
            {128, 129, 127, 233, 245}, // Trái đất
            {130, 131, 132, 233, 237}, // Namek
            {133, 135, 134, 233, 241} // Xayda
        };

        int[] selectedItemIds = itemIds[gender][select];
        int itemId = selectedItemIds[Util.nextInt(selectedItemIds.length)];
        int[] possibleOptions = optionIds[gender];
        int optionRandom = possibleOptions[Util.nextInt(possibleOptions.length)];

        Item item = createItemSKH(itemId, optionRandom);
        if (item != null) {
            InventoryService.gI().addItemBag(player, item);
            InventoryService.gI().sendItemBags(player);
            Service.gI().sendThongBao(player, "Bạn đã nhận được " + item.template.name);
            InventoryService.gI().subQuantityItemsBag(player, itemUse, 1);
            InventoryService.gI().sendItemBags(player);
        }
    }

    public void OpenVeTangNgoc(Player player, int itemUseId, int select) throws Exception {
        if (select < 0 || select > 4) {
            return;
        }
        if (InventoryService.gI().getCountEmptyBag(player) <= 0) {
            Service.gI().sendThongBao(player, "Bạn phải có ít nhất 1 ô trống trong hành trang!");
            return;
        }

        Item itemUse = InventoryService.gI().findItem(player.inventory.itemsBag, itemUseId);
        if (itemUse == null) {
            return;
        }

        int gender = player.gender;
        if (gender > 2) {
            gender = 2;
        }
        int[][][] itemIds = {
            { // Trái đất
                {0, 3, 33, 34, 136, 137, 138, 139, 230, 231, 232, 233}, // Áo
                {6, 9, 35, 36, 140, 141, 142, 143, 242, 243, 244, 245}, // Quần
                {21, 24, 37, 38, 144, 145, 146, 147, 254, 256, 257}, // Găng
                {27, 30, 39, 40, 148, 149, 150, 151, 266, 267, 268, 269}, // Giày
                {12, 57, 58, 59, 184, 185, 186, 187, 278, 279, 280, 281} // Rada
            },
            { // Namek
                {1, 4, 41, 42, 152, 153, 154, 155, 235, 236, 237}, // Áo
                {7, 10, 43, 44, 156, 157, 158, 159, 246, 247, 248, 249}, // Quần
                {22, 25, 45, 46, 160, 161, 162, 163, 259, 260, 261}, // Găng
                {28, 31, 47, 48, 164, 165, 166, 167, 270, 271, 272, 273}, // Giày
                {12, 57, 58, 59, 184, 185, 186, 187, 278, 279, 280, 281} // Rada
            },
            { // Xayda
                {2, 5, 49, 50, 168, 169, 170, 171, 238, 239, 240, 241}, // Áo
                {8, 11, 51, 52, 172, 173, 174, 175, 250, 251, 252, 253}, // Quần
                {23, 26, 53, 54, 176, 177, 178, 179, 262, 263, 264, 265}, // Găng
                {29, 32, 55, 56, 180, 181, 182, 183, 274, 275, 276, 277}, // Giày
                {12, 57, 58, 59, 184, 185, 186, 187, 278, 279, 280, 281} // Rada
            }
        };

        int[][] optionIds = {
            {128, 129, 127, 233, 245}, // Trái đất
            {130, 131, 132, 233, 237}, // Namek
            {133, 135, 134, 233, 241} // Xayda
        };

        int[] selectedItemIds = itemIds[gender][select];
        int itemId = selectedItemIds[Util.nextInt(selectedItemIds.length)];
        int[] possibleOptions = optionIds[gender];
        int optionRandom = possibleOptions[Util.nextInt(possibleOptions.length)];

        Item item = createItemSKH(itemId, optionRandom);
        if (item != null) {
            InventoryService.gI().addItemBag(player, item);
            InventoryService.gI().sendItemBags(player);
            Service.gI().sendThongBao(player, "Bạn đã nhận được " + item.template.name);
            InventoryService.gI().subQuantityItemsBag(player, itemUse, 1);
            InventoryService.gI().sendItemBags(player);
        }
    }

    public Item createItemSKH(int itemId, int skhId) {
        Item item = createItemSetKichHoat(itemId, 1);
        if (item != null) {
            item.itemOptions.addAll(ItemService.gI().getListOptionItemShop((short) itemId));
            item.itemOptions.add(new Item.ItemOption(skhId, 1));
            for (int subId : getOptionIdsBySKH(skhId)) {
                item.itemOptions.add(new Item.ItemOption(subId, 1));
            }
            item.itemOptions.add(new Item.ItemOption(30, 1));
        }
        return item;
    }

    public int optionItemSKH(int typeItem) {
        switch (typeItem) {
            case 0:
                return 47;
            case 1:
                return 6;
            case 2:
                return 0;
            case 3:
                return 7;
            default:
                return 14;
        }
    }

    public int pagramItemSKH(int typeItem) {
        switch (typeItem) {
            case 0:
            case 2:
                return Util.nextInt(5);
            case 1:
            case 3:
                return Util.nextInt(20, 30);
            default:
                return Util.nextInt(3);
        }
    }

    public int[] getOptionIdsBySKH(int skhId) {
        switch (skhId) {
            case 127:
                return new int[]{139};
            case 128:
                return new int[]{140};
            case 129:
                return new int[]{141};
            case 130:
                return new int[]{142};
            case 131:
                return new int[]{143};
            case 132:
                return new int[]{144};
            case 133:
                return new int[]{136};
            case 134:
                return new int[]{137};
            case 135:
                return new int[]{138};
            case 233:
                return new int[]{234};
            case 237:
                return new int[]{238, 239, 240};
            case 241:
                return new int[]{242, 243, 244};
            case 245:
                return new int[]{246, 247, 248};
            default:
                return new int[]{};
        }
    }

    public int[] getActivationSetIdsForPlanet(int gender) {
        if (gender < ConstPlayer.TRAI_DAT || gender > ConstPlayer.XAYDA) {
            return new int[0];
        }
        int[] classic = MOB_CLASSIC_ACTIVATION_SETS[gender];
        int[] sets = Arrays.copyOf(classic, classic.length + 1);
        sets[classic.length] = MOB_ADVANCED_ACTIVATION_SETS[gender];
        return sets;
    }

    public int randomSKHId(byte gender) {
        if (gender == 3) {
            gender = 2;
        }
        int[][] options = {{128, 129, 127, 233, 245}, {130, 131, 132, 233, 237}, {133, 135, 134, 233, 241}};
        int skhv1 = 25;
        int skhv2 = 35;
        int skhc = 40;
        int skhId = -1;
        int rd = Util.nextInt(1, 100);
        if (rd <= skhv1) {
            skhId = 0;
        } else if (rd <= skhv1 + skhv2) {
            skhId = 1;
        } else if (rd <= skhv1 + skhv2 + skhc) {
            skhId = 2;
        }
        return options[gender][skhId];
    }

    public Item createItemFromItemMap(ItemMap itemMap) {
        Item item = createStoredItem(itemMap.itemTemplate.id, itemMap.quantity);
        item.templateDefaultsPending = itemMap.templateDefaultsPending;
        item.itemOptions = itemMap.options;
        return item;
    }

    public ItemOptionTemplate getItemOptionTemplate(int id) {
        return Manager.ITEM_OPTION_TEMPLATES.get(id);
    }

    public Template.ItemTemplate getTemplate(int id) {
        return Manager.ITEM_TEMPLATES.get(id);
    }

    public int getPercentTrainArmor(Item item) {
        if (item != null) {
            switch (item.template.id) {
                case 529:
                case 534:
                    return 10;
                case 530:
                case 535:
                    return 20;
                case 531:
                case 536:
                    return 30;
                case 1716:
                    return 40;
                default:
                    return 0;
            }
        } else {
            return 0;
        }
    }

    public boolean isTrainArmor(Item item) {
        if (item != null && item.template != null) {
            switch (item.template.id) {
                case 529:
                case 534:
                case 530:
                case 535:
                case 531:
                case 536:
                case 1716:
                    return true;
                default:
                    return false;
            }
        } else {
            return false;
        }
    }

    public boolean isOutOfDateTime(Item item) {
        if (item != null) {
            for (Item.ItemOption io : item.itemOptions) {
                if (io.optionTemplate.id == 93) {
                    int dayPass = (int) TimeUtil.diffDate(new Date(), new Date(item.createTime), TimeUtil.DAY);
                    if (dayPass != 0) {
                        io.param -= dayPass;
                        if (io.param <= 0) {
                            return true;
                        } else {
                            item.createTime = System.currentTimeMillis();
                        }
                    }
                }
            }
        }
        return false;
    }

    public void OpenItem736(Player player, Item itemUse) {
        try {
            if (InventoryService.gI().getCountEmptyBag(player) <= 1) {
                Service.gI().sendThongBao(player, "Bạn phải có ít nhất 2 ô trống hành trang");
                return;
            }
            short[] icon = new short[2];
            int rd = Util.nextInt(1, 100);
            int rac = 50;
            int ruby = 20;
            int dbv = 10;
            int vb = 10;
            int bh = 5;
            int ct = 5;
            Item item = randomRac();
            if (rd <= rac) {
                item = randomRac();
            } else if (rd <= rac + ruby) {
                item = createItemSetKichHoat(77, 1);
            } else if (rd <= rac + ruby + dbv) {
                item = daBaoVe();
            } else if (rd <= rac + ruby + dbv + vb) {
                item = vanBay2011(true);
            } else if (rd <= rac + ruby + dbv + vb + bh) {
                item = phuKien2011(true);
            } else if (rd <= rac + ruby + dbv + vb + bh + ct) {
                item = caitrang2011(true);
            }
            if (item.template.id == 77) {
                item.quantity = Util.nextInt(1, 2);
            }
            icon[0] = itemUse.template.iconID;
            icon[1] = item.template.iconID;
            InventoryService.gI().subQuantityItemsBag(player, itemUse, 1);
            InventoryService.gI().addItemBag(player, item);
            InventoryService.gI().sendItemBags(player);
            player.inventory.event++;
            Service.gI().sendThongBao(player, "Bạn đã nhận được " + item.template.name);
            CombineService.gI().sendEffectOpenItem(player, icon[0], icon[1]);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void OpenItem648(Player player, Item itemUse) {
        try {
            if (InventoryService.gI().getCountEmptyBag(player) <= 1) {
                Service.gI().sendThongBao(player, "Bạn phải có ít nhất 2 ô trống hành trang");
                return;
            }
            short[] icon = new short[2];
            int rd = Util.nextInt(1, 100);
            int rac = 50;
            int ruby = 20;
            int dbv = 10;
            int vb = 10;
            int bh = 5;
            int ct = 5;
            Item item = randomRac();
            if (rd <= rac) {
                item = randomRac2();
            } else if (rd <= rac + ruby) {
                item = createItemSetKichHoat(77, 1);
            } else if (rd <= rac + ruby + dbv) {
                item = vatphamsk(true);
            } else if (rd <= rac + ruby + dbv + vb) {
                item = vanBayChrimas(true);
            } else if (rd <= rac + ruby + dbv + vb + bh) {
                item = phuKienChristmas(true);
            } else if (rd <= rac + ruby + dbv + vb + bh + ct) {
                item = caitrangChristmas(true);
            }
            if (item.template.id == 77) {
                item.quantity = Util.nextInt(1, 2);
            }
            icon[0] = itemUse.template.iconID;
            icon[1] = item.template.iconID;
            InventoryService.gI().subQuantityItemsBag(player, itemUse, 1);
            InventoryService.gI().addItemBag(player, item);
            InventoryService.gI().sendItemBags(player);
            player.inventory.event++;
            Service.gI().sendThongBao(player, "Bạn đã nhận được " + item.template.name);
            CombineService.gI().sendEffectOpenItem(player, icon[0], icon[1]);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    //Cải trang sự kiện 20/11
    public Item caitrang2011(boolean rating) {
        Item item = createItemSetKichHoat(680, 1);
        item.itemOptions.add(new Item.ItemOption(76, 1));//VIP
        item.itemOptions.add(new Item.ItemOption(77, 24));//hp 28%
        item.itemOptions.add(new Item.ItemOption(103, 25));//ki 25%
        item.itemOptions.add(new Item.ItemOption(147, 24));//sd 26%
        if (Util.isTrue(995, 1000) && rating) {// tỉ lệ ra hsd
            item.itemOptions.add(new Item.ItemOption(93, new Random().nextInt(3) + 1));//hsd
        }
        return item;
    }

    //Cải trang sự kiện giáng sinh
    public Item caitrangChristmas(boolean rating) {
        Item item = createItemSetKichHoat(Util.nextInt(386, 394), 1);
        item.itemOptions.add(new Item.ItemOption(77, Util.nextInt(15, 20)));
        item.itemOptions.add(new Item.ItemOption(103, Util.nextInt(15, 20)));
        item.itemOptions.add(new Item.ItemOption(147, Util.nextInt(15, 20)));
        item.itemOptions.add(new Item.ItemOption(95, Util.nextInt(1, 10)));
        item.itemOptions.add(new Item.ItemOption(5, Util.nextInt(1, 30)));
        item.itemOptions.add(new Item.ItemOption(106, 0));//sd 26%
        if (Util.isTrue(995, 1000) && rating) {// tỉ lệ ra hsd
            item.itemOptions.add(new Item.ItemOption(93, new Random().nextInt(3) + 1));//hsd
        }
        return item;
    }

    //610 - bong hoa
    //Phụ kiện bó hoa 20/11
    public Item phuKien2011(boolean rating) {
        Item item = createItemSetKichHoat(954, 1);
        item.itemOptions.add(new Item.ItemOption(77, new Random().nextInt(5) + 5));
        item.itemOptions.add(new Item.ItemOption(103, new Random().nextInt(5) + 5));
        item.itemOptions.add(new Item.ItemOption(147, new Random().nextInt(5) + 5));
        if (Util.isTrue(1, 100)) {
            item.itemOptions.get(Util.nextInt(item.itemOptions.size() - 1)).param = 10;
        }
        item.itemOptions.add(new Item.ItemOption(30, 1));//ko the gd
        if (Util.isTrue(995, 1000) && rating) {// tỉ lệ ra hsd
            item.itemOptions.add(new Item.ItemOption(93, new Random().nextInt(3) + 1));//hsd
        }
        return item;
    }

    public Item phuKienChristmas(boolean rating) {
        Item item = createItemSetKichHoat(745, 1);
        item.itemOptions.add(new Item.ItemOption(77, new Random().nextInt(5) + 5));
        item.itemOptions.add(new Item.ItemOption(103, new Random().nextInt(5) + 5));
        item.itemOptions.add(new Item.ItemOption(147, new Random().nextInt(5) + 5));
        if (Util.isTrue(1, 100)) {
            item.itemOptions.get(Util.nextInt(item.itemOptions.size() - 1)).param = 10;
        }
        item.itemOptions.add(new Item.ItemOption(30, 1));//ko the gd
        if (Util.isTrue(995, 1000) && rating) {// tỉ lệ ra hsd
            item.itemOptions.add(new Item.ItemOption(93, new Random().nextInt(3) + 1));//hsd
        }
        return item;
    }

    public Item vanBay2011(boolean rating) {
        Item item = createItemSetKichHoat(795, 1);
        item.itemOptions.add(new Item.ItemOption(89, 1));
        item.itemOptions.add(new Item.ItemOption(30, 1));//ko the gd
        if (Util.isTrue(950, 1000) && rating) {// tỉ lệ ra hsd
            item.itemOptions.add(new Item.ItemOption(93, new Random().nextInt(3) + 1));//hsd
        }
        return item;
    }

    public Item daBaoVe() {
        Item item = createItemSetKichHoat(987, 1);
        item.itemOptions.add(new Item.ItemOption(30, 1));//ko the gd
        return item;
    }

    public Item randomRac() {
        short[] racs = {20, 19, 18, 17};
        Item item = createItemSetKichHoat(racs[Util.nextInt(racs.length - 1)], 1);
        if (optionRac(item.template.id) != 0) {
            item.itemOptions.add(new Item.ItemOption(optionRac(item.template.id), 1));
        }
        return item;
    }

    public Item randomRac2() {
        short[] racs = {585, 704, 2048, 379, 384, 385, 381, 828, 829, 830, 831, 832, 833, 834, 835, 836, 837, 838, 839, 840, 841, 842, 934, 935};
        int idItem = racs[Util.nextInt(racs.length - 1)];
        if (Util.isTrue(1, 100)) {
            idItem = 956;
        }
        Item item = createItemSetKichHoat(idItem, 1);
        if (optionRac(item.template.id) != 0) {
            item.itemOptions.add(new Item.ItemOption(optionRac(item.template.id), 1));
        }
        return item;
    }

    public Item vanBayChrimas(boolean rating) {
        Item item = createItemSetKichHoat(746, 1);
        item.itemOptions.add(new Item.ItemOption(89, 1));
        item.itemOptions.add(new Item.ItemOption(30, 1));//ko the gd
        if (Util.isTrue(950, 1000) && rating) {// tỉ lệ ra hsd
            item.itemOptions.add(new Item.ItemOption(93, new Random().nextInt(3) + 1));//hsd
        }
        return item;
    }

    public byte optionRac(short itemId) {
        switch (itemId) {
            case 220:
                return 71;
            case 221:
                return 70;
            case 222:
                return 69;
            case 224:
                return 67;
            case 223:
                return 68;
            default:
                return 0;
        }
    }

    public Item vatphamsk(boolean hsd) {
        int[] itemId = {2025, 2026, 2036, 2037, 2038, 2039, 2040, 2019, 2020, 2021, 2022, 2023, 2024, 954, 955, 952, 953, 924, 860, 742};
        byte[] option = {77, 80, 81, 103, 50, 94, 5};
        byte[] option_v2 = {14, 16, 17, 19, 27, 28, 47, 87}; //77 %hp // 80 //81 //103 //50 //94 //5 % sdcm
        byte optionid = 0;
        byte optionid_v2 = 0;
        byte param = 0;
        Item lt = ItemService.gI().createNewItem((short) itemId[Util.nextInt(itemId.length)]);
        lt.itemOptions.clear();
        optionid = option[Util.nextInt(0, 6)];
        param = (byte) Util.nextInt(5, 15);
        lt.itemOptions.add(new Item.ItemOption(optionid, param));
        if (Util.isTrue(1, 100)) {
            optionid_v2 = option_v2[Util.nextInt(option_v2.length)];
            lt.itemOptions.add(new Item.ItemOption(optionid_v2, param));
        }
        if (Util.isTrue(999, 1000) && hsd) {
            lt.itemOptions.add(new Item.ItemOption(93, Util.nextInt(1, 7)));
        }
        lt.itemOptions.add(new Item.ItemOption(30, 0));
        return lt;
    }

    public List<Item.ItemOption> getListOptionItemShop(short id) {
        for (Shop shop : Manager.SHOPS) {
            for (TabShop tab : shop.tabShops) {
                for (ItemShop item : tab.itemShops) {
                    if (item.temp.id == id && !item.options.isEmpty()) {
                        return item.options.stream().map(ItemOption::new).collect(Collectors.toCollection(ArrayList::new));
                    }
                }
            }
        }
        return new ArrayList<>();
    }

    public ItemMap rollBossStarredDrop(Zone zone, int x, int y, long ownerId) {
        int group = Util.nextInt(1, 100) <= 70 ? 0 : 1;
        int[] ids = BOSS_STARRED_TEMPLATES[group];
        int itemId = ids[Util.nextInt(ids.length)];
        List<ItemOption> options = rollBossStarredOptions(itemId);
        ItemMap drop = new ItemMap(zone, itemId, 1, x, y, ownerId);
        drop.options.addAll(options);
        return drop;
    }

    public boolean isBossStarredEquipment(int itemId) {
        return Arrays.stream(BOSS_STARRED_TEMPLATES).flatMapToInt(Arrays::stream).anyMatch(id -> id == itemId);
    }

    public List<ItemOption> rollBossStarredOptions(int itemId) {
        List<ItemOption> options = getListOptionItemShop((short) itemId);
        for (ItemOption option : options) {
            option.param = (int) ((long) option.param * Util.nextInt(100, 115) / 100.0);
        }
        int roll = Util.nextInt(1, 100);
        int slots = roll <= 80 ? Util.nextInt(1, 3) : roll <= 97 ? Util.nextInt(4, 5) : 6;
        options.add(new ItemOption(107, slots));
        return options;
    }

    public List<ItemOption> rollBabyCostumeOptions() {
        return List.of(
                new ItemOption(50, Util.nextInt(30, 40)),
                new ItemOption(77, Util.nextInt(30, 40)),
                new ItemOption(103, Util.nextInt(30, 40)),
                new ItemOption(94, Util.nextInt(10, 20)),
                new ItemOption(5, Util.nextInt(10, 20)),
                new ItemOption(204, Util.nextInt(10, 20)),
                new ItemOption(30, 0),
                new ItemOption(93, Util.nextInt(2, 5)));
    }

    public List<ItemOption> goldenFriezaCostumeOptions() {
        return List.of(new ItemOption(30, 1), new ItemOption(50, 20), new ItemOption(77, 20),
                new ItemOption(103, 20), new ItemOption(93, 20));
    }

    public List<ItemOption> rollMatTroiRewardOptions() {
        return List.of(new ItemOption(50, Util.nextInt(7, 10)), new ItemOption(77, Util.nextInt(7, 10)),
                new ItemOption(103, Util.nextInt(7, 10)), new ItemOption(30, 0), new ItemOption(93, Util.nextInt(2, 5)));
    }

    public int destronGasCostumeBase(int level) {
        return level > 110 ? 26 : Math.max(3, 14 + level / 10);
    }

    public List<ItemOption> rollDestronGasCostumeOptions(int itemId, int level) {
        int secondaryOption = switch (itemId) {
            case 729 -> 5;
            case 738 -> 94;
            default -> throw new IllegalArgumentException("Mã cải trang Khí Gas không hợp lệ.");
        };
        int base = destronGasCostumeBase(level);
        int days = Math.min(21, Util.nextInt(3, base));
        return List.of(
                new ItemOption(50, base + Util.nextInt(8, 11)),
                new ItemOption(77, base + Util.nextInt(8, 11)),
                new ItemOption(103, base + Util.nextInt(8, 11)),
                new ItemOption(secondaryOption, base + Util.nextInt(0, 3)),
                new ItemOption(93, days),
                new ItemOption(30, 0));
    }

    public List<ItemOption> rollFestivalCostumeOptions(int itemId) {
        int minStats = switch (itemId) {
            case 421, 422 -> 15;
            case 2123, 2124 -> 10;
            default -> throw new IllegalArgumentException("Mã cải trang sự kiện không hợp lệ.");
        };
        List<ItemOption> options = new ArrayList<>();
        options.add(new ItemOption(77, Util.nextInt(minStats, 20)));
        options.add(new ItemOption(103, Util.nextInt(minStats, 20)));
        options.add(new ItemOption(50, Util.nextInt(minStats, 20)));
        options.add(new ItemOption(94, Util.nextInt(1, 10)));
        switch (itemId) {
            case 421 -> {
                options.add(new ItemOption(95, Util.nextInt(1, 15)));
                if (Util.isTrue(1, 15)) {
                    options.add(new ItemOption(116, 0));
                }
            }
            case 422 -> options.add(new ItemOption(14, Util.nextInt(2, 5)));
            case 2123, 2124 -> options.add(new ItemOption(14, Util.nextInt(1, 10)));
        }
        options.add(new ItemOption(154, 0));
        options.add(new ItemOption(93, Util.nextInt(1, 15)));
        return options;
    }

    public List<ItemOption> energyJarOptions() {
        return List.of(new ItemOption(KILIS_OPTION_ID, 0));
    }

    public List<ItemOption> rollCadichRewardOptions() {
        return List.of(new ItemOption(112, 80), new ItemOption(93, 90), new ItemOption(20, Util.nextInt(10000)));
    }

    public List<ItemOption> cloneRewardOptions() {
        return List.of(new ItemOption(93, 30), new ItemOption(30, 0));
    }

    public List<ItemOption> towerRewardOptions() {
        return List.of(new ItemOption(30, 0), new ItemOption(93, 1));
    }

    public int randTempItemDoSao(int gender) {
        // Xác định type
        int type;
        if (Util.isTrue(10, 100)) {
            type = 4; // rada
        } else if (Util.isTrue(23, 100)) {
            type = 3; // giay
        } else if (Util.isTrue(23, 100)) {
            type = 1; // ao
        } else if (Util.isTrue(23, 100)) {
            type = 0; // gang
        } else {
            type = 2; // quan
        }

        int[] items = MOB_STARRED_TEMPLATES[type][gender];
        return items[Util.nextInt(items.length)];
    }

    public int randTempItemKichHoat(int gender) {
        int type;
        if (Util.isTrue(10, 100)) {
            type = 4; // rada
        } else if (Util.isTrue(23, 100)) {
            type = 3; // gang
        } else if (Util.isTrue(23, 100)) {
            type = 1; // quan
        } else if (Util.isTrue(23, 100)) {
            type = 0; // ao
        } else {
            type = 2; // giay
        }

        return MOB_ACTIVATION_TEMPLATES[type][gender][Util.nextInt(2)];
    }

    public boolean isMobActivationDropTemplate(int itemId, int gender) {
        return gender >= 0 && gender <= ConstPlayer.XAYDA && Arrays.stream(MOB_ACTIVATION_TEMPLATES)
                .flatMapToInt(byGender -> Arrays.stream(byGender[gender])).anyMatch(id -> id == itemId);
    }

    public List<ItemOption> rollMobActivationOptions(int itemId, int gender) {
        List<ItemOption> options = getListOptionItemShop((short) itemId);
        int set = rollMobActivationSet(gender);
        options.add(new ItemOption(set, 0));
        for (int effect : getOptionIdsBySKH(set)) {
            options.add(new ItemOption(effect, 0));
        }
        options.add(new ItemOption(30, 0));
        return options;
    }

    public boolean isMobStarredDropTemplate(int itemId) {
        return Arrays.stream(MOB_STARRED_TEMPLATES).flatMap(Arrays::stream).flatMapToInt(Arrays::stream)
                .anyMatch(id -> id == itemId);
    }

    public ItemOption rollMobStarSlots(boolean starterGear) {
        int roll = Util.nextInt(100);
        return new ItemOption(107, roll < (starterGear ? 60 : 50) ? 1 : roll < 90 ? 2 : 3);
    }

    public List<ItemOption> rollMobStarredOptions(int itemId, boolean starterGear) {
        List<ItemOption> options = getListOptionItemShop((short) itemId);
        options.add(rollMobStarSlots(starterGear));
        return options;
    }

    public int randDoSao(int gender) {
        int rand = Util.nextInt(100);

        int type;
        if (rand < 10) {
            type = 4; // rada (10%)
        } else if (rand < 32) {
            type = 0; // ao (22.5%)
        } else if (rand < 55) {
            type = 1; // quan (22.5%)
        } else if (rand < 77) {
            type = 2; // giày (22.5%)
        } else {
            type = 3; // găng (22.5%)
        }

        return MOB_ACTIVATION_TEMPLATES[type][gender][Util.nextInt(2)];
    }

    private int rollMobActivationSet(int gender) {
        int planet = (gender == ConstPlayer.TRAI_DAT || gender == ConstPlayer.NAMEC) ? gender : ConstPlayer.XAYDA;
        if (Util.isTrue(30, 100)) {
            return MOB_ADVANCED_ACTIVATION_SETS[planet];
        }
        int[] sets = MOB_CLASSIC_ACTIVATION_SETS[planet];
        for (int slot = 0; slot < sets.length - 1; slot++) {
            if (Util.isTrue(50, 100)) {
                return sets[slot];
            }
        }
        return sets[sets.length - 1];
    }

    private List<ItemOption> getBaseDivineEquipmentOptions(int itemId) {
        List<ItemOption> stats = divineEquipmentStats(itemId, 100);
        if (stats.isEmpty()) {
            return stats;
        }
        List<ItemOption> options = new ArrayList<>(stats);
        options.add(new ItemOption(21, 15));
        return options;
    }

    private List<ItemOption> getBaseAngelEquipmentOptions(Template.ItemTemplate template) {
        int itemId = template.id;
        int gender = template.gender;
        ItemOption stat = switch ((itemId - 1048) / 3) {
            case 0 -> new ItemOption(47, Util.highlightsItem(gender == ConstPlayer.XAYDA, ANGEL_ARMOR_MIN));
            case 1 -> new ItemOption(22, Util.highlightsItem(gender == ConstPlayer.TRAI_DAT, ANGEL_HP_MIN));
            case 2 -> new ItemOption(0, Util.highlightsItem(gender == ConstPlayer.XAYDA, ANGEL_DAMAGE_MIN));
            case 3 -> new ItemOption(23, Util.highlightsItem(gender == ConstPlayer.NAMEC, ANGEL_MP_MIN));
            default -> new ItemOption(14, Util.highlightsItem(gender == ConstPlayer.NAMEC, ANGEL_CRIT_MIN));
        };
        return List.of(stat, new ItemOption(21, 30), new ItemOption(30, 1));
    }

    public List<ItemOption> getDefaultItemOptions(Template.ItemTemplate template) {
        return getDefaultItemOptions(template, true);
    }

    public List<ItemOption> getDefaultItemOptions(Template.ItemTemplate template, boolean includeShop) {
        int itemId = template.id;
        if (itemId == ConstItem.RUONG_GO) {
            return List.of(new ItemOption(ConstItem.WOOD_CHEST_LEVEL_OPTION, ConstItem.DEFAULT_GIFT_WOOD_CHEST_LEVEL),
                    new ItemOption(30, 0));
        }
        if (itemId == ENERGY_JAR_ID) {
            return energyJarOptions();
        }
        ItemOption crystal = CombineSystem.getBaseCrystalOption(itemId);
        if (crystal != null) {
            return List.of(crystal);
        }
        if (itemId >= 555 && itemId <= 567) {
            return getBaseDivineEquipmentOptions(itemId);
        }
        if (itemId >= 650 && itemId <= 662) {
            return RewardService.gI().getBaseClothesOptions(itemId, template.type);
        }
        if (itemId >= 1048 && itemId <= 1062) {
            return getBaseAngelEquipmentOptions(template);
        }
        if (includeShop) {
            for (Shop shop : Manager.SHOPS) {
                for (TabShop tab : shop.tabShops) {
                    for (ItemShop entry : tab.itemShops) {
                        if (entry.temp.id == itemId && entry.options.stream().anyMatch(ItemService::isConfiguredOption)) {
                            return entry.options.stream().map(ItemOption::new).toList();
                        }
                    }
                }
            }
        }
        for (int tier = 0; tier < MagicTree.PEA_TEMP.length; tier++) {
            if (MagicTree.PEA_TEMP[tier] == itemId) {
                return List.of(new ItemOption(tier > 1 ? 2 : 48, MagicTree.PEA_PARAM[tier]));
            }
        }
        if (itemId >= 220 && itemId <= 224) {
            return List.of(new ItemOption(optionRac(template.id), 0));
        }
        List<ItemOption> rewardOptions = getEventRewardOptions(itemId);
        return rewardOptions.isEmpty() ? RewardService.gI().getBaseClothesOptions(itemId, template.type) : rewardOptions;
    }

    public void openMaterialChest(Player player, Item chest) {
        List<Item> bag = player.inventory.itemsBag;
        synchronized (bag) {
            if (!bag.contains(chest) || !chest.isNotNullItem() || chest.quantity < 1) {
                return;
            }
            InventoryService inventory = InventoryService.gI();
            if (inventory.getCountEmptyBag(player) < 1) {
                Service.gI().sendThongBao(player, "Cần ít nhất 1 ô trống trong hành trang.");
                return;
            }

            int rewardId = switch (chest.template.id) {
                case ConstItem.RUONG_TRANH_NGOC_NAMEC -> ConstItem.NGOC_RONG_3_SAO;
                case 1173 -> Util.nextInt(1066, 1070);
                case 1440 -> Util.nextInt(441, 447);
                case 1453 -> Util.nextInt(1416, 1422);
                case 1671 -> Util.nextInt(1614, 1616);
                default -> throw new IllegalArgumentException("Mã rương vật phẩm không hợp lệ.");
            };
            Item reward = createNewItem((short) rewardId);
            reward.itemOptions.addAll(getDefaultItemOptions(reward.template));
            if (!inventory.addItemBag(player, reward)) {
                return;
            }
            inventory.subQuantityItemsBag(player, chest, 1);
            Service.gI().sendThongBao(player, "Bạn nhận được " + reward.template.name + ".");
        }
    }

    public List<ItemOption> getEventRewardOptions(int itemId) {
        return switch (itemId) {
            case 680 -> caitrang2011(false).itemOptions;
            case 746 -> vanBayChrimas(false).itemOptions;
            case 590, 933, 934, 935 -> List.of(new ItemOption(31, 1));
            case 592, 593, 594 -> List.of(new ItemOption(47, 400), new ItemOption(97, 10), new ItemOption(14, 10));
            case 883 -> List.of(new ItemOption(50, 24), new ItemOption(14, 3), new ItemOption(103, 19),
                    new ItemOption(80, 10), new ItemOption(93, 90));
            case 905, 907, 911 -> List.of(new ItemOption(50, 22), new ItemOption(47, 400), new ItemOption(108, 30),
                    new ItemOption(33, 1), new ItemOption(93, 90));
            case 1542, 1556 -> List.of(new ItemOption(93, 30));
            case 584, 1248, 1252, 1254, 1554, 1655, 1771, 1772 -> List.of(new ItemOption(30, 0));
            case 1044, 1211, 1212 -> List.of(new ItemOption(217, 0), new ItemOption(21, 40), new ItemOption(30, 0),
                    new ItemOption(87, 0), new ItemOption(219, 5), new ItemOption(212, 1000));
            default -> List.of();
        };
    }

    private static boolean isConfiguredOption(ItemOption option) {
        return option != null && option.optionTemplate != null && option.optionTemplate.id != 73;
    }

    public void restoreMissingItemOptions(Item item) {
        if (item == null || !item.isNotNullItem()) {
            return;
        }
        repairActivationPair(item);
        if (item.template.id == 746 && item.itemOptions.stream().anyMatch(option ->
                option != null && option.optionTemplate != null && option.optionTemplate.id == 73)) {
            return;
        }
        if (item.template.id == ENERGY_JAR_ID && item.itemOptions.stream().noneMatch(option ->
                isConfiguredOption(option) && option.optionTemplate.id == KILIS_OPTION_ID)) {
            item.itemOptions.removeIf(option -> !isConfiguredOption(option));
            item.itemOptions.addAll(energyJarOptions());
            item.info = item.getInfo();
            return;
        }
        if (item.itemOptions.stream().anyMatch(ItemService::isConfiguredOption)) {
            return;
        }
        List<ItemOption> options = getDefaultItemOptions(item.template);
        boolean permanent = item.itemOptions.stream().anyMatch(option -> option != null
                && option.optionTemplate != null && option.optionTemplate.id == 73 && option.param == 0);
        if (permanent) {
            options = options.stream().filter(option -> option.optionTemplate.id != 93).toList();
        }
        if (!options.isEmpty()) {
            item.itemOptions.clear();
            item.itemOptions.addAll(options);
            if (options.size() == 1 && options.get(0).optionTemplate.id == 31) {
                item.itemOptions.get(0).param *= Math.max(1, item.quantity);
                item.quantity = 1;
            }
            item.info = item.getInfo();
        }
    }

    public void repairActivationPair(Item item) {
        if (item != null && item.isNotNullItem() && repairActivationPair(item.template, item.itemOptions)) {
            item.info = item.getInfo();
        }
    }

    public boolean repairActivationPair(Template.ItemTemplate template, List<ItemOption> options) {
        if (template.type < 0 || template.type > 4) {
            return false;
        }
        int set = -1;
        int effectIndex = -1;
        for (int i = 0; i < options.size(); i++) {
            ItemOption option = options.get(i);
            if (!isConfiguredOption(option)) {
                continue;
            }
            int id = option.optionTemplate.id;
            if (id == 139 || id == 140) {
                if (effectIndex != -1) {
                    return false;
                }
                effectIndex = i;
            } else if ((id >= 127 && id <= 135) || id == 233 || id == 237 || id == 241 || id == 245) {
                if (set != -1 && set != id) {
                    return false;
                }
                set = id;
            }
        }
        if ((set == 127 || set == 128) && effectIndex >= 0) {
            int expected = getOptionIdsBySKH(set)[0];
            ItemOption effect = options.get(effectIndex);
            if (effect.optionTemplate.id != expected) {
                options.set(effectIndex, new ItemOption(expected, effect.param));
                return true;
            }
        }
        return false;
    }

    private static List<ItemOption> divineEquipmentStats(int itemId, int percent) {
        return switch (itemId) {
            case 555 -> List.of(new ItemOption(47, 800 * percent / 100));
            case 557 -> List.of(new ItemOption(47, 850 * percent / 100));
            case 559 -> List.of(new ItemOption(47, 900 * percent / 100));
            case 556 -> divinePantsStats(52_000 * percent / 100);
            case 558 -> divinePantsStats(50_000 * percent / 100);
            case 560 -> divinePantsStats(48_000 * percent / 100);
            case 561 -> List.of(new ItemOption(14, 14 * percent / 100));
            case 562 -> List.of(new ItemOption(0, 4_400 * percent / 100));
            case 564 -> List.of(new ItemOption(0, 4_300 * percent / 100));
            case 566 -> List.of(new ItemOption(0, 4_500 * percent / 100));
            case 563 -> divineBootStats(48_000 * percent / 100);
            case 565 -> divineBootStats(50_000 * percent / 100);
            case 567 -> {
                int stats = 46_000 * percent / 100;
                yield List.of(new ItemOption(23, stats / 1000), new ItemOption(28, stats * 150 / 1000));
            }
            default -> List.of();
        };
    }

    private static List<ItemOption> divinePantsStats(int stats) {
        return List.of(new ItemOption(22, stats / 1000), new ItemOption(27, stats / 20));
    }

    private static List<ItemOption> divineBootStats(int stats) {
        return List.of(new ItemOption(23, stats / 1000), new ItemOption(28, stats / 20));
    }

    public ItemMap randDoTL(Zone zone, int quantity, int x, int y, long id) {
        short itemId = rollDivineDropTemplateId();
        List<ItemOption> options = rollDivineDropOptions(itemId, false);
        ItemMap drop = new ItemMap(zone, itemId, quantity, x, y, id);
        drop.options.addAll(options);
        return drop;
    }

    public ItemMap randDoTLBoss(Zone zone, int quantity, int x, int y, long id) {
        short itemId = rollDivineDropTemplateId();
        List<ItemOption> options = rollDivineDropOptions(itemId, true);
        ItemMap drop = new ItemMap(zone, itemId, quantity, x, y, id);
        drop.options.addAll(options);
        return drop;
    }

    private static short rollDivineDropTemplateId() {
        if (Util.isTrue(10, 100)) {
            return 561;
        }
        short[] ids;
        if (Util.isTrue(25, 100)) {
            ids = new short[]{562, 564, 566};
        } else if (Util.isTrue(45, 100)) {
            ids = new short[]{556, 558, 560};
        } else if (Util.isTrue(75, 100)) {
            ids = new short[]{555, 557, 559};
        } else {
            ids = new short[]{563, 565, 567};
        }
        return ids[Util.nextInt(ids.length)];
    }

    public List<ItemOption> rollDivineDropOptions(int itemId, boolean fromBoss) {
        int quality = Util.nextInt(100, 115);
        List<ItemOption> options = new ArrayList<>(divineEquipmentStats(itemId, quality));
        if (itemId != 561 && quality > 100 && !options.isEmpty()) {
            options.add(new ItemOption(fromBoss ? 207 : 206, quality - 100));
        }
        if (Util.isTrue(30, 100) && (fromBoss || Util.isTrue(70, 100))) {
            options.add(new ItemOption(86 + Util.nextInt(2), 0));
        }
        options.add(new ItemOption(21, Util.nextInt(15, 17)));
        return options;
    }

    public Item DoThienSu(int itemId, int gender) {
        Item item = createItemSetKichHoat(itemId, 1);
        item.itemOptions.addAll(rollAngelEquipmentOptions(itemId, gender));
        return item;
    }

    public List<ItemOption> rollAngelEquipmentOptions(int itemId, int gender) {
        List<ItemOption> options = new ArrayList<>();
        List<Integer> ao = Arrays.asList(1048, 1049, 1050);
        List<Integer> quan = Arrays.asList(1051, 1052, 1053);
        List<Integer> gang = Arrays.asList(1054, 1055, 1056);
        List<Integer> giay = Arrays.asList(1057, 1058, 1059);
        List<Integer> nhan = Arrays.asList(1060, 1061, 1062);
        //áo
        if (ao.contains(itemId)) {
            options.add(new ItemOption(47, Util.highlightsItem(gender == 2, new Random().nextInt(1201) + ANGEL_ARMOR_MIN))); // áo từ 2800-4000 giáp
        }
        //quần
        if (Util.isTrue(80, 100)) {
            if (quan.contains(itemId)) {
                options.add(new ItemOption(22, Util.highlightsItem(gender == 0, new Random().nextInt(11) + ANGEL_HP_MIN))); // hp 120k-130k
            }
        } else {
            if (quan.contains(itemId)) {
                options.add(new ItemOption(22, Util.highlightsItem(gender == 0, new Random().nextInt(21) + 130))); // hp 130-150k 15%
            }
        }
        //găng
        if (Util.isTrue(80, 100)) {
            if (gang.contains(itemId)) {
                options.add(new ItemOption(0, Util.highlightsItem(gender == 2, new Random().nextInt(651) + ANGEL_DAMAGE_MIN))); // 9350-10000
            }
        } else {
            if (gang.contains(itemId)) {
                options.add(new ItemOption(0, Util.highlightsItem(gender == 2, new Random().nextInt(1001) + 10500))); // gang 15% 10-11k -xayda 12k1
            }
        }
        //giày
        if (Util.isTrue(80, 100)) {
            if (giay.contains(itemId)) {
                options.add(new ItemOption(23, Util.highlightsItem(gender == 1, new Random().nextInt(21) + ANGEL_MP_MIN))); // ki 90-110k
            }
        } else {
            if (giay.contains(itemId)) {
                options.add(new ItemOption(23, Util.highlightsItem(gender == 1, new Random().nextInt(21) + 110))); // ki 110-130k
            }
        }
        if (nhan.contains(itemId)) {
            options.add(new ItemOption(14, Util.highlightsItem(gender == 1, new Random().nextInt(3) + ANGEL_CRIT_MIN))); // nhẫn 18-20%
        }
        options.add(new ItemOption(21, 30));
        options.add(new ItemOption(30, 1));
        return options;
    }

    public List<ItemOption> rollWhisCraftedAngelOptions(int itemId, int gender, int luckStoneLevel) {
        if (luckStoneLevel < 1 || luckStoneLevel > 5) {
            throw new IllegalArgumentException("Cấp đá may mắn phải từ 1 đến 5.");
        }
        List<ItemOption> options = rollAngelEquipmentOptions(itemId, gender);
        for (ItemOption option : options) {
            int id = option.optionTemplate.id;
            if (id != 0 && id != 20) {
                option.param *= 2;
            }
        }

        int luck = 5 * (1 + luckStoneLevel);
        int roll = Util.nextInt(0, 50);
        if (roll <= luck) {
            int bonuses = roll >= luck - 3 ? 3 : roll >= luck - 10 ? 2 : 1;
            options.add(new ItemOption(15, bonuses));
            List<Integer> available = new ArrayList<>(List.of(50, 77, 103, 94, 5));
            for (int i = 0; i < bonuses; i++) {
                int optionId = available.remove(Util.nextInt(available.size()));
                options.add(new ItemOption(optionId, Util.nextInt(1, 3)));
            }
        }
        return options;
    }

    public void AddOption(ItemMap item, int skhId) {
        Option_All(item.options, skhId);
    }

    public void Option(Item item, int skhId) {
        Option_All(item.itemOptions, skhId);
    }

    private void Option_All(List<ItemOption> item, int skhId) {
        item.add(new ItemOption(skhId, 1));
        item.add(new ItemOption(ID(skhId), 1));
        item.add(new ItemOption(30, 1));
    }

    public int ID(int skhId) {
        switch (skhId) {
            case 127: // 1
                return 139;
            case 128: // 2
                return 140;
            case 129: // 3
                return 141;
            case 130: // 1
                return 142;
            case 131: // 2
                return 143;
            case 132: // 3
                return 144;
            case 133: // 1
                return 136;
            case 134: // 2
                return 137;
            case 135: // 3
                return 138;
        }
        return 0;
    }

}
