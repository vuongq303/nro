package nro.models.admin;

import nro.models.combine.CombineSystem;
import nro.models.consts.ConstItem;
import nro.models.item.Item.ItemOption;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.server.Manager;
import nro.models.services.EventItemOptions;
import nro.models.services.ItemService;
import nro.models.services_func.ChestRewardItems;
import nro.models.services_func.EquipmentChest;
import nro.models.shop.ItemShop;
import nro.models.shop.Shop;
import nro.models.shop.ShopService;
import nro.models.shop.TabShop;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;

final class AdminItemSources {

    record Variant(String id, String label, List<ItemOption> preview, String detail,
                   IntFunction<List<ItemOption>> options) {
    }

    private AdminItemSources() {
    }

    static List<Variant> forItem(ItemTemplate template) {
        ItemService items = ItemService.gI();
        int id = template.id;
        List<Variant> sources = new ArrayList<>();

        if (id >= 555 && id <= 567) {
            sources.add(new Variant("cold", "Quái ở Cold", List.of(),
                    "Chỉ số gốc quay 100–115%, yêu cầu 15–17 tỷ sức mạnh. Có thể có thêm dòng thưởng khi rơi từ quái.",
                    gender -> items.rollDivineDropOptions(id, false)));
            sources.add(new Variant("boss-divine", "Boss rơi đồ Thần Linh", List.of(),
                    "Chỉ số gốc quay 100–115%, yêu cầu 15–17 tỷ sức mạnh. Dòng thưởng theo bảng rơi của boss.",
                    gender -> items.rollDivineDropOptions(id, true)));
        } else if (id >= 1048 && id <= 1062) {
            sources.add(new Variant("whis", "Trang bị Thiên Sứ từ Whis", List.of(),
                    "Chỉ số được quay theo loại trang bị và hành tinh.",
                    gender -> items.rollAngelEquipmentOptions(id, sourceGender(template, gender))));
            for (int level = 1; level <= 5; level++) {
                int stoneLevel = level;
                sources.add(new Variant("whis-craft-" + level, "Whis chế tạo với đá may mắn cấp " + level, List.of(),
                        "Chỉ số và các dòng thưởng được quay theo công thức chế tạo Thiên Sứ.",
                        gender -> items.rollWhisCraftedAngelOptions(id, sourceGender(template, gender), stoneLevel)));
            }
        } else if (id == 1785 || id == 1786 || id == 1788) {
            sources.add(new Variant("baby", "Boss Baby", List.of(),
                    "Mỗi dòng sức đánh, HP và KI quay 30–40%. Giảm sát thương và sát thương chí mạng 10–20%, hạn 2–5 ngày.",
                    gender -> items.rollBabyCostumeOptions()));
        } else if (id == 629) {
            sources.add(fixed("fide-vang", "Boss Fide Vàng", items.goldenFriezaCostumeOptions()));
        } else if (id == 1562) {
            sources.add(new Variant("mat-troi", "Mini boss Mặt Trời", List.of(),
                    "Sức đánh, HP và KI ngẫu nhiên 7–10%, hạn 2–5 ngày.",
                    gender -> items.rollMatTroiRewardOptions()));
        } else if (id == 729 || id == 738) {
            String boss = id == 729 ? "Hatchiyack" : "Dr Lychee";
            for (int level : new int[]{1, 70, 110}) {
                int base = items.destronGasCostumeBase(level);
                sources.add(new Variant("gas-" + level, boss + " ở Khí Gas cấp " + level, List.of(),
                        "Sức đánh, HP và KI " + (base + 8) + "–" + (base + 11)
                                + "%, hạn 3–" + Math.min(21, base) + " ngày.",
                        gender -> items.rollDestronGasCostumeOptions(id, level)));
            }
        } else if (id == 421 || id == 422 || id == 2123 || id == 2124) {
            String boss = switch (id) {
                case 421 -> "Sơn Tinh";
                case 422 -> "Thủy Tinh";
                case 2123 -> "Nguyệt Thần";
                default -> "Nhật Thần";
            };
            sources.add(new Variant("festival-boss", "Boss sự kiện " + boss, List.of(),
                    "Chỉ số theo bảng thưởng của boss, hạn 1–15 ngày.",
                    gender -> items.rollFestivalCostumeOptions(id)));
        } else if (id == 680) {
            sources.add(new Variant("chest-736", "Rương sự kiện 20/11", items.getEventRewardOptions(id),
                    "Có thể nhận bản vĩnh viễn, đa số có hạn 1–3 ngày.",
                    gender -> items.caitrang2011(true).itemOptions));
        } else if (id == 459) {
            sources.add(new Variant("cadich", "Ca Đích ở Con Đường Rắn Độc", List.of(),
                    "Hạn 90 ngày, có một dòng chỉ số ngẫu nhiên.",
                    gender -> items.rollCadichRewardOptions()));
        } else if (id == 638) {
            sources.add(fixed("clone", "Đấu với bản sao", items.cloneRewardOptions()));
        } else if (id == 726) {
            sources.add(fixed("tower", "Vật phẩm rơi ở map 52", items.towerRewardOptions()));
        } else if (id == 225) {
            sources.add(fixed("mob-225", "Quái ở Doanh Trại và ba hành tinh", List.of(new ItemOption(74, 0))));
        } else if (id == 1795) {
            sources.add(fixed("hirudegarn", "Bình hút năng lượng từ Hirudegarn", items.energyJarOptions()));
        } else if (id == ConstItem.RUONG_GO) {
            sources.add(fixed("vo-dai", "Rương Gỗ cấp 1", items.getDefaultItemOptions(template)));
        }

        ItemOption crystal = CombineSystem.getBaseCrystalOption(id);
        if (crystal != null) {
            String label = id >= 441 && id <= 447 ? "Sao pha lê rơi từ quái" : "Chỉ số dùng khi ép sao";
            sources.add(fixed("crystal", label, List.of(crystal)));
        }
        if (items.isBossStarredEquipment(id)) {
            sources.add(new Variant("boss-stars", "Trang bị có lỗ sao từ boss", List.of(),
                    "Chỉ số gốc theo mẫu cửa hàng, tăng ngẫu nhiên đến 15% và có 1–6 lỗ sao.",
                    gender -> items.rollBossStarredOptions(id)));
        }
        boolean starterGear = items.isMobActivationDropTemplate(id, 0)
                || items.isMobActivationDropTemplate(id, 1)
                || items.isMobActivationDropTemplate(id, 2);
        if (starterGear) {
            sources.add(new Variant("mob-activation", "Trang bị kích hoạt rơi từ quái", List.of(),
                    "Dòng kích hoạt được quay theo hành tinh của món đồ hoặc người nhận đối với món dùng chung.",
                    gender -> items.rollMobActivationOptions(id, sourceGender(template, gender))));
        }
        if (starterGear || items.isMobStarredDropTemplate(id)) {
            sources.add(new Variant("mob-stars", "Trang bị có lỗ sao rơi từ quái", List.of(),
                    "Chỉ số gốc theo mẫu cửa hàng, có 1–3 lỗ sao.",
                    gender -> items.rollMobStarredOptions(id, starterGear)));
        }

        for (ChestRewardItems chest : ChestRewardItems.values()) {
            if (chest.contains(id)) {
                sources.add(new Variant(chest.id(), chest.label(), List.of(), chest.detail(),
                        gender -> chest.create(id).itemOptions));
            }
        }
        for (int tier = 1; tier <= 4; tier++) {
            List<ItemOption> options = EventItemOptions.vip(id, tier);
            if (!options.isEmpty()) {
                sources.add(fixed("vip-" + tier, "Quà VIP ToriBot bậc " + tier, options));
            }
        }
        List<ItemOption> kol = EventItemOptions.kol(id);
        if (!kol.isEmpty()) {
            sources.add(fixed("kol", "Quà nhiệm vụ KOL của Quy Lão", kol));
        }

        addShopSources(sources, id);
        if (EquipmentChest.hasEquipmentReward(template)) {
            sources.add(new Variant("equipment-chest", "Rương trang bị theo cấp", List.of(),
                    "Trang bị dùng bảng chỉ số của rương chọn cấp.",
                    gender -> EquipmentChest.createReward(template).itemOptions));
        }
        if (sources.isEmpty()) {
            List<ItemOption> options = items.getDefaultItemOptions(template, false);
            sources.add(fixed("default", "Theo dữ liệu vật phẩm", options));
        }
        return sources;
    }

    private static int sourceGender(ItemTemplate item, int recipientGender) {
        return item.gender >= 0 && item.gender <= 2 ? item.gender : recipientGender;
    }

    static Variant fixed(String id, String label, List<ItemOption> options) {
        return new Variant(id, label, options, null, gender -> options);
    }

    private static void addShopSources(List<Variant> sources, int itemId) {
        for (Shop shop : Manager.SHOPS) {
            if ("SHOP_VIP".equals(shop.tagName)) {
                // Santa has no menu option that opens this shop in the running game.
                continue;
            }
            for (TabShop tab : shop.tabShops) {
                for (ItemShop row : tab.itemShops) {
                    if (row.temp.id == itemId && row.options.stream().anyMatch(
                            option -> option != null && option.optionTemplate != null && option.optionTemplate.id != 73)) {
                        String id = "shop-" + shop.id + "-" + tab.id + "-" + row.id;
                        String label = shopName(shop) + (tab.name == null ? "" : " / " + tab.name.replace('\n', ' ').strip());
                        label += " #" + row.id;
                        if ("BILL".equals(shop.tagName) && row.temp.level == 14) {
                            sources.add(new Variant(id, label, List.of(),
                                    "Các chỉ số gốc được quay thêm 0–15% theo cửa hàng Bill.",
                                    gender -> ShopService.rollBillItemOptions(row.options, true)));
                        } else {
                            sources.add(fixed(id, label, row.options));
                        }
                    }
                }
            }
        }
    }

    private static String shopName(Shop shop) {
        return Manager.NPC_TEMPLATES.stream()
                .filter(npc -> npc.id == Byte.toUnsignedInt(shop.npcId))
                .findFirst()
                .map(npc -> npc.name + " (" + shop.tagName + ")")
                .orElse(shop.tagName);
    }

    static Variant choose(List<Variant> variants, String id) {
        if (id.isBlank()) {
            return variants.get(0);
        }
        return variants.stream().filter(variant -> variant.id().equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nguồn này không áp dụng cho vật phẩm đã chọn."));
    }
}
