package nro.models.boss.Boss_Manager;

import nro.models.boss.Android.Android13;
import nro.models.boss.Android.Android14;
import nro.models.boss.Android.Android15;
import nro.models.boss.Android.Android19;
import nro.models.boss.Android.DrKore;
import nro.models.boss.Android.KingKong;
import nro.models.boss.Android.Pic;
import nro.models.boss.Android.Poc;
import nro.models.boss.AdminBossCatalog;
import nro.models.boss.Black_Goku.BlackGoku;
import nro.models.boss.Boss;
import nro.models.boss.BossID;
import nro.models.boss.Boss_mini.AnTrom;
import nro.models.boss.Boss_mini.Odo;
import nro.models.boss.Boss_mini.RongNhi;
import nro.models.boss.Boss_mini.SoiHecQuyn;
import nro.models.boss.Boss_mini.Virut;
import nro.models.boss.Broly.Broly;
import nro.models.boss.Cell.SieuBoHung;
import nro.models.boss.Cell.XENCON1;
import nro.models.boss.Cell.XENCON2;
import nro.models.boss.Cell.XENCON3;
import nro.models.boss.Cell.XENCON4;
import nro.models.boss.Cell.XENCON5;
import nro.models.boss.Cell.XENCON6;
import nro.models.boss.Cell.XENCON7;
import nro.models.boss.Cell.XenBoHung;
import nro.models.boss.Cold.Cooler;
import nro.models.boss.trai_dat.BIDO;
import nro.models.boss.trai_dat.BOJACK;
import nro.models.boss.trai_dat.BUJIN;
import nro.models.boss.trai_dat.KOGU;
import nro.models.boss.trai_dat.SUPER_BOJACK;
import nro.models.boss.trai_dat.ZANGYA;
import nro.models.boss.Frieza.Fide;
import nro.models.boss.Golden_fireza.DeathBeam1;
import nro.models.boss.Golden_fireza.DeathBeam2;
import nro.models.boss.Golden_fireza.DeathBeam3;
import nro.models.boss.Golden_fireza.DeathBeam4;
import nro.models.boss.Golden_fireza.DeathBeam5;
import nro.models.boss.Golden_fireza.GoldenFrieza;
import nro.models.boss.MajinBuu_12h.BuiBui;
import nro.models.boss.MajinBuu_12h.BuiBui2;
import nro.models.boss.MajinBuu_12h.Cadic;
import nro.models.boss.MajinBuu_12h.Drabura;
import nro.models.boss.MajinBuu_12h.Drabura2;
import nro.models.boss.MajinBuu_12h.Drabura3;
import nro.models.boss.MajinBuu_12h.Goku;
import nro.models.boss.MajinBuu_12h.Mabu;
import nro.models.boss.MajinBuu_12h.Yacon;
import nro.models.boss.MajinBuu_14h.Mabu2H;
import nro.models.boss.MajinBuu_14h.SuperBu;
import nro.models.boss.tieu_doi_sat_thu_namek.SO1_NM;
import nro.models.boss.tieu_doi_sat_thu_namek.SO2_NM;
import nro.models.boss.tieu_doi_sat_thu_namek.SO3_NM;
import nro.models.boss.tieu_doi_sat_thu_namek.SO4_NM;
import nro.models.boss.tieu_doi_sat_thu_namek.TDT_NM;
import nro.models.boss.Nappa.Kuku;
import nro.models.boss.Nappa.MapDauDinh;
import nro.models.boss.Nappa.Rambo;
import nro.models.boss.tieu_doi_sat_thu.SO1;
import nro.models.boss.tieu_doi_sat_thu.SO2;
import nro.models.boss.tieu_doi_sat_thu.SO3;
import nro.models.boss.tieu_doi_sat_thu.SO4;
import nro.models.boss.tieu_doi_sat_thu.TDT;
import nro.models.boss.Tau_PayPay.TaoPaiPai;
import nro.models.boss.yardrat.CHIENBINH0;
import nro.models.boss.yardrat.CHIENBINH1;
import nro.models.boss.yardrat.CHIENBINH2;
import nro.models.boss.yardrat.CHIENBINH3;
import nro.models.boss.yardrat.CHIENBINH4;
import nro.models.boss.yardrat.CHIENBINH5;
import nro.models.boss.yardrat.DOITRUONG5;
import nro.models.boss.yardrat.TANBINH0;
import nro.models.boss.yardrat.TANBINH1;
import nro.models.boss.yardrat.TANBINH2;
import nro.models.boss.yardrat.TANBINH3;
import nro.models.boss.yardrat.TANBINH4;
import nro.models.boss.yardrat.TANBINH5;
import nro.models.boss.yardrat.TAPSU0;
import nro.models.boss.yardrat.TAPSU1;
import nro.models.boss.yardrat.TAPSU2;
import nro.models.boss.yardrat.TAPSU3;
import nro.models.boss.yardrat.TAPSU4;
import nro.models.boss.event.Halloween.BiMa;
import nro.models.boss.event.Halloween.Doi;
import nro.models.boss.event.Halloween.MaTroi;
import nro.models.boss.event_hung_vuong.SonTinh;
import nro.models.boss.event_hung_vuong.ThuyTinh;
import nro.models.boss.event_trung_thu.KhiDot;
import nro.models.boss.event_trung_thu.NguyetThan;
import nro.models.boss.event_trung_thu.NhatThan;
import nro.models.boss.event_tet.LanCon;
import nro.models.boss.event_noel.OngGiaNoel;
import nro.models.player.Player;
import nro.models.network.Message;
import nro.models.map.service.ChangeMapService;
import nro.models.map.service.MapService;
import nro.models.services.Service;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import nro.models.boss.Baby.Baby;
import nro.models.boss.Boss_mini.MatTroi;
import nro.models.boss.cumber.Cumber;
import nro.models.consts.ConstMap;
import nro.models.consts.BossStatus;
import nro.models.map.Map;
import nro.models.map.Zone;
import nro.models.mob_bigboss.GauTuongCuop;
import nro.models.server.ServerManager;
import nro.models.utils.Logger;

public class BossManager implements Runnable {

    private static final int ADMIN_REQUESTS_PER_TICK = 4;
    private static final int ADMIN_REQUEST_WAIT_SECONDS = 8;
    private static final long BOSS_TICK_MS = 1_500L;
    private static final Set<Integer> RESERVED_MAPS = Set.of(ConstMap.DAU_TRUONG, ConstMap.DAI_HOI_VO_THUAT,
            ConstMap.VO_DAI_HAT_MIT, ConstMap.DAI_HOI_VO_THUAT_113, ConstMap.DAI_HOI_VO_THUAT_129,
            ConstMap.VO_DAI_SIEU_CAP, 153);
    private static final ThreadLocal<AdminConstruction> ADMIN_CONSTRUCTION = new ThreadLocal<>();

    private static final BossManager INSTANCE = new BossManager();
    public static byte ratioReward = 10;

    private record AdminBossRequest<T>(Supplier<T> command, AtomicBoolean claimed, CompletableFuture<T> result) {
        private AdminBossRequest(Supplier<T> command) {
            this(command, new AtomicBoolean(), new CompletableFuture<>());
        }

        private void execute() {
            if (claimed.compareAndSet(false, true)) {
                try {
                    result.complete(command.get());
                } catch (RuntimeException failure) {
                    result.completeExceptionally(failure);
                }
            }
        }
    }

    private record AdminSpawnRequest(AdminBossCatalog.Entry boss, Zone zone, int x, int y) {}

    private record AdminConstruction(BossManager owner, List<Boss> members) {
    }

    public record AdminBossWithdrawal(UUID encounterId, long actorId, String name, int mapId, String mapName,
            int zoneId, int x, int y, int hp, int maxHp, int members) {}

    public record AdminBossLive(UUID instanceId, UUID encounterId, long id, String name, int mapId, String mapName,
            int zoneId, int x, int y, int hp, int maxHp) {}

    public record AdminBossLiveChange(AdminBossLive before, AdminBossLive after) {}

    private static final class AdminEncounter {
        private final UUID id = UUID.randomUUID();
        private final Boss root;
        private final Zone zone;
        private final List<Boss> members;
        private final Set<Long> ids;

        private AdminEncounter(Boss root, Zone zone, List<Boss> members, Set<Long> ids) {
            this.root = root;
            this.zone = zone;
            this.members = List.copyOf(members);
            this.ids = Set.copyOf(ids);
        }

        private boolean finished() {
            return this.root.adminSpawnFinished() && this.members.stream()
                    .allMatch(member -> member.zone == null && member.bossStatus == BossStatus.REST);
        }
    }

    private final ArrayBlockingQueue<AdminBossRequest<?>> adminRequests = new ArrayBlockingQueue<>(16);
    private final List<AdminEncounter> adminEncounters = new CopyOnWriteArrayList<>();

    public static BossManager gI() {
        return INSTANCE;
    }

    protected final List<Boss> bosses = new CopyOnWriteArrayList<>();

    public List<Boss> getBosses() {
        return this.bosses;
    }

    public void addBoss(Boss boss) {
        AdminConstruction construction = ADMIN_CONSTRUCTION.get();
        if (construction == null) {
            this.bosses.add(boss);
        } else if (construction.owner() == this) {
            construction.members().add(boss);
        } else {
            throw new IllegalStateException("Boss cần bộ quản lý riêng của sự kiện hoặc phụ bản.");
        }
    }

    public void removeBoss(Boss boss) {
        this.bosses.remove(boss);
    }

    public void loadBoss() {
        this.createBoss(BossID.TIEU_DOI_TRUONG);
        this.createBoss(BossID.TIEU_DOI_TRUONG_NM);
        this.createBoss(BossID.BOJACK);
        this.createBoss(BossID.SUPER_BOJACK);
        this.createBoss(BossID.KING_KONG);
        this.createBoss(BossID.XEN_BO_HUNG, 1);
        this.createBoss(BossID.SIEU_BO_HUNG, 1);
        this.createBoss(BossID.KUKU, 5);
        this.createBoss(BossID.MAP_DAU_DINH, 5);
        this.createBoss(BossID.RAMBO, 5);
        this.createBoss(BossID.FIDE);
        this.createBoss(BossID.ANDROID_14);
        this.createBoss(BossID.DR_KORE);
        this.createBoss(BossID.CUMBER);
        this.createBoss(BossID.COOLER, 1);
        this.createBoss(BossID.BLACK_GOKU, 2);
        this.createBoss(BossID.GOLDEN_FRIEZA, 1);
        this.createBoss(BossID.SOI_HEC_QUYN1, 2);
        this.createBoss(BossID.AN_TROM, 5);
        this.createBoss(BossID.O_DO1, 5);
        this.createBoss(BossID.BABY, 2);
        this.createBoss(BossID.MAT_TROI, 20);

    }

    public void createBoss(int bossID, int total) {
        for (int i = 0; i < total; i++) {
            createBoss(bossID);
        }
    }

    public Boss createBoss(int bossID) {
        try {
            return switch (bossID) {               
                case BossID.BROLY ->
                    new Broly();
                case BossID.TAP_SU_0 ->
                    new TAPSU0();
                case BossID.TAP_SU_1 ->
                    new TAPSU1();
                case BossID.TAP_SU_2 ->
                    new TAPSU2();
                case BossID.TAP_SU_3 ->
                    new TAPSU3();
                case BossID.TAP_SU_4 ->
                    new TAPSU4();
                case BossID.TAN_BINH_5 ->
                    new TANBINH5();
                case BossID.TAN_BINH_0 ->
                    new TANBINH0();
                case BossID.TAN_BINH_1 ->
                    new TANBINH1();
                case BossID.TAN_BINH_2 ->
                    new TANBINH2();
                case BossID.TAN_BINH_3 ->
                    new TANBINH3();
                case BossID.TAN_BINH_4 ->
                    new TANBINH4();
                case BossID.CHIEN_BINH_5 ->
                    new CHIENBINH5();
                case BossID.CHIEN_BINH_0 ->
                    new CHIENBINH0();
                case BossID.CHIEN_BINH_1 ->
                    new CHIENBINH1();
                case BossID.CHIEN_BINH_2 ->
                    new CHIENBINH2();
                case BossID.CHIEN_BINH_3 ->
                    new CHIENBINH3();
                case BossID.CHIEN_BINH_4 ->
                    new CHIENBINH4();
                case BossID.DOI_TRUONG_5 ->
                    new DOITRUONG5();
                case BossID.SO_4 ->
                    new SO4();
                case BossID.SO_3 ->
                    new SO3();
                case BossID.SO_2 ->
                    new SO2();
                case BossID.SO_1 ->
                    new SO1();
                case BossID.TIEU_DOI_TRUONG ->
                    new TDT();
                case BossID.SO_4_NM ->
                    new SO4_NM();
                case BossID.SO_3_NM ->
                    new SO3_NM();
                case BossID.SO_2_NM ->
                    new SO2_NM();
                case BossID.SO_1_NM ->
                    new SO1_NM();
                case BossID.TIEU_DOI_TRUONG_NM ->
                    new TDT_NM();
                case BossID.BUJIN ->
                    new BUJIN();
                case BossID.KOGU ->
                    new KOGU();
                case BossID.ZANGYA ->
                    new ZANGYA();
                case BossID.BIDO ->
                    new BIDO();
                case BossID.BOJACK ->
                    new BOJACK();
                case BossID.SUPER_BOJACK ->
                    new SUPER_BOJACK();
                case BossID.KUKU ->
                    new Kuku();
                case BossID.MAP_DAU_DINH ->
                    new MapDauDinh();
                case BossID.RAMBO ->
                    new Rambo();
                case BossID.TAU_PAY_PAY_DONG_NAM_KARIN ->
                    new TaoPaiPai();
                case BossID.DRABURA ->
                    new Drabura();
                case BossID.BUI_BUI ->
                    new BuiBui();
                case BossID.BUI_BUI_2 ->
                    new BuiBui2();
                case BossID.YA_CON ->
                    new Yacon();
                case BossID.DRABURA_2 ->
                    new Drabura2();
                case BossID.GOKU ->
                    new Goku();
                case BossID.CADIC ->
                    new Cadic();
                case BossID.MABU_12H ->
                    new Mabu();
                case BossID.DRABURA_3 ->
                    new Drabura3();
                case BossID.MABU ->
                    new Mabu2H();
                case BossID.SUPERBU ->
                    new SuperBu();
                case BossID.FIDE ->
                    new Fide();
                case BossID.DR_KORE ->
                    new DrKore();
                case BossID.ANDROID_19 ->
                    new Android19();
                case BossID.ANDROID_13 ->
                    new Android13();
                case BossID.ANDROID_14 ->
                    new Android14();
                case BossID.ANDROID_15 ->
                    new Android15();
                case BossID.PIC ->
                    new Pic();
                case BossID.POC ->
                    new Poc();
                case BossID.KING_KONG ->
                    new KingKong();
                case BossID.XEN_BO_HUNG ->
                    new XenBoHung();
                case BossID.SIEU_BO_HUNG ->
                    new SieuBoHung();
                case BossID.XEN_CON_1 ->
                    new XENCON1();
                case BossID.XEN_CON_2 ->
                    new XENCON2();
                case BossID.XEN_CON_3 ->
                    new XENCON3();
                case BossID.XEN_CON_4 ->
                    new XENCON4();
                case BossID.XEN_CON_5 ->
                    new XENCON5();
                case BossID.XEN_CON_6 ->
                    new XENCON6();
                case BossID.XEN_CON_7 ->
                    new XENCON7();
                case BossID.COOLER ->
                    new Cooler();
                case BossID.KHIDOT ->
                    new KhiDot();
                case BossID.NGUYETTHAN ->
                    new NguyetThan();
                case BossID.NHATTHAN ->
                    new NhatThan();
                case BossID.GOLDEN_FRIEZA ->
                    new GoldenFrieza();
                case BossID.DEATH_BEAM_1 ->
                    new DeathBeam1();
                case BossID.DEATH_BEAM_2 ->
                    new DeathBeam2();
                case BossID.DEATH_BEAM_3 ->
                    new DeathBeam3();
                case BossID.DEATH_BEAM_4 ->
                    new DeathBeam4();
                case BossID.DEATH_BEAM_5 ->
                    new DeathBeam5();
                case BossID.BIMA ->
                    new BiMa();
                case BossID.MATROI ->
                    new MaTroi();
                case BossID.DOI ->
                    new Doi();
                case BossID.ONG_GIA_NOEL ->
                    new OngGiaNoel();
                case BossID.SON_TINH ->
                    new SonTinh();
                case BossID.THUY_TINH ->
                    new ThuyTinh();
                case BossID.LAN_CON ->
                    new LanCon();
                case BossID.SOI_HEC_QUYN1 ->
                    new SoiHecQuyn();
                case BossID.O_DO1 ->
                    new Odo();
                case BossID.Virut ->
                    new Virut();
                case BossID.MAT_TROI ->
                    new MatTroi();
                case BossID.BLACK_GOKU ->
                    new BlackGoku();
                case BossID.CUMBER ->
                    new Cumber();
                case BossID.AN_TROM ->
                    new AnTrom();
                case BossID.RONG_NHI ->
                    new RongNhi();
                case BossID.BABY ->
                    new Baby();
                default ->
                    null;
            };
        } catch (Exception e) {
            Logger.error(e + "\n");
            return null;
        }
    }

    public Boss getBoss(int id) {
        try {
            Boss boss = this.bosses.get(id);
            if (boss != null) {
                return boss;
            }
        } catch (Exception e) {
        }
        return null;
    }

    public void showListBoss(Player player) {
        if (!player.isAdmin()) {
            return;
        }
        player.idMark.setMenuType(3);
        Message msg;
        try {
            msg = new Message(-96);
            msg.writer().writeByte(0);
            msg.writer().writeUTF("Boss");
            msg.writer().writeByte((int) bosses.stream().filter(boss -> !MapService.gI().isMapBossFinal(boss.data[0].getMapJoin()[0]) && !MapService.gI().isMapHuyDiet(boss.data[0].getMapJoin()[0]) && !MapService.gI().isMapCadic(boss.data[0].getMapJoin()[0]) && !MapService.gI().isMapYardart(boss.data[0].getMapJoin()[0]) && !MapService.gI().isMapMaBu(boss.data[0].getMapJoin()[0]) && !MapService.gI().isMapBlackBallWar(boss.data[0].getMapJoin()[0])).count());
            for (int i = 0; i < bosses.size(); i++) {
                Boss boss = this.bosses.get(i);
                if (MapService.gI().isMapBossFinal(boss.data[0].getMapJoin()[0]) || MapService.gI().isMapCadic(boss.data[0].getMapJoin()[0]) || MapService.gI().isMapYardart(boss.data[0].getMapJoin()[0]) || MapService.gI().isMapHuyDiet(boss.data[0].getMapJoin()[0]) || MapService.gI().isMapMaBu(boss.data[0].getMapJoin()[0]) || MapService.gI().isMapBlackBallWar(boss.data[0].getMapJoin()[0])) {
                    continue;
                }
                msg.writer().writeInt(i);
                msg.writer().writeInt(i);
                msg.writer().writeShort(boss.data[0].getOutfit()[0]);
                if (player.getSession().version >= 214) {
                    msg.writer().writeShort(-1);
                }
                msg.writer().writeShort(boss.data[0].getOutfit()[1]);
                msg.writer().writeShort(boss.data[0].getOutfit()[2]);
                msg.writer().writeUTF(boss.data[0].getName());
                if (boss.zone != null) {
                    msg.writer().writeUTF(boss.bossStatus.toString());
                    msg.writer().writeUTF(boss.zone.map.mapName + "(" + boss.zone.map.mapId + ") khu " + boss.zone.zoneId + "");
                } else {
                    msg.writer().writeUTF(boss.bossStatus.toString());
                    msg.writer().writeUTF("=))");
                }
            }
            player.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
        }
    }

    public Boss getBossById(int bossId) {
        return this.bosses.stream()
                .filter(boss -> boss.id == bossId && !boss.isAdminSpawn() && !boss.isDie())
                .findFirst().orElse(null);
    }

    public boolean checkBosses(Zone zone, int BossID) {
        return this.bosses.stream().filter(boss -> boss.id == BossID && boss.zone != null && boss.zone.equals(zone) && !boss.isDie()).findFirst().orElse(null) != null;
    }

    public Player findBossClone(Player player) {
        return player.zone.getBosses().stream().filter(boss -> boss.id < -100_000_000 && !boss.isDie()).findFirst().orElse(null);
    }

    public Boss getBossById(int bossId, int mapId, int zoneId) {
        return this.bosses.stream().filter(boss -> boss.id == bossId && boss.zone != null && boss.zone.map.mapId == mapId && boss.zone.zoneId == zoneId && !boss.isDie()).findFirst().orElse(null);
    }

    public Boss spawnAdminBoss(int bossId, Zone zone, int x, int y) {
        AdminBossCatalog.Entry entry = AdminBossCatalog.find(bossId);
        if (entry == null) {
            throw new IllegalArgumentException("Không tìm thấy loại boss này.");
        }
        if (entry.mode() == AdminBossCatalog.Mode.UNAVAILABLE) {
            throw new IllegalArgumentException(entry.reason());
        }
        return this.submitAdminRequest(() -> this.placeAdminBoss(new AdminSpawnRequest(entry, zone, x, y)),
                "Không thể thả boss vào khu đã chọn.");
    }

    public UUID getAdminEncounterId(Boss boss) {
        if (!boss.isAdminSpawn() || boss.adminSpawnFinished()) {
            return null;
        }
        for (AdminEncounter encounter : this.adminEncounters) {
            if (encounter.members.contains(boss)) {
                return encounter.id;
            }
        }
        return null;
    }

    public AdminBossWithdrawal withdrawAdminBoss(UUID encounterId) {
        if (encounterId == null) {
            throw new IllegalArgumentException("Thiếu mã cuộc chạm trán.");
        }
        return this.submitAdminRequest(() -> this.withdrawAdminEncounter(encounterId),
                "Không thể thu hồi nhóm boss.");
    }

    public List<AdminBossLive> listAdminBossLive() {
        List<AdminBossLive> result = new ArrayList<>();
        for (Boss boss : this.bosses) {
            var marker = boss.idMark;
            if (marker != null && boss.getBalanceInstanceId() != null) {
                synchronized (marker) {
                    AdminBossLive current = this.liveBossSnapshot(boss);
                    if (current != null) {
                        result.add(current);
                    }
                }
            }
        }
        return result;
    }

    public AdminBossLiveChange editAdminBossLive(UUID instanceId, UUID encounterId, int actorId,
            Integer maxHp, Integer hp, Integer x, Integer y) {
        return this.submitAdminRequest(() -> this.applyAdminBossLive(instanceId, encounterId, actorId, maxHp, hp, x, y),
                "Không thể cập nhật boss đang hoạt động.");
    }

    private <T> T submitAdminRequest(Supplier<T> action, String failureMessage) {
        if (this != INSTANCE || !ServerManager.isRunning) {
            throw new IllegalStateException("Máy chủ boss chưa sẵn sàng.");
        }

        AdminBossRequest<T> request = new AdminBossRequest<>(action);
        if (!this.adminRequests.offer(request)) {
            throw new IllegalStateException("Máy chủ boss đang bận. Hãy thử lại sau.");
        }
        try {
            return request.result().get(ADMIN_REQUEST_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException exception) {
            if (exception.getCause() instanceof IllegalArgumentException invalid) {
                throw invalid;
            }
            throw new IllegalStateException(failureMessage, exception.getCause());
        } catch (TimeoutException exception) {
            throw stopWaitingForAdminRequest(request);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw stopWaitingForAdminRequest(request);
        }
    }

    public static boolean isAdminSpawnMapAllowed(Map map) {
        if (map == null || map.type != ConstMap.MAP_NORMAL || map.mapWidth <= 0 || map.mapHeight <= 0 || map.zones == null) {
            return false;
        }
        int mapId = map.mapId;
        MapService maps = MapService.gI();
        return !RESERVED_MAPS.contains(mapId) && !maps.isHome(mapId) && !maps.isMapRiengTu(mapId)
                && !maps.isMapNgucTu(mapId) && !maps.isMapPhoBan(mapId) && !maps.isMapBossFinal(mapId)
                && !maps.isMapYardart(mapId) && !maps.isMapSieuThanhThuy(mapId) && !maps.isMapHuyDiet(mapId)
                && !maps.isMapCadic(mapId) && !maps.isMapBlackBallWar(mapId) && !maps.isMapMaBu(mapId)
                && !maps.isMapMabu2H(mapId);
    }

    public boolean isAdminEncounterZoneReserved(Boss candidate, Zone zone) {
        return this.adminEncounters.stream().anyMatch(encounter -> encounter.zone == zone
                && !encounter.members.contains(candidate) && sharesEncounterId(candidate, encounter.ids));
    }

    private IllegalStateException stopWaitingForAdminRequest(AdminBossRequest<?> request) {
        if (request.claimed().compareAndSet(false, true)) {
            this.adminRequests.remove(request);
            return new IllegalStateException("Máy chủ xử lý quá chậm. Hãy thử lại.");
        }
        return new IllegalStateException("Yêu cầu đã được nhận. Hãy kiểm tra khu đã chọn trước khi thử lại.");
    }

    private void processAdminRequests() {
        for (int index = 0; index < ADMIN_REQUESTS_PER_TICK; index++) {
            AdminBossRequest<?> request = this.adminRequests.poll();
            if (request == null) {
                return;
            }
            request.execute();
        }
    }

    private Boss placeAdminBoss(AdminSpawnRequest request) {
        Zone destination = request.zone();
        if (destination == null || !isAdminSpawnMapAllowed(destination.map)
                || destination.zoneId < 0 || !destination.map.zones.contains(destination)
                || request.x() < 0 || request.x() >= destination.map.mapWidth
                || request.y() < 0 || request.y() >= destination.map.mapHeight
                || request.x() > Short.MAX_VALUE || request.y() > Short.MAX_VALUE) {
            throw new IllegalArgumentException("Bản đồ, khu hoặc tọa độ không hợp lệ.");
        }
        AdminBossCatalog.Entry entry = request.boss();
        if (entry.requiredMapId() >= 0 && destination.map.mapId != entry.requiredMapId()) {
            throw new IllegalArgumentException("Boss này chỉ có thể xuất hiện ở bản đồ " + entry.requiredMapId() + ".");
        }

        List<Boss> members = new ArrayList<>();
        Boss root;
        ADMIN_CONSTRUCTION.set(new AdminConstruction(this, members));
        try {
            root = this.createBoss(entry.id());
        } finally {
            ADMIN_CONSTRUCTION.remove();
        }
        if (root == null || !members.contains(root) || !completeCohorts(root)) {
            throw new IllegalStateException("Không khởi tạo được boss.");
        }
        Set<Long> ids = new HashSet<>();
        for (Boss boss : members) {
            if (!ids.add(boss.id)) {
                throw new IllegalStateException("Nhóm boss có mã nhân vật trùng.");
            }
        }
        for (Player actor : destination.getHumanoids().toArray(Player[]::new)) {
            if (actor != null && (ids.contains(actor.id) || actor instanceof Boss boss && sharesEncounterId(boss, ids))) {
                throw new IllegalArgumentException("Khu đã chọn đang có boss cùng loại hoặc thành viên của nhóm boss này.");
            }
        }
        if (this.adminEncounters.stream().anyMatch(encounter -> encounter.zone == destination
                && !java.util.Collections.disjoint(encounter.ids, ids))) {
            throw new IllegalArgumentException("Khu đã chọn đang có cuộc chạm trán trùng nhóm boss.");
        }

        AdminEncounter encounter = new AdminEncounter(root, destination, members, ids);
        members.forEach(Boss::markAdminEncounterMember);
        this.adminEncounters.add(encounter);
        try {
            root.startAdminSpawn(destination, request.x(), request.y());
            this.bosses.addAll(members);
            return root;
        } catch (RuntimeException exception) {
            this.removeAdminEncounter(encounter);
            Logger.logException(BossManager.class, exception, "Lỗi thả boss thủ công");
            throw exception;
        }
    }

    private static boolean completeCohorts(Boss boss) {
        for (Boss[] group : boss.bossAppearTogether) {
            if (group != null) {
                for (Boss member : group) {
                    if (member == null || !completeCohorts(member)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean sharesEncounterId(Boss boss, Set<Long> ids) {
        if (ids.contains(boss.id)) {
            return true;
        }
        for (Boss[] group : boss.bossAppearTogether) {
            if (group != null) {
                for (Boss member : group) {
                    if (member != null && sharesEncounterId(member, ids)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void removeAdminEncounter(AdminEncounter encounter) {
        this.bosses.removeAll(encounter.members);
        for (Boss member : encounter.members) {
            synchronized (member) {
                member.stopAdminEncounter();
                Zone current = member.zone;
                if (current != null) {
                    try {
                        ChangeMapService.gI().exitMap(member);
                    } catch (RuntimeException failure) {
                        current.removePlayer(member);
                        member.zone = null;
                        Logger.logException(BossManager.class, failure, "Lỗi dọn nhóm boss đã thả");
                    }
                }
            }
        }
        this.adminEncounters.remove(encounter);
    }

    private AdminBossWithdrawal withdrawAdminEncounter(UUID encounterId) {
        for (AdminEncounter encounter : this.adminEncounters) {
            if (encounter.id.equals(encounterId)) {
                for (Boss member : encounter.members) {
                    AdminBossWithdrawal withdrawal = null;
                    synchronized (member) {
                        Zone zone = member.zone;
                        if (zone != null && zone.getBosses().contains(member) && !member.adminSpawnFinished()
                                && member.nPoint != null && member.nPoint.hp > 0 && member.location != null) {
                            withdrawal = new AdminBossWithdrawal(encounter.id, member.id, member.name,
                                    zone.map.mapId, zone.map.mapName, zone.zoneId, member.location.x, member.location.y,
                                    member.nPoint.hp, member.nPoint.hpMax, encounter.members.size());
                            member.stopAdminEncounter();
                        }
                    }
                    if (withdrawal != null) {
                        this.removeAdminEncounter(encounter);
                        return withdrawal;
                    }
                }
                break;
            }
        }
        throw new IllegalArgumentException("Nhóm boss do quản trị triệu hồi đã rời bản đồ hoặc không còn hoạt động.");
    }

    private AdminBossLive liveBossSnapshot(Boss boss) {
        UUID instanceId = boss.getBalanceInstanceId();
        Zone zone = boss.zone;
        if (instanceId == null || boss.beforeDispose || boss.adminSpawnFinished() || boss.prepareBom
                || zone == null || !isAdminSpawnMapAllowed(zone.map) || !zone.getBosses().contains(boss)
                || boss.location == null || boss.nPoint == null || boss.nPoint.hp < 1) {
            return null;
        }
        return new AdminBossLive(instanceId, this.getAdminEncounterId(boss), boss.id, boss.name, zone.map.mapId,
                zone.map.mapName, zone.zoneId, boss.location.x, boss.location.y, boss.nPoint.hp, boss.nPoint.hpMax);
    }

    private AdminBossLiveChange applyAdminBossLive(UUID instanceId, UUID encounterId, int actorId,
            Integer maxHp, Integer hp, Integer x, Integer y) {
        if ((instanceId == null && encounterId == null) || (maxHp == null && hp == null && x == null && y == null)) {
            throw new IllegalArgumentException("Chọn một boss đang hoạt động và nhập chỉ số hoặc tọa độ cần sửa.");
        }
        if ((x == null) != (y == null)) {
            throw new IllegalArgumentException("Hãy nhập cả tọa độ X và Y.");
        }
        for (Boss boss : this.bosses) {
            if (boss.id != actorId || boss.getBalanceInstanceId() == null || boss.idMark == null) {
                continue;
            }
            synchronized (boss) {
                synchronized (boss.idMark) {
                    AdminBossLive before = this.liveBossSnapshot(boss);
                    if (before == null || instanceId != null && !instanceId.equals(before.instanceId())
                            || encounterId != null && !encounterId.equals(before.encounterId())) {
                        continue;
                    }
                    int targetMaxHp = maxHp == null ? before.maxHp() : maxHp;
                    int targetHp = hp == null ? Math.min(before.hp(), targetMaxHp) : hp;
                    if (targetHp < 1 || targetHp > targetMaxHp) {
                        throw new IllegalArgumentException("HP hiện tại phải từ 1 đến HP tối đa.");
                    }
                    if (x != null && (x > Short.MAX_VALUE || y > Short.MAX_VALUE || !boss.zone.map.isPlayablePosition(x, y))) {
                        throw new IllegalArgumentException("Tọa độ không hợp lệ trên bản đồ hiện tại.");
                    }
                    if (maxHp != null) {
                        boss.nPoint.hpg = targetMaxHp;
                        boss.nPoint.hpMax = targetMaxHp;
                    }
                    if (maxHp != null || hp != null) {
                        boss.nPoint.setHp(targetHp);
                        Service.gI().reload_HP_NV(boss);
                    }
                    if (x != null) {
                        Service.gI().setPos(boss, x, y);
                    }
                    return new AdminBossLiveChange(before, this.liveBossSnapshot(boss));
                }
            }
        }
        throw new IllegalArgumentException("Boss đã rời khu, đổi dạng hoặc không còn hoạt động. Hãy tải lại danh sách.");
    }

    private void removeFinishedAdminEncounters() {
        for (AdminEncounter encounter : this.adminEncounters) {
            if (encounter.finished()) {
                this.removeAdminEncounter(encounter);
            }
        }
    }

    @Override
    public void run() {
        while (ServerManager.isRunning) {
            long started = System.nanoTime();
            if (this == INSTANCE) {
                try {
                    this.removeFinishedAdminEncounters();
                    this.processAdminRequests();
                } catch (RuntimeException failure) {
                    Logger.logException(BossManager.class, failure, "Lỗi xử lý yêu cầu quản trị boss");
                }
            }
            for (Boss boss : this.bosses) {
                if (boss.adminSpawnFinished() || boss.isAdminSpawn() && !this.bosses.contains(boss)) {
                    continue;
                }
                try {
                    boss.update();
                    if (boss.adminSpawnFinished()) {
                        this.removeFinishedAdminEncounters();
                    }
                } catch (RuntimeException failure) {
                    if (boss.error < 5) {
                        boss.error++;
                        Logger.logException(BossManager.class, failure, "Lỗi cập nhật boss " + boss.id);
                    }
                }
            }
            try {
                long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
                Thread.sleep(Math.max(1L, BOSS_TICK_MS - elapsed));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}
