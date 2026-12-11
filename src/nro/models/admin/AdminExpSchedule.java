package nro.models.admin;

import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import nro.models.server.Manager;
import nro.models.utils.Logger;

final class AdminExpSchedule {
    private static final Path FILE = Path.of("admin-exp-schedule.properties").toAbsolutePath();
    private static boolean initialized;
    private static int baseRate;
    private static Schedule schedule;

    private AdminExpSchedule() {}

    static synchronized void initialize() {
        if (initialized) {
            return;
        }
        baseRate = Manager.RATE_EXP_SERVER;
        if (Files.exists(FILE)) {
            try (var input = Files.newInputStream(FILE)) {
                Properties saved = new Properties();
                saved.load(input);
                Schedule restored = new Schedule(Integer.parseInt(saved.getProperty("rate")),
                        Long.parseLong(saved.getProperty("start")), Long.parseLong(saved.getProperty("end")));
                if (restored.rate < 1 || restored.rate > Byte.MAX_VALUE || restored.startsAt < 0
                        || restored.endsAt <= restored.startsAt) {
                    throw new IllegalArgumentException("Dữ liệu lịch EXP không hợp lệ.");
                }
                schedule = restored;
            } catch (IOException | IllegalArgumentException error) {
                Logger.log(Logger.YELLOW, "Không thể đọc lịch sự kiện EXP: " + error.getMessage() + "\n");
            }
        }
        initialized = true;
        refresh();
        Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, "NRO Admin EXP Schedule");
            thread.setDaemon(true);
            return thread;
        }).scheduleWithFixedDelay(AdminExpSchedule::refresh, 250, 250, TimeUnit.MILLISECONDS);
    }

    static synchronized JsonObject view() {
        initialize();
        long now = System.currentTimeMillis();
        applyRate(now);
        JsonObject output = new JsonObject();
        output.addProperty("baseRate", baseRate);
        output.addProperty("currentRate", Manager.RATE_EXP_SERVER);
        if (schedule == null) {
            output.add("schedule", JsonNull.INSTANCE);
        } else {
            JsonObject entry = new JsonObject();
            entry.addProperty("rate", schedule.rate);
            entry.addProperty("startsAt", schedule.startsAt);
            entry.addProperty("endsAt", schedule.endsAt);
            entry.addProperty("status", schedule.status(now));
            output.add("schedule", entry);
        }
        return output;
    }

    static synchronized String setManualRate(int rate) {
        if (rate < 1 || rate > Byte.MAX_VALUE) {
            throw new IllegalArgumentException("Hệ số phải từ 1 đến 127.");
        }
        initialize();
        baseRate = rate;
        long now = System.currentTimeMillis();
        applyRate(now);
        Logger.log(Logger.YELLOW, "[Admin web] set base EXP rate to " + rate + "\n");
        if (schedule != null && schedule.applies(now)) {
            return "Đã đặt hệ số nền x" + rate + ". Hệ số sự kiện x" + schedule.rate + " vẫn áp dụng đến khi kết thúc.";
        }
        return "Đã áp dụng hệ số nền x" + rate + " đến khi server khởi động lại.";
    }

    static synchronized void set(int rate, long start, long end) {
        initialize();
        if (rate < 1 || rate > Byte.MAX_VALUE || start < 0 || end <= start || end <= System.currentTimeMillis()) {
            throw new IllegalArgumentException("Hệ số phải từ 1 đến 127 và thời điểm kết thúc phải sau thời điểm bắt đầu và hiện tại.");
        }
        Schedule replacement = new Schedule(rate, start, end);
        Path temporary = null;
        try {
            temporary = Files.createTempFile(FILE.getParent(), "admin-exp-", ".tmp");
            Properties properties = new Properties();
            properties.setProperty("rate", Integer.toString(rate));
            properties.setProperty("start", Long.toString(start));
            properties.setProperty("end", Long.toString(end));
            try (var output = Files.newOutputStream(temporary)) {
                properties.store(output, "NRO EXP schedule");
            }
            try {
                Files.move(temporary, FILE, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, FILE, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            Logger.logException(AdminExpSchedule.class, e);
            throw new IllegalStateException("Không thể lưu lịch EXP trên máy chủ.");
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
        schedule = replacement;
        refresh();
    }

    static synchronized void cancel() {
        initialize();
        try {
            Files.deleteIfExists(FILE);
        } catch (IOException e) {
            Logger.logException(AdminExpSchedule.class, e);
            throw new IllegalStateException("Không thể hủy lịch EXP đã lưu.");
        }
        schedule = null;
        refresh();
    }

    private static synchronized void refresh() {
        applyRate(System.currentTimeMillis());
    }

    private static void applyRate(long now) {
        Manager.RATE_EXP_SERVER = (byte) (schedule != null && schedule.applies(now) ? schedule.rate : baseRate);
    }

    private record Schedule(int rate, long startsAt, long endsAt) {
        boolean applies(long now) {
            return startsAt <= now && now < endsAt;
        }

        String status(long now) {
            return now < startsAt ? "scheduled" : applies(now) ? "active" : "ended";
        }
    }
}
