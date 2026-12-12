package nro.models.admin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import nro.models.server.Client;
import nro.models.server.Manager;
import nro.models.utils.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AdminWeb {

    private static final int MAX_BODY_SIZE = 8192;
    private static final String LOOPBACK = "127.0.0.1";
    private static final Pattern PLAYER_ACTION = Pattern.compile("/api/players/([1-9][0-9]*)/(give|stats|disciple|account|inventory|inventory-batch|character)");
    private static final Pattern PLAYER_TASKS = Pattern.compile("/api/players/([1-9][0-9]*)/tasks");
    private static final Pattern ACCOUNT = Pattern.compile("/api/accounts/([1-9][0-9]*)");
    private static final Pattern BALANCE_TEMPLATE = Pattern.compile("/api/balance/(items|skills|bosses)/(-?(?:0|[1-9][0-9]*))");
    private static final Pattern ITEM_ICON = Pattern.compile("/item-icons/(0|[1-9][0-9]{0,4})\\.png");
    private static final Map<String, Asset> ASSETS = Map.ofEntries(
            Map.entry("/", new Asset("index.html", "text/html; charset=utf-8")),
            Map.entry("/index.html", new Asset("index.html", "text/html; charset=utf-8")),
            Map.entry("/styles.css", new Asset("styles.css", "text/css; charset=utf-8")),
            Map.entry("/operations.css", new Asset("operations.css", "text/css; charset=utf-8")),
            Map.entry("/app.js", new Asset("app.js", "text/javascript; charset=utf-8")),
            Map.entry("/management.js", new Asset("management.js", "text/javascript; charset=utf-8")),
            Map.entry("/operations.js", new Asset("operations.js", "text/javascript; charset=utf-8")),
            Map.entry("/balance.js", new Asset("balance.js", "text/javascript; charset=utf-8")),
            Map.entry("/guide-quests.json", new Asset("guide-quests.json", "application/json; charset=utf-8")),
            Map.entry("/guide-equipment.json", new Asset("guide-equipment.json", "application/json; charset=utf-8")),
            Map.entry("/guide-disciple.json", new Asset("guide-disciple.json", "application/json; charset=utf-8")),
            Map.entry("/guide-world.json", new Asset("guide-world.json", "application/json; charset=utf-8")),
            Map.entry("/guide-systems.json", new Asset("guide-systems.json", "application/json; charset=utf-8")));

    private static HttpServer server;

    private AdminWeb() {
    }

    public static synchronized void start() {
        if (server != null) return;
        AdminAccounts.initialize();
        AdminEvents.initialize();
        try {
            String value = System.getenv("NRO_ADMIN_PORT");
            int port = value == null || value.isBlank() ? 8090 : Integer.parseInt(value);
            if (port < 1 || port > 65535) throw new IllegalArgumentException();
            HttpServer listener = HttpServer.create(new InetSocketAddress(LOOPBACK, port), 16);
            listener.createContext("/", exchange -> handle(exchange, port));
            listener.start();
            server = listener;
            Logger.success("Admin web: http://" + LOOPBACK + ":" + port + "\n");
        } catch (IOException | IllegalArgumentException e) {
            Logger.error("Admin web không khởi động được. Kiểm tra NRO_ADMIN_PORT và cổng đang sử dụng.\n");
        }
    }

    public static synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    private static void handle(HttpExchange exchange, int port) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.getResponseHeaders().set("Referrer-Policy", "no-referrer");
            exchange.getResponseHeaders().set("Content-Security-Policy",
                    "default-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; form-action 'self'");
            Headers headers = exchange.getRequestHeaders();
            if (!isLocalBrowserRequest(headers, port)) {
                reply(exchange, 403, jsonText("error", "Hãy mở trang quản trị trên máy chạy server."));
                return;
            }
            String path = exchange.getRequestURI().getPath();
            String method = exchange.getRequestMethod();
            if (!path.startsWith("/api/")) {
                serveAsset(exchange, method, path);
                return;
            }

            // A cross-origin website cannot send this non-safelisted header without CORS permission.
            if (!"local".equals(headers.getFirst("X-NRO-Admin"))) {
                reply(exchange, 403, jsonText("error", "Hãy thao tác từ trang quản trị."));
                return;
            }

            try {
                AdminAudit.operator(operator(headers));
                if ("GET".equals(method)) {
                    readApi(exchange, path);
                } else if ("POST".equals(method)) {
                    writeApi(exchange, path);
                } else {
                    reply(exchange, 405, jsonText("error", "Phương thức không được hỗ trợ."));
                }
            } catch (AdminInventory.Conflict e) {
                reply(exchange, 409, jsonText("error", e.getMessage()));
            } catch (IllegalArgumentException | JsonParseException e) {
                String message = e instanceof JsonParseException ? "Dữ liệu JSON không hợp lệ." : e.getMessage();
                reply(exchange, 400, jsonText("error", message));
            } catch (SQLException e) {
                Logger.error("Admin web: lỗi cơ sở dữ liệu (" + e.getSQLState() + ").\n");
                reply(exchange, 500, jsonText("error", "Thao tác cơ sở dữ liệu thất bại. Hãy kiểm tra log server."));
            } catch (RuntimeException e) {
                Logger.error("Admin web: " + e.getClass().getSimpleName() + ".\n");
                reply(exchange, 500, jsonText("error", "Server không xử lý được thao tác."));
            } finally {
                AdminAudit.clearOperator();
            }
        }
    }

    private static boolean isLocalBrowserRequest(Headers headers, int port) {
        List<String> hosts = headers.get("Host");
        if (hosts == null || hosts.size() != 1) return false;
        String hostname = hosts.get(0).toLowerCase(Locale.ROOT);
        String portSuffix = ":" + port;
        if (hostname.endsWith(portSuffix)) {
            hostname = hostname.substring(0, hostname.length() - portSuffix.length());
        } else if (port != 80) {
            return false;
        }
        // Enforce the browser's loopback origin even if a domain resolves to this loopback address.
        if (!LOOPBACK.equals(hostname) && !"localhost".equals(hostname)) return false;
        String expectedOrigin = "http://" + hostname + (port == 80 ? "" : portSuffix);
        List<String> origins = headers.get("Origin");
        return origins == null || (origins.size() == 1 && expectedOrigin.equals(origins.get(0)));
    }

    private static String operator(Headers headers) {
        String encoded = headers.getFirst("X-NRO-Operator");
        if (encoded == null || encoded.length() > 720) return null;
        try {
            String name = URLDecoder.decode(encoded, StandardCharsets.UTF_8).strip();
            if (name.length() <= 60 && name.chars().noneMatch(Character::isISOControl)) return name;
        } catch (IllegalArgumentException invalidEncoding) {
            return null;
        }
        return null;
    }

    private static void readApi(HttpExchange exchange, String path) throws IOException, SQLException {
        JsonObject result;
        switch (path) {
            case "/api/overview" -> {
                synchronized (Client.PLAYER_STATE_LOCK) {
                    result = AdminQueries.overview();
                }
            }
            case "/api/players" -> {
                synchronized (Client.PLAYER_STATE_LOCK) {
                    result = AdminQueries.players(search(exchange));
                }
            }
            case "/api/items" -> result = AdminQueries.items(search(exchange), itemPage(exchange));
            case "/api/item-options" -> result = AdminItemOptions.list(queryParameter(exchange, "context"),
                    queryParameter(exchange, "itemId"));
            case "/api/balance/items" -> result = AdminItemBalance.list(search(exchange), itemPage(exchange));
            case "/api/balance/skills" -> result = AdminSkillBalance.list(search(exchange));
            case "/api/balance/bosses" -> result = AdminBossBalance.list();
            case "/api/balance/bosses/live" -> result = AdminBossBalance.live();
            case "/api/audit" -> result = AdminAudit.history(search(exchange), itemPage(exchange));
            case "/api/accounts" -> result = AdminAccounts.search(search(exchange));
            case "/api/events" -> result = AdminEvents.view();
            case "/api/world" -> result = AdminWorld.view();
            case "/api/tasks" -> result = AdminTaskCatalog.list(taskGender(exchange));
            case "/api/bosses" -> result = AdminBosses.list();
            case "/api/maps" -> result = AdminBossMaps.list();
            case "/api/rate" -> {
                result = new JsonObject();
                result.addProperty("rate", Manager.RATE_EXP_SERVER);
            }
            default -> {
                Matcher template = BALANCE_TEMPLATE.matcher(path);
                if (template.matches()) {
                    int id = Integer.parseInt(template.group(2));
                    result = switch (template.group(1)) {
                        case "items" -> AdminItemBalance.view(id);
                        case "skills" -> AdminSkillBalance.view(balanceClass(exchange), id);
                        default -> AdminBossBalance.detail(id);
                    };
                    reply(exchange, 200, result);
                    return;
                }
                Matcher action = PLAYER_ACTION.matcher(path);
                if (action.matches()) {
                    int id = Integer.parseInt(action.group(1));
                    result = switch (action.group(2)) {
                        case "character" -> AdminCharacter.view(id);
                        case "disciple" -> AdminDisciple.view(id);
                        case "inventory" -> AdminInventory.view(id);
                        default -> null;
                    };
                    if (result != null) {
                        reply(exchange, 200, result);
                        return;
                    }
                }
                Matcher account = ACCOUNT.matcher(path);
                if (account.matches()) {
                    reply(exchange, 200, AdminAccounts.view(Integer.parseInt(account.group(1))));
                    return;
                }
                Matcher tasks = PLAYER_TASKS.matcher(path);
                if (tasks.matches()) {
                    reply(exchange, 200, AdminTaskCatalog.forPlayer(Integer.parseInt(tasks.group(1))));
                    return;
                }
                reply(exchange, 404, jsonText("error", "Không tìm thấy chức năng."));
                return;
            }
        }
        reply(exchange, 200, result);
    }

    private static void writeApi(HttpExchange exchange, String path) throws IOException, SQLException {
        Matcher template = BALANCE_TEMPLATE.matcher(path);
        if (template.matches()) {
            int id = Integer.parseInt(template.group(2));
            JsonObject body = readBody(exchange);
            JsonObject result = switch (template.group(1)) {
                case "items" -> AdminItemBalance.update(id, body);
                case "skills" -> AdminSkillBalance.update(balanceClass(exchange), id, body);
                default -> AdminBossBalance.save(id, body);
            };
            reply(exchange, 200, result);
            return;
        }
        switch (path) {
            case "/api/balance/bosses/live" -> {
                reply(exchange, 200, AdminBossBalance.editLive(readBody(exchange)));
                return;
            }
            case "/api/audit/restore" -> {
                reply(exchange, 200, AdminAudit.undo(readBody(exchange)));
                return;
            }
            case "/api/events" -> {
                reply(exchange, 200, AdminEvents.action(readBody(exchange)));
                return;
            }
            case "/api/world" -> {
                reply(exchange, 200, AdminWorld.action(readBody(exchange)));
                return;
            }
            default -> {
                Matcher account = ACCOUNT.matcher(path);
                if (account.matches()) {
                    reply(exchange, 200, AdminAccounts.update(Integer.parseInt(account.group(1)), readBody(exchange)));
                    return;
                }
            }
        }
        if ("/api/bosses/spawn".equals(path)) {
            try {
                reply(exchange, 200, AdminBosses.spawn(readBody(exchange)));
            } catch (IllegalStateException e) {
                reply(exchange, 503, jsonText("error", e.getMessage()));
            }
            return;
        }
        Matcher match = PLAYER_ACTION.matcher(path);
        if (!match.matches() && !"/api/announce".equals(path) && !"/api/rate".equals(path)) {
            reply(exchange, 404, jsonText("error", "Không tìm thấy chức năng."));
            return;
        }
        JsonObject body = readBody(exchange);
        String result;
        if ("/api/announce".equals(path)) {
            result = AdminOperations.announce(body);
        } else if ("/api/rate".equals(path)) {
            int rate = AdminOperations.integer(body, "rate", Byte.MAX_VALUE);
            if (rate < 1) throw new IllegalArgumentException("Hệ số phải từ 1 đến 127.");
            result = AdminEvents.setManualRate(rate);
        } else {
            int id = Integer.parseInt(match.group(1));
            String action = match.group(2);
            JsonObject response = switch (action) {
                case "character" -> AdminCharacter.update(id, body);
                case "disciple" -> AdminDisciple.update(id, body);
                case "inventory" -> AdminInventory.change(id, body);
                case "inventory-batch" -> AdminInventory.batch(id, body);
                default -> null;
            };
            if (response != null) {
                reply(exchange, 200, response);
                return;
            }
            result = switch (action) {
                case "give" -> AdminOperations.give(id, body);
                case "stats" -> AdminOperations.stats(id, body);
                default -> AdminOperations.account(id, body);
            };
        }
        reply(exchange, 200, jsonText("message", result));
    }

    private static JsonObject readBody(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
            throw new IllegalArgumentException("Yêu cầu phải dùng application/json.");
        }
        byte[] data = exchange.getRequestBody().readNBytes(MAX_BODY_SIZE + 1);
        if (data.length > MAX_BODY_SIZE) {
            throw new IllegalArgumentException("Dữ liệu gửi lên quá lớn.");
        }
        var value = new JsonParser().parse(new String(data, StandardCharsets.UTF_8));
        if (!value.isJsonObject()) throw new IllegalArgumentException("Dữ liệu gửi lên phải là một JSON object.");
        return value.getAsJsonObject();
    }

    private static String search(HttpExchange exchange) {
        String value = queryParameter(exchange, "q");
        if (value.length() > 100) throw new IllegalArgumentException("Từ khóa quá dài.");
        return value;
    }

    private static int itemPage(HttpExchange exchange) {
        String value = queryParameter(exchange, "page");
        if (value.isEmpty()) return 1;
        try {
            if (value.matches("[0-9]+")) {
                int page = Integer.parseInt(value);
                if (page > 0) return page;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Số trang phải là số nguyên dương.");
    }

    private static byte taskGender(HttpExchange exchange) {
        return switch (queryParameter(exchange, "gender")) {
            case "", "0" -> 0;
            case "1" -> 1;
            case "2" -> 2;
            default -> throw new IllegalArgumentException("Hành tinh phải là Trái Đất, Namếc hoặc Xayda.");
        };
    }

    private static int balanceClass(HttpExchange exchange) {
        return switch (queryParameter(exchange, "classId")) {
            case "", "0" -> 0;
            case "1" -> 1;
            case "2" -> 2;
            default -> throw new IllegalArgumentException("Hành tinh phải là Trái Đất, Namếc hoặc Xayda.");
        };
    }

    private static String queryParameter(HttpExchange exchange, String name) {
        String query = exchange.getRequestURI().getRawQuery();
        if (query == null) return "";
        for (String part : query.split("&")) {
            String[] parameter = part.split("=", 2);
            if (name.equals(URLDecoder.decode(parameter[0], StandardCharsets.UTF_8))) {
                return parameter.length == 2 ? URLDecoder.decode(parameter[1], StandardCharsets.UTF_8) : "";
            }
        }
        return "";
    }

    private static void serveAsset(HttpExchange exchange, String method, String path) throws IOException {
        Matcher icon = ITEM_ICON.matcher(path);
        if ("GET".equals(method) && icon.matches()) {
            serveItemIcon(exchange, Integer.parseInt(icon.group(1)));
            return;
        }
        Asset asset = ASSETS.get(path);
        if (asset == null || !"GET".equals(method)) {
            reply(exchange, 404, jsonText("error", "Không tìm thấy trang."));
            return;
        }
        byte[] bytes;
        try (InputStream stream = AdminWeb.class.getResourceAsStream("/admin-web/" + asset.file())) {
            bytes = stream == null ? Files.readAllBytes(Path.of("admin-web", asset.file())) : stream.readAllBytes();
        } catch (IOException e) {
            reply(exchange, 503, jsonText("error", "Thiếu tệp giao diện quản trị."));
            return;
        }
        send(exchange, 200, asset.contentType(), bytes);
    }

    private static void serveItemIcon(HttpExchange exchange, int id) throws IOException {
        exchange.getResponseHeaders().set("Cross-Origin-Resource-Policy", "same-origin");
        for (int zoom = 4; zoom >= 1; zoom--) {
            Path path = Path.of("data", "icon", "x" + zoom, id + ".png");
            if (Files.isRegularFile(path)) {
                byte[] image = Files.readAllBytes(path);
                exchange.getResponseHeaders().set("Cache-Control", "private, max-age=900");
                send(exchange, 200, "image/png", image);
                return;
            }
        }
        reply(exchange, 404, jsonText("error", "Không tìm thấy ảnh vật phẩm."));
    }

    private static JsonObject jsonText(String key, String message) {
        JsonObject value = new JsonObject();
        value.addProperty(key, message);
        return value;
    }

    private static void reply(HttpExchange exchange, int status, JsonObject body) throws IOException {
        send(exchange, status, "application/json; charset=utf-8", body.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String contentType, byte[] bytes) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private record Asset(String file, String contentType) {
    }
}
