-- MySQL 8.4 cho team2026. Mặc đủ 5 món Thiên Sứ rồi thoát game trước khi chạy.
-- Chạy với @ap_dung = 0 để xem trước. Kiểm tra kết quả và lưu bản sao trước khi đổi sang 1.
SET NAMES utf8mb4;
USE team2026;
SET @ten_nhan_vat = 'TEN_NHAN_VAT';
SET @ap_dung = 0;

SET @group_concat_cu = @@SESSION.group_concat_max_len;
SET SESSION group_concat_max_len = 65535;
START TRANSACTION;

SET @player_id = (
    SELECT IF(COUNT(*) = 1, MAX(id), NULL) FROM player WHERE BINARY name = BINARY @ten_nhan_vat
);
SET @do_cu = NULL;
SET @do_moi = NULL;
SELECT items_body INTO @do_cu FROM player WHERE id = @player_id FOR UPDATE;
-- Giữ nguyên giá trị gốc để so sánh theo byte, dùng bản UTF-8 khi đọc JSON.
SET @do_doc = CONVERT(@do_cu USING utf8mb4);

WITH RECURSIVE
o_trang_bi AS (
    SELECT j.vi_tri - 1 AS o,
        IF(JSON_VALID(JSON_UNQUOTE(j.mon)), JSON_UNQUOTE(j.mon), '[]') AS mon
    FROM JSON_TABLE(IF(JSON_VALID(@do_doc), @do_doc, _utf8mb4'[]'), '$[*]'
        COLUMNS (vi_tri FOR ORDINALITY, mon JSON PATH '$')) AS j
    WHERE j.vi_tri <= 5
),
thien_su AS (
    SELECT o, mon, JSON_UNQUOTE(JSON_EXTRACT(mon, '$[2]')) AS chi_so
    FROM o_trang_bi
    WHERE JSON_EXTRACT(mon, '$[0]') BETWEEN 1048 + 3 * o AND 1050 + 3 * o
        AND JSON_EXTRACT(mon, '$[1]') > 0
        AND JSON_LENGTH(mon) = 4
),
chi_so_cu AS (
    SELECT t.o, j.vi_tri, v.ma, v.gia_tri
    FROM thien_su AS t
    CROSS JOIN JSON_TABLE(IF(JSON_VALID(t.chi_so), t.chi_so, '[]'), '$[*]'
        COLUMNS (vi_tri FOR ORDINALITY, cap_chi_so JSON PATH '$')) AS j
    CROSS JOIN JSON_TABLE(IF(JSON_VALID(JSON_UNQUOTE(j.cap_chi_so)), JSON_UNQUOTE(j.cap_chi_so), '[]'), '$'
        COLUMNS (ma INT PATH '$[0]', gia_tri DECIMAL(20,0) PATH '$[1]')) AS v
),
cap_va_dong_chinh AS (
    SELECT o, COALESCE(MAX(CASE WHEN ma = 72 THEN gia_tri END), 0) AS cap,
        MIN(CASE WHEN (o = 0 AND ma = 47) OR (o = 1 AND ma IN (6, 22))
                    OR (o = 2 AND ma = 0) OR (o = 3 AND ma IN (7, 23))
                    OR (o = 4 AND ma = 14) THEN vi_tri END) AS vi_tri_chinh,
        MIN(CASE WHEN (o = 1 AND ma = 27) OR (o = 3 AND ma = 28) THEN vi_tri END) AS vi_tri_hoi
    FROM chi_so_cu
    GROUP BY o
    HAVING SUM(ma IS NULL OR gia_tri IS NULL) = 0 AND SUM(ma = 72) <= 1
),
nang_cap AS (
    SELECT c.o, c.vi_tri, c.ma, c.gia_tri, p.cap
    FROM chi_so_cu AS c JOIN cap_va_dong_chinh AS p ON c.o = p.o
    WHERE (c.vi_tri = p.vi_tri_chinh OR c.vi_tri = p.vi_tri_hoi) AND p.cap BETWEEN 0 AND 7
    UNION ALL
    SELECT o, vi_tri, ma, gia_tri + GREATEST(1, gia_tri DIV 10), cap + 1
    FROM nang_cap WHERE cap < 7
),
giu_cac_dong_cu AS (
    SELECT c.o, GROUP_CONCAT(
        JSON_QUOTE(CONVERT(JSON_ARRAY(c.ma, COALESCE(n.gia_tri, c.gia_tri)) USING utf8mb4))
        ORDER BY c.vi_tri SEPARATOR ','
    ) AS cac_dong
    FROM chi_so_cu AS c
    LEFT JOIN nang_cap AS n ON c.o = n.o AND c.vi_tri = n.vi_tri AND n.cap = 7
    WHERE c.ma NOT IN (50, 72, 107, 233, 234)
        AND c.ma NOT BETWEEN 127 AND 144 AND c.ma NOT BETWEEN 237 AND 248
    GROUP BY c.o
),
mon_moi AS (
    SELECT t.o, CONVERT(JSON_SET(t.mon, '$[2]', CONVERT(CONCAT(
        _utf8mb4'["[245,1]","[246,1]","[247,1]","[248,1]","[72,7]","[107,10]","[50,10]",',
        d.cac_dong, ']'
    ) USING utf8mb4)) USING utf8mb4) AS mon
    FROM thien_su AS t
    JOIN cap_va_dong_chinh AS p ON t.o = p.o
    JOIN giu_cac_dong_cu AS d ON t.o = d.o
    WHERE p.cap BETWEEN 0 AND 7 AND p.vi_tri_chinh IS NOT NULL
        AND NOT EXISTS (
            SELECT 1 FROM nang_cap AS n WHERE n.o = t.o
                AND (n.gia_tri < 0 OR n.gia_tri > IF(n.ma IN (6, 7), 2147483647, 65535))
        )
)
SELECT CASE WHEN COUNT(*) = 5 THEN CONVERT(JSON_SET(@do_doc,
    '$[0]', CONVERT(MAX(CASE WHEN o = 0 THEN mon END) USING utf8mb4),
    '$[1]', CONVERT(MAX(CASE WHEN o = 1 THEN mon END) USING utf8mb4),
    '$[2]', CONVERT(MAX(CASE WHEN o = 2 THEN mon END) USING utf8mb4),
    '$[3]', CONVERT(MAX(CASE WHEN o = 3 THEN mon END) USING utf8mb4),
    '$[4]', CONVERT(MAX(CASE WHEN o = 4 THEN mon END) USING utf8mb4))
    USING utf8mb4) END INTO @do_moi
FROM mon_moi;

UPDATE player SET items_body = @do_moi
WHERE id = @player_id AND @ap_dung = 1 AND @do_moi IS NOT NULL
    AND BINARY items_body = BINARY @do_cu;
SET @so_dong_sua = ROW_COUNT();
COMMIT;
SET SESSION group_concat_max_len = @group_concat_cu;

SELECT @player_id AS player_id, @ten_nhan_vat AS ten_nhan_vat, @so_dong_sua AS so_dong_sua,
    CASE WHEN @player_id IS NULL THEN 'Tên nhân vật không khớp duy nhất'
        WHEN @do_moi IS NULL THEN 'Cần đủ 5 món Thiên Sứ đang mặc, cấp 0–7 và có chỉ số chính hợp lệ'
        WHEN @ap_dung <> 1 THEN 'Xem trước. Chưa cập nhật dữ liệu'
        WHEN @so_dong_sua = 1 THEN 'Đã cập nhật đủ 5 món'
        ELSE 'Dữ liệu đã ở cấu hình yêu cầu' END AS ket_qua;

SELECT j.vi_tri - 1 AS o_trang_bi, JSON_EXTRACT(JSON_UNQUOTE(j.mon), '$[0]') AS item_id,
    JSON_UNQUOTE(JSON_EXTRACT(JSON_UNQUOTE(j.mon), '$[2]')) AS chi_so_sau
FROM JSON_TABLE(COALESCE(CONVERT(@do_moi USING utf8mb4), _utf8mb4'[]'), '$[*]'
    COLUMNS (vi_tri FOR ORDINALITY, mon JSON PATH '$')) AS j
WHERE j.vi_tri <= 5;

SELECT @do_doc AS sao_luu_items_body;
