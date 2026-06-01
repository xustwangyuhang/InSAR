-- InSAR deformation monitoring visualization system
-- MySQL initialization file. Import directly or mount into docker-entrypoint-initdb.d.

CREATE DATABASE IF NOT EXISTS insar_monitor
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE insar_monitor;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS import_record;
DROP TABLE IF EXISTS warning_record;
DROP TABLE IF EXISTS warning_rule;
DROP TABLE IF EXISTS deformation_timeseries;
DROP TABLE IF EXISTS monitor_point;
DROP TABLE IF EXISTS dem_data;
DROP TABLE IF EXISTS insar_product;
DROP TABLE IF EXISTS insar_project;
DROP TABLE IF EXISTS sys_user;

SET FOREIGN_KEY_CHECKS = 1;

CREATE TABLE sys_user (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
    username VARCHAR(50) NOT NULL UNIQUE COMMENT '用户名',
    password VARCHAR(255) NOT NULL COMMENT 'PBKDF2密码摘要',
    real_name VARCHAR(50) COMMENT '真实姓名',
    role VARCHAR(30) DEFAULT 'USER' COMMENT '角色：SUPERADMIN、ADMIN、USER',
    menu_permissions VARCHAR(500) COMMENT '菜单权限，逗号分隔的前端路由路径',
    phone VARCHAR(20) COMMENT '手机号',
    email VARCHAR(100) COMMENT '邮箱',
    status TINYINT DEFAULT 1 COMMENT '状态：1启用，0禁用',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户表';

CREATE TABLE insar_project (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '项目ID',
    project_name VARCHAR(100) NOT NULL COMMENT '项目名称',
    project_code VARCHAR(50) NOT NULL UNIQUE COMMENT '项目编号',
    project_type VARCHAR(50) COMMENT '项目类型',
    location VARCHAR(255) COMMENT '项目位置',
    center_lon DECIMAL(12,8) COMMENT '中心经度',
    center_lat DECIMAL(12,8) COMMENT '中心纬度',
    min_lon DECIMAL(12,8) COMMENT '最小经度',
    max_lon DECIMAL(12,8) COMMENT '最大经度',
    min_lat DECIMAL(12,8) COMMENT '最小纬度',
    max_lat DECIMAL(12,8) COMMENT '最大纬度',
    monitor_start DATE COMMENT '监测开始日期',
    monitor_end DATE COMMENT '监测结束日期',
    data_source VARCHAR(100) COMMENT '数据来源',
    project_photo VARCHAR(255) COMMENT '项目照片路径',
    description TEXT COMMENT '项目描述',
    status TINYINT DEFAULT 1 COMMENT '状态：1正常，0停用',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='InSAR监测项目表';

CREATE TABLE insar_product (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '产品ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    product_name VARCHAR(100) NOT NULL COMMENT '产品名称',
    product_type VARCHAR(50) NOT NULL COMMENT '产品类型：VELOCITY、CUMULATIVE、SINGLE_PERIOD、COHERENCE、WARNING_ZONE',
    satellite VARCHAR(50) COMMENT '卫星名称',
    orbit_direction VARCHAR(20) COMMENT '轨道方向：ASCENDING、DESCENDING',
    observation_start DATE COMMENT '观测开始日期',
    observation_end DATE COMMENT '观测结束日期',
    acquisition_date DATE COMMENT '影像日期',
    coordinate_system VARCHAR(100) COMMENT '坐标系',
    resolution VARCHAR(50) COMMENT '空间分辨率',
    unit VARCHAR(20) DEFAULT 'mm' COMMENT '单位',
    min_value DECIMAL(12,4) COMMENT '最小值',
    max_value DECIMAL(12,4) COMMENT '最大值',
    mean_value DECIMAL(12,4) COMMENT '平均值',
    min_lon DECIMAL(12,8) COMMENT '最小经度',
    max_lon DECIMAL(12,8) COMMENT '最大经度',
    min_lat DECIMAL(12,8) COMMENT '最小纬度',
    max_lat DECIMAL(12,8) COMMENT '最大纬度',
    tif_path VARCHAR(255) COMMENT '原始GeoTIFF路径',
    tile_path VARCHAR(255) COMMENT '地图切片路径',
    color_table VARCHAR(100) COMMENT '色带方案',
    description TEXT COMMENT '说明',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    CONSTRAINT fk_product_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    INDEX idx_project_id (project_id),
    INDEX idx_product_type (product_type),
    INDEX idx_observation_time (observation_start, observation_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='InSAR成果产品表';

CREATE TABLE dem_data (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'DEM数据ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    dem_name VARCHAR(100) NOT NULL COMMENT 'DEM名称',
    coordinate_system VARCHAR(100) COMMENT '坐标系',
    resolution VARCHAR(50) COMMENT '空间分辨率',
    min_elevation DECIMAL(12,4) COMMENT '最低高程',
    max_elevation DECIMAL(12,4) COMMENT '最高高程',
    mean_elevation DECIMAL(12,4) COMMENT '平均高程',
    min_lon DECIMAL(12,8) COMMENT '最小经度',
    max_lon DECIMAL(12,8) COMMENT '最大经度',
    min_lat DECIMAL(12,8) COMMENT '最小纬度',
    max_lat DECIMAL(12,8) COMMENT '最大纬度',
    dem_path VARCHAR(255) COMMENT 'DEM原始文件路径',
    hillshade_path VARCHAR(255) COMMENT '山体阴影图路径',
    tile_path VARCHAR(255) COMMENT 'DEM切片路径',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    CONSTRAINT fk_dem_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    INDEX idx_project_id (project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='DEM高程数据表';

CREATE TABLE monitor_point (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '监测点ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    point_code VARCHAR(50) NOT NULL COMMENT '点位编号',
    point_name VARCHAR(100) COMMENT '点位名称',
    lon DECIMAL(12,8) NOT NULL COMMENT '经度',
    lat DECIMAL(12,8) NOT NULL COMMENT '纬度',
    elevation DECIMAL(10,3) COMMENT '高程',
    point_type VARCHAR(50) COMMENT '点位类型',
    risk_level VARCHAR(20) DEFAULT 'NORMAL' COMMENT '风险等级',
    latest_deformation DECIMAL(12,4) COMMENT '最新形变量',
    latest_velocity DECIMAL(12,4) COMMENT '最新形变速率',
    latest_obs_date DATE COMMENT '最新观测日期',
    status TINYINT DEFAULT 1 COMMENT '状态：1正常，0停用',
    remark VARCHAR(255) COMMENT '备注',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    CONSTRAINT fk_point_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    UNIQUE KEY uk_project_point (project_id, point_code),
    INDEX idx_project_id (project_id),
    INDEX idx_lon_lat (lon, lat),
    INDEX idx_risk_level (risk_level)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='监测点表';

CREATE TABLE deformation_timeseries (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '时序ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    point_id BIGINT NOT NULL COMMENT '监测点ID',
    point_code VARCHAR(50) NOT NULL COMMENT '点位编号',
    obs_date DATE NOT NULL COMMENT '观测日期',
    los_deformation DECIMAL(12,4) COMMENT 'LOS向形变量，单位mm',
    vertical_deformation DECIMAL(12,4) COMMENT '垂向形变量，单位mm',
    cumulative_deformation DECIMAL(12,4) COMMENT '累计形变量，单位mm',
    velocity DECIMAL(12,4) COMMENT '形变速率，单位mm/year',
    coherence DECIMAL(6,4) COMMENT '相干系数',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    CONSTRAINT fk_timeseries_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    CONSTRAINT fk_timeseries_point FOREIGN KEY (point_id) REFERENCES monitor_point(id) ON DELETE CASCADE,
    UNIQUE KEY uk_point_date (point_id, obs_date),
    INDEX idx_project_id (project_id),
    INDEX idx_point_id (point_id),
    INDEX idx_point_code (point_code),
    INDEX idx_obs_date (obs_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='InSAR时序形变数据表';

CREATE TABLE warning_rule (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '规则ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    rule_name VARCHAR(100) NOT NULL COMMENT '规则名称',
    rule_type VARCHAR(50) NOT NULL COMMENT '规则类型：VELOCITY、CUMULATIVE、ACCELERATION',
    normal_threshold DECIMAL(12,4) COMMENT '正常阈值',
    attention_threshold DECIMAL(12,4) COMMENT '关注阈值',
    warning_threshold DECIMAL(12,4) COMMENT '预警阈值',
    danger_threshold DECIMAL(12,4) COMMENT '危险阈值',
    enabled TINYINT DEFAULT 1 COMMENT '是否启用',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    CONSTRAINT fk_rule_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    INDEX idx_project_id (project_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='预警规则表';

CREATE TABLE warning_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '预警记录ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    point_id BIGINT COMMENT '监测点ID',
    point_code VARCHAR(50) COMMENT '点位编号',
    product_id BIGINT COMMENT '产品ID',
    warning_level VARCHAR(20) NOT NULL COMMENT '预警等级',
    warning_type VARCHAR(50) COMMENT '预警类型',
    warning_value DECIMAL(12,4) COMMENT '触发预警的数值',
    warning_content VARCHAR(500) COMMENT '预警内容',
    warning_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '预警时间',
    handle_status TINYINT DEFAULT 0 COMMENT '处理状态：0未处理，1已处理',
    handle_user VARCHAR(50) COMMENT '处理人',
    handle_time DATETIME COMMENT '处理时间',
    handle_remark VARCHAR(500) COMMENT '处理说明',
    CONSTRAINT fk_warning_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    CONSTRAINT fk_warning_point FOREIGN KEY (point_id) REFERENCES monitor_point(id) ON DELETE SET NULL,
    CONSTRAINT fk_warning_product FOREIGN KEY (product_id) REFERENCES insar_product(id) ON DELETE SET NULL,
    INDEX idx_project_id (project_id),
    INDEX idx_point_id (point_id),
    INDEX idx_warning_level (warning_level),
    INDEX idx_warning_time (warning_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='形变预警记录表';

CREATE TABLE import_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '导入记录ID',
    project_id BIGINT NOT NULL COMMENT '项目ID',
    file_name VARCHAR(255) NOT NULL COMMENT '文件名称',
    file_type VARCHAR(50) COMMENT '文件类型：GEOTIFF、DEM、CSV',
    file_path VARCHAR(255) COMMENT '文件路径',
    import_status VARCHAR(30) COMMENT '导入状态：SUCCESS、FAILED、PARTIAL_SUCCESS、PROCESSING',
    total_count INT COMMENT '总记录数',
    success_count INT COMMENT '成功记录数',
    fail_count INT COMMENT '失败记录数',
    error_message TEXT COMMENT '错误信息',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '导入时间',
    CONSTRAINT fk_import_project FOREIGN KEY (project_id) REFERENCES insar_project(id) ON DELETE CASCADE,
    INDEX idx_project_id (project_id),
    INDEX idx_file_type (file_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据导入记录表';

INSERT INTO sys_user(username, password, real_name, role, menu_permissions, phone, email)
VALUES
('admin', 'pbkdf2$120000$roIp2Ac8lFv/ZhGKtBQ2PA==$X6dzuurY1rObEuJ03gmG91TIcbbqKCZOMep7N/F1Pog=', '超级管理员', 'SUPERADMIN', '/dashboard,/projects,/products,/dem,/profile-analysis,/points,/warnings,/users', '13800000000', 'admin@insar.local'),
('manager', 'pbkdf2$120000$roIp2Ac8lFv/ZhGKtBQ2PA==$X6dzuurY1rObEuJ03gmG91TIcbbqKCZOMep7N/F1Pog=', '项目管理员', 'ADMIN', '/dashboard,/projects,/products,/dem,/points,/warnings', '13800000001', 'manager@insar.local'),
('viewer', 'pbkdf2$120000$roIp2Ac8lFv/ZhGKtBQ2PA==$X6dzuurY1rObEuJ03gmG91TIcbbqKCZOMep7N/F1Pog=', '大屏用户', 'USER', '/dashboard,/points,/warnings', NULL, 'viewer@insar.local');

INSERT INTO insar_project(project_name, project_code, project_type, location, center_lon, center_lat, min_lon, max_lon, min_lat, max_lat, monitor_start, monitor_end, data_source, project_photo, description)
VALUES
('三峡库区滑坡InSAR形变监测项目', 'SXKQ-INSAR-2026', '滑坡/库岸形变监测', '湖北省宜昌市三峡库区', 110.52000000, 30.78000000, 110.08000000, 110.98000000, 30.42000000, 31.12000000, '2025-03-01', '2025-12-01', 'Sentinel-1A 升轨', NULL, '用于滑坡区域形变速率、累计形变量、风险等级和预警记录展示的示例项目。');

INSERT INTO insar_product(project_id, product_name, product_type, satellite, orbit_direction, observation_start, observation_end, acquisition_date, coordinate_system, resolution, unit, min_value, max_value, mean_value, min_lon, max_lon, min_lat, max_lat, tif_path, tile_path, color_table, description)
VALUES
(1, '2025年度平均形变速率图', 'VELOCITY', 'Sentinel-1', 'ASCENDING', '2025-01-01', '2025-12-31', '2025-12-31', 'WGS84 / EPSG:4326', '10m', 'mm/year', -72.4000, 24.8000, -11.6000, 110.08000000, 110.98000000, 30.42000000, 31.12000000, '/uploads/demo/velocity_2025.tif', '/tiles/insar/1/{z}/{x}/{y}.png', 'red-blue', '示例形变速率产品元数据。'),
(1, '2025年度累计形变量图', 'CUMULATIVE', 'Sentinel-1', 'ASCENDING', '2025-01-01', '2025-12-31', '2025-12-31', 'WGS84 / EPSG:4326', '10m', 'mm', -118.5000, 34.2000, -19.3000, 110.08000000, 110.98000000, 30.42000000, 31.12000000, '/uploads/demo/cumulative_2025.tif', '/tiles/insar/2/{z}/{x}/{y}.png', 'red-blue', '示例累计形变量产品元数据。');

INSERT INTO dem_data(project_id, dem_name, coordinate_system, resolution, min_elevation, max_elevation, mean_elevation, min_lon, max_lon, min_lat, max_lat, dem_path, hillshade_path, tile_path)
VALUES
(1, '三峡库区DEM地形数据', 'WGS84 / EPSG:4326', '30m', 86.2000, 1386.4000, 512.8000, 110.08000000, 110.98000000, 30.42000000, 31.12000000, '/uploads/demo/dem_project_area.tif', '/uploads/demo/dem_hillshade.tif', '/tiles/dem/1/{z}/{x}/{y}.png');

INSERT INTO monitor_point(project_id, point_code, point_name, lon, lat, elevation, point_type, risk_level, latest_deformation, latest_velocity, latest_obs_date, remark)
VALUES
(1, 'P001', '库岸监测点1', 110.42135600, 30.74261100, 245.600, 'SLOPE', 'ATTENTION', -24.6000, -18.9000, '2025-12-01', '持续缓慢沉降'),
(1, 'P002', '库岸监测点2', 110.45897200, 30.76631900, 251.300, 'SLOPE', 'NORMAL', 5.2000, 6.8000, '2025-12-01', '轻微抬升'),
(1, 'P003', '滑坡后缘点', 110.50642100, 30.80124500, 318.900, 'SLOPE', 'WARNING', -56.7000, -38.6000, '2025-12-01', '需现场复核'),
(1, 'P004', '高陡边坡点', 110.55283800, 30.82471500, 402.700, 'SLOPE', 'DANGER', -92.4000, -64.2000, '2025-12-01', '危险点，建议重点巡查'),
(1, 'P005', '移民安置区点', 110.60311800, 30.78125400, 198.400, 'BUILDING', 'NORMAL', -7.4000, -8.1000, '2025-12-01', '正常波动'),
(1, 'P006', '道路边坡点', 110.63855200, 30.75509600, 286.100, 'ROAD', 'ATTENTION', -31.5000, -24.7000, '2025-12-01', '形变有所增强'),
(1, 'P007', '支沟口监测点', 110.69821300, 30.83800200, 356.200, 'SLOPE', 'WARNING', -62.8000, -42.3000, '2025-12-01', '连续沉降'),
(1, 'P008', '库岸监测点8', 110.72410900, 30.70432100, 222.900, 'SLOPE', 'NORMAL', 2.9000, 4.5000, '2025-12-01', '稳定');

INSERT INTO deformation_timeseries(project_id, point_id, point_code, obs_date, los_deformation, vertical_deformation, cumulative_deformation, velocity, coherence)
VALUES
(1, 1, 'P001', '2025-03-01', -6.3000, -5.0000, -6.3000, -13.1000, 0.8600),
(1, 1, 'P001', '2025-06-01', -12.8000, -10.1000, -12.8000, -16.4000, 0.8700),
(1, 1, 'P001', '2025-09-01', -19.7000, -15.9000, -19.7000, -18.2000, 0.8500),
(1, 1, 'P001', '2025-12-01', -24.6000, -19.5000, -24.6000, -18.9000, 0.8400),
(1, 2, 'P002', '2025-03-01', 1.2000, 0.9000, 1.2000, 4.1000, 0.8800),
(1, 2, 'P002', '2025-06-01', 2.3000, 1.8000, 2.3000, 5.2000, 0.8900),
(1, 2, 'P002', '2025-09-01', 3.9000, 3.1000, 3.9000, 6.1000, 0.8800),
(1, 2, 'P002', '2025-12-01', 5.2000, 4.2000, 5.2000, 6.8000, 0.8700),
(1, 3, 'P003', '2025-03-01', -11.9000, -9.7000, -11.9000, -21.5000, 0.8400),
(1, 3, 'P003', '2025-06-01', -25.3000, -20.6000, -25.3000, -29.8000, 0.8200),
(1, 3, 'P003', '2025-09-01', -41.2000, -33.7000, -41.2000, -35.4000, 0.8000),
(1, 3, 'P003', '2025-12-01', -56.7000, -46.8000, -56.7000, -38.6000, 0.7800),
(1, 4, 'P004', '2025-03-01', -18.5000, -15.3000, -18.5000, -31.7000, 0.8300),
(1, 4, 'P004', '2025-06-01', -39.4000, -32.1000, -39.4000, -45.6000, 0.8000),
(1, 4, 'P004', '2025-09-01', -66.9000, -54.8000, -66.9000, -58.7000, 0.7600),
(1, 4, 'P004', '2025-12-01', -92.4000, -75.9000, -92.4000, -64.2000, 0.7300),
(1, 5, 'P005', '2025-03-01', -1.8000, -1.4000, -1.8000, -5.2000, 0.8900),
(1, 5, 'P005', '2025-06-01', -3.6000, -2.8000, -3.6000, -6.5000, 0.9000),
(1, 5, 'P005', '2025-09-01', -5.4000, -4.2000, -5.4000, -7.5000, 0.8900),
(1, 5, 'P005', '2025-12-01', -7.4000, -5.9000, -7.4000, -8.1000, 0.8800),
(1, 6, 'P006', '2025-03-01', -7.5000, -6.1000, -7.5000, -14.2000, 0.8500),
(1, 6, 'P006', '2025-06-01', -16.8000, -13.7000, -16.8000, -19.6000, 0.8300),
(1, 6, 'P006', '2025-09-01', -24.1000, -19.8000, -24.1000, -22.4000, 0.8200),
(1, 6, 'P006', '2025-12-01', -31.5000, -25.7000, -31.5000, -24.7000, 0.8100),
(1, 7, 'P007', '2025-03-01', -13.7000, -11.0000, -13.7000, -25.5000, 0.8400),
(1, 7, 'P007', '2025-06-01', -29.4000, -23.9000, -29.4000, -32.2000, 0.8200),
(1, 7, 'P007', '2025-09-01', -46.9000, -38.5000, -46.9000, -39.1000, 0.7900),
(1, 7, 'P007', '2025-12-01', -62.8000, -51.6000, -62.8000, -42.3000, 0.7700),
(1, 8, 'P008', '2025-03-01', 0.8000, 0.6000, 0.8000, 2.9000, 0.8900),
(1, 8, 'P008', '2025-06-01', 1.4000, 1.1000, 1.4000, 3.2000, 0.9000),
(1, 8, 'P008', '2025-09-01', 2.1000, 1.7000, 2.1000, 4.0000, 0.8900),
(1, 8, 'P008', '2025-12-01', 2.9000, 2.3000, 2.9000, 4.5000, 0.8800);

INSERT INTO warning_rule(project_id, rule_name, rule_type, normal_threshold, attention_threshold, warning_threshold, danger_threshold)
VALUES
(1, '形变速率阈值规则', 'VELOCITY', 10.0000, 30.0000, 50.0000, 50.0000),
(1, '累计形变量阈值规则', 'CUMULATIVE', 20.0000, 50.0000, 80.0000, 80.0000);

INSERT INTO warning_record(project_id, point_id, point_code, warning_level, warning_type, warning_value, warning_content, warning_time)
VALUES
(1, 3, 'P003', 'WARNING', 'VELOCITY', -38.6000, '点位 P003 形变速率 -38.6 mm/year，达到预警等级。', '2025-12-01 10:15:00'),
(1, 4, 'P004', 'DANGER', 'VELOCITY', -64.2000, '点位 P004 形变速率 -64.2 mm/year，达到危险等级。', '2025-12-01 10:18:00'),
(1, 7, 'P007', 'WARNING', 'VELOCITY', -42.3000, '点位 P007 连续沉降，达到预警等级。', '2025-12-01 10:22:00');

INSERT INTO import_record(project_id, file_name, file_type, file_path, import_status, total_count, success_count, fail_count)
VALUES
(1, 'demo_points_2025.csv', 'CSV', '/uploads/demo/demo_points_2025.csv', 'SUCCESS', 32, 32, 0);
