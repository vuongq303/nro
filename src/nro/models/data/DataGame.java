package nro.models.data;

import nro.models.player_system.Template.HeadAvatar;
import nro.models.player_system.Template.MapTemplate;

import java.util.HashMap;
import java.util.Map;

import nro.models.utils.FileIO;
import nro.models.services.Service;
import nro.models.skill.NClass;
import nro.models.skill.Skill;
import nro.models.player_system.Template.MobTemplate;
import nro.models.player_system.Template.NpcTemplate;
import nro.models.player_system.Template.SkillTemplate;
import nro.models.interfaces.ISession;
import nro.models.network.Message;
import nro.models.player.NPoint;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.WeakHashMap;
import nro.models.server.Manager;
import nro.models.network.MySession;
import nro.models.utils.Logger;

import nro.models.player_system.Template.BgItem;

public class DataGame {

    public static byte vsData = 10;
    public static byte vsMap = 2;
    public static volatile byte vsSkill = 1;
    public static volatile byte vsItem = 11;
    public static final Object CATALOG_LOCK = new Object();
    public static int vsRes = 1;
    public static short maxSmallVersion = 32767;
    private static final int MAX_RESOURCE_FRAME_BYTES = 0xFFFFFF;
    private static final Map<MySession, ResourceOffer> RESOURCE_OFFERS = new WeakHashMap<>();
    private static final Map<MySession, Integer> CATALOG_OFFERS = new WeakHashMap<>();

    public static String LINK_IP_PORT = "Ngọc Rồng Online:36.50.134.190:14445:0";
    public static Map<Object, Object> MAP_MOUNT_NUM = new HashMap<>();

    public static void sendVersionGame(MySession session) {
        synchronized (CATALOG_LOCK) {
            sendCatalogOffer(session);
        }
    }

    public static boolean catalogOfferCurrent(MySession session) {
        synchronized (CATALOG_LOCK) {
            Integer offered = CATALOG_OFFERS.get(session);
            if (offered != null && offered != catalogVersionPair()) {
                sendCatalogOffer(session);
                return false;
            }
            return true;
        }
    }

    private static int catalogVersionPair() {
        return (Byte.toUnsignedInt(vsSkill) << 8) | Byte.toUnsignedInt(vsItem);
    }

    private static void sendCatalogOffer(MySession session) {
        Message msg;
        try {
            msg = Service.gI().messageNotMap((byte) 4);
            msg.writer().writeByte(vsData);
            msg.writer().writeByte(vsMap);
            msg.writer().writeByte(vsSkill);
            msg.writer().writeByte(vsItem);
            msg.writer().writeByte(0);

            long[] smtieuchuan = {1000L, 3000L, 15000L, 40000L, 90000L, 170000L, 340000L, 700000L,
                1500000L, 15000000L, 150000000L, 1500000000L, 5000000000L, 10000000000L, 40000000000L,
                50_010_000_000L, 60_010_000_000L, 70_010_000_000L, 80_010_000_000L, 90_010_000_000L,
                NPoint.MAX_POWER, 1_000_010_000_000L, 10_000_010_000_000L};
            msg.writer().writeByte(smtieuchuan.length);
            for (int i = 0; i < smtieuchuan.length; i++) {
                msg.writer().writeLong(smtieuchuan[i]);
            }
            CATALOG_OFFERS.put(session, catalogVersionPair());
            session.sendMessage(msg);
            msg.cleanup();
        } catch (IOException e) {
        }
    }

    //vData
    public static void updateData(MySession session) {
        final byte[] dart = FileIO.readFile("data/update_data/dart");
        final byte[] arrow = FileIO.readFile("data/update_data/arrow");
        final byte[] effect = FileIO.readFile("data/update_data/effect");
        final byte[] image = FileIO.readFile("data/update_data/image");
        final byte[] part = FileIO.readFile("data/update_data/part");
        final byte[] skill = FileIO.readFile("data/update_data/skill");

        Message msg;
        try {
            msg = new Message(-87);
            msg.writer().writeByte(vsData);
            msg.writer().writeInt(dart.length);
            msg.writer().write(dart);
            msg.writer().writeInt(arrow.length);
            msg.writer().write(arrow);
            msg.writer().writeInt(effect.length);
            msg.writer().write(effect);
            msg.writer().writeInt(image.length);
            msg.writer().write(image);
            msg.writer().writeInt(part.length);
            msg.writer().write(part);
            msg.writer().writeInt(skill.length);
            msg.writer().write(skill);

            session.doSendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    //vMap
    public static void updateMap(MySession session) {
        Message msg;
        try {
            msg = Service.gI().messageNotMap((byte) 6);
            msg.writer().writeByte(vsMap);
            msg.writer().writeByte(Manager.MAP_TEMPLATES.length);
            for (MapTemplate temp : Manager.MAP_TEMPLATES) {
                msg.writer().writeUTF(temp.name);
            }
            msg.writer().writeByte(Manager.NPC_TEMPLATES.size());
            for (NpcTemplate temp : Manager.NPC_TEMPLATES) {
                msg.writer().writeUTF(temp.name);
                msg.writer().writeShort(temp.head);
                msg.writer().writeShort(temp.body);
                msg.writer().writeShort(temp.leg);
                msg.writer().writeByte(0);
            }
            msg.writer().writeByte(Manager.MOB_TEMPLATES.size());
            for (MobTemplate temp : Manager.MOB_TEMPLATES) {
                msg.writer().writeByte(temp.type);
                msg.writer().writeUTF(temp.name);
                msg.writer().writeInt(temp.hp);
                msg.writer().writeByte(temp.rangeMove);
                msg.writer().writeByte(temp.speed);
                msg.writer().writeByte(temp.dartType);
            }
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(DataGame.class, e);
        }
    }

    //vSkill
    public static void updateSkill(MySession session) {
        synchronized (CATALOG_LOCK) {
            if (!catalogOfferCurrent(session)) {
                return;
            }
            Message msg = new Message(-28);
            try {
                msg.writer().writeByte(7);
                msg.writer().writeByte(vsSkill);
                msg.writer().writeByte(0); // count skill option
                msg.writer().writeByte(Manager.NCLASS.size());
                for (NClass nClass : Manager.NCLASS) {
                    msg.writer().writeUTF(nClass.name);
                    msg.writer().writeByte(nClass.skillTemplatess.size());
                    for (SkillTemplate template : nClass.skillTemplatess) {
                        msg.writer().writeByte(template.id);
                        msg.writer().writeUTF(template.name);
                        msg.writer().writeByte(template.maxPoint);
                        msg.writer().writeByte(template.manaUseType);
                        msg.writer().writeByte(template.type);
                        msg.writer().writeShort(template.iconId);
                        msg.writer().writeUTF(template.damInfo);
                        msg.writer().writeUTF("null");
                        msg.writer().writeByte(template.skillss.size() + (template.id == 0 ? 2 : 0));
                        for (Skill level : template.skillss) {
                            writeSkillLevel(msg, template, level);
                        }
                        if (template.id == 0) {
                            // Legacy clients expect two empty skill IDs after the Dragon levels.
                            for (int id = 105; id <= 106; id++) {
                                Skill empty = new Skill();
                                empty.skillId = (short) id;
                                empty.moreInfo = "";
                                writeSkillLevel(msg, template, empty);
                            }
                        }
                    }
                }
                session.sendMessage(msg);
            } catch (Exception e) {
                Logger.logException(DataGame.class, e);
            } finally {
                msg.cleanup();
            }
        }
    }

    private static void writeSkillLevel(Message msg, SkillTemplate template, Skill skill) throws IOException {
        Skill.Balance tuning = skill.balance();
        msg.writer().writeShort(skill.skillId);
        msg.writer().writeByte(skill.point);
        msg.writer().writeLong(tuning.powerRequire());
        msg.writer().writeShort(tuning.manaUse());
        msg.writer().writeInt(tuning.cooldownMs());
        msg.writer().writeShort(tuning.dx());
        msg.writer().writeShort(tuning.dy());
        msg.writer().writeByte(tuning.maxTargets());
        msg.writer().writeShort(switch (template.id) {
            case Skill.THAI_DUONG_HA_SAN -> Math.min(Short.MAX_VALUE, skill.effectDuration(tuning.damage()));
            case Skill.THOI_MIEN -> skill.effectDuration(tuning.damage() * 1000) / 1000;
            case Skill.TRI_THUONG, Skill.TAI_TAO_NANG_LUONG, Skill.HUYT_SAO -> skill.effectPercent(tuning.damage());
            default -> tuning.damage();
        });
        msg.writer().writeShort(skill.price);
        msg.writer().writeUTF(skill.moreInfo);
    }

    public static void sendDataImageVersion(MySession session) {
        Message msg;
        try {
        } catch (Exception e) {
            Logger.logException(DataGame.class, e);
        }
    }

    public static void sendEffectTemplate(MySession session, int id, int... idtemp) {
        int idT = id;
        if (idtemp.length > 0 && idtemp[0] != 0) {
            idT = idtemp[0];
        }
        Message msg;
        try {
            final byte[] effData = FileIO.readFile("data/effdata/DataEffect_" + idT);
            final byte[] effImg = FileIO.readFile("data/effect/x" + session.zoomLevel + "/ImgEffect_" + idT + ".png");
            if (effData == null || effImg == null) {
                return;
            }
            msg = new Message(-66);
            msg.writer().writeShort(id);
            msg.writer().writeInt(effData.length);
            msg.writer().write(effData);
            if (session.version > 220) {
                msg.writer().write(idT == 60 ? 2 : 0);
            }
            msg.writer().writeInt(effImg.length);
            msg.writer().write(effImg);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendBgItemVersion(MySession session) {
        Message msg;
        try {
            msg = new Message(-93);
            msg.writer().writeShort(Manager.BG_ITEMS.size());
            for (BgItem bgItem : Manager.BG_ITEMS) {
                msg.writer().writeByte(bgItem.id);
            }
            session.sendMessage(msg);
        } catch (Exception e) {
            Logger.logException(DataGame.class, e);
        }
    }

    public static void sendItemBGTemplate(MySession session, int id) {
        Message msg;
        try {
            final byte[] bg_temp = FileIO.readFile("data/item_bg_temp/x" + session.zoomLevel + "/" + id + ".png");
            if (bg_temp == null) {
                return;
            }
            msg = new Message(-32);
            msg.writer().writeShort(id);
            msg.writer().writeInt(bg_temp.length);
            msg.writer().write(bg_temp);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(DataGame.class, e);
        }
    }

    public static void sendDataItemBG(MySession session) {
        Message msg;
        try {
            msg = new Message(-31);
            msg.writer().writeShort(Manager.BG_ITEMS.size());
            for (BgItem bgItem : Manager.BG_ITEMS) {
                msg.writer().writeShort(bgItem.idImage);
                msg.writer().writeByte(bgItem.layer);
                msg.writer().writeShort(bgItem.dx);
                msg.writer().writeShort(bgItem.dy);
                msg.writer().writeByte(0);
            }
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendIcon(MySession session, int id) {
        Message msg;
        try {
            final byte[] icon = FileIO.readFile("data/icon/x" + session.zoomLevel + "/" + id + ".png");

            if (icon == null) {
                return;
            }

            msg = new Message(-67);
            msg.writer().writeInt(id);
            msg.writer().writeInt(icon.length);
            msg.writer().write(icon);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendSmallVersion(MySession session) {
        Message msg;
        try {
            msg = new Message(-77);
            msg.writer().writeShort(maxSmallVersion);
            for (int i = 0; i < maxSmallVersion; i++) {
                msg.writer().writeByte(0);
            }
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void requestMobTemplate(MySession session, int id) {
        Message msg;
        try {
//            if (!session.check && id > 106) {
//                byte[] mob = FileIO.readFile("data/mob/x" + session.zoomLevel + "/" + 0);
//                msg = new Message(11);
//                msg.writer().writeByte(id);
//                msg.writer().write(mob);
//                session.sendMessage(msg);
//                msg.cleanup();
//                return;
//            }
            final byte[] mob = FileIO.readFile("data/mob/x" + session.zoomLevel + "/" + id);
            msg = new Message(11);
            msg.writer().writeByte(id);
            msg.writer().write(mob);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
        }
    }

    public static byte[] readTileSetInfo() throws IOException {
        try {
            return Files.readAllBytes(Path.of("data/map/tile_set_Info"));
        } catch (NoSuchFileException e) {
            return Files.readAllBytes(Path.of("data/map/tile_set_info"));
        }
    }

    public static void sendTileSetInfo(MySession session) {
        Message msg = null;
        try {
            byte[] data = readTileSetInfo();
            if (data.length == 0) {
                throw new IOException("Tệp dữ liệu tileset trống");
            }
            msg = new Message(-82);
            msg.writer().write(data);
            session.sendMessage(msg);
        } catch (IOException e) {
            Logger.logException(DataGame.class, e);
        } finally {
            if (msg != null) {
                msg.cleanup();
            }
        }
    }

    //data vẽ map
    public static void sendMapTemp(MySession session, int id) {
        Message msg;
        try {
            final byte[] data = FileIO.readFile("data/map/tile_map_data/" + id);
            if (data == null) {
                return;
            }
            msg = new Message(-28);
            msg.writer().writeByte(10);
            msg.writer().write(data);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            Logger.logException(DataGame.class, e);
        }
    }

    //head-avatar
    public static void sendHeadAvatar(Message msg) {
        try {
            msg.writer().writeShort(Manager.HEAD_AVATARS.size());
            for (HeadAvatar ha : Manager.HEAD_AVATARS) {
                msg.writer().writeShort(ha.headId);
                msg.writer().writeShort(ha.avatarId);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendImageByName(MySession session, String imgName) {
        Message msg;
        try {
            msg = new Message(66);
            msg.writer().writeUTF(imgName);
            msg.writer().writeByte(Manager.getNFrameImageByName(imgName));

            final byte[] data = FileIO.readFile("data/img_by_name/x" + session.zoomLevel + "/" + imgName + ".png");

            if (data == null) {
                msg.writer().writeInt(0);
            } else {
                msg.writer().writeInt(data.length);
                msg.writer().write(data);
            }

            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendVersionRes(ISession session) {
        Message msg;
        try {
            msg = new Message(-74);
            msg.writer().writeByte(0);
            msg.writer().writeInt(vsRes);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void sendSizeRes(MySession session) {
        Message message = new Message(-74);
        try {
            ResourceOffer offer = listResources(session.zoomLevel, vsRes);
            synchronized (RESOURCE_OFFERS) {
                RESOURCE_OFFERS.put(session, offer);
            }
            message.writer().writeByte(1);
            message.writer().writeShort(offer.files().size());
            session.sendMessage(message);
        } catch (IOException e) {
            Logger.logException(DataGame.class, e);
        } finally {
            message.cleanup();
        }
    }

    public static void sendRes(MySession session) {
        ResourceOffer offered;
        synchronized (RESOURCE_OFFERS) {
            offered = RESOURCE_OFFERS.remove(session);
        }
        byte zoom = session.zoomLevel;
        int version = vsRes;
        session.queueResourceStream(() -> {
            session.recordResourceProgress();
            try {
                sendResourceFiles(session, offered != null ? offered : listResources(zoom, version));
            } catch (IOException e) {
                if (session.isConnected()) {
                    Logger.logException(DataGame.class, e);
                }
                throw e;
            }
        });
    }

    private static ResourceOffer listResources(byte zoom, int version) throws IOException {
        Path folder = Path.of("data", "res", "x" + zoom);
        if (!Files.isDirectory(folder)) {
            return new ResourceOffer(List.of(), version);
        }
        try (var entries = Files.list(folder)) {
            List<Path> files = entries.filter(Files::isRegularFile).sorted().toList();
            if (files.size() > Short.MAX_VALUE) {
                throw new IOException("Quá nhiều tài nguyên trong " + folder);
            }
            return new ResourceOffer(files, version);
        }
    }

    private static void sendResourceFiles(MySession session, ResourceOffer offer) throws Exception {
        for (Path file : offer.files()) {
            if (!session.isConnected()) {
                return;
            }
            if (Files.size(file) > MAX_RESOURCE_FRAME_BYTES) {
                throw new IOException("Tệp tài nguyên vượt giới hạn gói tin: " + file.getFileName());
            }
            byte[] data = Files.readAllBytes(file);
            Message message = new Message(-74);
            try {
                message.writer().writeByte(2);
                message.writer().writeUTF(file.getFileName().toString());
                message.writer().writeInt(data.length);
                if ((long) message.writer().size() + data.length > MAX_RESOURCE_FRAME_BYTES) {
                    throw new IOException("Gói tài nguyên vượt giới hạn: " + file.getFileName());
                }
                message.writer().write(data);
                session.doSendMessage(message);
                session.recordResourceProgress();
            } finally {
                message.cleanup();
            }
        }
        if (session.isConnected()) {
            Message finish = new Message(-74);
            try {
                finish.writer().writeByte(3);
                finish.writer().writeInt(offer.version());
                session.doSendMessage(finish);
                session.recordResourceProgress();
            } finally {
                finish.cleanup();
            }
        }
    }

    private record ResourceOffer(List<Path> files, int version) {
    }

    public static void sendLinkIP(MySession session) {
        Message msg;
        try {
            msg = new Message(-29);
            msg.writer().writeByte(2);
            msg.writer().writeUTF(LINK_IP_PORT + ",0,0");
            msg.writer().writeByte(1);
            session.sendMessage(msg);
            msg.cleanup();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
