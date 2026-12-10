package nro.models.boss;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import nro.models.boss.Boss_mini.AnTrom;
import nro.models.boss.Boss_mini.MatTroi;
import nro.models.boss.Boss_mini.Odo;
import nro.models.boss.Boss_mini.Virut;
import nro.models.boss.Broly.Broly;
import nro.models.boss.Broly.SuperBroly;
import nro.models.boss.doanh_trai.NinjaAoTim;
import nro.models.boss.doanh_trai.NinjaClone;
import nro.models.boss.doanh_trai.RobotVeSi;
import nro.models.boss.doanh_trai.TrungUyThep;
import nro.models.boss.doanh_trai.TrungUyTrang;
import nro.models.boss.doanh_trai.TrungUyXanhLo;
import nro.models.boss.khi_gas.DrLychee;
import nro.models.boss.khi_gas.Hatchiyack;
import nro.models.boss.ma_vuong_picolo.Pocolo;
import nro.models.boss_con_duong_ran_doc.CADICH;
import nro.models.boss_con_duong_ran_doc.NADIC;
import nro.models.boss_con_duong_ran_doc.SAIBAMEN;
import nro.models.consts.ConstMob;

public final class AdminBossCatalog {

    public enum Mode {
        ORIGINAL, STANDALONE, UNAVAILABLE
    }

    public record Entry(int id, String name, Mode mode, String category, String reason) {
        public int wireId() {
            return this.mode == Mode.ORIGINAL ? this.id : -this.id;
        }
    }

    private record Definition(Entry entry, Supplier<BossData> source, String spawnName) {
    }

    private static final String GIANT_MOB_REASON = "Client tạo quái khổng lồ từ ô quái có sẵn khi vào bản đồ. "
            + "Client hiện tại chưa hỗ trợ thêm ô quái trong khu đang chạy.";
    private static final Map<Integer, Definition> DEFINITIONS = buildDefinitions();
    private static final List<Entry> ENTRIES = DEFINITIONS.values().stream().map(Definition::entry).toList();

    private AdminBossCatalog() {
    }

    public static List<Entry> entries() {
        return ENTRIES;
    }

    public static Entry find(int id) {
        Definition definition = DEFINITIONS.get(id);
        return definition == null ? null : definition.entry();
    }

    public static Boss createStandalone(int id, int mapId) throws Exception {
        Definition definition = DEFINITIONS.get(id);
        if (definition == null || definition.entry().mode() != Mode.STANDALONE) {
            throw new IllegalArgumentException("Mẫu boss độc lập không hợp lệ.");
        }
        return new AdminStandaloneBoss(definition.entry().wireId(), definition.source().get(), definition.spawnName(), mapId);
    }

    private static Map<Integer, Definition> buildDefinitions() {
        Map<Integer, Definition> definitions = new LinkedHashMap<>();
        original(definitions, BossID.KUKU, "Nappa", BossesData.KUKU);
        original(definitions, BossID.MAP_DAU_DINH, "Nappa", BossesData.MAP_DAU_DINH);
        original(definitions, BossID.RAMBO, "Nappa", BossesData.RAMBO);

        standalone(definitions, "SO_4", "Tiểu đội Sát Thủ", BossesData.SO_4);
        standalone(definitions, "SO_3", "Tiểu đội Sát Thủ", BossesData.SO_3);
        standalone(definitions, "SO_2", "Tiểu đội Sát Thủ", BossesData.SO_2);
        standalone(definitions, "SO_1", "Tiểu đội Sát Thủ", BossesData.SO_1);
        standalone(definitions, "TIEU_DOI_TRUONG", "Tiểu đội Sát Thủ", BossesData.TIEU_DOI_TRUONG);
        standalone(definitions, "SO_4_NM", "Tiểu đội Sát Thủ", BossesData.SO_4_NM);
        standalone(definitions, "SO_3_NM", "Tiểu đội Sát Thủ", BossesData.SO_3_NM);
        standalone(definitions, "SO_2_NM", "Tiểu đội Sát Thủ", BossesData.SO_2_NM);
        standalone(definitions, "SO_1_NM", "Tiểu đội Sát Thủ", BossesData.SO_1_NM);
        standalone(definitions, "TIEU_DOI_TRUONG_NM", "Tiểu đội Sát Thủ", BossesData.TIEU_DOI_TRUONG_NM);

        original(definitions, BossID.FIDE, "Fide và Cooler", BossesData.FIDE_DAI_CA_1);
        standalone(definitions, "FIDE_DAI_CA_2", "Fide và Cooler", BossesData.FIDE_DAI_CA_2);
        standalone(definitions, "FIDE_DAI_CA_3", "Fide và Cooler", BossesData.FIDE_DAI_CA_3);
        original(definitions, BossID.COOLER, "Fide và Cooler", BossesData.COOLER);
        standalone(definitions, "COOLER_2", "Fide và Cooler", BossesData.COOLER_2);
        standalone(definitions, "GOLDEN_FRIEZA", "Fide và Cooler", BossesData.GOLDEN_FRIEZA);
        for (int i = 1; i <= 5; i++) {
            String name = "Tia tử thần " + i;
            standalone(definitions, "DEATH_BEAM_" + i, "Fide và Cooler", name, name, () -> BossesData.DEATH_BEAM);
        }

        standalone(definitions, "DR_KORE", "Android", BossesData.DR_KORE);
        standalone(definitions, "ANDROID_19", "Android", BossesData.ANDROID_19);
        standalone(definitions, "ANDROID_13", "Android", BossesData.ANDROID_13);
        standalone(definitions, "ANDROID_14", "Android", BossesData.ANDROID_14);
        standalone(definitions, "ANDROID_15", "Android", BossesData.ANDROID_15);
        standalone(definitions, "PIC", "Android", BossesData.PIC);
        standalone(definitions, "POC", "Android", BossesData.POC);
        standalone(definitions, "KING_KONG", "Android", BossesData.KING_KONG);

        original(definitions, BossID.XEN_BO_HUNG, "Xên", BossesData.XEN_BO_HUNG_1);
        standalone(definitions, "XEN_BO_HUNG_2", "Xên", BossesData.XEN_BO_HUNG_2, "Xên hoàn thiện (dạng 2)");
        standalone(definitions, "XEN_BO_HUNG_3", "Xên", BossesData.XEN_BO_HUNG_3, "Xên hoàn thiện (dạng 3)");
        standalone(definitions, "SIEU_BO_HUNG_1", "Xên", BossesData.SIEU_BO_HUNG_1, "Xên hoàn thiện (Siêu Bọ Hung)");
        standalone(definitions, "SIEU_BO_HUNG_2", "Xên", BossesData.SIEU_BO_HUNG_2);
        standalone(definitions, "XEN_CON_1", "Xên", BossesData.XEN_CON_1);
        standalone(definitions, "XEN_CON_2", "Xên", BossesData.XEN_CON_2);
        standalone(definitions, "XEN_CON_3", "Xên", BossesData.XEN_CON_3);
        standalone(definitions, "XEN_CON_4", "Xên", BossesData.XEN_CON_4);
        standalone(definitions, "XEN_CON_5", "Xên", BossesData.XEN_CON_5);
        standalone(definitions, "XEN_CON_6", "Xên", BossesData.XEN_CON_6);
        standalone(definitions, "XEN_CON_7", "Xên", BossesData.XEN_CON_7);

        original(definitions, BossID.BLACK_GOKU, "Hành tinh tương lai", BossesData.BLACK_GOKU);
        standalone(definitions, "SUPER_BLACK_GOKU", "Hành tinh tương lai", BossesData.SUPER_BLACK_GOKU);
        original(definitions, BossID.CUMBER, "Hành tinh tương lai", BossesData.CUMBER);
        standalone(definitions, "SUPER_CUMBER", "Hành tinh tương lai", BossesData.SUPER_CUMBER);
        original(definitions, BossID.BABY, "Hành tinh tương lai", BossesData.BABY);
        standalone(definitions, "BABY_2", "Hành tinh tương lai", BossesData.BABY_2, "Baby (dạng 2)");
        standalone(definitions, "BABY_3", "Hành tinh tương lai", BossesData.BABY_3, "Baby (dạng 3)");
        standalone(definitions, "CADIC_M", "Hành tinh tương lai", BossesData.CADIC_M);

        standalone(definitions, "MABU", "Mabư", BossesData.MABU);
        standalone(definitions, "SUPER_BU", "Mabư", BossesData.SUPER_BU);
        standalone(definitions, "BU_TENK", "Mabư", BossesData.BU_TENK);
        standalone(definitions, "BU_HAN", "Mabư", BossesData.BU_HAN);
        standalone(definitions, "KID_BU", "Mabư", BossesData.KID_BU);
        standalone(definitions, "SUPER_BU_BUNG", "Mabư", BossesData.SUPER_BU_BUNG, "Super Bư (bụng)");
        standalone(definitions, "MABU_12H", "Mabư", BossesData.MABU_12H);
        standalone(definitions, "GOKU", "Mabư", BossesData.GOKU);
        standalone(definitions, "CADIC", "Mabư", BossesData.CADIC, "Ca Đít (Mabư)");
        standalone(definitions, "DRABURA", "Mabư", BossesData.DRABURA);
        standalone(definitions, "DRABURA_2", "Mabư", BossesData.DRABURA_2, "Drabura (dạng 2)");
        standalone(definitions, "DRABURA_3", "Mabư", BossesData.DRABURA_3, "Drabura (dạng 3)");
        standalone(definitions, "BUI_BUI", "Mabư", BossesData.BUI_BUI);
        standalone(definitions, "BUI_BUI_2", "Mabư", BossesData.BUI_BUI_2, "Bui Bui (dạng 2)");
        standalone(definitions, "YACON", "Mabư", BossesData.YACON);

        standalone(definitions, "XINBATO", "Đại hội võ thuật", BossesData.XINBATO);
        standalone(definitions, "CHA_PA", "Đại hội võ thuật", BossesData.CHA_PA);
        standalone(definitions, "PON_PUT", "Đại hội võ thuật", BossesData.PON_PUT);
        standalone(definitions, "CHAN_XU", "Đại hội võ thuật", BossesData.CHAN_XU);
        standalone(definitions, "TAU_PAY_PAY", "Đại hội võ thuật", BossesData.TAU_PAY_PAY);
        standalone(definitions, "YAMCHA", "Đại hội võ thuật", BossesData.YAMCHA);
        standalone(definitions, "POCOLO", "Đại hội võ thuật", BossesData.POCOLO, "Pôcôlô (đại hội)");
        standalone(definitions, "JACKY_CHUN", "Đại hội võ thuật", BossesData.JACKY_CHUN);
        standalone(definitions, "THIEN_XIN_HANG", "Đại hội võ thuật", BossesData.THIEN_XIN_HANG);
        standalone(definitions, "THIEN_XIN_HANG_CLONE", "Đại hội võ thuật", BossesData.THIEN_XIN_HANG_CLONE, "Thiên Xin Hăng (phân thân)");
        standalone(definitions, "LIU_LIU", "Đại hội võ thuật", BossesData.LIU_LIU);

        standalone(definitions, "SOI_HEC_QUYN", "Boss ngoài bản đồ", BossesData.SOI_HEC_QUYN, "Sói Héc Quyn (đại hội)");
        standalone(definitions, "O_DO", "Boss ngoài bản đồ", BossesData.O_DO, "Ở dơ (đại hội)");
        standalone(definitions, "TAU_PAY_PAY_DONG_NAM_KARIN", "Boss ngoài bản đồ", BossesData.TAU_PAY_PAY_DONG_NAM_KARIN, "Tàu Pảy Pảy (Đông Nam Karin)");
        standalone(definitions, "AN_TROM", "Boss ngoài bản đồ", BossesData.AN_TROM, "Ăn trộm (mẫu dự phòng)");
        original(definitions, BossID.RONG_NHI, "Boss ngoài bản đồ", BossesData.RONG_NHI);

        standalone(definitions, "BUJIN", "Băng Bojack", BossesData.BUJIN);
        standalone(definitions, "KOGU", "Băng Bojack", BossesData.KOGU);
        standalone(definitions, "ZANGYA", "Băng Bojack", BossesData.ZANGYA);
        standalone(definitions, "BIDO", "Băng Bojack", BossesData.BIDO);
        standalone(definitions, "BOJACK", "Băng Bojack", BossesData.BOJACK);
        standalone(definitions, "SUPER_BOJACK", "Băng Bojack", BossesData.SUPER_BOJACK, "Siêu Bojack (dạng biến hình)");
        original(definitions, BossID.SUPER_BOJACK, "Băng Bojack", BossesData.SUPER_BOJACK_2);

        standalone(definitions, "TAP_SU_0", "Yardrat", BossesData.TAP_SU_0);
        standalone(definitions, "TAP_SU_1", "Yardrat", BossesData.TAP_SU_1);
        standalone(definitions, "TAP_SU_2", "Yardrat", BossesData.TAP_SU_2);
        standalone(definitions, "TAP_SU_3", "Yardrat", BossesData.TAP_SU_3);
        standalone(definitions, "TAP_SU_4", "Yardrat", BossesData.TAP_SU_4);
        standalone(definitions, "TAN_BINH_5", "Yardrat", BossesData.TAN_BINH_5);
        standalone(definitions, "TAN_BINH_0", "Yardrat", BossesData.TAN_BINH_0);
        standalone(definitions, "TAN_BINH_1", "Yardrat", BossesData.TAN_BINH_1);
        standalone(definitions, "TAN_BINH_2", "Yardrat", BossesData.TAN_BINH_2);
        standalone(definitions, "TAN_BINH_3", "Yardrat", BossesData.TAN_BINH_3);
        standalone(definitions, "TAN_BINH_4", "Yardrat", BossesData.TAN_BINH_4);
        standalone(definitions, "CHIEN_BINH_5", "Yardrat", BossesData.CHIEN_BINH_5);
        standalone(definitions, "CHIEN_BINH_0", "Yardrat", BossesData.CHIEN_BINH_0);
        standalone(definitions, "CHIEN_BINH_1", "Yardrat", BossesData.CHIEN_BINH_1);
        standalone(definitions, "CHIEN_BINH_2", "Yardrat", BossesData.CHIEN_BINH_2);
        standalone(definitions, "CHIEN_BINH_3", "Yardrat", BossesData.CHIEN_BINH_3);
        standalone(definitions, "CHIEN_BINH_4", "Yardrat", BossesData.CHIEN_BINH_4);
        standalone(definitions, "DOI_TRUONG_5", "Yardrat", BossesData.DOI_TRUONG_5);

        standalone(definitions, "KHIDOT", "Sự kiện", BossesData.KHIDOT);
        standalone(definitions, "NGUYETTHAN", "Sự kiện", BossesData.NGUYETTHAN);
        standalone(definitions, "NHATTTHAN", "Sự kiện", BossesData.NHATTTHAN);
        standalone(definitions, "MA_TROI", "Sự kiện", BossesData.MA_TROI);
        standalone(definitions, "DOI", "Sự kiện", BossesData.DOI);
        standalone(definitions, "BI_MA", "Sự kiện", BossesData.BI_MA);
        standalone(definitions, "ONG_GIA_NOEL", "Sự kiện", BossesData.ONG_GIA_NOEL);
        standalone(definitions, "THUY_TINH", "Sự kiện", BossesData.THUY_TINH);
        standalone(definitions, "SON_TINH", "Sự kiện", BossesData.SON_TINH);
        standalone(definitions, "LAN_CON", "Sự kiện", BossesData.LAN_CON);

        standalone(definitions, "DRACULA", "Võ đài Hạt Mít", BossesData.DRACULA);
        standalone(definitions, "NGUOI_VO_HINH", "Võ đài Hạt Mít", BossesData.NGUOI_VO_HINH);
        standalone(definitions, "BONG_BANG", "Võ đài Hạt Mít", BossesData.BONG_BANG);
        standalone(definitions, "VUA_QUY_SA_TANG", "Võ đài Hạt Mít", BossesData.VUA_QUY_SA_TANG);
        standalone(definitions, "THO_DAU_BAC", "Võ đài Hạt Mít", BossesData.THO_DAU_BAC);

        standalone(definitions, "TAUPAYPAY", "Luyện tập", BossesData.TAUPAYPAY, "Tàu Pảy Pảy (luyện tập)");
        standalone(definitions, "KARIN", "Luyện tập", BossesData.KARIN);
        standalone(definitions, "YAJIRO", "Luyện tập", BossesData.YAJIRO);
        standalone(definitions, "MRPOPO", "Luyện tập", BossesData.MRPOPO);
        standalone(definitions, "THUONG_DE", "Luyện tập", BossesData.THUONG_DE);
        standalone(definitions, "KHI_BUBBLES", "Luyện tập", BossesData.KHI_BUBBLES);
        standalone(definitions, "THAN_VU_TRU", "Luyện tập", BossesData.THAN_VU_TRU);
        standalone(definitions, "TO_SU_KAIO", "Luyện tập", BossesData.TO_SU_KAIO);
        standalone(definitions, "WHIS", "Luyện tập", BossesData.WHIS);
        standalone(definitions, "BROLY", "Boss ngoài bản đồ", "Broly", null, Broly::adminTemplate);
        standalone(definitions, "SUPER_BROLY", "Boss ngoài bản đồ", "Super Broly", null, SuperBroly::adminTemplate);
        standalone(definitions, "AN_TROM_TREN_BAN_DO", "Boss ngoài bản đồ", "Ăn trộm", null, AnTrom::adminTemplate);
        standalone(definitions, "O_DO_TREN_BAN_DO", "Boss ngoài bản đồ", "Ở dơ", null, Odo::adminTemplate);
        standalone(definitions, "VIRUT", "Boss ngoài bản đồ", "Vi-rút", null, Virut::adminTemplate);
        standalone(definitions, "MAT_TROI", "Boss ngoài bản đồ", "Mặt trời", null, MatTroi::adminTemplate);

        // The regular instances scale with clan or player stats. These are fixed admin encounters.
        standalone(definitions, "POCOLO_THAN_THUY", "Siêu Thần Thủy", "Ma vương Pôcôlô", null,
                () -> Pocolo.template(10, 600));
        String redRibbon = "Doanh Trại";
        standalone(definitions, "TRUNG_UY_TRANG", redRibbon, TrungUyTrang.template(10_000, 1_000_000));
        standalone(definitions, "TRUNG_UY_XANH_LO", redRibbon, TrungUyXanhLo.template(11_000, 1_100_000));
        standalone(definitions, "TRUNG_UY_THEP", redRibbon, TrungUyThep.template(11_500, 1_150_000));
        standalone(definitions, "NINJA_AO_TIM", redRibbon, NinjaAoTim.template(12_000, 1_200_000));
        standalone(definitions, "NINJA_AO_TIM_CLONE", redRibbon, NinjaClone.template(1_200, 120_000),
                "Ninja Áo Tím (phân thân)");
        for (int i = 0; i < 4; i++) {
            standalone(definitions, "ROBOT_VE_SI_" + i, redRibbon, RobotVeSi.template(i, 13_000, 1_300_000));
        }
        standalone(definitions, "TRUNG_UY_XANH_LO_BDKB", "Bản Đồ Kho Báu",
                nro.models.boss.ban_do_kho_bau.TrungUyXanhLo.template(200_000, 20_000_000));
        standalone(definitions, "DR_LYCHEE", "Khí Gas Hủy Diệt", DrLychee.template(1_000, 15_000_000));
        standalone(definitions, "HATCHIYACK", "Khí Gas Hủy Diệt", "Hatchiyack", "Hatchiyack",
                () -> Hatchiyack.template(16_500, 24_000_000));
        String snakeWay = "Con Đường Rắn Độc";
        for (int i = 1; i <= 6; i++) {
            standalone(definitions, "SAIBAMEN_" + i, snakeWay, SAIBAMEN.template(i, 200_000, 2_000_000));
        }
        standalone(definitions, "NADIC", snakeWay, NADIC.template(1_000_000, 10_000_000));
        standalone(definitions, "CADICH", snakeWay, CADICH.template(10_000_000, 100_000_000));

        giantMob(definitions, ConstMob.HIRUDEGARN, "Hirudegarn");
        giantMob(definitions, ConstMob.VUA_BACH_TUOC, "Vua Bạch Tuộc");
        giantMob(definitions, ConstMob.ROBOT_BAO_VE, "Rôbốt bảo vệ");
        giantMob(definitions, ConstMob.GAU_TUONG_CUOP, "Gấu Tướng Cướp");
        giantMob(definitions, ConstMob.VOI_CHIN_NGA, "Voi Chín Ngà");
        giantMob(definitions, ConstMob.GA_CHIN_CUA, "Gà Chín Cựa");
        giantMob(definitions, ConstMob.NGUA_CHIN_LMAO, "Ngựa Chín Lmao");
        giantMob(definitions, ConstMob.PIANO, "Piano");
        giantMob(definitions, ConstMob.MAY_DO_SUC_MANH, "Máy Đo Sức Mạnh");
        unavailable(definitions, catalogId("SUPER_RANK_RIVAL"), "Đối thủ Siêu Hạng", "Đại hội võ thuật",
                "Đối thủ được tạo từ ngoại hình, chỉ số và kỹ năng của nhân vật tham gia Siêu Hạng.");
        unavailable(definitions, catalogId("NHAN_BAN"), "Nhân bản", "Luyện tập",
                "Nhân bản được tạo từ ngoại hình, chỉ số và kỹ năng của một nhân vật cụ thể.");
        return java.util.Collections.unmodifiableMap(definitions);
    }

    private static void original(Map<Integer, Definition> definitions, int id, String category, BossData data) {
        add(definitions, new Definition(new Entry(id, data.getName(), Mode.ORIGINAL, category, ""), null, null));
    }

    private static void standalone(Map<Integer, Definition> definitions, String key, String category, BossData data) {
        standalone(definitions, key, category, data, data.getName());
    }

    private static void standalone(Map<Integer, Definition> definitions, String key, String category, BossData data, String displayName) {
        standalone(definitions, key, category, displayName, null, () -> data);
    }

    private static void standalone(Map<Integer, Definition> definitions, String key, String category,
            String displayName, String spawnName, Supplier<BossData> source) {
        int id = catalogId(key);
        add(definitions, new Definition(new Entry(id, displayName, Mode.STANDALONE, category, ""), source, spawnName));
    }

    private static void giantMob(Map<Integer, Definition> definitions, int mobId, String name) {
        unavailable(definitions, mobId, name, "Quái khổng lồ", GIANT_MOB_REASON);
    }

    private static void unavailable(Map<Integer, Definition> definitions, int id, String name, String category, String reason) {
        add(definitions, new Definition(new Entry(id, name, Mode.UNAVAILABLE, category, reason), null, null));
    }

    private static int catalogId(String key) {
        // A stable catalog ID leaves the matching negative wire ID outside the original and clone ranges.
        return 1_000_000 + (key.hashCode() & 0x00ff_ffff);
    }

    private static void add(Map<Integer, Definition> definitions, Definition definition) {
        Entry entry = definition.entry();
        if (definitions.putIfAbsent(entry.id(), definition) != null) {
            throw new IllegalStateException("Mã mẫu boss bị trùng: " + entry.id());
        }
    }
}
