package nro.models.combine;

import nro.models.consts.ConstNpc;
import nro.models.item.Item;
import nro.models.item.Item.ItemOption;
import nro.models.player.Player;
import nro.models.services.InventoryService;
import nro.models.services.Service;
import nro.models.utils.Util;

/**
 *
 * @author By Mr Blue
 */
public class EpSaoTrangBi {

    public static void showInfoCombine(Player player) {
        if (player.combineNew.itemsCombine.size() == 2) {
            Item trangBi = null;
            Item daPhaLe = null;
            for (Item item : player.combineNew.itemsCombine) {
                if (CombineSystem.isTrangBiPhaLeHoa(item)) {
                    trangBi = item;
                } else if (CombineSystem.isDaPhaLe(item) && item.isNotNullItem() && item.quantity > 0) {
                    daPhaLe = item;
                }
            }
            int star = 0;
            int starEmpty = 0;
            if (trangBi != null && daPhaLe != null) {
                ItemOption effect = CombineSystem.getCrystalOption(daPhaLe);
                if (effect == null) {
                    CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                            "Đá pha lê này chưa có hiệu ứng.", "Đóng");
                    return;
                }
                for (ItemOption io : trangBi.itemOptions) {
                    if (io.optionTemplate.id == 102) {
                        star = io.param;
                    } else if (io.optionTemplate.id == 107) {
                        starEmpty = io.param;
                    }
                }

                if (star >= 0 && star < starEmpty && starEmpty <= CombineService.MAX_STAR_ITEM) {
                    if (!CombineService.gI().CheckSlot(trangBi, star + 1)) {
                        CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                                "Cần cường hóa lỗ sao pha lê này trước", "Đóng");
                        return;
                    }

                    player.combineNew.gemCombine = CombineSystem.getGemEpSao(star);
                    String npcSay = trangBi.template.name + "\n|2|";
                    for (ItemOption io : trangBi.itemOptions) {
                        if (io.optionTemplate.id != 102) {
                            npcSay += io.getOptionString() + "\n";
                        }
                    }

                    npcSay += "|7|" + effect.getOptionString() + "\n";
                    npcSay += "|1|Cần " + Util.numberToMoney(player.combineNew.gemCombine) + " ngọc";
                    CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.MENU_START_COMBINE, npcSay,
                            "Nâng cấp\ncần " + player.combineNew.gemCombine + " ngọc");
                } else {
                    CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                            "Cần 1 trang bị có lỗ sao pha lê và 1 loại đá pha lê để ép vào, và lỗ sao tối đa là 9", "Đóng");
                }
            } else {
                CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                        "Cần 1 trang bị có lỗ sao pha lê và 1 loại đá pha lê để ép vào", "Đóng");
            }
        } else {
            CombineService.gI().baHatMit.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                    "Cần 1 trang bị có lỗ sao pha lê và 1 loại đá pha lê để ép vào", "Đóng");
        }
    }

    public static void epSaoTrangBi(Player player) {
        if (player.combineNew.itemsCombine.size() == 2) {
            Item trangBi = null;
            Item daPhaLe = null;

            for (Item item : player.combineNew.itemsCombine) {
                if (CombineSystem.isTrangBiPhaLeHoa(item)) {
                    trangBi = item;
                } else if (CombineSystem.isDaPhaLe(item) && item.isNotNullItem() && item.quantity > 0) {
                    daPhaLe = item;
                }
            }

            if (trangBi == null || daPhaLe == null || !player.inventory.itemsBag.contains(trangBi)
                    || !player.inventory.itemsBag.contains(daPhaLe)) {
                Service.gI().sendThongBao(player, "Trang bị hoặc đá pha lê không còn trong hành trang.");
                return;
            }

            int star = 0;
            int starEmpty = 0;
            ItemOption optionStar = null;

            for (ItemOption io : trangBi.itemOptions) {
                if (io.optionTemplate.id == 102) {
                    star = io.param;
                    optionStar = io;
                } else if (io.optionTemplate.id == 107) {
                    starEmpty = io.param;
                }
            }

            if (star < 0 || star >= starEmpty || starEmpty > CombineService.MAX_STAR_ITEM) {
                Service.gI().sendThongBao(player, "Không thể ép sao cao hơn lỗ");
                return;
            }

            if (!CombineService.gI().CheckSlot(trangBi, star + 1)) {
                Service.gI().sendThongBao(player, "Cần cường hóa lỗ sao pha lê này trước");
                return;
            }

            ItemOption effect = CombineSystem.getCrystalOption(daPhaLe);
            if (effect == null) {
                Service.gI().sendThongBao(player, "Đá pha lê này chưa có hiệu ứng.");
                return;
            }
            int gem = CombineSystem.getGemEpSao(star);
            if (player.inventory.gem < gem) {
                Service.gI().sendThongBao(player, "Không đủ ngọc để thực hiện");
                return;
            }
            player.inventory.subGem(gem);

            int optionId = effect.optionTemplate.id;
            int param = effect.param;
            int currentSlot = star + 1;
            boolean shouldSplitOption;

            if (currentSlot == 8 || currentSlot == 9) {
                shouldSplitOption = true;
            } else {
                shouldSplitOption = false;
            }

            if (shouldSplitOption) {
                trangBi.itemOptions.add(new ItemOption(optionId, param));
            } else {
                boolean merged = false;
                for (ItemOption io : trangBi.itemOptions) {
                    if (io.optionTemplate.id == optionId) {
                        io.param += param;
                        merged = true;
                        break;
                    }
                }
                if (!merged) {
                    trangBi.itemOptions.add(new ItemOption(optionId, param));
                }
            }

            if (optionStar != null) {
                optionStar.param += 1;
            } else {
                trangBi.itemOptions.add(new ItemOption(102, 1));
            }

            InventoryService.gI().subQuantityItemsBag(player, daPhaLe, 1);
            CombineService.gI().sendEffectSuccessCombine(player);
            InventoryService.gI().sendItemBags(player);
            Service.gI().sendMoney(player);
            CombineService.gI().reOpenItemCombine(player);
        }
    }

}
