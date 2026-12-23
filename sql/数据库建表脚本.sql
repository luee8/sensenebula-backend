-- ============================================================
-- 智慧校园人脸识别管理系统  数据库建表脚本
-- 技术路线：Java 8 + Spring Boot 2.7 + MySQL 5.7/8.0 + Vue 3
-- 数据库：sensenebula；字符集：utf8mb4；引擎：InnoDB
-- 说明：脚本使用 IF NOT EXISTS / IF EXISTS，可重复执行；如需重建请先备份。
-- ============================================================
CREATE DATABASE IF NOT EXISTS `sensenebula` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `sensenebula`;
SET NAMES utf8mb4;

-- ------------------------------------------------------------
-- 系统角色表（sys_role）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_role` (
  `role_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '角色ID（主键）',
  `role_code` VARCHAR(30) NOT NULL COMMENT '角色编码：ADMIN/GUARD/VIEWER',
  `role_name` VARCHAR(50) NOT NULL COMMENT '角色名称',
  `description` VARCHAR(200) NULL COMMENT '角色说明',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`role_id`),
  UNIQUE KEY `uk_role_code` (`role_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统角色表';

-- ------------------------------------------------------------
-- 系统用户表（sys_user）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user` (
  `user_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户ID（主键）',
  `username` VARCHAR(50) NOT NULL COMMENT '登录用户名',
  `password_hash` VARCHAR(100) NOT NULL COMMENT 'BCrypt口令哈希',
  `real_name` VARCHAR(50) NOT NULL COMMENT '真实姓名',
  `phone` VARCHAR(20) NULL COMMENT '联系电话（脱敏展示）',
  `role_id` BIGINT UNSIGNED NOT NULL COMMENT '角色ID（外键）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
  `last_login_at` DATETIME NULL COMMENT '最后登录时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_user_username` (`username`),
  KEY `idx_user_role` (`role_id`),
  CONSTRAINT `fk_user_role` FOREIGN KEY (`role_id`) REFERENCES sys_role(role_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统用户表';

-- ------------------------------------------------------------
-- 系统操作日志表（sys_log）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_log` (
  `log_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志ID（主键）',
  `user_id` BIGINT UNSIGNED NULL COMMENT '操作用户ID（外键，可为空）',
  `module` VARCHAR(50) NOT NULL COMMENT '模块名称',
  `operation` VARCHAR(100) NOT NULL COMMENT '操作名称',
  `method` VARCHAR(10) NULL COMMENT 'HTTP方法',
  `path` VARCHAR(200) NULL COMMENT '请求路径',
  `ip` VARCHAR(45) NULL COMMENT '客户端IP',
  `detail` VARCHAR(1000) NULL COMMENT '操作详情',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '结果：1成功，0失败',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
  PRIMARY KEY (`log_id`),
  KEY `idx_syslog_user` (`user_id`),
  KEY `idx_syslog_time` (`created_at`),
  CONSTRAINT `fk_syslog_user` FOREIGN KEY (`user_id`) REFERENCES sys_user(user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='系统操作日志表';

-- ------------------------------------------------------------
-- 设备表（device）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `device` (
  `device_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '设备ID（主键）',
  `device_code` VARCHAR(50) NOT NULL COMMENT '设备编码',
  `device_name` VARCHAR(100) NOT NULL COMMENT '设备名称',
  `device_type` ENUM('CAMERA','EDGE_NODE') NOT NULL COMMENT '设备类型：摄像头/边缘节点',
  `model` VARCHAR(50) NULL COMMENT '设备型号',
  `ip_address` VARCHAR(45) NOT NULL COMMENT '设备IP',
  `port` INT NOT NULL DEFAULT 80 COMMENT '服务端口',
  `protocol` VARCHAR(20) NOT NULL DEFAULT 'HTTP' COMMENT '访问协议：HTTP/RTSP',
  `access_user` VARCHAR(50) NULL COMMENT '设备登录用户名',
  `access_secret` VARCHAR(255) NULL COMMENT 'AES加密后的设备登录口令',
  `online_status` TINYINT NOT NULL DEFAULT 0 COMMENT '在线状态：1在线，0离线',
  `last_heartbeat_at` DATETIME NULL COMMENT '最后心跳时间',
  `remark` VARCHAR(200) NULL COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`device_id`),
  UNIQUE KEY `uk_device_code` (`device_code`),
  KEY `idx_device_type` (`device_type`),
  KEY `idx_device_ip` (`ip_address`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='设备表（摄像头与边缘节点）';

-- ------------------------------------------------------------
-- 人脸库表（face_library）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `face_library` (
  `library_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '人脸库ID（主键）',
  `library_name` VARCHAR(100) NOT NULL COMMENT '人脸库名称',
  `library_type` ENUM('WHITE','BLACK','STRANGER') NOT NULL COMMENT '库类型：白/黑/陌生人库',
  `external_id` VARCHAR(64) NULL COMMENT '边缘节点中的库标识/名称',
  `description` VARCHAR(200) NULL COMMENT '库说明',
  `created_by` BIGINT UNSIGNED NULL COMMENT '创建人ID（外键）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
  `sync_status` TINYINT NOT NULL DEFAULT 0 COMMENT '同步状态：0未同步，1已同步，2同步失败',
  `last_sync_at` DATETIME NULL COMMENT '最后同步时间',
  `sync_message` VARCHAR(200) NULL COMMENT '同步结果说明',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`library_id`),
  UNIQUE KEY `uk_face_library_name` (`library_name`),
  KEY `idx_face_library_type` (`library_type`),
  KEY `idx_face_library_creator` (`created_by`),
  CONSTRAINT `fk_face_library_creator` FOREIGN KEY (`created_by`) REFERENCES sys_user(user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='人脸库表';

-- ------------------------------------------------------------
-- 人员表（person）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `person` (
  `person_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '人员ID（主键）',
  `library_id` BIGINT UNSIGNED NOT NULL COMMENT '所属人脸库ID（外键）',
  `person_no` VARCHAR(50) NOT NULL COMMENT '人员编号（学号/工号/访客号）',
  `external_id` VARCHAR(64) NULL COMMENT '边缘节点中的人员标识',
  `name` VARCHAR(50) NOT NULL COMMENT '姓名',
  `gender` ENUM('MALE','FEMALE','UNKNOWN') NOT NULL DEFAULT 'UNKNOWN' COMMENT '性别',
  `age_group` VARCHAR(20) NULL COMMENT '年龄段',
  `phone` VARCHAR(20) NULL COMMENT '联系电话（脱敏展示）',
  `photo_url` VARCHAR(500) NULL COMMENT '底库照片地址',
  `valid_from` DATE NULL COMMENT '有效期开始',
  `valid_to` DATE NULL COMMENT '有效期结束',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1有效，0停用',
  `sync_status` TINYINT NOT NULL DEFAULT 0 COMMENT '同步状态：0未同步，1已同步，2同步失败',
  `last_sync_at` DATETIME NULL COMMENT '最后同步时间',
  `sync_message` VARCHAR(200) NULL COMMENT '同步结果说明',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`person_id`),
  UNIQUE KEY `uk_person_library_no` (`library_id`, `person_no`),
  KEY `idx_person_name` (`name`),
  KEY `idx_person_phone` (`phone`),
  CONSTRAINT `fk_person_library` FOREIGN KEY (`library_id`) REFERENCES face_library(library_id) ON DELETE CASCADE ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='人员（人脸库成员）表';

-- ------------------------------------------------------------
-- 视频通道表（channel）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `channel` (
  `channel_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '通道ID（主键）',
  `edge_id` BIGINT UNSIGNED NOT NULL COMMENT '所属边缘节点ID（外键）',
  `camera_id` BIGINT UNSIGNED NULL COMMENT '关联摄像头ID（外键）',
  `channel_no` VARCHAR(50) NOT NULL COMMENT '通道编号',
  `channel_name` VARCHAR(100) NOT NULL COMMENT '通道名称',
  `face_library_id` BIGINT UNSIGNED NULL COMMENT '绑定人脸库ID（外键）',
  `stream_url` VARCHAR(500) NULL COMMENT 'RTSP地址（口令应加密/脱敏）',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用，0停用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`channel_id`),
  UNIQUE KEY `uk_channel_edge_no` (`edge_id`, `channel_no`),
  KEY `idx_channel_camera` (`camera_id`),
  KEY `idx_channel_face_library` (`face_library_id`),
  CONSTRAINT `fk_channel_edge` FOREIGN KEY (`edge_id`) REFERENCES device(device_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_channel_camera` FOREIGN KEY (`camera_id`) REFERENCES device(device_id) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_channel_face_library` FOREIGN KEY (`face_library_id`) REFERENCES face_library(library_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='视频通道表';

-- ------------------------------------------------------------
-- 人脸抓拍记录表（capture_record）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `capture_record` (
  `capture_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '抓拍ID（主键）',
  `channel_id` BIGINT UNSIGNED NOT NULL COMMENT '通道ID（外键）',
  `source_type` VARCHAR(20) NOT NULL DEFAULT 'EDGE_API' COMMENT '来源：EDGE_API/EDGE_PUSH/MANUAL',
  `source_record_id` VARCHAR(80) NOT NULL COMMENT '边缘节点源记录ID/幂等键',
  `capture_time` DATETIME NOT NULL COMMENT '抓拍时间',
  `trigger_type` VARCHAR(50) NULL COMMENT '边缘节点触发方式（trigger）',
  `image_url` VARCHAR(500) NULL COMMENT '抓拍图地址/边缘路径',
  `quality_score` DECIMAL(5,2) NULL COMMENT '抓拍质量分',
  `status` TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1有效，0作废',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '入库时间',
  PRIMARY KEY (`capture_id`),
  UNIQUE KEY `uk_capture_source` (`source_type`, `source_record_id`),
  KEY `idx_capture_channel_time` (`channel_id`, `capture_time`),
  KEY `idx_capture_time` (`capture_time`),
  CONSTRAINT `fk_capture_channel` FOREIGN KEY (`channel_id`) REFERENCES channel(channel_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='人脸抓拍记录主表';

-- ------------------------------------------------------------
-- 人脸抓拍明细表（face_capture_detail）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `face_capture_detail` (
  `capture_id` BIGINT UNSIGNED NOT NULL COMMENT '抓拍ID（主键、外键）',
  `face_library_id` BIGINT UNSIGNED NULL COMMENT '比对使用的人脸库ID（外键）',
  `person_id` BIGINT UNSIGNED NULL COMMENT '命中的人员ID（外键，可为空）',
  `similarity` DECIMAL(5,2) NULL COMMENT '相似度（0-100）',
  `match_result` ENUM('WHITE','BLACK','STRANGER','NO_MATCH','UNKNOWN') NOT NULL DEFAULT 'UNKNOWN' COMMENT '比对结果',
  `gender` ENUM('MALE','FEMALE','UNKNOWN') NULL COMMENT '性别',
  `age_group` VARCHAR(20) NULL COMMENT '年龄段',
  `has_mask` TINYINT NULL COMMENT '是否佩戴口罩：1是，0否',
  `has_hat` TINYINT NULL COMMENT '是否佩戴帽子：1是，0否',
  `has_glasses` TINYINT NULL COMMENT '是否佩戴眼镜：1是，0否',
  `has_mustache` TINYINT NULL COMMENT '是否有胡须：1是，0否',
  `expression` VARCHAR(20) NULL COMMENT '表情',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`capture_id`),
  KEY `idx_face_detail_library` (`face_library_id`),
  KEY `idx_face_detail_person` (`person_id`),
  KEY `idx_face_detail_result` (`match_result`),
  CONSTRAINT `fk_face_detail_capture` FOREIGN KEY (`capture_id`) REFERENCES capture_record(capture_id) ON DELETE CASCADE ON UPDATE CASCADE,
  CONSTRAINT `fk_face_detail_library` FOREIGN KEY (`face_library_id`) REFERENCES face_library(library_id) ON DELETE SET NULL ON UPDATE CASCADE,
  CONSTRAINT `fk_face_detail_person` FOREIGN KEY (`person_id`) REFERENCES person(person_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='人脸抓拍明细表';

-- ------------------------------------------------------------
-- 告警表（alarm）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `alarm` (
  `alarm_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '告警ID（主键）',
  `capture_id` BIGINT UNSIGNED NOT NULL COMMENT '关联抓拍ID（外键）',
  `alarm_type` ENUM('FACE_BLACKLIST','FACE_STRANGER') NOT NULL COMMENT '告警类型',
  `alarm_level` TINYINT NOT NULL DEFAULT 2 COMMENT '告警级别：1高，2中，3低',
  `alarm_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '告警时间',
  `alarm_status` ENUM('PENDING','PROCESSING','HANDLED','IGNORED') NOT NULL DEFAULT 'PENDING' COMMENT '处置状态',
  `handled_by` BIGINT UNSIGNED NULL COMMENT '处置人ID（外键）',
  `handled_at` DATETIME NULL COMMENT '首次处置/办结时间',
  `handle_remark` VARCHAR(500) NULL COMMENT '处置备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`alarm_id`),
  UNIQUE KEY `uk_alarm_capture_type` (`capture_id`, `alarm_type`),
  KEY `idx_alarm_status` (`alarm_status`),
  KEY `idx_alarm_time` (`alarm_time`),
  KEY `idx_alarm_handler` (`handled_by`),
  CONSTRAINT `fk_alarm_capture` FOREIGN KEY (`capture_id`) REFERENCES capture_record(capture_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_alarm_handler` FOREIGN KEY (`handled_by`) REFERENCES sys_user(user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='告警表';

-- ------------------------------------------------------------
-- 告警处置日志表（alarm_log）
-- ------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `alarm_log` (
  `log_id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志ID（主键）',
  `alarm_id` BIGINT UNSIGNED NOT NULL COMMENT '告警ID（外键）',
  `operator_id` BIGINT UNSIGNED NULL COMMENT '操作人ID（外键，可为空）',
  `action` ENUM('CREATE','ASSIGN','HANDLE','IGNORE','REOPEN') NOT NULL COMMENT '动作',
  `from_status` VARCHAR(20) NULL COMMENT '变更前状态',
  `to_status` VARCHAR(20) NULL COMMENT '变更后状态',
  `remark` VARCHAR(500) NULL COMMENT '操作备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
  PRIMARY KEY (`log_id`),
  KEY `idx_alarm_log_alarm` (`alarm_id`),
  KEY `idx_alarm_log_operator` (`operator_id`),
  KEY `idx_alarm_log_time` (`created_at`),
  CONSTRAINT `fk_alarm_log_alarm` FOREIGN KEY (`alarm_id`) REFERENCES alarm(alarm_id) ON DELETE RESTRICT ON UPDATE CASCADE,
  CONSTRAINT `fk_alarm_log_operator` FOREIGN KEY (`operator_id`) REFERENCES sys_user(user_id) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='告警处置日志表';


-- ============================================================
-- 视图设计
-- ============================================================
CREATE OR REPLACE VIEW v_face_capture AS
SELECT c.capture_id, c.capture_time, c.image_url, c.quality_score, c.trigger_type,
       c.channel_id, ch.channel_name, cam.device_name AS camera_name,
       d.face_library_id, fl.library_name, d.person_id, p.name AS person_name,
       d.similarity, d.match_result, d.gender, d.age_group,
       d.has_mask, d.has_hat, d.has_glasses, d.has_mustache, d.expression
FROM capture_record c
JOIN face_capture_detail d ON d.capture_id = c.capture_id
JOIN channel ch ON ch.channel_id = c.channel_id
LEFT JOIN device cam ON cam.device_id = ch.camera_id
LEFT JOIN face_library fl ON fl.library_id = d.face_library_id
LEFT JOIN person p ON p.person_id = d.person_id;

CREATE OR REPLACE VIEW v_alarm_list AS
SELECT a.alarm_id, a.alarm_type, a.alarm_level, a.alarm_time, a.alarm_status,
       a.capture_id, c.capture_time, c.image_url,
       c.channel_id, ch.channel_name, cam.device_name AS camera_name,
       p.name AS person_name,
       a.handled_by, u.real_name AS handler_name, a.handled_at, a.handle_remark
FROM alarm a
JOIN capture_record c ON c.capture_id = a.capture_id
JOIN channel ch ON ch.channel_id = c.channel_id
LEFT JOIN device cam ON cam.device_id = ch.camera_id
LEFT JOIN face_capture_detail fd ON fd.capture_id = c.capture_id
LEFT JOIN person p ON p.person_id = fd.person_id
LEFT JOIN sys_user u ON u.user_id = a.handled_by;

CREATE OR REPLACE VIEW v_daily_capture_stat AS
SELECT DATE(c.capture_time) AS stat_date, c.channel_id, ch.channel_name,
       COUNT(*) AS capture_count
FROM capture_record c
JOIN channel ch ON ch.channel_id = c.channel_id
GROUP BY DATE(c.capture_time), c.channel_id, ch.channel_name;

CREATE OR REPLACE VIEW v_daily_alarm_stat AS
SELECT DATE(a.alarm_time) AS stat_date, a.alarm_type,
       COUNT(*) AS alarm_count,
       SUM(CASE WHEN a.alarm_status = 'PENDING' THEN 1 ELSE 0 END) AS pending_count,
       SUM(CASE WHEN a.alarm_status = 'PROCESSING' THEN 1 ELSE 0 END) AS processing_count,
       SUM(CASE WHEN a.alarm_status = 'HANDLED' THEN 1 ELSE 0 END) AS handled_count,
       SUM(CASE WHEN a.alarm_status = 'IGNORED' THEN 1 ELSE 0 END) AS ignored_count
FROM alarm a
GROUP BY DATE(a.alarm_time), a.alarm_type;


-- ============================================================
-- 函数设计
-- ============================================================
SET GLOBAL log_bin_trust_function_creators = 1;

DROP FUNCTION IF EXISTS fn_face_hit_rate;
DELIMITER //
CREATE FUNCTION fn_face_hit_rate(p_library_id BIGINT UNSIGNED, p_start DATE, p_end DATE)
RETURNS DECIMAL(6,2)
READS SQL DATA
BEGIN
  DECLARE v_total INT DEFAULT 0;
  DECLARE v_hit INT DEFAULT 0;
  SELECT COUNT(*), SUM(CASE WHEN d.match_result IN ('WHITE','BLACK') THEN 1 ELSE 0 END)
    INTO v_total, v_hit
  FROM capture_record c
  JOIN face_capture_detail d ON d.capture_id = c.capture_id
  WHERE d.face_library_id = p_library_id
    AND c.capture_time >= p_start
    AND c.capture_time < DATE_ADD(p_end, INTERVAL 1 DAY);
  IF v_total = 0 OR v_hit IS NULL THEN
    RETURN 0;
  END IF;
  RETURN ROUND(v_hit * 100.0 / v_total, 2);
END//
DELIMITER ;

DROP FUNCTION IF EXISTS fn_alarm_close_rate;
DELIMITER //
CREATE FUNCTION fn_alarm_close_rate(p_start DATE, p_end DATE)
RETURNS DECIMAL(6,2)
READS SQL DATA
BEGIN
  DECLARE v_total INT DEFAULT 0;
  DECLARE v_close INT DEFAULT 0;
  SELECT COUNT(*), SUM(CASE WHEN alarm_status IN ('HANDLED','IGNORED') THEN 1 ELSE 0 END)
    INTO v_total, v_close
  FROM alarm
  WHERE alarm_time >= p_start
    AND alarm_time < DATE_ADD(p_end, INTERVAL 1 DAY);
  IF v_total = 0 OR v_close IS NULL THEN
    RETURN 0;
  END IF;
  RETURN ROUND(v_close * 100.0 / v_total, 2);
END//
DELIMITER ;

DROP FUNCTION IF EXISTS fn_channel_capture_count;
DELIMITER //
CREATE FUNCTION fn_channel_capture_count(p_channel_id BIGINT UNSIGNED, p_date DATE)
RETURNS INT
READS SQL DATA
BEGIN
  RETURN (SELECT COUNT(*) FROM capture_record
          WHERE channel_id = p_channel_id
            AND capture_time >= p_date
            AND capture_time < DATE_ADD(p_date, INTERVAL 1 DAY));
END//
DELIMITER ;


-- ============================================================
-- 触发器设计
-- ============================================================
DROP TRIGGER IF EXISTS trg_face_detail_ai;
DELIMITER //
CREATE TRIGGER trg_face_detail_ai
AFTER INSERT ON face_capture_detail
FOR EACH ROW
BEGIN
  IF NEW.match_result = 'BLACK' THEN
    INSERT IGNORE INTO alarm (capture_id, alarm_type, alarm_level, alarm_time, alarm_status)
    VALUES (NEW.capture_id, 'FACE_BLACKLIST', 1, NOW(), 'PENDING');
  ELSEIF NEW.match_result = 'STRANGER' THEN
    INSERT IGNORE INTO alarm (capture_id, alarm_type, alarm_level, alarm_time, alarm_status)
    VALUES (NEW.capture_id, 'FACE_STRANGER', 2, NOW(), 'PENDING');
  END IF;
END//
DELIMITER ;

DROP TRIGGER IF EXISTS trg_face_detail_au;
DELIMITER //
CREATE TRIGGER trg_face_detail_au
AFTER UPDATE ON face_capture_detail
FOR EACH ROW
BEGIN
  IF NEW.match_result <> OLD.match_result THEN
    IF NEW.match_result = 'BLACK' THEN
      INSERT IGNORE INTO alarm (capture_id, alarm_type, alarm_level, alarm_time, alarm_status)
      VALUES (NEW.capture_id, 'FACE_BLACKLIST', 1, NOW(), 'PENDING');
    ELSEIF NEW.match_result = 'STRANGER' THEN
      INSERT IGNORE INTO alarm (capture_id, alarm_type, alarm_level, alarm_time, alarm_status)
      VALUES (NEW.capture_id, 'FACE_STRANGER', 2, NOW(), 'PENDING');
    END IF;
  END IF;
END//
DELIMITER ;

DROP TRIGGER IF EXISTS trg_alarm_ai;
DELIMITER //
CREATE TRIGGER trg_alarm_ai
AFTER INSERT ON alarm
FOR EACH ROW
BEGIN
  INSERT INTO alarm_log (alarm_id, operator_id, action, from_status, to_status, remark)
  VALUES (NEW.alarm_id, NULL, 'CREATE', NULL, NEW.alarm_status, '告警自动生成');
END//
DELIMITER ;

DROP TRIGGER IF EXISTS trg_alarm_bu;
DELIMITER //
CREATE TRIGGER trg_alarm_bu
BEFORE UPDATE ON alarm
FOR EACH ROW
BEGIN
  IF NEW.alarm_status IN ('PROCESSING','HANDLED','IGNORED') AND NEW.handled_by IS NULL THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = '处置告警必须指定处置人';
  END IF;
  IF NEW.alarm_status = 'HANDLED' AND OLD.alarm_status <> 'HANDLED' THEN
    SET NEW.handled_at = IFNULL(NEW.handled_at, NOW());
  END IF;
  IF NEW.alarm_status = 'PENDING' THEN
    SET NEW.handled_by = NULL, NEW.handled_at = NULL;
  END IF;
END//
DELIMITER ;

DROP TRIGGER IF EXISTS trg_alarm_au;
DELIMITER //
CREATE TRIGGER trg_alarm_au
AFTER UPDATE ON alarm
FOR EACH ROW
BEGIN
  IF NEW.alarm_status <> OLD.alarm_status THEN
    INSERT INTO alarm_log (alarm_id, operator_id, action, from_status, to_status, remark)
    VALUES (NEW.alarm_id, NEW.handled_by,
      CASE NEW.alarm_status
        WHEN 'PROCESSING' THEN 'ASSIGN'
        WHEN 'HANDLED' THEN 'HANDLE'
        WHEN 'IGNORED' THEN 'IGNORE'
        WHEN 'PENDING' THEN 'REOPEN'
        ELSE 'ASSIGN'
      END,
      OLD.alarm_status, NEW.alarm_status, NEW.handle_remark);
  END IF;
END//
DELIMITER ;
