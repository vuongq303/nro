-- Chọn cơ sở dữ liệu game hiện tại trong HeidiSQL hoặc MySQL rồi chạy file này.
-- Server tạo nhân vật bằng luồng tạo nhân vật của game khi nạp danh sách AI.
-- Chạy lại sẽ bổ sung cho đủ 100 tài khoản đã đánh dấu, kể cả các tài khoản đang tắt.
-- Tên tài khoản hoặc nhân vật đã có được bỏ qua. Mật khẩu và trạng thái cũ được giữ nguyên.

CREATE TABLE IF NOT EXISTS `ai_player_account` (
    `account_id` INT NOT NULL,
    `profile` VARCHAR(24) NOT NULL DEFAULT 'adventurer',
    `preferred_gender` TINYINT UNSIGNED NOT NULL DEFAULT 0,
    `character_name` VARCHAR(20) NOT NULL,
    `enabled` TINYINT NOT NULL DEFAULT 1,
    PRIMARY KEY (`account_id`),
    CONSTRAINT `fk_ai_player_account`
        FOREIGN KEY (`account_id`) REFERENCES `account` (`id`) ON DELETE CASCADE,
    CHECK (`profile` IN ('adventurer', 'farmer', 'fighter', 'support')),
    CHECK (`preferred_gender` BETWEEN 0 AND 2),
    CHECK (`enabled` IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

DROP TEMPORARY TABLE IF EXISTS `tmp_nro_ai_new_accounts`;
CREATE TEMPORARY TABLE `tmp_nro_ai_new_accounts` (
    `username` VARCHAR(20) NOT NULL,
    `password` CHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `character_name` VARCHAR(20) NOT NULL,
    `profile` VARCHAR(24) NOT NULL,
    `preferred_gender` TINYINT UNSIGNED NOT NULL,
    PRIMARY KEY (`username`)
) ENGINE=InnoDB DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

SET @nro_ai_roster_lock_name = CONCAT('nro_ai_roster:', MD5(DATABASE()));
SET @nro_ai_roster_locked = GET_LOCK(@nro_ai_roster_lock_name, 15);

START TRANSACTION;

SELECT GREATEST(0, 100 - COUNT(*)) INTO @nro_ai_accounts_needed
FROM `ai_player_account`;

INSERT INTO `tmp_nro_ai_new_accounts` (`username`, `password`, `character_name`, `profile`, `preferred_gender`)
WITH RECURSIVE suffixes (number) AS (
    SELECT 1
    UNION ALL
    SELECT number + 1 FROM suffixes WHERE number < 999
), candidates AS (
    SELECT number,
           CONCAT('nro_ai_', LPAD(number, 3, '0')) AS username,
           CONCAT('aibot', LPAD(number, 3, '0')) AS character_name
    FROM suffixes
), available AS (
    SELECT candidate.number, candidate.username, candidate.character_name,
           ROW_NUMBER() OVER (ORDER BY candidate.number) AS position_in_roster
    FROM candidates AS candidate
    WHERE NOT EXISTS (
        SELECT 1 FROM `account` AS existing
        WHERE existing.username = CONVERT(candidate.username USING utf8mb4) COLLATE utf8mb4_general_ci
    ) AND NOT EXISTS (
        SELECT 1 FROM `player` AS existing
        WHERE existing.name = CONVERT(candidate.character_name USING utf8mb4) COLLATE utf8mb4_general_ci
    ) AND NOT EXISTS (
        SELECT 1 FROM `ai_player_account` AS existing
        WHERE existing.character_name = CONVERT(candidate.character_name USING utf8mb4) COLLATE utf8mb4_general_ci
    )
)
SELECT username,
       LOWER(HEX(RANDOM_BYTES(12))),
       character_name,
       ELT(1 + MOD(number - 1, 4), 'adventurer', 'farmer', 'fighter', 'support'),
       MOD(number - 1, 3)
FROM available
WHERE @nro_ai_roster_locked = 1 AND position_in_roster <= @nro_ai_accounts_needed;

-- IGNORE bảo vệ trường hợp một tài khoản cùng tên được tạo trong lúc chạy.
INSERT IGNORE INTO `account` (`username`, `password`, `email`, `ban`, `active`, `is_admin`, `admin`,
                              `token`, `xsrf_token`, `newpass`)
SELECT username, password, CONCAT(username, '@example.invalid'), 0, 1, 0, 0, '', '', ''
FROM `tmp_nro_ai_new_accounts`;

-- Chỉ đánh dấu các tài khoản khớp mật khẩu ngẫu nhiên vừa tạo trong lượt này.
INSERT INTO `ai_player_account` (`account_id`, `profile`, `preferred_gender`, `character_name`)
SELECT account.id, new_account.profile, new_account.preferred_gender, new_account.character_name
FROM `tmp_nro_ai_new_accounts` AS new_account
JOIN `account` AS account
    ON account.username = new_account.username COLLATE utf8mb4_general_ci
    AND CAST(account.password AS BINARY) = CAST(new_account.password AS BINARY);

SET @nro_ai_accounts_created = ROW_COUNT();

COMMIT;

DROP TEMPORARY TABLE `tmp_nro_ai_new_accounts`;
DO IF(@nro_ai_roster_locked = 1, RELEASE_LOCK(@nro_ai_roster_lock_name), NULL);

SELECT @nro_ai_accounts_created AS so_tai_khoan_moi,
       COUNT(*) AS tong_tai_khoan_ai,
       COALESCE(SUM(enabled = 1), 0) AS so_tai_khoan_bat,
       CASE
           WHEN COALESCE(@nro_ai_roster_locked, 0) <> 1 THEN 'Đang có lượt nhập khác. Hãy chạy lại.'
           WHEN COUNT(*) < 100 THEN 'Chưa đủ 100 tài khoản AI. Kiểm tra tên tài khoản trùng.'
           ELSE 'Danh sách AI đã sẵn sàng.'
       END AS trang_thai
FROM `ai_player_account`;

-- Có thể xem mật khẩu một tài khoản AI khi cần đăng nhập kiểm tra.
-- SELECT a.username, a.password
-- FROM ai_player_account AS ai JOIN account AS a ON a.id = ai.account_id
-- WHERE a.username = 'nro_ai_001';
