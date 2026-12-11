package nro.models.player_system;

import java.util.List;
import nro.models.item.Item.ItemOption;

public record GiftCode(int id, String code, int remaining, long createdAt, long expiresAt, List<Reward> rewards) {
    public static final int UNLIMITED = -1;
    public static final int STOPPED = -2;

    public String status(long now) {
        if (remaining == STOPPED) {
            return "stopped";
        }
        if (expiresAt <= now) {
            return "expired";
        }
        return remaining == UNLIMITED || remaining > 0 ? "active" : "exhausted";
    }

    public record Reward(int id, int quantity, List<ItemOption> options) {}
}
