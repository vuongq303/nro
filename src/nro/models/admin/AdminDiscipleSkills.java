package nro.models.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import nro.models.player.Pet;
import nro.models.player_system.Template.SkillTemplate;
import nro.models.skill.PlayerSkill;
import nro.models.skill.Skill;
import nro.models.utils.SkillUtil;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class AdminDiscipleSkills {

    // The native rolls are in PetService.createNewPet and Pet.openSkill2 through openSkill5.
    private static final int[][] CHOICES = {
        {Skill.DRAGON, Skill.DEMON, Skill.GALICK},
        {Skill.KAMEJOKO, Skill.MASENKO, Skill.ANTOMIC},
        {Skill.THAI_DUONG_HA_SAN, Skill.TAI_TAO_NANG_LUONG, Skill.KAIOKEN},
        {Skill.BIEN_KHI, Skill.DE_TRUNG, Skill.KHIEN_NANG_LUONG},
    };
    private static final int[][] SPECIAL_CHOICES = {
        {Skill.SUPER_KAME}, {Skill.MA_PHONG_BA}, {Skill.LIEN_HOAN_CHUONG}
    };
    private static final long[] UNLOCK_POWER = {0, 150_000_000L, 1_500_000_000L, 20_000_000_000L, 40_000_000_000L};

    private AdminDiscipleSkills() {
    }

    static JsonArray view(JsonArray encoded, int type, int gender, long power) {
        JsonArray stored = AdminDisciple.array(encoded.get(3));
        JsonArray slots = new JsonArray();
        int slotCount = hasSpecial(type) ? UNLOCK_POWER.length : CHOICES.length;
        for (int index = 0; index < slotCount; index++) {
            StoredSkill current = storedSkill(stored, index);
            boolean unlocked = isUnlocked(stored, index, type, power);
            JsonArray choices = new JsonArray();
            int highestChoice = 0;
            int currentMax = 0;
            for (int id : choices(index, type, gender)) {
                SkillTemplate template = SkillUtil.findSkillTemplate(id);
                int limit = maxLevel(template, index);
                if (limit == 0) {
                    continue;
                }
                JsonObject choice = new JsonObject();
                choice.addProperty("id", id);
                choice.addProperty("name", template.name);
                choice.addProperty("minLevel", 1);
                choice.addProperty("maxLevel", limit);
                choices.add(choice);
                highestChoice = Math.max(highestChoice, limit);
                if (id == current.id()) {
                    currentMax = limit;
                }
            }
            SkillTemplate template = current.id() < 0 ? null : SkillUtil.findSkillTemplate(current.id());
            JsonObject item = new JsonObject();
            item.addProperty("slot", index + 1);
            item.addProperty("id", current.id());
            item.addProperty("name", template != null ? template.name : current.id() < 0 ? "" : "Kỹ năng " + current.id());
            item.addProperty("level", current.level());
            item.addProperty("unlocked", unlocked);
            item.addProperty("editable", unlocked && highestChoice > 0 && (index != 4 || currentMax == 0 || current.level() != 1));
            item.addProperty("minLevel", highestChoice > 0 ? 1 : 0);
            item.addProperty("maxLevel", currentMax > 0 ? currentMax : highestChoice);
            item.addProperty("requiredPower", Long.toString(UNLOCK_POWER[index]));
            item.add("choices", choices);
            slots.add(item);
        }
        return slots;
    }

    static Edit plan(JsonArray encoded, Pet live, JsonArray requested, int type, int gender, long power) {
        JsonArray stored = AdminDisciple.array(encoded.get(3));
        Map<Integer, Skill> replacements = new HashMap<>();
        Set<Integer> requestedSlots = new HashSet<>();
        for (JsonElement element : requested) {
            if (!element.isJsonObject()) {
                throw new IllegalArgumentException("Mỗi kỹ năng phải gồm ô và cấp.");
            }
            JsonObject input = element.getAsJsonObject();
            if (!Set.of("slot", "id", "level").containsAll(input.keySet())) {
                throw new IllegalArgumentException("Trường kỹ năng đệ tử không hợp lệ.");
            }
            int slot = integer(input, "slot");
            if (slot < 1 || slot > UNLOCK_POWER.length || !requestedSlots.add(slot)) {
                throw new IllegalArgumentException("Ô kỹ năng đệ tử không hợp lệ hoặc bị lặp.");
            }
            int index = slot - 1;
            if (!isUnlocked(stored, index, type, power)) {
                throw new IllegalArgumentException("Ô kỹ năng " + slot + " của đệ tử chưa mở.");
            }
            StoredSkill current = storedSkill(stored, index);
            int id = input.has("id") ? integer(input, "id") : current.id();
            int level = integer(input, "level");
            if (!allows(index, type, gender, id)) {
                throw new IllegalArgumentException("Kỹ năng không phù hợp với ô " + slot + " của đệ tử.");
            }
            SkillTemplate template = SkillUtil.findSkillTemplate(id);
            int max = maxLevel(template, index);
            if (level < 1 || level > max) {
                throw new IllegalArgumentException("Cấp kỹ năng ô " + slot + " phải từ 1 đến " + max + ".");
            }
            if (id == current.id() && level == current.level()) {
                continue;
            }
            Skill replacement = SkillUtil.createSkill(id, level);
            if (replacement == null || replacement.point != level || replacement.skillId == -1) {
                throw new IllegalArgumentException("Cấp kỹ năng này chưa có dữ liệu trong game.");
            }
            if (index == 1) {
                replacement.coolDown = 1000;
            }
            replacement.lastTimeUseThisSkill = current.lastUsed();
            if (id == current.id()) {
                replacement.currLevel = current.mastery();
            }
            replacements.put(index, replacement);
        }

        String disconnectReason = disconnectReason(live, replacements);
        for (Map.Entry<Integer, Skill> replacement : replacements.entrySet()) {
            int index = replacement.getKey();
            Skill skill = replacement.getValue();
            JsonArray record = new JsonArray();
            record.add(skill.template.id);
            record.add(skill.point);
            record.add(skill.lastTimeUseThisSkill);
            record.add(skill.currLevel);
            while (stored.size() <= index) {
                stored.add("[-1,0,0,0]");
            }
            stored.set(index, new JsonPrimitive(record.toString()));
        }
        if (!replacements.isEmpty()) {
            encoded.set(3, new JsonPrimitive(stored.toString()));
        }
        return new Edit(replacements, disconnectReason);
    }

    private static boolean isUnlocked(JsonArray stored, int index, int type, long power) {
        if (power < UNLOCK_POWER[index] || (index == 4 && !hasSpecial(type))) {
            return false;
        }
        for (int prior = 0; prior < index; prior++) {
            if (storedSkill(stored, prior).level() == 0) {
                return false;
            }
        }
        return true;
    }

    private static boolean hasSpecial(int type) {
        return type == 2 || type == 3 || type == 4;
    }

    private static int[] choices(int index, int type, int gender) {
        if (index < CHOICES.length) {
            return CHOICES[index];
        }
        return hasSpecial(type) && gender >= 0 && gender < SPECIAL_CHOICES.length ? SPECIAL_CHOICES[gender] : new int[0];
    }

    private static boolean allows(int index, int type, int gender, int id) {
        for (int choice : choices(index, type, gender)) {
            if (choice == id) {
                return true;
            }
        }
        return false;
    }

    private static int maxLevel(SkillTemplate template, int index) {
        if (template == null || template.skillss == null) {
            return 0;
        }
        // Only skills in the first four slots have an in-game disciple upgrade item.
        return Math.min(index == 4 ? 1 : 7, Math.min(template.skillss.size(), template.maxPoint));
    }

    private static int integer(JsonObject body, String key) {
        JsonElement value = body.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsString().matches("-?\\d{1,9}")) {
            throw new IllegalArgumentException("Giá trị " + key + " của kỹ năng đệ tử không hợp lệ.");
        }
        return Integer.parseInt(value.getAsString());
    }

    private static StoredSkill storedSkill(JsonArray stored, int index) {
        if (index >= stored.size()) {
            return new StoredSkill(-1, 0, 0L, (short) 0);
        }
        JsonArray record = AdminDisciple.array(stored.get(index));
        int level = record.get(1).getAsInt();
        int id = level > 0 ? record.get(0).getAsInt() : -1;
        long lastUsed = record.size() > 2 ? record.get(2).getAsLong() : 0L;
        short mastery = record.size() > 3 ? record.get(3).getAsShort() : 0;
        return new StoredSkill(id, level, lastUsed, mastery);
    }

    private static String disconnectReason(Pet pet, Map<Integer, Skill> replacements) {
        if (pet == null || replacements.isEmpty()) {
            return null;
        }
        PlayerSkill state = pet.playerSkill;
        for (int index : replacements.keySet()) {
            if (index >= state.skills.size()) {
                continue;
            }
            Skill current = state.skills.get(index);
            if (current == null || current.template == null || current.skillId == -1) {
                continue;
            }
            if ((pet.newSkill != null && pet.newSkill.isStartSkillSpecial && pet.newSkill.skillSelect == current)
                    || (current.template.id == Skill.TAI_TAO_NANG_LUONG && pet.effectSkill != null && pet.effectSkill.isCharging)
                    || (current.template.id == Skill.QUA_CAU_KENH_KHI && state.prepareQCKK)
                    || (current.template.id == Skill.TU_SAT && state.prepareTuSat)
                    || (current.template.id == Skill.MAKANKOSAPPO && state.prepareLaze)) {
                return "Đệ tử đang thi triển " + current.template.name + ". Hãy đăng nhập lại để dùng kỹ năng mới.";
            }
        }
        return null;
    }

    private record StoredSkill(int id, int level, long lastUsed, short mastery) {
    }

    record Edit(Map<Integer, Skill> replacements, String disconnectReason) {
        void apply(Pet pet) {
            if (pet == null) {
                return;
            }
            List<Skill> skills = pet.playerSkill.skills;
            for (Map.Entry<Integer, Skill> entry : replacements.entrySet()) {
                int index = entry.getKey();
                Skill skill = entry.getValue();
                while (skills.size() <= index) {
                    skills.add(SkillUtil.createSkillLevel0(-1));
                }
                Skill old = skills.set(index, skill);
                if (pet.playerSkill.skillSelect == old) {
                    pet.playerSkill.skillSelect = skill;
                }
            }
        }
    }
}
