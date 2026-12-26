# Swift Guide

Thêm vào JEI các trang tra cứu đọc từ **chính thế giới đang chơi**, cho Minecraft Java 26.3 (nhánh `26.3`) và 26.4 (nhánh `26.4`), Fabric.
Thay cho Just Enough Resources và Just Enough Professions. Có tiếng Việt và tiếng Anh.

| Trang | Nội dung |
|---|---|
| Phân bố quặng | Biểu đồ số khối quặng theo từng tầng Y, tầng nhiều nhất, quần xã có quặng, đồ rơi |
| Đồ quái rơi | Số lượng, tỉ lệ thật, điều kiện (người chơi hạ, Looting, cưỡi thú...) |
| Rương và nguồn khác | Mọi rương, câu cá, đổi vàng, khảo cổ, quà tặng, thử thách... của game và của mod |
| Đập khối | Cây trồng, lá, cỏ, đá... khối nào đập ra thứ khác với chính nó |
| Phù phép | Gắn được vào đâu, cấp cao nhất, có từ đâu, xung khắc với gì |
| Trao đổi với dân làng | Từng nghề, từng cấp, khối làm việc, người buôn lang thang |

## Cách làm

- `data/GuideBuilder` chạy ở luồng nền của máy chủ ngay sau khi thế giới mở (và sau `/reload`), rồi gửi kết quả cho máy chơi. Không ghi cứng dữ liệu nào.
- `data/OreReader` chạy đúng các bước rải mạch quặng của thế giới (đã qua Orelode, gói dữ liệu, mod thêm quặng), bỏ các bước cần nhìn địa hình. Con số tính trong đá đặc; đếm trong thế giới thật ra khoảng 70–90% vì có hang.
- `data/LootReader` đọc bảng loot đã nạp và tính xác suất theo công thức. Món phụ thuộc bảng điểm riêng của gói dữ liệu thì bỏ qua, trừ Mine Treasure (`MineTreasure` đọc được tỉ lệ).
- `client/*Category` vẽ trang JEI. Không cài JEI thì mod nằm yên.

## Build

Chép jar JEI đúng phiên bản vào `libs/`, rồi `gradlew assemble`.

Mã viết mới, giấy phép [MIT](LICENSE).
