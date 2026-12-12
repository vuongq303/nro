-- Chọn cơ sở dữ liệu game và dừng server trước khi nhập file này.
-- Chạy ai-player-accounts.sql trước để có danh sách tài khoản AI.
-- Phiên bản 2 bổ sung bộ kích hoạt đúng hành tinh và các chiêu thức gốc của nhân vật.
-- Mỗi phiên bản áp dụng một lần. Nhân vật chưa tạo sẽ nhận khi server tạo xong.
-- Bản sao đầu tiên nằm trong ai_max_power_backup, còn bản trước khi nâng phiên bản
-- nằm trong ai_max_power_revision_backup.

CREATE TABLE IF NOT EXISTS `ai_black_flag_account` (
    `account_id` INT NOT NULL,
    `enabled` TINYINT NOT NULL DEFAULT 1,
    `applied_player_id` INT DEFAULT NULL,
    `applied_loadout_version` SMALLINT UNSIGNED NOT NULL DEFAULT 0,
    PRIMARY KEY (`account_id`),
    CONSTRAINT `fk_ai_black_flag_account`
        FOREIGN KEY (`account_id`) REFERENCES `ai_player_account` (`account_id`) ON DELETE CASCADE,
    CHECK (`enabled` IN (0, 1))
) ENGINE=InnoDB;

SET @nro_ai_loadout_marker_migration = IF(
    EXISTS (
        SELECT 1 FROM `information_schema`.`columns`
        WHERE `table_schema` = DATABASE() AND `table_name` = 'ai_black_flag_account'
          AND `column_name` = 'applied_loadout_version'
    ),
    'SET @nro_ai_loadout_marker_ready = 1',
    'ALTER TABLE `ai_black_flag_account` ADD COLUMN `applied_loadout_version` SMALLINT UNSIGNED NOT NULL DEFAULT 0'
);
PREPARE nro_ai_marker_migration FROM @nro_ai_loadout_marker_migration;
EXECUTE nro_ai_marker_migration;
DEALLOCATE PREPARE nro_ai_marker_migration;

CREATE TABLE IF NOT EXISTS `ai_max_power_backup` (
    `account_id` INT NOT NULL,
    `player_id` INT NOT NULL,
    `data_point` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `items_body` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `archived_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`account_id`, `player_id`)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS `ai_max_power_revision_backup` (
    `account_id` INT NOT NULL,
    `player_id` INT NOT NULL,
    `loadout_version` SMALLINT UNSIGNED NOT NULL,
    `data_point` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `items_body` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `skills` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
    `archived_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`account_id`, `player_id`, `loadout_version`)
) ENGINE=InnoDB;

DROP PROCEDURE IF EXISTS `nro_apply_ai_max_power`;
DELIMITER $$
CREATE PROCEDURE `nro_apply_ai_max_power`(IN target_account_id INT)
    MODIFIES SQL DATA
    SQL SECURITY INVOKER
BEGIN
    DECLARE issued_at BIGINT UNSIGNED DEFAULT 0;
    DECLARE current_loadout_version SMALLINT UNSIGNED DEFAULT 2;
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
        `old_skills` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        `new_points` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        `new_equipment` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        `new_skills` LONGTEXT CHARACTER SET utf8mb4 NOT NULL,
        PRIMARY KEY (`account_id`, `player_id`)
    ) ENGINE=InnoDB;

    START TRANSACTION;

    INSERT INTO `tmp_nro_ai_max_power_ready`
        (`account_id`, `player_id`, `old_points`, `old_equipment`, `old_skills`, `new_points`, `new_equipment`, `new_skills`)
    WITH RECURSIVE
    -- Kaioken (Trái Đất), Masenko (Namếc) và Galick (Xayda).
    planets (gender, activation) AS (
        SELECT 0, JSON_ARRAY('[245,1]', '[246,1]', '[247,1]', '[248,1]') UNION ALL
        SELECT 1, JSON_ARRAY('[237,1]', '[238,1]', '[239,1]', '[240,1]') UNION ALL
        SELECT 2, JSON_ARRAY('[133,1]', '[136,1]')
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
        SELECT stats.gender, stats.body_slot,
               CAST(JSON_ARRAY(
                   1048 + stats.body_slot * 3 + stats.gender,
                   1,
                   CAST(JSON_MERGE_PRESERVE(
                       JSON_ARRAY(CAST(JSON_ARRAY(stats.option_id, stats.stat) AS CHAR CHARACTER SET utf8mb4),
                                  '[21,60]', '[30,2]', '[15,3]', '[50,3]', '[77,3]', '[94,3]'),
                       planets.activation,
                       JSON_ARRAY('[72,8]')
                   ) AS CHAR CHARACTER SET utf8mb4),
                   issued_at
               ) AS CHAR CHARACTER SET utf8mb4) AS serialized_item
        FROM upgraded AS stats
        JOIN planets ON planets.gender = stats.gender
        WHERE stats.item_level = 8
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
    -- Đọc cả định dạng JSON chuẩn lẫn kiểu chuỗi cũ mà Manager chuẩn hóa khi mở server.
    skill_catalog AS (
        SELECT t.nclass_id AS gender, t.id AS skill_id, t.slot AS skill_slot, t.type AS skill_type,
               LEAST(t.max_point, IF(t.type = 4, 9, 7)) AS max_skill_level,
               CASE WHEN JSON_VALID(t.skills) THEN t.skills
                    ELSE REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(t.skills,
                         '["', '['), '"[', '['), '"]', ']'), ']"', ']'), '}","{', '},{') END AS levels
        FROM `skill_template` AS t
        WHERE t.nclass_id BETWEEN 0 AND 2 AND t.id BETWEEN 0 AND 127
    ),
    skill_definitions AS (
        SELECT t.gender, t.skill_id, t.skill_slot, t.skill_type, t.max_skill_level, native_level.ordinal,
               CASE WHEN JSON_VALID(JSON_UNQUOTE(native_level.payload))
                    THEN CAST(JSON_UNQUOTE(native_level.payload) AS JSON) ELSE NULL END AS definition
        FROM skill_catalog AS t
        CROSS JOIN JSON_TABLE(
            CASE WHEN JSON_VALID(t.levels) THEN t.levels ELSE JSON_ARRAY() END,
            '$[*]' COLUMNS (
                ordinal FOR ORDINALITY,
                payload JSON PATH '$' NULL ON EMPTY NULL ON ERROR
            )
        ) AS native_level
    ),
    highest_skills AS (
        SELECT gender, skill_id, skill_slot, skill_type, MAX(ordinal) AS skill_level
        FROM skill_definitions
        WHERE ordinal <= max_skill_level
          AND JSON_VALUE(definition, '$.point' RETURNING UNSIGNED) = ordinal
          AND JSON_VALUE(definition, '$.power_require' RETURNING UNSIGNED) <= 100000000000
        GROUP BY gender, skill_id, skill_slot, skill_type
    ),
    skill_books AS (
        SELECT t.gender,
               JSON_ARRAYAGG(CAST(JSON_ARRAY(t.skill_id, COALESCE(s.skill_level, 0), 0,
                   IF(t.skill_type = 4 AND s.skill_level > 0, 1000, 0)) AS CHAR CHARACTER SET utf8mb4))
                   OVER (PARTITION BY t.gender ORDER BY t.skill_slot, t.skill_id
                         ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) AS learned_skills,
               ROW_NUMBER() OVER (PARTITION BY t.gender ORDER BY t.skill_slot, t.skill_id) AS player_skill_row,
               MAX(CASE WHEN t.skill_slot = 0 THEN s.skill_level END) OVER (PARTITION BY t.gender) AS starting_attack_level
        FROM skill_catalog AS t
        LEFT JOIN highest_skills AS s ON s.gender = t.gender AND s.skill_id = t.skill_id
    ),
    pending_players AS (
        SELECT p.account_id, p.id, p.gender, p.data_point, p.items_body, p.skills,
               CASE WHEN JSON_VALID(p.data_point) THEN CAST(p.data_point AS JSON) ELSE NULL END AS points,
               CASE WHEN JSON_VALID(p.items_body) THEN CAST(p.items_body AS JSON) ELSE NULL END AS equipment
        FROM `ai_black_flag_account` AS policy
        JOIN `ai_player_account` AS ai ON ai.account_id = policy.account_id
        JOIN `account` AS a ON a.id = ai.account_id
        JOIN `player` AS p ON p.account_id = ai.account_id
        WHERE policy.enabled = 1 AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
          AND (target_account_id IS NULL OR p.account_id = target_account_id)
          AND (policy.applied_player_id IS NULL OR policy.applied_player_id <> p.id
               OR policy.applied_loadout_version < current_loadout_version)
    )
    SELECT p.account_id, p.id, p.data_point, p.items_body, p.skills,
           JSON_SET(p.points, '$[0]', 10, '$[1]', 100000000000,
                    '$[5]', 2000000, '$[6]', 2000000, '$[7]', 100000,
                    '$[8]', 5000, '$[9]', 15, '$[12]', 2147483647, '$[13]', 2147483647),
           JSON_SET(p.equipment, '$[0]', gear.shirt, '$[1]', gear.trousers, '$[2]', gear.gloves,
                    '$[3]', gear.boots, '$[4]', gear.ring),
           skills.learned_skills
    FROM pending_players AS p
    JOIN equipment_sets AS gear ON p.gender = gear.gender
    JOIN skill_books AS skills ON skills.gender = p.gender AND skills.player_skill_row = 1
        AND skills.starting_attack_level > 0
    WHERE JSON_TYPE(p.points) = 'ARRAY' AND JSON_LENGTH(p.points) >= 14
      AND JSON_TYPE(p.equipment) = 'ARRAY' AND JSON_LENGTH(p.equipment) >= 10;

    -- HP/KI hiện tại sẽ được server hạ về mức tối đa thật sau khi cộng trang bị.
    -- Giữ nguyên bản sao đầu tiên, kể cả khi tài khoản AI về sau bị gỡ khỏi danh sách.
    INSERT IGNORE INTO `ai_max_power_backup` (`account_id`, `player_id`, `data_point`, `items_body`)
    SELECT ready.account_id, ready.player_id, ready.old_points, ready.old_equipment
    FROM `tmp_nro_ai_max_power_ready` AS ready
    JOIN `account` AS a ON a.id = ready.account_id
    WHERE a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0;

    INSERT IGNORE INTO `ai_max_power_revision_backup`
        (`account_id`, `player_id`, `loadout_version`, `data_point`, `items_body`, `skills`)
    SELECT ready.account_id, ready.player_id, current_loadout_version, ready.old_points, ready.old_equipment, ready.old_skills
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
        p.skills = ready.new_skills,
        policy.applied_player_id = p.id,
        policy.applied_loadout_version = current_loadout_version
    WHERE policy.enabled = 1 AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
      AND (policy.applied_player_id IS NULL OR policy.applied_player_id <> p.id
           OR policy.applied_loadout_version < current_loadout_version)
      AND CAST(p.data_point AS BINARY) = CAST(ready.old_points AS BINARY)
      AND CAST(p.items_body AS BINARY) = CAST(ready.old_equipment AS BINARY)
      AND CAST(p.skills AS BINARY) = CAST(ready.old_skills AS BINARY);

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
       COALESCE(SUM(policy.enabled = 1 AND p.id = policy.applied_player_id AND policy.applied_loadout_version >= 2), 0) AS nhan_vat_da_nang,
       COALESCE(SUM(policy.enabled = 1 AND p.id IS NULL), 0) AS tai_khoan_cho_tao_nhan_vat,
       COALESCE(SUM(policy.enabled = 1 AND p.id IS NOT NULL
                    AND (policy.applied_player_id IS NULL OR policy.applied_player_id <> p.id
                         OR policy.applied_loadout_version < 2)), 0) AS nhan_vat_chua_ap_dung,
       COALESCE(SUM(policy.enabled = 0), 0) AS da_tat_che_do_co_den
FROM `ai_black_flag_account` AS policy
JOIN `account` AS a ON a.id = policy.account_id AND a.active = 1 AND a.ban = 0 AND a.is_admin = 0 AND a.admin = 0
LEFT JOIN `player` AS p ON p.account_id = policy.account_id;
