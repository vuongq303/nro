# nro

## Chạy trên máy cục bộ

Trên Windows, khởi động MySQL trong Laragon rồi chạy `run.bat`. Client Unity kết nối trực tiếp bằng TCP tới `127.0.0.1:14445` theo cấu hình mặc định.

Để chơi trên thiết bị Android cắm USB, bật gỡ lỗi USB rồi chạy lệnh sau trên máy đang chạy server trước khi mở game.

```sh
adb reverse tcp:14445 tcp:14445
```

Để chơi qua Wi-Fi, đặt `GameServerAddress` trong `client/Assets/Scripts/Assembly-CSharp/Management.cs` thành IP LAN của máy chạy server rồi build lại APK. Điện thoại cần ở cùng mạng và kết nối được tới cổng TCP `14445` của máy chủ.
