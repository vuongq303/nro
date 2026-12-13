# nro

## Chạy trên máy cục bộ

Trên Windows, khởi động MySQL trong Laragon rồi chạy `run.bat`. Client Unity kết nối trực tiếp bằng TCP tới `127.0.0.1:14445` theo cấu hình mặc định.

Để chơi trên thiết bị Android cắm USB, bật gỡ lỗi USB rồi chạy lệnh sau trên máy đang chạy server trước khi mở game.

```sh
adb reverse tcp:14445 tcp:14445
```

Để chơi qua Wi-Fi, đặt `GameServerAddress` trong `client/Assets/Scripts/Assembly-CSharp/Management.cs` thành IP LAN của máy chạy server rồi build lại APK. Điện thoại cần ở cùng mạng và kết nối được tới cổng TCP `14445` của máy chủ.

## Người chơi AI

1. Mở HeidiSQL, chọn cơ sở dữ liệu mà máy chủ đang dùng trong `Config.properties` và chạy [sql/ai-player-accounts.sql](sql/ai-player-accounts.sql). Script bổ sung cho đủ 100 tài khoản AI và chỉ tạo mật khẩu cho tài khoản mới.
2. Khởi động máy chủ bằng `run.bat` với bản `nro-admin.jar` mới. Máy chủ đăng nhập từng AI theo đợt và tạo nhân vật còn thiếu bằng luồng tạo nhân vật của game. Dùng client Windows hoặc Android để kết nối.
3. Để thử với ít nhân vật hơn, thêm `ai.players.max=20` vào `Config.properties` và khởi động lại. Mặc định tối đa 100. Đặt `ai.players.max=0` để tắt.

AI chơi từ nhiệm vụ đầu, nhận kinh nghiệm và đồ rơi qua trận đánh, mặc đồ nhặt được, tập luyện và chăm đệ tử khi sở hữu. Chúng có thể lập bang, nhận lời mời từ AI khác và đấu tập với nhau khi đáp ứng điều kiện game. Tiến độ, hành trang, chỉ số, đệ tử và bang hội dùng dữ liệu nhân vật thông thường. Máy chủ lưu định kỳ và lưu khi nhân vật rời game.

Sau phần hướng dẫn, AI ưu tiên nhặt vật phẩm hữu ích mà mình được phép lấy. Khi đã qua các nhiệm vụ đầu, AI có thể đến cửa hàng mua trang bị tốt hơn đồ đang có, về nhà thu hoạch và nâng cấp cây đậu, và dùng ngọc xanh để hoàn tất bài học kỹ năng phù hợp sớm hơn. Các khoản chi dùng giá và tài nguyên trong game, đồng thời giữ lại một phần vàng và ngọc cho những nhu cầu khác.

AI giữ điểm đến giữa các lượt ra quyết định và có thể chạy, nhảy qua bậc, tiếp đất hoặc bay theo địa hình. Dùng `nro-admin.jar` mới cùng client Windows hoặc Android build lại từ Unity để client nội suy chuyển động và hiển thị đúng hoạt ảnh của AI. Khi giao tranh, AI có thể giữ cự ly, chọn chiêu ít tốn KI để kết liễu và tìm lúc an toàn để hồi phục. Tiềm năng kiếm được dùng để tăng HP, KI và sức đánh gốc theo vai trò và nhu cầu hiện tại, có tính đến chi phí học kỹ năng.

Chế độ cờ đen trang bị cho AI năm món Thiên Sứ Whis +8, bộ kích hoạt theo hành tinh và các chiêu được học tới giới hạn trong game. AI cùng đệ tử đạt 100 tỷ sức mạnh và tối đa chỉ số gốc. Máy chủ bổ sung đệ tử thường cho bot chưa có và hợp thể bằng Porata.

Dừng máy chủ, chọn cơ sở dữ liệu game trong HeidiSQL, chạy toàn bộ [sql/ai-max-power.sql](sql/ai-max-power.sql), rồi khởi động lại với `nro-admin.jar` mới. Chạy phiên bản SQL này cả khi đã nhập bản trước. Nhân vật chưa được tạo sẽ nhận cấu hình khi máy chủ tạo nhân vật. Bản sao chỉ số, trang bị và kỹ năng trước lượt nâng cấp được lưu trong `ai_max_power_revision_backup`.

Máy chủ ưu tiên chia đều bot cờ đen vào khu 0 và khu 1 của làng Aru, Moori và Kakarot, trộn bot Trái Đất, Namec và Xayda trong từng khu dựa trên nhân vật đã tạo. Bot chừa một chỗ cho người chơi ở mỗi khu ưu tiên khi vào khu. Khi các khu ưu tiên đạt hạn mức, bot còn lại vào khu tiếp theo. Bot tuần tra ở nhiều đoạn và ưu tiên giao chiến với người chơi ở gần. Người chơi bật cờ có thể đánh và bị bot đánh ngay cả gần NPC hoặc cổng, sau thời gian bảo vệ khi chuyển khu hoặc hồi sinh. Người chưa bật cờ vẫn được bảo vệ gần NPC và cổng. Để tắt chế độ này cho tất cả bot đã bật, chạy `UPDATE ai_black_flag_account SET enabled = 0`. Chế độ tắt khi máy chủ đọc lại danh sách AI.

Có thể tìm mật khẩu của một tài khoản bằng truy vấn ở cuối file SQL. Đăng nhập tài khoản đó bằng client sẽ tiếp quản nhân vật đang chơi. Máy chủ sẽ điều khiển lại sau khi người chơi rời đi. Để tạm dừng riêng một nhân vật, đổi `nro_ai_001` thành tài khoản cần dừng rồi chạy câu lệnh sau.

```sql
UPDATE ai_player_account AS ai
JOIN account AS a ON a.id = ai.account_id
SET ai.enabled = 0
WHERE a.username = 'nro_ai_001';
```
