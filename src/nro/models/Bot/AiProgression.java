package nro.models.Bot;

import nro.models.boss.Boss;
import nro.models.boss.BossID;
import nro.models.boss.Boss_Manager.BossManager;
import nro.models.boss.Boss_Manager.BrolyManager;
import nro.models.consts.BossStatus;
import nro.models.consts.ConstMob;
import nro.models.consts.ConstNpc;
import nro.models.consts.ConstPlayer;
import nro.models.consts.ConstTask;
import nro.models.item.Item;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.map.service.NpcManager;
import nro.models.mob.Mob;
import nro.models.network.Message;
import nro.models.npc.Npc;
import nro.models.player.NPoint;
import nro.models.player.Player;
import nro.models.player_system.Template.ItemTemplate;
import nro.models.server.Manager;
import nro.models.services.InventoryService;
import nro.models.services.ItemService;
import nro.models.services.Service;
import nro.models.services.TaskService;
import nro.models.services_func.UseItem;
import nro.models.shop.ItemShop;
import nro.models.shop.ShopService;
import nro.models.skill.Skill;
import nro.models.task.SideTask;
import nro.models.task.SubTaskMain;
import nro.models.task.TaskMain;
import nro.models.utils.SkillUtil;
import nro.models.utils.Util;

final class AiProgression {

    private static final int NPC_RANGE = 48;
    private static final int[] MENTOR_MAPS = {5, 13, 20};
    private static final int[] MOTHER_MOB_MAPS = {2, 9, 16};
    private static final int[] SEVEN_STAR_MOBS = {ConstMob.PHI_LONG_ME, ConstMob.QUY_BAY_ME, ConstMob.THAN_LAN_ME};
    private static final int[] FIRST_SKILL_BOOKS = {66, 79, 87};
    private static final int[] FIRST_BLAST_BOOKS = {94, 101, 108};
    private static final int LEARN_SKILL_CONFIRMATION = 671;
    private static final int FAST_STUDY_MENU = 12;
    private static final long MIN_FAST_STUDY_REMAINING_MS = 600_000;
    private static final long FAST_STUDY_COOLDOWN_MS = 3_600_000;
    private static final int MAX_FAST_STUDY_GEMS = 20;
    private static final int ANY_MAP = -1;
    private static final int STARTER_RADAR = 12;

    private long nextFastStudyAt;

    String main(Player actor, AiCombat combat) {
        if (!canAct(actor)) {
            return null;
        }
        TaskMain quest = actor.playerTask.taskMain;
        if (quest == null || quest.index < 0 || quest.index >= quest.subTasks.size()) {
            return null;
        }
        SubTaskMain stage = quest.subTasks.get(quest.index);
        int action = TaskService.gI().getIdTask(actor);
        int race = actor.gender;
        int home = 21 + race;
        int village = race * 7;
        int mentorMap = MENTOR_MAPS[race];
        String activity = switch (action) {
            case ConstTask.TASK_0_0 -> tutorialMovement(actor, combat);
            case ConstTask.TASK_0_1, ConstTask.TASK_12_0 -> enter(actor, combat, home);
            case ConstTask.TASK_0_3 -> takeRadar(actor, combat, home);
            case ConstTask.TASK_0_4 -> harvestPeas(actor, combat, home);
            case ConstTask.TASK_1_0 -> farm(actor, combat, village, ConstMob.MOC_NHAN);
            case ConstTask.TASK_2_0 -> collect(actor, combat, village + 1, 73,
                    ConstMob.KHUNG_LONG + race);
            case ConstTask.TASK_3_0, ConstTask.TASK_27_0 -> trainStats(actor, true) ? "Luyện chỉ số" : null;
            case ConstTask.TASK_3_1 -> collect(actor, combat, 42 + race, 78, -1);
            case ConstTask.TASK_4_0, ConstTask.TASK_5_1, ConstTask.TASK_6_1 ->
                farm(actor, combat, MOTHER_MOB_MAPS[0], ConstMob.KHUNG_LONG_ME);
            case ConstTask.TASK_4_1, ConstTask.TASK_5_0, ConstTask.TASK_6_2 ->
                farm(actor, combat, MOTHER_MOB_MAPS[1], ConstMob.LON_LOI_ME);
            case ConstTask.TASK_4_2, ConstTask.TASK_5_2, ConstTask.TASK_6_0 ->
                farm(actor, combat, MOTHER_MOB_MAPS[2], ConstMob.QUY_DAT_ME);
            case ConstTask.TASK_7_0, ConstTask.TASK_8_0, ConstTask.TASK_10_0,
                    ConstTask.TASK_11_0, ConstTask.TASK_11_1, ConstTask.TASK_11_2,
                    ConstTask.TASK_20_0, ConstTask.TASK_21_0 -> checkPower(actor, action);
            case ConstTask.TASK_7_1 -> farm(actor, combat, stage.mapId, ConstMob.THAN_LAN_BAY + race);
            case ConstTask.TASK_8_1 -> farm(actor, combat, ANY_MAP, SEVEN_STAR_MOBS[race]);
            case ConstTask.TASK_9_0 -> enter(actor, combat, mentorMap);
            case ConstTask.TASK_10_1 -> farm(actor, combat, mentorMap, ConstMob.OC_MUON_HON + race);
            case ConstTask.TASK_11_3 -> talk(actor, combat, mentorMap, ConstNpc.QUY_LAO_KAME + race);
            case ConstTask.TASK_13_0 -> actor.clan == null || actor.clan.members.size() < 2 ? null
                    : talk(actor, combat, mentorMap, ConstNpc.QUY_LAO_KAME + race);
            case ConstTask.TASK_14_0, ConstTask.TASK_14_1, ConstTask.TASK_14_2 ->
                actor.clan == null ? null : farm(actor, combat, stage.mapId, ConstMob.HEO_RUNG + quest.index);
            case ConstTask.TASK_15_0, ConstTask.TASK_15_1, ConstTask.TASK_15_2 ->
                actor.clan == null ? null : farm(actor, combat, stage.mapId, ConstMob.BULON + quest.index);
            case ConstTask.TASK_16_0, ConstTask.TASK_16_1, ConstTask.TASK_16_2 ->
                farm(actor, combat, stage.mapId, ConstMob.TAMBOURINE + quest.index);
            case ConstTask.TASK_17_0 -> enter(actor, combat, 19);
            case ConstTask.TASK_18_0, ConstTask.TASK_18_1, ConstTask.TASK_18_2,
                    ConstTask.TASK_18_3, ConstTask.TASK_18_4 ->
                farm(actor, combat, stage.mapId, ConstMob.NAPPA + quest.index);
            case ConstTask.TASK_18_5, ConstTask.TASK_19_3, ConstTask.TASK_20_6, ConstTask.TASK_21_4 ->
                talk(actor, combat, 5, ConstNpc.QUY_LAO_KAME);
            case ConstTask.TASK_22_4 -> farm(actor, combat, stage.mapId, ConstMob.XEN_CON_CAP_1);
            case ConstTask.TASK_23_0 -> enter(actor, combat, 93);
            case ConstTask.TASK_23_3 -> farm(actor, combat, stage.mapId, ConstMob.XEN_CON_CAP_3);
            case ConstTask.TASK_24_0 -> enter(actor, combat, 104);
            case ConstTask.TASK_25_0 -> enter(actor, combat, 97);
            case ConstTask.TASK_25_4 -> farm(actor, combat, stage.mapId, ConstMob.XEN_CON_CAP_5);
            case ConstTask.TASK_26_0 -> enter(actor, combat, 100);
            case ConstTask.TASK_26_4 -> farm(actor, combat, stage.mapId, ConstMob.XEN_CON_CAP_8);
            case ConstTask.TASK_27_1 -> collect(actor, combat, ANY_MAP, 380, ConstMob.XEN_CON_CAP_1);
            case ConstTask.TASK_27_2 -> enter(actor, combat, 103);
            default -> otherMainAction(actor, combat, action, stage);
        };
        return activity == null ? null : "Nhiệm vụ chính · " + stage.name + " · " + activity;
    }

    String daily(Player actor, AiCombat combat) {
        if (!canAct(actor) || actor.playerTask.sideTask == null || actor.nPoint.power < 200_000L) {
            return null;
        }
        SideTask side = actor.playerTask.sideTask;
        if (side.template == null || side.isDone()) {
            if (side.template == null) {
                side.renew();
                if (side.leftTask <= 0 || Manager.SIDE_TASKS_TEMPLATE.isEmpty()) {
                    return null;
                }
            } else if (InventoryService.gI().getCountEmptyBag(actor) <= 1) {
                return null;
            }
            int destination = actor.zone.map.mapId == 84 ? 84 : 47;
            Npc npc = NpcManager.getByIdAndMap(ConstNpc.BO_MONG, destination);
            if (npc == null) {
                return null;
            }
            if (!near(actor, npc)) {
                return approach(actor, combat, npc);
            }
            if (!npc.canOpenNpc(actor)) {
                return null;
            }
            if (side.template == null) {
                TaskService.gI().changeSideTask(actor, ConstTask.EASY);
                return "Nhận nhiệm vụ hằng ngày từ Bò Mộng";
            }
            TaskService.gI().paySideTask(actor);
            return "Trả nhiệm vụ hằng ngày cho Bò Mộng";
        }

        int id = side.template.id;
        String activity = dailyObjective(actor, combat, id);
        return activity == null ? null : "Nhiệm vụ hằng ngày · " + side.getName() + " · " + activity;
    }

    boolean clanHunt(Player actor, AiCombat combat, int taskTemplateId) {
        return canAct(actor) && dailyObjective(actor, combat, taskTemplateId) != null;
    }

    private String dailyObjective(Player actor, AiCombat combat, int id) {
        if (id == 58) {
            for (var drop : actor.zone.getItemMapsForPlayer(actor)) {
                if (drop.itemTemplate.type == 9 && (drop.playerId == actor.id || drop.playerId == -1)
                        && combat.pickUp(drop.itemTemplate.id)) {
                    return "Nhặt vàng";
                }
            }
            return null;
        }
        int mob = sideMob(id);
        return mob < 0 ? null : farm(actor, combat, ANY_MAP, mob);
    }

    String train(Player actor, AiCombat combat) {
        if (!canAct(actor)) {
            return null;
        }
        if (actor.LearnSkill.Time > 0) {
            if (finishStudy(actor)) {
                return "Học xong kỹ năng";
            }
            String activity = rushStudy(actor);
            if (activity != null) {
                return activity;
            }
        } else {
            String activity = useBook(actor);
            if (activity != null) {
                return activity;
            }
            if (actor.nPoint.power >= 40_000L) {
                activity = startStudy(actor);
                if (activity != null) {
                    return activity;
                }
            }
        }
        return trainStats(actor, false) ? "Dùng tiềm năng luyện chỉ số" : null;
    }

    boolean seekDisciple(Player actor, AiCombat combat) {
        if (!canAct(actor) || actor.pet != null || actor.pvp != null || actor.nPoint.power < 40_000L
                || (long) actor.nPoint.hp * 2 < actor.nPoint.hpMax) {
            return false;
        }
        for (Boss boss : BrolyManager.gI().getBosses()) {
            Zone zone = boss.zone;
            if (boss.id != BossID.SUPER_BROLY || boss.bossStatus != BossStatus.ACTIVE || boss.isDie()
                    || zone == null || zone.map != actor.zone.map || boss.nPoint == null
                    || actor.nPoint.hpMax < Math.max(1L, (long) boss.nPoint.dame * 3)
                    || actor.nPoint.dame < Math.max(1, boss.nPoint.hpMax / 2_000)) {
                continue;
            }
            if (zone == actor.zone) {
                return combat.attack(boss);
            }
            if (!zone.isFullPlayer() && Util.canDoWithTime(actor.idMark.getLastTimeChangeZone(), 5000)) {
                ChangeMapService.gI().changeZone(actor, zone.zoneId);
                return actor.zone == zone;
            }
        }
        return false;
    }

    private String otherMainAction(Player actor, AiCombat combat, int action, SubTaskMain stage) {
        int boss = switch (action) {
            case ConstTask.TASK_19_0 -> BossID.KUKU;
            case ConstTask.TASK_19_1 -> BossID.MAP_DAU_DINH;
            case ConstTask.TASK_19_2 -> BossID.RAMBO;
            case ConstTask.TASK_20_1 -> BossID.SO_4;
            case ConstTask.TASK_20_2 -> BossID.SO_3;
            case ConstTask.TASK_20_3 -> BossID.SO_2;
            case ConstTask.TASK_20_4 -> BossID.SO_1;
            case ConstTask.TASK_20_5 -> BossID.TIEU_DOI_TRUONG;
            case ConstTask.TASK_21_1, ConstTask.TASK_21_2, ConstTask.TASK_21_3 -> BossID.FIDE;
            case ConstTask.TASK_23_1 -> BossID.ANDROID_19;
            case ConstTask.TASK_23_2 -> BossID.DR_KORE;
            case ConstTask.TASK_24_1 -> BossID.ANDROID_15;
            case ConstTask.TASK_24_2 -> BossID.ANDROID_14;
            case ConstTask.TASK_24_3 -> BossID.ANDROID_13;
            case ConstTask.TASK_25_1 -> BossID.POC;
            case ConstTask.TASK_25_2 -> BossID.PIC;
            case ConstTask.TASK_25_3 -> BossID.KING_KONG;
            case ConstTask.TASK_26_1, ConstTask.TASK_26_2, ConstTask.TASK_26_3 -> BossID.XEN_BO_HUNG;
            case ConstTask.TASK_27_4 -> BossID.SIEU_BO_HUNG;
            default -> 0;
        };
        if (boss != 0) {
            return hunt(actor, combat, boss);
        }
        return stage.npcId >= 0 ? talk(actor, combat, stage.mapId, stage.npcId) : null;
    }

    private String tutorialMovement(Player actor, AiCombat combat) {
        int map = 39 + actor.gender;
        if (actor.zone.map.mapId != map) {
            return combat.travelTo(map) ? "Đến vách núi hướng dẫn" : null;
        }
        if (actor.location.x >= 635) {
            TaskService.gI().checkDoneTaskGoToMap(actor, actor.zone);
            return "Đến mũi tên chỉ dẫn";
        }
        return combat.moveTo(679, actor.zone.map.findGroundY(679, 384), 22)
                ? "Đi tới mũi tên chỉ dẫn" : null;
    }

    private String enter(Player actor, AiCombat combat, int destination) {
        if (actor.zone.map.mapId != destination) {
            return combat.travelTo(destination) ? "Đi đường" : null;
        }
        int before = TaskService.gI().getIdTask(actor);
        TaskService.gI().checkDoneTaskGoToMap(actor, actor.zone);
        return TaskService.gI().getIdTask(actor) != before ? "Đến nơi" : null;
    }

    private String takeRadar(Player actor, AiCombat combat, int home) {
        Npc chest = NpcManager.getByIdAndMap(ConstNpc.RUONG_DO, home);
        if (chest == null || !near(actor, chest)) {
            return approach(actor, combat, chest);
        }
        chest.openBaseMenu(actor);
        for (int index = 0; index < actor.inventory.itemsBox.size(); index++) {
            Item item = actor.inventory.itemsBox.get(index);
            if (item != null && item.isNotNullItem() && item.template.id == STARTER_RADAR) {
                int quantity = item.quantity;
                InventoryService.gI().itemBoxToBodyOrBag(actor, index);
                if (actor.inventory.itemsBox.get(index) != item || item.quantity != quantity) {
                    TaskService.gI().checkDoneTaskGetItemBox(actor);
                    return "Lấy rađa trong rương";
                }
                return null;
            }
        }
        return null;
    }

    private String harvestPeas(Player actor, AiCombat combat, int home) {
        Npc tree = NpcManager.getByIdAndMap(ConstNpc.DAU_THAN, home);
        if (tree == null || !near(actor, tree)) {
            return approach(actor, combat, tree);
        }
        int before = TaskService.gI().getIdTask(actor);
        tree.openBaseMenu(actor);
        int menu = actor.idMark.getIndexMenu();
        if (menu == ConstNpc.MAGIC_TREE_NON_UPGRADE_LEFT_PEA
                || menu == ConstNpc.MAGIC_TREE_NON_UPGRADE_FULL_PEA) {
            tree.confirmMenu(actor, 0);
        }
        return TaskService.gI().getIdTask(actor) != before ? "Thu hoạch đậu thần" : null;
    }

    private String checkPower(Player actor, int before) {
        TaskService.gI().checkDoneTaskPower(actor, actor.nPoint.power);
        return TaskService.gI().getIdTask(actor) == before ? null : "Đạt mốc sức mạnh";
    }

    private String talk(Player actor, AiCombat combat, int mapId, int npcId) {
        Npc npc = findNpc(actor, mapId, npcId);
        if (npc == null || !near(actor, npc)) {
            return approach(actor, combat, npc);
        }
        int before = TaskService.gI().getIdTask(actor);
        npc.openBaseMenu(actor);
        return TaskService.gI().getIdTask(actor) != before ? "Nói chuyện và báo cáo" : null;
    }

    private Npc findNpc(Player actor, int mapId, int npcId) {
        if (mapId >= 0) {
            return NpcManager.getByIdAndMap(npcId, mapId);
        }
        Npc local = NpcManager.getByIdAndMap(npcId, actor.zone.map.mapId);
        if (local != null) {
            return local;
        }
        for (Npc npc : Manager.NPCS) {
            if (npc.tempId == npcId && npc.mapId >= 0) {
                return npc;
            }
        }
        return null;
    }

    private String approach(Player actor, AiCombat combat, Npc npc) {
        if (npc == null) {
            return null;
        }
        if (actor.zone.map.mapId != npc.mapId) {
            return combat.travelTo(npc.mapId) ? "Đi đến NPC" : null;
        }
        return combat.moveTo(npc.cx, npc.cy, NPC_RANGE) ? "Tiến đến NPC" : null;
    }

    private boolean near(Player actor, Npc npc) {
        return actor.zone.map.mapId == npc.mapId
                && Util.getDistance(actor.location.x, actor.location.y, npc.cx, npc.cy) <= NPC_RANGE;
    }

    private String collect(Player actor, AiCombat combat, int mapId, int itemId, int mobId) {
        if (mapId >= 0 && actor.zone.map.mapId != mapId) {
            return combat.travelTo(mapId) ? "Đi đến chỗ vật phẩm" : null;
        }
        if (combat.pickUp(itemId)) {
            return "Nhặt vật phẩm nhiệm vụ";
        }
        return mobId < 0 ? null : farm(actor, combat, mapId, mobId);
    }

    private String farm(Player actor, AiCombat combat, int mapId, int mobId) {
        if (mapId < 0) {
            mapId = mobMap(actor, mobId);
        }
        if (mapId < 0) {
            return null;
        }
        if (actor.zone.map.mapId != mapId) {
            return combat.travelTo(mapId) ? "Đi tìm quái" : null;
        }
        return combat.farm(mobId) ? "Đánh quái" : null;
    }

    private int mobMap(Player actor, int templateId) {
        if (hasMob(actor.zone, templateId)) {
            return actor.zone.map.mapId;
        }
        int otherPlanet = ANY_MAP;
        for (Map map : Manager.MAPS) {
            if (map.zones.isEmpty() || MapService.gI().isMapPhoBan(map.mapId)
                    || !hasMob(map.zones.get(0), templateId)) {
                continue;
            }
            if (map.planetId == actor.zone.map.planetId) {
                return map.mapId;
            }
            if (otherPlanet == ANY_MAP) {
                otherPlanet = map.mapId;
            }
        }
        return otherPlanet;
    }

    private boolean hasMob(Zone zone, int templateId) {
        for (Mob mob : zone.mobs) {
            if (mob != null && mob.tempId == templateId) {
                return true;
            }
        }
        return false;
    }

    private String hunt(Player actor, AiCombat combat, int bossId) {
        if (combat.attackBoss(bossId)) {
            return "Đánh boss";
        }
        for (Boss boss : BossManager.gI().getBosses()) {
            Zone zone = boss.zone;
            if (boss.id != bossId || zone == null || boss.isDie()) {
                continue;
            }
            if (zone.map.mapId != actor.zone.map.mapId && combat.travelTo(zone.map.mapId)) {
                return "Đi tìm boss";
            }
            if (zone.map == actor.zone.map && zone != actor.zone && !zone.isFullPlayer()
                    && Util.canDoWithTime(actor.idMark.getLastTimeChangeZone(), 5000)) {
                ChangeMapService.gI().changeZone(actor, zone.zoneId);
                return actor.zone == zone ? "Đổi khu tìm boss" : null;
            }
        }
        return null;
    }

    private int sideMob(int id) {
        if (id < 0 || id >= 58) {
            return -1;
        }
        if (id < 12) {
            return ConstMob.KHUNG_LONG + id;
        }
        if (id < 15) {
            return ConstMob.HEO_RUNG + id - 12;
        }
        if (id < 18) {
            return ConstMob.OC_MUON_HON + id - 15;
        }
        if (id < 21) {
            return ConstMob.KHONG_TAC + id - 18;
        }
        if (id < 24) {
            return ConstMob.HEO_RUNG_ME + id - 21;
        }
        if (id < 27) {
            return ConstMob.TAMBOURINE + id - 24;
        }
        return ConstMob.NAPPA + id - 27;
    }

    private boolean trainStats(Player actor, boolean forQuest) {
        NPoint points = actor.nPoint;
        // Keep a reserve so repeated small stat purchases do not consume the next study fee.
        if (!forQuest && points.tiemNang < Math.max(5_000L, points.power / 5)) {
            return false;
        }
        synchronized (points) {
            long potential = points.tiemNang;
            if (!forQuest && points.hpg < points.dameg * 8L) {
                points.increasePoint((byte) 0, (short) 1, null);
            }
            if (!forQuest && potential == points.tiemNang && points.mpg < points.dameg * 6L) {
                points.increasePoint((byte) 1, (short) 1, null);
            }
            if (!forQuest && potential == points.tiemNang && points.defg < points.dameg / 50
                    && points.defg < points.getDefLimit()) {
                points.increasePoint((byte) 3, (short) 1, null);
            }
            if (!forQuest && potential == points.tiemNang && points.critg < points.dameg / 250
                    && points.critg < points.getCritLimit()) {
                points.increasePoint((byte) 4, (short) 1, null);
            }
            if (potential == points.tiemNang) {
                points.increasePoint((byte) 2, (short) 1, null);
            }
            if (forQuest && TaskService.gI().getIdTask(actor) == ConstTask.TASK_3_0
                    && potential == points.tiemNang) {
                points.increasePoint((byte) 0, (short) 1, null);
            }
            return points.tiemNang != potential;
        }
    }

    private String useBook(Player actor) {
        var bag = actor.inventory.itemsBag;
        for (int i = 0; i < Math.min(bag.size(), Byte.MAX_VALUE + 1); i++) {
            Item book = bag.get(i);
            if (book == null || !book.isNotNullItem() || book.template.type != 7) {
                continue;
            }
            var definition = nextSkill(actor, book.template);
            if (definition == null) {
                continue;
            }
            String name = book.template.name;
            Message action = new Message((byte) -43, new byte[]{3, 1, (byte) i});
            try {
                UseItem.gI().doItem(actor, action);
            } finally {
                action.cleanup();
            }
            Skill learned = actor.playerSkill.getSkillbyId(definition.template.id);
            if (learned != null && learned.point == definition.point) {
                return "Đọc " + name;
            }
        }
        return null;
    }

    private String startStudy(Player actor) {
        Npc mentor = nearbyMentor(actor);
        if (mentor == null) {
            return null;
        }
        ItemShop book = chooseStudy(actor);
        Npc cat = NpcManager.getByIdAndMap(ConstNpc.CON_MEO, -1);
        if (book == null || cat == null || !mentor.canOpenNpc(actor)) {
            return null;
        }
        ShopService.gI().opendShop(actor, "QUY_LAO", false);
        var shop = actor.idMark.getShopOpen();
        if (shop == null || !"QUY_LAO".equals(shop.tagName) || shop.getItemShop(book.temp.id) == null) {
            return null;
        }
        actor.idMark.setIndexMenu(ConstNpc.IGNORE_MENU);
        ShopService.gI().buyItem(actor, book.temp.id);
        if (actor.idMark.getIndexMenu() != LEARN_SKILL_CONFIRMATION || actor.LearnSkill.ItemTemplateSkillId != book.temp.id) {
            return null;
        }
        synchronized (actor.nPoint) {
            cat.confirmMenu(actor, 0);
        }
        return actor.LearnSkill.Time > 0 ? "Bắt đầu học " + book.temp.name : null;
    }

    private String rushStudy(Player actor) {
        long now = System.currentTimeMillis();
        long remaining = actor.LearnSkill.Time - now;
        if (now < nextFastStudyAt || remaining < MIN_FAST_STUDY_REMAINING_MS || actor.pvp != null
                || actor.canReward || actor.LearnSkill.Potential < 0 || !withinRushBudget(actor, remaining)) {
            return null;
        }
        Npc mentor = nearbyMentor(actor);
        ItemTemplate book = studyBook(actor);
        if (mentor == null || book == null || actor.BoughtSkill.contains((int) book.id)
                || !isCombatStudy(actor, SkillUtil.getTempSkillSkillByItemID(book.id))) {
            return null;
        }
        Skill next = nextSkill(actor, book);
        if (next == null || actor.playerSkill.getSkillbyId(next.template.id) == null) {
            return null;
        }
        Skill fromMentor = SkillUtil.createSkill(next.template.id, next.point);
        if (fromMentor == null || fromMentor.point != next.point || fromMentor.skillId != next.skillId) {
            return null;
        }
        actor.idMark.setIndexMenu(ConstNpc.IGNORE_MENU);
        mentor.openBaseMenu(actor);
        if (!actor.idMark.isBaseMenu()) {
            return null;
        }
        if (actor.gender == ConstPlayer.TRAI_DAT) {
            mentor.confirmMenu(actor, 0); // Quy Lão opens a conversation before showing the study menu.
            if (actor.idMark.getIndexMenu() != 0) {
                return null;
            }
        }
        mentor.confirmMenu(actor, 1);
        if (actor.idMark.getIndexMenu() != FAST_STUDY_MENU) {
            return null;
        }
        remaining = actor.LearnSkill.Time - System.currentTimeMillis();
        if (remaining < MIN_FAST_STUDY_REMAINING_MS || !withinRushBudget(actor, remaining)) {
            return null;
        }
        int before = actor.inventory.gem;
        mentor.confirmMenu(actor, 0);
        if (actor.inventory.gem >= before) {
            return null;
        }
        nextFastStudyAt = now + FAST_STUDY_COOLDOWN_MS;
        Skill learned = actor.playerSkill.getSkillbyId(next.template.id);
        return learned != null && learned.point == next.point ? "Học cấp tốc " + book.name : null;
    }

    private boolean withinRushBudget(Player actor, long remaining) {
        // Preview the same ten-minute bands used by the racial mentors. The NPC charges the actual price.
        long bands = remaining / 600_000;
        long quotedGems = 5 + (bands >= 2 ? bands : 0);
        // Use at most a fifth of what remains above the shared reserve.
        return quotedGems <= MAX_FAST_STUDY_GEMS && AiBudget.canSpendGems(actor, quotedGems * 5);
    }

    private Npc nearbyMentor(Player actor) {
        int map = MENTOR_MAPS[actor.gender];
        if (actor.zone.map.mapId != map) {
            return null;
        }
        Npc mentor = NpcManager.getByIdAndMap(ConstNpc.QUY_LAO_KAME + actor.gender, map);
        return mentor != null && near(actor, mentor) ? mentor : null;
    }

    private ItemShop chooseStudy(Player actor) {
        for (var shop : Manager.SHOPS) {
            if (!"QUY_LAO".equals(shop.tagName)) {
                continue;
            }
            ItemShop chosen = null;
            long lowest = Long.MAX_VALUE;
            for (var tab : shop.tabShops) {
                for (ItemShop book : tab.itemShops) {
                    var template = book.temp;
                    var skillId = SkillUtil.getTempSkillSkillByItemID(template.id);
                    if (!isCombatStudy(actor, skillId) || actor.BoughtSkill.contains((int) template.id)) {
                        continue;
                    }
                    Skill definition = nextSkill(actor, template);
                    if (definition == null || definition.getPowerRequire() < 0) {
                        continue;
                    }
                    long cost = definition.getPowerRequire();
                    if (cost <= actor.nPoint.tiemNang && cost < lowest) {
                        lowest = cost;
                        chosen = book;
                    }
                }
            }
            return chosen;
        }
        return null;
    }

    private boolean isCombatStudy(Player actor, byte skillId) {
        return skillId == SkillUtil.getTempSkillSkillByItemID(FIRST_SKILL_BOOKS[actor.gender])
                || skillId == SkillUtil.getTempSkillSkillByItemID(FIRST_BLAST_BOOKS[actor.gender]);
    }

    private ItemTemplate studyBook(Player actor) {
        int itemId = actor.LearnSkill.ItemTemplateSkillId;
        return itemId < 0 || itemId >= Manager.ITEM_TEMPLATES.size() ? null : ItemService.gI().getTemplate(itemId);
    }

    private boolean finishStudy(Player actor) {
        var study = actor.LearnSkill;
        if (study.Time <= 0 || study.Time > System.currentTimeMillis() || study.Potential < 0) {
            return false;
        }
        var template = studyBook(actor);
        var skill = template == null ? null : nextSkill(actor, template);
        if (skill == null || actor.BoughtSkill.contains((int) study.ItemTemplateSkillId)) {
            // A previously paid lesson can become obsolete if a human/admin has since changed the skill.
            Skill known = template == null ? null : SkillUtil.getSkillByItemID(actor, template.id);
            if (template == null || actor.BoughtSkill.contains((int) study.ItemTemplateSkillId)
                    || known != null && known.point >= bookLevel(template)) {
                study.Time = -1;
            }
            return false;
        }
        Skill learned = new Skill(skill);
        SkillUtil.setSkill(actor, learned);
        actor.BoughtSkill.add((int) study.ItemTemplateSkillId);
        study.Time = -1;
        Service.gI().point(actor);
        return true;
    }

    static Skill nextSkill(Player actor, ItemTemplate template) {
        if (template.type != 7 || (template.gender != actor.gender && template.gender != 3)
                || template.name == null || template.name.isEmpty()) {
            return null;
        }
        int level = bookLevel(template);
        byte skillId = SkillUtil.getTempSkillSkillByItemID(template.id);
        Skill definition = level < 1 || level > 7 || skillId < 0 ? null : SkillUtil.findSkillLevel(skillId, level);
        if (definition == null || actor.nPoint.power < Math.max(template.strRequire, definition.getEditedPowerRequire())) {
            return null;
        }
        Skill current = actor.playerSkill.getSkillbyId(skillId);
        return level == (current == null ? 0 : current.point) + 1 ? definition : null;
    }

    private static int bookLevel(ItemTemplate template) {
        return template.name == null || template.name.isEmpty() ? -1
                : template.name.charAt(template.name.length() - 1) - '0';
    }

    private boolean canAct(Player actor) {
        return actor.isPl() && actor.gender >= 0 && actor.gender < MENTOR_MAPS.length
                && !actor.beforeDispose && actor.zone != null && actor.location != null && !actor.isDie()
                && actor.playerTask != null && actor.playerSkill != null && actor.nPoint != null
                && actor.inventory != null && actor.idMark != null;
    }
}
