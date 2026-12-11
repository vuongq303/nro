package nro.models.boss;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import nro.models.consts.ConstMob;

public final class AdminBossCatalog {

    public enum Mode {
        ORIGINAL, UNAVAILABLE
    }

    public record Entry(int id, String name, Mode mode, String category, String reason, int requiredMapId) {
    }

    private static final int ANY_PUBLIC_MAP = -1;
    private static final String TOURNAMENT_REASON = "Đối thủ được tạo theo lượt thi đấu của người chơi trong Đại hội võ thuật.";
    private static final String ARENA_REASON = "Đối thủ gắn với người chơi và lượt đấu tại Võ đài Hạt Mít.";
    private static final String TRAINING_REASON = "Xuất hiện qua lựa chọn thách đấu hoặc luyện tập với NPC.";
    private static final String YARDRAT_REASON = "Thuộc chuỗi thử thách tại Yardrat, có tiến trình và điều kiện riêng.";
    private static final String EVENT_REASON = "Được hệ thống sự kiện tạo theo lịch và luật thưởng của sự kiện đó.";
    private static final String MABU_REASON = "Thuộc lượt mở phụ bản Mabư và tiến trình của khu đó.";
    private static final String BROLY_REASON = "Thuộc chuỗi Broly và Super Broly, có cơ chế biến hình và nhận đệ tử riêng.";
    private static final String THIEF_REASON = "Dùng kịch bản trộm vàng và trả thưởng riêng trên bản đồ gốc.";
    private static final String MINI_WORLD_REASON = "Dùng kịch bản di chuyển, hiệu ứng và thưởng riêng trên bản đồ gốc.";
    private static final String RED_RIBBON_REASON = "Được tạo trong Doanh Trại, chỉ số dựa trên các thành viên bang tham gia.";
    private static final String SNAKE_WAY_REASON = "Được tạo theo cấp trong phụ bản Con Đường Rắn Độc của bang.";
    private static final String GIANT_MOB_REASON = "Client tạo quái khổng lồ từ ô quái có sẵn khi vào bản đồ. "
            + "Client hiện tại chưa hỗ trợ thêm ô quái trong khu đang chạy.";
    private static final Map<Integer, Entry> DEFINITIONS = buildDefinitions();
    private static final List<Entry> ENTRIES = List.copyOf(DEFINITIONS.values());

    private AdminBossCatalog() {
    }

    public static List<Entry> entries() {
        return ENTRIES;
    }

    public static Entry find(int id) {
        return DEFINITIONS.get(id);
    }

    private static Map<Integer, Entry> buildDefinitions() {
        Map<Integer, Entry> definitions = new LinkedHashMap<>();
        original(definitions, BossID.KUKU, "Nappa", BossesData.KUKU);
        original(definitions, BossID.MAP_DAU_DINH, "Nappa", BossesData.MAP_DAU_DINH);
        original(definitions, BossID.RAMBO, "Nappa", BossesData.RAMBO);

        unavailable(definitions, "SO_4", "Tiểu đội Sát Thủ", BossesData.SO_4.getName(), "Thành viên Tiểu đội Sát Thủ. Chọn Tiểu đội trưởng để mở cả trận.");
        unavailable(definitions, "SO_3", "Tiểu đội Sát Thủ", BossesData.SO_3.getName(), "Thành viên Tiểu đội Sát Thủ. Chọn Tiểu đội trưởng để mở cả trận.");
        unavailable(definitions, "SO_2", "Tiểu đội Sát Thủ", BossesData.SO_2.getName(), "Thành viên Tiểu đội Sát Thủ. Chọn Tiểu đội trưởng để mở cả trận.");
        unavailable(definitions, "SO_1", "Tiểu đội Sát Thủ", BossesData.SO_1.getName(), "Thành viên Tiểu đội Sát Thủ. Chọn Tiểu đội trưởng để mở cả trận.");
        original(definitions, BossID.TIEU_DOI_TRUONG, "Tiểu đội Sát Thủ", BossesData.TIEU_DOI_TRUONG.getName(),
                "Thả cùng bốn thành viên Tiểu đội Sát Thủ theo kịch bản gốc.", ANY_PUBLIC_MAP);
        unavailable(definitions, "SO_4_NM", "Tiểu đội Sát Thủ", BossesData.SO_4_NM.getName(), "Thành viên Tiểu đội Sát Thủ Namek. Chọn Tiểu đội trưởng Namek để mở cả trận.");
        unavailable(definitions, "SO_3_NM", "Tiểu đội Sát Thủ", BossesData.SO_3_NM.getName(), "Thành viên Tiểu đội Sát Thủ Namek. Chọn Tiểu đội trưởng Namek để mở cả trận.");
        unavailable(definitions, "SO_2_NM", "Tiểu đội Sát Thủ", BossesData.SO_2_NM.getName(), "Thành viên Tiểu đội Sát Thủ Namek. Chọn Tiểu đội trưởng Namek để mở cả trận.");
        unavailable(definitions, "SO_1_NM", "Tiểu đội Sát Thủ", BossesData.SO_1_NM.getName(), "Thành viên Tiểu đội Sát Thủ Namek. Chọn Tiểu đội trưởng Namek để mở cả trận.");
        original(definitions, BossID.TIEU_DOI_TRUONG_NM, "Tiểu đội Sát Thủ", BossesData.TIEU_DOI_TRUONG_NM.getName(),
                "Thả cùng bốn thành viên Tiểu đội Sát Thủ Namek theo kịch bản gốc.", ANY_PUBLIC_MAP);

        original(definitions, BossID.FIDE, "Fide và Cooler", BossesData.FIDE_DAI_CA_1);
        unavailable(definitions, "FIDE_DAI_CA_2", "Fide và Cooler", BossesData.FIDE_DAI_CA_2.getName(), phaseOf("Fide Đại Ca"));
        unavailable(definitions, "FIDE_DAI_CA_3", "Fide và Cooler", BossesData.FIDE_DAI_CA_3.getName(), phaseOf("Fide Đại Ca"));
        original(definitions, BossID.COOLER, "Fide và Cooler", BossesData.COOLER);
        unavailable(definitions, "COOLER_2", "Fide và Cooler", BossesData.COOLER_2.getName(), phaseOf("Cooler"));
        unavailable(definitions, "GOLDEN_FRIEZA", "Fide và Cooler", BossesData.GOLDEN_FRIEZA.getName(), "Xuất hiện theo lịch Fide Vàng và triệu hồi các Tia tử thần.");
        for (int i = 1; i <= 5; i++) {
            String name = "Tia tử thần " + i;
            unavailable(definitions, "DEATH_BEAM_" + i, "Fide và Cooler", name, "Được Fide Vàng triệu hồi trong trận.");
        }

        original(definitions, BossID.DR_KORE, "Android", BossesData.DR_KORE.getName(),
                "Thả cùng Android 19 theo kịch bản gốc.", ANY_PUBLIC_MAP);
        unavailable(definitions, "ANDROID_19", "Android", BossesData.ANDROID_19.getName(), "Đi cùng Dr.Kôrê. Chọn Dr.Kôrê để mở cả trận.");
        unavailable(definitions, "ANDROID_13", "Android", BossesData.ANDROID_13.getName(), "Tham chiến theo kịch bản của Android 14.");
        original(definitions, BossID.ANDROID_14, "Android", BossesData.ANDROID_14.getName(),
                "Thả cùng Android 13 và Android 15 theo kịch bản gốc.", ANY_PUBLIC_MAP);
        unavailable(definitions, "ANDROID_15", "Android", BossesData.ANDROID_15.getName(), "Đi cùng Android 14. Chọn Android 14 để mở cả trận.");
        unavailable(definitions, "PIC", "Android", BossesData.PIC.getName(), "Đi cùng King Kong. Chọn King Kong để mở cả trận.");
        unavailable(definitions, "POC", "Android", BossesData.POC.getName(), "Đi cùng King Kong. Chọn King Kong để mở cả trận.");
        original(definitions, BossID.KING_KONG, "Android", BossesData.KING_KONG.getName(),
                "Thả cùng Pic và Poc theo kịch bản gốc.", ANY_PUBLIC_MAP);

        original(definitions, BossID.XEN_BO_HUNG, "Xên", BossesData.XEN_BO_HUNG_1);
        unavailable(definitions, "XEN_BO_HUNG_2", "Xên", "Xên hoàn thiện (dạng 2)", phaseOf("Xên bọ hung"));
        unavailable(definitions, "XEN_BO_HUNG_3", "Xên", "Xên hoàn thiện (dạng 3)", phaseOf("Xên bọ hung"));
        original(definitions, BossID.SIEU_BO_HUNG, "Xên", "Xên hoàn thiện (Siêu Bọ Hung)",
                "Thả tại Võ đài Xên. Bảy Xên con xuất hiện theo diễn biến trận đánh.", 103);
        unavailable(definitions, "SIEU_BO_HUNG_2", "Xên", BossesData.SIEU_BO_HUNG_2.getName(), phaseOf("Xên Hoàn Thiện (Siêu Bọ Hung)"));
        unavailable(definitions, "XEN_CON_1", "Xên", BossesData.XEN_CON_1.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");
        unavailable(definitions, "XEN_CON_2", "Xên", BossesData.XEN_CON_2.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");
        unavailable(definitions, "XEN_CON_3", "Xên", BossesData.XEN_CON_3.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");
        unavailable(definitions, "XEN_CON_4", "Xên", BossesData.XEN_CON_4.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");
        unavailable(definitions, "XEN_CON_5", "Xên", BossesData.XEN_CON_5.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");
        unavailable(definitions, "XEN_CON_6", "Xên", BossesData.XEN_CON_6.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");
        unavailable(definitions, "XEN_CON_7", "Xên", BossesData.XEN_CON_7.getName(), "Được Xên Hoàn Thiện (Siêu Bọ Hung) gọi tại Võ đài Xên.");

        original(definitions, BossID.BLACK_GOKU, "Hành tinh tương lai", BossesData.BLACK_GOKU);
        unavailable(definitions, "SUPER_BLACK_GOKU", "Hành tinh tương lai", BossesData.SUPER_BLACK_GOKU.getName(), phaseOf("Black Goku"));
        original(definitions, BossID.CUMBER, "Hành tinh tương lai", BossesData.CUMBER);
        unavailable(definitions, "SUPER_CUMBER", "Hành tinh tương lai", BossesData.SUPER_CUMBER.getName(), phaseOf("Cumber"));
        original(definitions, BossID.BABY, "Hành tinh tương lai", BossesData.BABY);
        unavailable(definitions, "BABY_2", "Hành tinh tương lai", "Baby (dạng 2)", phaseOf("Baby"));
        unavailable(definitions, "BABY_3", "Hành tinh tương lai", "Baby (dạng 3)", phaseOf("Baby"));
        unavailable(definitions, "CADIC_M", "Hành tinh tương lai", BossesData.CADIC_M.getName(), "Mẫu dữ liệu chưa được nối với một trận boss trong máy chủ.");

        unavailable(definitions, "MABU", "Mabư", BossesData.MABU.getName(), MABU_REASON);
        unavailable(definitions, "SUPER_BU", "Mabư", BossesData.SUPER_BU.getName(), MABU_REASON);
        unavailable(definitions, "BU_TENK", "Mabư", BossesData.BU_TENK.getName(), MABU_REASON);
        unavailable(definitions, "BU_HAN", "Mabư", BossesData.BU_HAN.getName(), MABU_REASON);
        unavailable(definitions, "KID_BU", "Mabư", BossesData.KID_BU.getName(), MABU_REASON);
        unavailable(definitions, "SUPER_BU_BUNG", "Mabư", "Super Bư (bụng)", MABU_REASON);
        unavailable(definitions, "MABU_12H", "Mabư", BossesData.MABU_12H.getName(), MABU_REASON);
        unavailable(definitions, "GOKU", "Mabư", BossesData.GOKU.getName(), MABU_REASON);
        unavailable(definitions, "CADIC", "Mabư", "Ca Đít (Mabư)", MABU_REASON);
        unavailable(definitions, "DRABURA", "Mabư", BossesData.DRABURA.getName(), MABU_REASON);
        unavailable(definitions, "DRABURA_2", "Mabư", "Drabura (dạng 2)", MABU_REASON);
        unavailable(definitions, "DRABURA_3", "Mabư", "Drabura (dạng 3)", MABU_REASON);
        unavailable(definitions, "BUI_BUI", "Mabư", BossesData.BUI_BUI.getName(), MABU_REASON);
        unavailable(definitions, "BUI_BUI_2", "Mabư", "Bui Bui (dạng 2)", MABU_REASON);
        unavailable(definitions, "YACON", "Mabư", BossesData.YACON.getName(), MABU_REASON);

        unavailable(definitions, "XINBATO", "Đại hội võ thuật", BossesData.XINBATO.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "CHA_PA", "Đại hội võ thuật", BossesData.CHA_PA.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "PON_PUT", "Đại hội võ thuật", BossesData.PON_PUT.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "CHAN_XU", "Đại hội võ thuật", BossesData.CHAN_XU.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "TAU_PAY_PAY", "Đại hội võ thuật", BossesData.TAU_PAY_PAY.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "YAMCHA", "Đại hội võ thuật", BossesData.YAMCHA.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "POCOLO", "Đại hội võ thuật", "Pôcôlô (đại hội)", TOURNAMENT_REASON);
        unavailable(definitions, "JACKY_CHUN", "Đại hội võ thuật", BossesData.JACKY_CHUN.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "THIEN_XIN_HANG", "Đại hội võ thuật", BossesData.THIEN_XIN_HANG.getName(), TOURNAMENT_REASON);
        unavailable(definitions, "THIEN_XIN_HANG_CLONE", "Đại hội võ thuật", "Thiên Xin Hăng (phân thân)", TOURNAMENT_REASON);
        unavailable(definitions, "LIU_LIU", "Đại hội võ thuật", BossesData.LIU_LIU.getName(), TOURNAMENT_REASON);

        unavailable(definitions, "SOI_HEC_QUYN", "Đại hội võ thuật", "Sói Héc Quyn (đại hội)", TOURNAMENT_REASON);
        unavailable(definitions, "O_DO", "Đại hội võ thuật", "Ở dơ (đại hội)", TOURNAMENT_REASON);
        unavailable(definitions, "TAU_PAY_PAY_DONG_NAM_KARIN", "Boss ngoài bản đồ", "Tàu Pảy Pảy (Đông Nam Karin)", "Xuất hiện theo kịch bản riêng của Đông Nam Karin, bản đồ 111.");
        unavailable(definitions, "AN_TROM", "Boss ngoài bản đồ", "Ăn trộm (mẫu dự phòng)", "Mẫu dữ liệu dự phòng. Boss Ăn trộm ngoài bản đồ dùng kịch bản riêng.");
        original(definitions, BossID.RONG_NHI, "Boss ngoài bản đồ", BossesData.RONG_NHI);

        unavailable(definitions, "BUJIN", "Băng Bojack", BossesData.BUJIN.getName(), "Thành viên băng Bojack. Chọn Bojack để mở cả trận.");
        unavailable(definitions, "KOGU", "Băng Bojack", BossesData.KOGU.getName(), "Thành viên băng Bojack. Chọn Bojack để mở cả trận.");
        unavailable(definitions, "ZANGYA", "Băng Bojack", BossesData.ZANGYA.getName(), "Thành viên băng Bojack. Chọn Bojack để mở cả trận.");
        unavailable(definitions, "BIDO", "Băng Bojack", BossesData.BIDO.getName(), "Thành viên băng Bojack. Chọn Bojack để mở cả trận.");
        original(definitions, BossID.BOJACK, "Băng Bojack", BossesData.BOJACK.getName(),
                "Thả cả băng Bojack và mở dạng Siêu Bojack theo diễn biến trận đánh.", ANY_PUBLIC_MAP);
        unavailable(definitions, "SUPER_BOJACK", "Băng Bojack", "Siêu Bojack (dạng biến hình)", phaseOf("Bojack"));
        original(definitions, BossID.SUPER_BOJACK, "Băng Bojack", BossesData.SUPER_BOJACK_2);

        unavailable(definitions, "TAP_SU_0", "Yardrat", BossesData.TAP_SU_0.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAP_SU_1", "Yardrat", BossesData.TAP_SU_1.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAP_SU_2", "Yardrat", BossesData.TAP_SU_2.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAP_SU_3", "Yardrat", BossesData.TAP_SU_3.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAP_SU_4", "Yardrat", BossesData.TAP_SU_4.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAN_BINH_5", "Yardrat", BossesData.TAN_BINH_5.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAN_BINH_0", "Yardrat", BossesData.TAN_BINH_0.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAN_BINH_1", "Yardrat", BossesData.TAN_BINH_1.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAN_BINH_2", "Yardrat", BossesData.TAN_BINH_2.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAN_BINH_3", "Yardrat", BossesData.TAN_BINH_3.getName(), YARDRAT_REASON);
        unavailable(definitions, "TAN_BINH_4", "Yardrat", BossesData.TAN_BINH_4.getName(), YARDRAT_REASON);
        unavailable(definitions, "CHIEN_BINH_5", "Yardrat", BossesData.CHIEN_BINH_5.getName(), YARDRAT_REASON);
        unavailable(definitions, "CHIEN_BINH_0", "Yardrat", BossesData.CHIEN_BINH_0.getName(), YARDRAT_REASON);
        unavailable(definitions, "CHIEN_BINH_1", "Yardrat", BossesData.CHIEN_BINH_1.getName(), YARDRAT_REASON);
        unavailable(definitions, "CHIEN_BINH_2", "Yardrat", BossesData.CHIEN_BINH_2.getName(), YARDRAT_REASON);
        unavailable(definitions, "CHIEN_BINH_3", "Yardrat", BossesData.CHIEN_BINH_3.getName(), YARDRAT_REASON);
        unavailable(definitions, "CHIEN_BINH_4", "Yardrat", BossesData.CHIEN_BINH_4.getName(), YARDRAT_REASON);
        unavailable(definitions, "DOI_TRUONG_5", "Yardrat", BossesData.DOI_TRUONG_5.getName(), YARDRAT_REASON);

        unavailable(definitions, "KHIDOT", "Sự kiện", BossesData.KHIDOT.getName(), EVENT_REASON);
        unavailable(definitions, "NGUYETTHAN", "Sự kiện", BossesData.NGUYETTHAN.getName(), EVENT_REASON);
        unavailable(definitions, "NHATTTHAN", "Sự kiện", BossesData.NHATTTHAN.getName(), EVENT_REASON);
        unavailable(definitions, "MA_TROI", "Sự kiện", BossesData.MA_TROI.getName(), EVENT_REASON);
        unavailable(definitions, "DOI", "Sự kiện", BossesData.DOI.getName(), EVENT_REASON);
        unavailable(definitions, "BI_MA", "Sự kiện", BossesData.BI_MA.getName(), EVENT_REASON);
        unavailable(definitions, "ONG_GIA_NOEL", "Sự kiện", BossesData.ONG_GIA_NOEL.getName(), EVENT_REASON);
        unavailable(definitions, "THUY_TINH", "Sự kiện", BossesData.THUY_TINH.getName(), EVENT_REASON);
        unavailable(definitions, "SON_TINH", "Sự kiện", BossesData.SON_TINH.getName(), EVENT_REASON);
        unavailable(definitions, "LAN_CON", "Sự kiện", BossesData.LAN_CON.getName(), EVENT_REASON);

        unavailable(definitions, "DRACULA", "Võ đài Hạt Mít", BossesData.DRACULA.getName(), ARENA_REASON);
        unavailable(definitions, "NGUOI_VO_HINH", "Võ đài Hạt Mít", BossesData.NGUOI_VO_HINH.getName(), ARENA_REASON);
        unavailable(definitions, "BONG_BANG", "Võ đài Hạt Mít", BossesData.BONG_BANG.getName(), ARENA_REASON);
        unavailable(definitions, "VUA_QUY_SA_TANG", "Võ đài Hạt Mít", BossesData.VUA_QUY_SA_TANG.getName(), ARENA_REASON);
        unavailable(definitions, "THO_DAU_BAC", "Võ đài Hạt Mít", BossesData.THO_DAU_BAC.getName(), ARENA_REASON);

        unavailable(definitions, "TAUPAYPAY", "Luyện tập", "Tàu Pảy Pảy (luyện tập)", TRAINING_REASON);
        unavailable(definitions, "KARIN", "Luyện tập", BossesData.KARIN.getName(), TRAINING_REASON);
        unavailable(definitions, "YAJIRO", "Luyện tập", BossesData.YAJIRO.getName(), TRAINING_REASON);
        unavailable(definitions, "MRPOPO", "Luyện tập", BossesData.MRPOPO.getName(), TRAINING_REASON);
        unavailable(definitions, "THUONG_DE", "Luyện tập", BossesData.THUONG_DE.getName(), TRAINING_REASON);
        unavailable(definitions, "KHI_BUBBLES", "Luyện tập", BossesData.KHI_BUBBLES.getName(), TRAINING_REASON);
        unavailable(definitions, "THAN_VU_TRU", "Luyện tập", BossesData.THAN_VU_TRU.getName(), TRAINING_REASON);
        unavailable(definitions, "TO_SU_KAIO", "Luyện tập", BossesData.TO_SU_KAIO.getName(), TRAINING_REASON);
        unavailable(definitions, "WHIS", "Luyện tập", BossesData.WHIS.getName(), TRAINING_REASON);
        unavailable(definitions, BossID.BROLY, "Broly", "Boss ngoài bản đồ", BROLY_REASON);
        unavailable(definitions, BossID.SUPER_BROLY, "Super Broly", "Boss ngoài bản đồ", BROLY_REASON);
        unavailable(definitions, "AN_TROM_TREN_BAN_DO", "Boss ngoài bản đồ", "Ăn trộm", THIEF_REASON);
        unavailable(definitions, "O_DO_TREN_BAN_DO", "Boss ngoài bản đồ", "Ở dơ", MINI_WORLD_REASON);
        unavailable(definitions, "VIRUT", "Boss ngoài bản đồ", "Vi-rút", MINI_WORLD_REASON);
        unavailable(definitions, "MAT_TROI", "Boss ngoài bản đồ", "Mặt trời", MINI_WORLD_REASON);

        unavailable(definitions, "POCOLO_THAN_THUY", "Siêu Thần Thủy", "Ma vương Pôcôlô",
                "Được tạo khi người chơi hoàn thành điều kiện trong thử thách Siêu Thần Thủy.");
        String redRibbon = "Doanh Trại";
        unavailable(definitions, "TRUNG_UY_TRANG", redRibbon, "Trung uý Trắng", RED_RIBBON_REASON);
        unavailable(definitions, "TRUNG_UY_XANH_LO", redRibbon, "Trung uý Xanh Lơ", RED_RIBBON_REASON);
        unavailable(definitions, "TRUNG_UY_THEP", redRibbon, "Trung uý Thép", RED_RIBBON_REASON);
        unavailable(definitions, "NINJA_AO_TIM", redRibbon, "Ninja Áo Tím", RED_RIBBON_REASON);
        unavailable(definitions, "NINJA_AO_TIM_CLONE", redRibbon, "Ninja Áo Tím (phân thân)",
                "Được Ninja Áo Tím gọi trong trận tại Doanh Trại.");
        for (int i = 0; i < 4; i++) {
            unavailable(definitions, "ROBOT_VE_SI_" + i, redRibbon, "Rôbốt Vệ Sĩ 0" + i, RED_RIBBON_REASON);
        }
        unavailable(definitions, "TRUNG_UY_XANH_LO_BDKB", "Bản Đồ Kho Báu", "Trung úy Xanh Lơ",
                "Được tạo theo cấp phụ bản Bản Đồ Kho Báu của bang.");
        unavailable(definitions, "DR_LYCHEE", "Khí Gas Hủy Diệt", "Dr Lychee",
                "Xuất hiện khi bang dọn hết quái trong Khí Gas Hủy Diệt.");
        unavailable(definitions, "HATCHIYACK", "Khí Gas Hủy Diệt", "Hatchiyack",
                "Xuất hiện sau trận Dr Lychee trong Khí Gas Hủy Diệt.");
        String snakeWay = "Con Đường Rắn Độc";
        for (int i = 1; i <= 6; i++) {
            unavailable(definitions, "SAIBAMEN_" + i, snakeWay, "Số " + i, SNAKE_WAY_REASON);
        }
        unavailable(definitions, "NADIC", snakeWay, "Nađíc", SNAKE_WAY_REASON);
        unavailable(definitions, "CADICH", snakeWay, "Cađích", SNAKE_WAY_REASON);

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
        return Collections.unmodifiableMap(definitions);
    }

    private static void original(Map<Integer, Entry> definitions, int id, String category, BossData data) {
        original(definitions, id, category, data.getName(), "", ANY_PUBLIC_MAP);
    }

    private static void original(Map<Integer, Entry> definitions, int id, String category,
            String name, String reason, int requiredMapId) {
        add(definitions, new Entry(id, name, Mode.ORIGINAL, category, reason, requiredMapId));
    }

    private static String phaseOf(String boss) {
        return "Dạng biến hình của " + boss + ". Thả boss gốc để chơi toàn bộ trận.";
    }

    private static void giantMob(Map<Integer, Entry> definitions, int mobId, String name) {
        unavailable(definitions, mobId, name, "Quái khổng lồ", GIANT_MOB_REASON);
    }

    private static void unavailable(Map<Integer, Entry> definitions, String key, String category,
            String name, String reason) {
        unavailable(definitions, catalogId(key), name, category, reason);
    }

    private static void unavailable(Map<Integer, Entry> definitions, int id, String name, String category, String reason) {
        add(definitions, new Entry(id, name, Mode.UNAVAILABLE, category, reason, ANY_PUBLIC_MAP));
    }

    private static int catalogId(String key) {
        // Keep stable dashboard identifiers for metadata without a spawnable boss ID.
        return 1_000_000 + (key.hashCode() & 0x00ff_ffff);
    }

    private static void add(Map<Integer, Entry> definitions, Entry entry) {
        if (definitions.putIfAbsent(entry.id(), entry) != null) {
            throw new IllegalStateException("Mã mẫu boss bị trùng: " + entry.id());
        }
    }
}
