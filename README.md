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

Bot tập trung ở khu Siêu Hạng trong Đại hội Võ thuật và tự xếp hàng thi đấu 1 đấu 1 cả ngày. Sau mỗi trận, bot hồi phục và trở lại hàng chờ. Máu, kỹ năng và điều khiển hiệu ứng được xử lý trên máy chủ theo cơ chế chiến đấu của game. Điểm Elo, thắng, thua và hòa của AI lưu vào cơ sở dữ liệu qua các lần khởi động.

Vào **Đại hội Võ thuật**, chọn **Giải Siêu Hạng**, rồi gặp **Trọng Tài** và chọn **Top 100 Bot** để xem thứ hạng. Với bản đồ mặc định, khu 4–11 dành cho trận bot khi có chỗ, còn các bot đang đợi tập trung ở khu 12 trở lên. Có thể vào các khu thi đấu để xem trận. Người chơi vẫn có thể vào **Top 100 Cao Thủ** và tham gia Giải Siêu Hạng qua Trọng Tài.

Dùng [sql/ai-max-power.sql](sql/ai-max-power.sql) nếu muốn trang bị cho AI và đệ tử bộ Thiên Sứ Whis +8, trang bị kích hoạt theo hành tinh và các chỉ số tối đa. Dữ liệu nhân vật, trang bị và đệ tử dùng cơ sở dữ liệu game.

Có thể tìm mật khẩu của một tài khoản bằng truy vấn ở cuối file SQL. Đăng nhập tài khoản đó bằng client sẽ tiếp quản nhân vật đang chơi. Máy chủ sẽ điều khiển lại sau khi người chơi rời đi. Để tạm dừng riêng một nhân vật, đổi `nro_ai_001` thành tài khoản cần dừng rồi chạy câu lệnh sau.

```sql
UPDATE ai_player_account AS ai
JOIN account AS a ON a.id = ai.account_id
SET ai.enabled = 0
WHERE a.username = 'nro_ai_001';
```
