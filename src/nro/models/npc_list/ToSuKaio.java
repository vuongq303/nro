package nro.models.npc_list;

import nro.models.boss.BossID;
import nro.models.consts.ConstNpc;
import nro.models.services_dungeon.TrainingService;
import nro.models.npc.Npc;
import nro.models.player.Player;
import nro.models.map.service.NpcService;
import nro.models.player.NPoint;
import nro.models.services.OpenPowerService;
import nro.models.services.Service;
import nro.models.utils.Util;

public class ToSuKaio extends Npc {

    public ToSuKaio(int mapId, int status, int cx, int cy, int tempId, int avartar) {
        super(mapId, status, cx, cy, tempId, avartar);
    }

    @Override
    public void openBaseMenu(Player player) {
        if (canOpenNpc(player)) {
            String message = String.format("Tập luyện với Tổ sư Kaio sẽ tăng %s sức mạnh mỗi phút, có thể tăng giảm tùy vào khả năng đánh quái của con",
                    Util.formatNumber(TrainingService.gI().getTnsmMoiPhut(player)));
            String autoTrainingOption = player.dangKyTapTuDong ? "Hủy đăng ký tập tự động" : "Đăng ký tập tự động";
            String autoTrainingMessage = player.dangKyTapTuDong ? "Hủy đăng\nký tập\ntự động" : "Đăng ký\ntập\ntự động";

            this.createOtherMenu(player, ConstNpc.BASE_MENU, message,
                    autoTrainingMessage, "Đồng ý\nluyện tập", "Nâng\nGiới hạn\nSức mạnh", "Không\nđồng ý");
        }
    }

    @Override
    public void confirmMenu(Player player, int select) {
        if (!canOpenNpc(player)) {
            return;
        }

        int menuId = player.idMark.getIndexMenu();

        if (menuId == ConstNpc.BASE_MENU) {
            switch (select) {
                case 0 ->
                    handleAutoTrainingMenu(player);
                case 1 ->
                    TrainingService.gI().callBoss(player, BossID.TO_SU_KAIO, false);
                case 2 ->
                    showLimitPowerMenu(player);
            }
        } else if (menuId == ConstNpc.MENU_NANG_GIOI_HAN) {
            switch (select) {
                case 0 ->
                    showUpgrade(player, player);
                case 1 ->
                    showUpgrade(player, player.pet);
                default ->
                    this.npcChat(player, "Khi nào con cần thì quay lại gặp ta!");
            }
        } else if (menuId == ConstNpc.OPEN_POWER_MYSEFT) {
            confirmUpgrade(player, player, select);
        } else if (menuId == ConstNpc.OPEN_POWER_PET) {
            confirmUpgrade(player, player.pet, select);
        } else if (menuId == 2001) {
            handleAutoTrainingRegistration(player, select);
        }
    }

    private void showLimitPowerMenu(Player player) {
        this.createOtherMenu(player, ConstNpc.MENU_NANG_GIOI_HAN,
                "Con muốn nâng giới hạn sức mạnh cho bản thân hay đệ tử?",
                "Bản thân", "Đệ tử", "Từ chối");
    }

    private void showUpgrade(Player player, Player target) {
        if (target == null) {
            Service.gI().sendThongBao(player, "Bạn chưa có đệ tử.");
            return;
        }
        int tier = target.nPoint.limitPower;
        if (tier >= NPoint.MAX_LIMIT) {
            this.createOtherMenu(player, ConstNpc.IGNORE_MENU, "Đã đạt giới hạn sức mạnh tối đa.", "Đóng");
            return;
        }
        if (tier < OpenPowerService.FIRST_KAIO_TIER) {
            this.createOtherMenu(player, ConstNpc.IGNORE_MENU,
                    "Hãy gặp Quốc Vương để nâng giới hạn ở bậc này.", "Đóng");
            return;
        }
        String description = OpenPowerService.gI().describeUpgrade(target);
        String speed = "Nâng ngay\n" + Util.numberToMoney(OpenPowerService.COST_SPEED_OPEN_LIMIT_POWER) + " vàng";
        if (target == player) {
            this.createOtherMenu(player, ConstNpc.OPEN_POWER_MYSEFT, description,
                    "Nâng\ngiới hạn\nsức mạnh", speed, "Đóng");
        } else {
            this.createOtherMenu(player, ConstNpc.OPEN_POWER_PET, description, speed, "Đóng");
        }
    }

    private void confirmUpgrade(Player player, Player target, int select) {
        player.idMark.setIndexMenu(ConstNpc.IGNORE_MENU);
        if (target == null) {
            Service.gI().sendThongBao(player, "Bạn chưa có đệ tử.");
            return;
        }
        int firstTier = OpenPowerService.FIRST_KAIO_TIER;
        if (target == player && select == 0) {
            OpenPowerService.gI().openPowerBasic(player, firstTier, NPoint.MAX_LIMIT);
        } else if ((target == player && select == 1) || (target != player && select == 0)) {
            OpenPowerService.gI().openPowerSpeed(player, target, firstTier, NPoint.MAX_LIMIT);
        }
    }

    private void handleAutoTrainingMenu(Player player) {
        if (player.dangKyTapTuDong) {
            player.dangKyTapTuDong = false;
            NpcService.gI().createTutorial(player, tempId, avartar, "Con đã hủy thành công đăng ký tập tự động\nTừ giờ con muốn tập Offline hãy tự đến đây trước");
        } else {
            showAutoTrainingRegistrationMenu(player);
        }
    }

    private void showAutoTrainingRegistrationMenu(Player player) {
        String message = String.format("Đăng ký để mỗi khi Offline quá 30 phút, con sẽ được tự động luyện tập với tốc độ %s sức mạnh mỗi phút",
                TrainingService.gI().getTnsmMoiPhut(player));
        this.createOtherMenu(player, 2001, message, "Hướng\ndẫn\nthêm", "Đồng ý\n1 vàng\nmỗi lần", "Không\nđồng ý");
    }

    private void handleAutoTrainingRegistration(Player player, int select) {
        switch (select) {
            case 0 ->
                NpcService.gI().createTutorial(player, tempId, avartar, ConstNpc.TAP_TU_DONG);
            case 1 -> {
                player.mapIdDangTapTuDong = mapId;
                player.dangKyTapTuDong = true;
                NpcService.gI().createTutorial(player, tempId, avartar, "Từ giờ, quá 30 phút Offline con sẽ được tự động luyện tập");
            }
        }
    }
}
