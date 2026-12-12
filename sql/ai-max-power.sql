-- Chọn cơ sở dữ liệu game và dừng server trước khi nhập file này.
-- Chạy ai-player-accounts.sql trước để có danh sách tài khoản AI.
-- Cấu hình áp dụng một lần cho mỗi nhân vật. Nhân vật chưa tạo sẽ nhận khi server tạo xong.
-- Bản sao chỉ số và trang bị đang mặc được lưu trong bảng ai_max_power_backup.

CREATE TABLE IF NOT EXISTS `ai_black_flag_account` (
    `account_id` INT NOT NULL,
    `enabled` TINYINT NOT NULL DEFAULT 1,
    `applied_player_id` INT DEFAULT NULL,
    PRIMARY KEY (`account_id`),
    CONSTRAINT `fk_ai_black_flag_account`
        FOREIGN KEY (`account_id`) REFERENCES `ai_player_account` (`account_id`) ON DELETE CASCADE,
    CHECK (`enabled` IN (0, 1))
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `ai_max_power_backup` (
    `account_id` INT NOT NULL,
    `player_id` INT NOT NULL,
    `data_point` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `items_body` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `archived_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`account_id`, `player_id`)
) ENGINE=InnoDB;

DROP PROCEDURE IF EXISTS `nro_apply_ai_max_power`;
DELIMITER $$
CREATE PROCEDURE `nro_apply_ai_max_power`(IN target_account_id INT)
    MODIFIES SQL DATA
    SQL SECURITY INVOKER
BEGIN
    DECLARE issued_at BIGINT UNSIGNED DEFAULT 0;
    DECLARE EXIT HANDLER FOR SQLEXCEPTION
    BEGIN
        ROLLBACK;
        DROP TEMPORARY TABLE IF EXISTS `tmp_nro_ai_max_power_ready`;
        RESIGNAL;
    END;

    SET issued_at = CAST(UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3)) * 1000 AS UNSIGNED);
    DROP TEMPORARY TABLE IF EXISTS `tmp_nro_ai_max_power_ready`;
    CREATE TEMPORARY TABLE `tmp_nro_ai_max_power_ready` (
        `account_id` INT NOT NULL,
        `player_id` INT NOT NULL,
        `old_points` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        `old_equipment` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        `new_points` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        `new_equipment` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        PRIMARY KEY (`account_id`, `player_id`)
    ) ENGINE=InnoDB;

    START TRANSACTION;

    INSERT INTO `tmp_nro_ai_max_power_ready`
        (`account_id`, `player_id`, `old_points`, `old_equipment`, `new_points`, `new_equipment`)
    WITH RECURSIVE
    planets (gender) AS (
        SELECT 0 UNION ALL SELECT 1 UNION ALL SELECT 2
    ),
    -- Các chỉ số gốc cao nhất có thể chế tạo ở Whis theo từng món.
    angel_templates (body_slot, option_id, base_stat, favored_gender, whis_multiplier) AS (
        SELECT 0, 47, 4000, 2, 2 UNION ALL
        SELECT 1, 22, 150, 0, 2 UNION ALL
        SELECT 2, 0, 11500, 2, 1 UNION ALL
        SELECT 3, 23, 130, 1, 2 UNION ALL
        SELECT 4, 14, 20, 1, 2
    ),
    upgraded (gender, body_slot, option_id, item_level, stat) AS (
        SELECT p.gender, t.body_slot, t.option_id, 0,
               CAST((IF(p.gender = t.favored_gender, (t.base_stat * 11) DIV 10, t.base_stat))
                    * t.whis_multiplier AS UNSIGNED)
        FROM planets AS p CROSS JOIN angel_templates AS t
        UNION ALL
        SELECT gender, body_slot, option_id, item_level + 1, stat + GREATEST(1, stat DIV 10)
        FROM upgraded
        WHERE item_level < 8
    ),
    angel_items AS (
        SELECT gender, body_slot,
               CAST(JSON_ARRAY(
                   1048 + body_slot * 3 + gender,
                   1,
                   CAST(JSON_ARRAY(
                       CAST(JSON_ARRAY(option_id, stat) AS CHAR CHARACTER SET utf8mb4),
                       '[21,60]', '[30,2]', '[15,3]', '[50,3]', '[77,3]', '[94,3]', '[72,8]'
                   ) AS CHAR CHARACTER SET utf8mb4),
                   issued_at
               ) AS CHAR CHARACTER SET utf8mb4) AS serialized_item
        FROM upgraded
        WHERE item_level = 8
    ),
    equipment_sets AS (
        SELECT gender,
               MAX(CASE WHEN body_slot = 0 THEN serialized_item END) AS shirt,
               MAX(CASE WHEN body_slot = 1 THEN serialized_item END) AS trousers,
               MAX(CASE WHEN body_slot = 2 THEN serialized_item END) AS gloves,
               MAX(CASE WHEN body_slot = 3 THEN serialized_item END) AS boots,
               MAX(CASE WHEN body_slot = 4 THEN serialized_item END) AS ring
        FROM angel_items
        GROUP BY gender
    ),
    pending_players AS (
        SELECT p.account_id, p.id, p.gender, p.data_point, p.items_body,
               CASE WHEN JSON_VALID(p.data_point) THEN CAST(p.data_point AS JSON) ELSE NULL END AS points,
               CASE WHEN JSON_VALID(p.items_body) THEN CAST(p.items_body AS JSON) ELSE NULL END AS equipment
        FROM `ai_black_flag_account` AS policy
        JOIN `ai_player_account` AS ai ON ai.account_id = policy.account_id
        JOIN `account` AS a ON a.id = ai.account_id
        JOIN `player` AS p ON p.account_id = ai.account_id
        WHERE policy.enabled = 1 AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
          AND (target_account_id IS NULL OR p.account_id = target_account_id)
          AND (policy.applied_player_id IS NULL OR policy.applied_player_id <> p.id)
    )
    SELECT p.account_id, p.id, p.data_point, p.items_body,
           JSON_SET(p.points, '$[0]', 10, '$[1]', 100000000000,
                    '$[5]', 2000000, '$[6]', 2000000, '$[7]', 100000,
                    '$[8]', 5000, '$[9]', 15, '$[12]', 2147483647, '$[13]', 2147483647),
           JSON_SET(p.equipment, '$[0]', gear.shirt, '$[1]', gear.trousers, '$[2]', gear.gloves,
                    '$[3]', gear.boots, '$[4]', gear.ring)
    FROM pending_players AS p
    JOIN equipment_sets AS gear ON p.gender = gear.gender
    WHERE JSON_TYPE(p.points) = 'ARRAY' AND JSON_LENGTH(p.points) >= 14
      AND JSON_TYPE(p.equipment) = 'ARRAY' AND JSON_LENGTH(p.equipment) >= 10;

    -- HP/KI hiện tại sẽ được server hạ về mức tối đa thật sau khi cộng trang bị.
    -- Giữ nguyên bản sao đầu tiên, kể cả khi tài khoản AI về sau bị gỡ khỏi danh sách.
    INSERT IGNORE INTO `ai_max_power_backup` (`account_id`, `player_id`, `data_point`, `items_body`)
    SELECT ready.account_id, ready.player_id, ready.old_points, ready.old_equipment
    FROM `tmp_nro_ai_max_power_ready` AS ready
    JOIN `account` AS a ON a.id = ready.account_id
    WHERE a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0;

    -- Chỉ ghi đè khi dữ liệu gốc chưa bị thay đổi sau khi đọc.
    UPDATE `player` AS p
    JOIN `tmp_nro_ai_max_power_ready` AS ready ON ready.player_id = p.id AND ready.account_id = p.account_id
    JOIN `ai_black_flag_account` AS policy ON policy.account_id = p.account_id
    JOIN `account` AS a ON a.id = p.account_id
    SET p.data_point = ready.new_points,
        p.items_body = ready.new_equipment,
        policy.applied_player_id = p.id
    WHERE policy.enabled = 1 AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
      AND (policy.applied_player_id IS NULL OR policy.applied_player_id <> p.id)
      AND CAST(p.data_point AS BINARY) = CAST(ready.old_points AS BINARY)
      AND CAST(p.items_body AS BINARY) = CAST(ready.old_equipment AS BINARY);

    COMMIT;
    DROP TEMPORARY TABLE `tmp_nro_ai_max_power_ready`;
END$$
DELIMITER ;

INSERT IGNORE INTO `ai_black_flag_account` (`account_id`)
SELECT ai.account_id
FROM `ai_player_account` AS ai
JOIN `account` AS a ON a.id = ai.account_id
WHERE a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0;

CALL `nro_apply_ai_max_power`(NULL);

SELECT COUNT(*) AS tai_khoan_ai_da_cau_hinh,
       COALESCE(SUM(policy.enabled = 1 AND p.id = policy.applied_player_id), 0) AS nhan_vat_da_nang,
       COALESCE(SUM(policy.enabled = 1 AND p.id IS NULL), 0) AS tai_khoan_cho_tao_nhan_vat,
       COALESCE(SUM(policy.enabled = 1 AND p.id IS NOT NULL
                    AND (policy.applied_player_id IS NULL OR policy.applied_player_id <> p.id)), 0) AS nhan_vat_chua_ap_dung,
       COALESCE(SUM(policy.enabled = 0), 0) AS da_tat_che_do_co_den
FROM `ai_black_flag_account` AS policy
JOIN `account` AS a ON a.id = policy.account_id AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
LEFT JOIN `player` AS p ON p.account_id = policy.account_id;
