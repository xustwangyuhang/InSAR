package com.insar.monitor.service;

import com.insar.monitor.common.BusinessException;
import com.insar.monitor.security.CurrentUser;
import com.insar.monitor.util.RiskLevel;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class InsarService {
    private final JdbcTemplate jdbcTemplate;
    private final FileStorageService fileStorageService;

    public InsarService(JdbcTemplate jdbcTemplate, FileStorageService fileStorageService) {
        this.jdbcTemplate = jdbcTemplate;
        this.fileStorageService = fileStorageService;
    }

    public List<Map<String, Object>> listProjects() {
        return jdbcTemplate.queryForList("""
            SELECT id, project_name, project_code, location, center_lon, center_lat, min_lon, max_lon, min_lat, max_lat,
                   project_type, monitor_start, monitor_end, data_source, project_photo,
                   description, status, create_time, update_time
            FROM insar_project
            ORDER BY create_time DESC
            """);
    }

    public Map<String, Object> getProject(long id) {
        return one("SELECT * FROM insar_project WHERE id = ?", id);
    }

    @Transactional
    public Map<String, Object> createProject(Map<String, Object> body) {
        String name = requiredText(body, "project_name", "projectName");
        String code = requiredText(body, "project_code", "projectCode");
        Long id = insert("""
            INSERT INTO insar_project(project_name, project_code, project_type, location, center_lon, center_lat,
                min_lon, max_lon, min_lat, max_lat, monitor_start, monitor_end, data_source, project_photo,
                description, status)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, COALESCE(?, 1))
            """,
            name, code, text(body, "project_type", "projectType"), text(body, "location"),
            decimal(body, "center_lon", "centerLon"), decimal(body, "center_lat", "centerLat"),
            decimal(body, "min_lon", "minLon"), decimal(body, "max_lon", "maxLon"),
            decimal(body, "min_lat", "minLat"), decimal(body, "max_lat", "maxLat"),
            date(body, "monitor_start", "monitorStart"), date(body, "monitor_end", "monitorEnd"),
            text(body, "data_source", "dataSource"), text(body, "project_photo", "projectPhoto"),
            text(body, "description"), integer(body, "status")
        );
        return getProject(id);
    }

    @Transactional
    public Map<String, Object> updateProject(long id, Map<String, Object> body) {
        jdbcTemplate.update("""
            UPDATE insar_project
            SET project_name = ?, project_code = ?, project_type = ?, location = ?, center_lon = ?, center_lat = ?,
                min_lon = ?, max_lon = ?, min_lat = ?, max_lat = ?, monitor_start = ?, monitor_end = ?,
                data_source = ?, project_photo = COALESCE(?, project_photo), description = ?, status = COALESCE(?, status)
            WHERE id = ?
            """,
            requiredText(body, "project_name", "projectName"),
            requiredText(body, "project_code", "projectCode"),
            text(body, "project_type", "projectType"),
            text(body, "location"),
            decimal(body, "center_lon", "centerLon"),
            decimal(body, "center_lat", "centerLat"),
            decimal(body, "min_lon", "minLon"),
            decimal(body, "max_lon", "maxLon"),
            decimal(body, "min_lat", "minLat"),
            decimal(body, "max_lat", "maxLat"),
            date(body, "monitor_start", "monitorStart"),
            date(body, "monitor_end", "monitorEnd"),
            text(body, "data_source", "dataSource"),
            text(body, "project_photo", "projectPhoto"),
            text(body, "description"),
            integer(body, "status"),
            id
        );
        return getProject(id);
    }

    @Transactional
    public Map<String, Object> uploadProjectPhoto(long id, MultipartFile file) {
        getProject(id);
        FileStorageService.StoredFile stored = fileStorageService.store("project-photo", file);
        jdbcTemplate.update("UPDATE insar_project SET project_photo = ? WHERE id = ?", stored.publicPath(), id);
        return getProject(id);
    }

    @Transactional
    public void deleteProject(long id) {
        jdbcTemplate.update("DELETE FROM insar_project WHERE id = ?", id);
    }

    public List<Map<String, Object>> listProducts(Long projectId) {
        if (projectId == null) {
            return jdbcTemplate.queryForList("SELECT * FROM insar_product ORDER BY create_time DESC");
        }
        return jdbcTemplate.queryForList("SELECT * FROM insar_product WHERE project_id = ? ORDER BY create_time DESC", projectId);
    }

    public Map<String, Object> getProduct(long id) {
        return one("SELECT * FROM insar_product WHERE id = ?", id);
    }

    public Map<String, Object> latestProduct(Long projectId, String type) {
        return one("""
            SELECT * FROM insar_product
            WHERE project_id = ? AND product_type = ?
            ORDER BY COALESCE(observation_end, acquisition_date, DATE(create_time)) DESC, id DESC
            LIMIT 1
            """, projectId, type);
    }

    @Transactional
    public Map<String, Object> uploadProduct(MultipartFile file, Map<String, Object> fields) {
        Long projectId = requiredLong(fields, "project_id", "projectId");
        FileStorageService.StoredFile stored = fileStorageService.store("geotiff", file);
        String productName = text(fields, "product_name", "productName");
        if (productName == null) {
            productName = stored.originalName();
        }
        Long id = insert("""
            INSERT INTO insar_product(project_id, product_name, product_type, satellite, orbit_direction,
                observation_start, observation_end, acquisition_date, coordinate_system, resolution, unit,
                min_value, max_value, mean_value, min_lon, max_lon, min_lat, max_lat, tif_path, tile_path,
                color_table, description)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            projectId, productName, textOrDefault(fields, "VELOCITY", "product_type", "productType"),
            text(fields, "satellite"), text(fields, "orbit_direction", "orbitDirection"),
            date(fields, "observation_start", "observationStart"),
            date(fields, "observation_end", "observationEnd"),
            date(fields, "acquisition_date", "acquisitionDate"),
            text(fields, "coordinate_system", "coordinateSystem"),
            text(fields, "resolution"),
            textOrDefault(fields, "mm", "unit"),
            decimal(fields, "min_value", "minValue"),
            decimal(fields, "max_value", "maxValue"),
            decimal(fields, "mean_value", "meanValue"),
            decimal(fields, "min_lon", "minLon"),
            decimal(fields, "max_lon", "maxLon"),
            decimal(fields, "min_lat", "minLat"),
            decimal(fields, "max_lat", "maxLat"),
            stored.publicPath(),
            text(fields, "tile_path", "tilePath"),
            textOrDefault(fields, "red-blue", "color_table", "colorTable"),
            text(fields, "description")
        );
        return getProduct(id);
    }

    @Transactional
    public void deleteProduct(long id) {
        jdbcTemplate.update("DELETE FROM insar_product WHERE id = ?", id);
    }

    @Transactional
    public Map<String, Object> markProductTiles(long id) {
        String path = "/tiles/insar/" + id + "/{z}/{x}/{y}.png";
        jdbcTemplate.update("UPDATE insar_product SET tile_path = ? WHERE id = ?", path, id);
        Map<String, Object> result = getProduct(id);
        result.put("message", "已登记切片访问路径；如需真实切片，请在部署环境安装 GDAL 并生成对应 XYZ 目录。");
        return result;
    }

    public List<Map<String, Object>> listDem(Long projectId) {
        if (projectId == null) {
            return jdbcTemplate.queryForList("SELECT * FROM dem_data ORDER BY create_time DESC");
        }
        return jdbcTemplate.queryForList("SELECT * FROM dem_data WHERE project_id = ? ORDER BY create_time DESC", projectId);
    }

    public Map<String, Object> getDem(long id) {
        return one("SELECT * FROM dem_data WHERE id = ?", id);
    }

    @Transactional
    public Map<String, Object> uploadDem(MultipartFile file, Map<String, Object> fields) {
        Long projectId = requiredLong(fields, "project_id", "projectId");
        FileStorageService.StoredFile stored = fileStorageService.store("dem", file);
        String demName = text(fields, "dem_name", "demName");
        if (demName == null) {
            demName = stored.originalName();
        }
        Long id = insert("""
            INSERT INTO dem_data(project_id, dem_name, coordinate_system, resolution, min_elevation,
                max_elevation, mean_elevation, min_lon, max_lon, min_lat, max_lat, dem_path,
                hillshade_path, tile_path)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """,
            projectId, demName,
            text(fields, "coordinate_system", "coordinateSystem"),
            text(fields, "resolution"),
            decimal(fields, "min_elevation", "minElevation"),
            decimal(fields, "max_elevation", "maxElevation"),
            decimal(fields, "mean_elevation", "meanElevation"),
            decimal(fields, "min_lon", "minLon"),
            decimal(fields, "max_lon", "maxLon"),
            decimal(fields, "min_lat", "minLat"),
            decimal(fields, "max_lat", "maxLat"),
            stored.publicPath(),
            text(fields, "hillshade_path", "hillshadePath"),
            text(fields, "tile_path", "tilePath")
        );
        return getDem(id);
    }

    @Transactional
    public void deleteDem(long id) {
        jdbcTemplate.update("DELETE FROM dem_data WHERE id = ?", id);
    }

    @Transactional
    public Map<String, Object> markDemTiles(long id) {
        String path = "/tiles/dem/" + id + "/{z}/{x}/{y}.png";
        jdbcTemplate.update("UPDATE dem_data SET tile_path = ? WHERE id = ?", path, id);
        Map<String, Object> result = getDem(id);
        result.put("message", "已登记 DEM 切片访问路径；真实切片目录需由 GDAL 预处理任务生成。");
        return result;
    }

    public List<Map<String, Object>> listPoints(Long projectId, String riskLevel, String keyword) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM monitor_point WHERE 1 = 1");
        if (projectId != null) {
            sql.append(" AND project_id = ?");
            params.add(projectId);
        }
        if (riskLevel != null && !riskLevel.isBlank()) {
            sql.append(" AND risk_level = ?");
            params.add(riskLevel);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (point_code LIKE ? OR point_name LIKE ?)");
            params.add("%" + keyword.trim() + "%");
            params.add("%" + keyword.trim() + "%");
        }
        sql.append(" ORDER BY FIELD(risk_level, 'DANGER', 'WARNING', 'ATTENTION', 'NORMAL'), latest_obs_date DESC, id DESC LIMIT 1000");
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getPoint(long id) {
        return one("SELECT * FROM monitor_point WHERE id = ?", id);
    }

    public Map<String, Object> getPointTimeseries(long id) {
        Map<String, Object> point = getPoint(id);
        List<Map<String, Object>> series = jdbcTemplate.queryForList("""
            SELECT obs_date AS date, los_deformation AS los, vertical_deformation AS vertical,
                   cumulative_deformation AS cumulative, velocity, coherence
            FROM deformation_timeseries
            WHERE point_id = ?
            ORDER BY obs_date
            """, id);
        Map<String, Object> result = new LinkedHashMap<>(point);
        result.put("series", series);
        return result;
    }

    @Transactional
    public Map<String, Object> updatePoint(long id, Map<String, Object> body) {
        jdbcTemplate.update("""
            UPDATE monitor_point
            SET point_name = ?, lon = ?, lat = ?, elevation = ?, point_type = ?, risk_level = ?,
                remark = ?, status = COALESCE(?, status)
            WHERE id = ?
            """,
            text(body, "point_name", "pointName"),
            decimal(body, "lon"),
            decimal(body, "lat"),
            decimal(body, "elevation"),
            text(body, "point_type", "pointType"),
            textOrDefault(body, "NORMAL", "risk_level", "riskLevel"),
            text(body, "remark"),
            integer(body, "status"),
            id
        );
        return getPoint(id);
    }

    @Transactional
    public void deletePoint(long id) {
        jdbcTemplate.update("DELETE FROM monitor_point WHERE id = ?", id);
    }

    public List<Map<String, Object>> listWarnings(Long projectId, String level, Integer limit) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT * FROM warning_record WHERE 1 = 1");
        if (projectId != null) {
            sql.append(" AND project_id = ?");
            params.add(projectId);
        }
        if (level != null && !level.isBlank()) {
            sql.append(" AND warning_level = ?");
            params.add(level);
        }
        sql.append(" ORDER BY warning_time DESC LIMIT ?");
        params.add(limit == null ? 100 : Math.min(limit, 500));
        return jdbcTemplate.queryForList(sql.toString(), params.toArray());
    }

    @Transactional
    public Map<String, Object> handleWarning(long id, Map<String, Object> body, CurrentUser user) {
        jdbcTemplate.update("""
            UPDATE warning_record
            SET handle_status = 1, handle_user = ?, handle_time = NOW(), handle_remark = ?
            WHERE id = ?
            """, user.username(), text(body, "handle_remark", "handleRemark"), id);
        return one("SELECT * FROM warning_record WHERE id = ?", id);
    }

    public List<Map<String, Object>> listImportRecords(Long projectId) {
        if (projectId == null) {
            return jdbcTemplate.queryForList("SELECT * FROM import_record ORDER BY create_time DESC LIMIT 200");
        }
        return jdbcTemplate.queryForList("SELECT * FROM import_record WHERE project_id = ? ORDER BY create_time DESC LIMIT 200", projectId);
    }

    @Transactional
    public Map<String, Object> importPointsCsv(Long projectId, MultipartFile file) {
        if (projectId == null) {
            throw new BusinessException("projectId 不能为空");
        }
        FileStorageService.StoredFile stored = fileStorageService.store("csv", file);
        int total = 0;
        int success = 0;
        int fail = 0;
        StringBuilder errors = new StringBuilder();
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                 .setHeader()
                 .setSkipHeaderRecord(true)
                 .setTrim(true)
                 .build()
                 .parse(reader)) {
            for (CSVRecord record : parser) {
                total++;
                try {
                    importRecord(projectId, record);
                    success++;
                } catch (Exception ex) {
                    fail++;
                    if (errors.length() < 2000) {
                        errors.append("第 ").append(total).append(" 行：").append(ex.getMessage()).append("; ");
                    }
                }
            }
        } catch (Exception ex) {
            fail = Math.max(fail, 1);
            errors.append(ex.getMessage());
        }
        String status = fail == 0 ? "SUCCESS" : (success == 0 ? "FAILED" : "PARTIAL_SUCCESS");
        Long importId = insert("""
            INSERT INTO import_record(project_id, file_name, file_type, file_path, import_status,
                total_count, success_count, fail_count, error_message)
            VALUES (?, ?, 'CSV', ?, ?, ?, ?, ?, ?)
            """, projectId, stored.originalName(), stored.publicPath(), status, total, success, fail,
            errors.isEmpty() ? null : errors.toString());
        return one("SELECT * FROM import_record WHERE id = ?", importId);
    }

    public Map<String, Object> dashboardOverview(Long projectId) {
        Long id = projectId == null ? firstProjectId() : projectId;
        Map<String, Object> result = jdbcTemplate.queryForMap("""
            SELECT p.id AS project_id, p.project_name,
                   (SELECT COUNT(*) FROM monitor_point WHERE project_id = p.id) AS point_count,
                   (SELECT COUNT(*) FROM insar_product WHERE project_id = p.id) AS product_count,
                   (SELECT COUNT(*) FROM dem_data WHERE project_id = p.id) AS dem_count,
                   (SELECT MIN(latest_deformation) FROM monitor_point WHERE project_id = p.id) AS max_settlement,
                   (SELECT MAX(latest_deformation) FROM monitor_point WHERE project_id = p.id) AS max_uplift,
                   (SELECT ROUND(AVG(latest_velocity), 2) FROM monitor_point WHERE project_id = p.id) AS avg_velocity,
                   (SELECT COUNT(*) FROM warning_record WHERE project_id = p.id AND handle_status = 0) AS warning_count,
                   (SELECT COUNT(*) FROM monitor_point WHERE project_id = p.id AND risk_level = 'DANGER') AS danger_count
            FROM insar_project p
            WHERE p.id = ?
            """, id);
        return result;
    }

    public List<Map<String, Object>> dashboardRiskCount(Long projectId) {
        Long id = projectId == null ? firstProjectId() : projectId;
        return jdbcTemplate.queryForList("""
            SELECT risk_level, COUNT(*) AS count
            FROM monitor_point
            WHERE project_id = ?
            GROUP BY risk_level
            ORDER BY FIELD(risk_level, 'NORMAL', 'ATTENTION', 'WARNING', 'DANGER')
            """, id);
    }

    public List<Map<String, Object>> dashboardTopDeformation(Long projectId, Integer limit) {
        Long id = projectId == null ? firstProjectId() : projectId;
        return jdbcTemplate.queryForList("""
            SELECT id, point_code, point_name, latest_deformation, latest_velocity, risk_level
            FROM monitor_point
            WHERE project_id = ?
            ORDER BY GREATEST(ABS(COALESCE(latest_deformation, 0)), ABS(COALESCE(latest_velocity, 0))) DESC
            LIMIT ?
            """, id, limit == null ? 10 : Math.min(limit, 50));
    }

    public List<Map<String, Object>> dashboardTrend(Long projectId) {
        Long id = projectId == null ? firstProjectId() : projectId;
        return jdbcTemplate.queryForList("""
            SELECT obs_date, ROUND(AVG(cumulative_deformation), 2) AS avg_cumulative,
                   ROUND(AVG(velocity), 2) AS avg_velocity
            FROM deformation_timeseries
            WHERE project_id = ?
            GROUP BY obs_date
            ORDER BY obs_date
            """, id);
    }

    private void importRecord(Long projectId, CSVRecord record) {
        String pointCode = requiredCsv(record, "point_code");
        BigDecimal lon = requiredDecimal(record, "lon");
        BigDecimal lat = requiredDecimal(record, "lat");
        LocalDate obsDate = requiredDate(record, "obs_date");
        String pointName = csv(record, "point_name");
        BigDecimal elevation = decimal(csv(record, "elevation"));
        BigDecimal los = firstDecimal(record, "los_deformation", "deformation");
        BigDecimal vertical = decimal(csv(record, "vertical_deformation"));
        BigDecimal cumulative = firstDecimal(record, "cumulative_deformation", "deformation", "los_deformation");
        BigDecimal velocity = decimal(csv(record, "velocity"));
        BigDecimal coherence = decimal(csv(record, "coherence"));
        Long pointId = findOrCreatePoint(projectId, pointCode, pointName, lon, lat, elevation);
        jdbcTemplate.update("""
            INSERT INTO deformation_timeseries(project_id, point_id, point_code, obs_date, los_deformation,
                vertical_deformation, cumulative_deformation, velocity, coherence)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON DUPLICATE KEY UPDATE
                los_deformation = VALUES(los_deformation),
                vertical_deformation = VALUES(vertical_deformation),
                cumulative_deformation = VALUES(cumulative_deformation),
                velocity = VALUES(velocity),
                coherence = VALUES(coherence)
            """, projectId, pointId, pointCode, Date.valueOf(obsDate), los, vertical, cumulative, velocity, coherence);
        String riskLevel = RiskLevel.fromVelocity(velocity);
        jdbcTemplate.update("""
            UPDATE monitor_point
            SET point_name = COALESCE(?, point_name), lon = ?, lat = ?, elevation = COALESCE(?, elevation),
                latest_deformation = ?, latest_velocity = ?, latest_obs_date = ?, risk_level = ?
            WHERE id = ? AND (latest_obs_date IS NULL OR latest_obs_date <= ?)
            """, pointName, lon, lat, elevation, cumulative, velocity, Date.valueOf(obsDate), riskLevel,
            pointId, Date.valueOf(obsDate));
        if ("WARNING".equals(riskLevel) || "DANGER".equals(riskLevel)) {
            jdbcTemplate.update("""
                INSERT INTO warning_record(project_id, point_id, point_code, warning_level, warning_type,
                    warning_value, warning_content)
                VALUES (?, ?, ?, ?, 'VELOCITY', ?, ?)
                """, projectId, pointId, pointCode, riskLevel, velocity,
                "点位 " + pointCode + " 形变速率 " + velocity + " mm/year，达到 " + riskLevel + " 等级");
        }
    }

    private Long findOrCreatePoint(Long projectId, String pointCode, String pointName, BigDecimal lon, BigDecimal lat, BigDecimal elevation) {
        try {
            return jdbcTemplate.queryForObject(
                "SELECT id FROM monitor_point WHERE project_id = ? AND point_code = ?",
                Long.class,
                projectId,
                pointCode
            );
        } catch (EmptyResultDataAccessException ex) {
            return insert("""
                INSERT INTO monitor_point(project_id, point_code, point_name, lon, lat, elevation, risk_level)
                VALUES (?, ?, ?, ?, ?, ?, 'NORMAL')
                """, projectId, pointCode, pointName, lon, lat, elevation);
        }
    }

    private Long firstProjectId() {
        try {
            return jdbcTemplate.queryForObject("SELECT id FROM insar_project ORDER BY id LIMIT 1", Long.class);
        } catch (EmptyResultDataAccessException ex) {
            throw new BusinessException("没有可用项目，请先创建项目");
        }
    }

    private Map<String, Object> one(String sql, Object... args) {
        try {
            return jdbcTemplate.queryForMap(sql, args);
        } catch (EmptyResultDataAccessException ex) {
            throw new BusinessException(404, "数据不存在");
        }
    }

    private Long insert(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new BusinessException(500, "新增记录失败");
        }
        return key.longValue();
    }

    private String requiredText(Map<String, Object> body, String... keys) {
        String value = text(body, keys);
        if (value == null) {
            throw new BusinessException(String.join("/", keys) + " 不能为空");
        }
        return value;
    }

    private Long requiredLong(Map<String, Object> body, String... keys) {
        Long value = number(body, keys);
        if (value == null) {
            throw new BusinessException(String.join("/", keys) + " 不能为空");
        }
        return value;
    }

    private String text(Map<String, Object> body, String... keys) {
        if (body == null) {
            return null;
        }
        for (String key : keys) {
            Object value = body.get(key);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value).trim();
            }
        }
        return null;
    }

    private String textOrDefault(Map<String, Object> body, String fallback, String... keys) {
        String value = text(body, keys);
        return value == null ? fallback : value;
    }

    private Long number(Map<String, Object> body, String... keys) {
        Object value = value(body, keys);
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private Integer integer(Map<String, Object> body, String... keys) {
        Object value = value(body, keys);
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private BigDecimal decimal(Map<String, Object> body, String... keys) {
        return decimalObject(value(body, keys));
    }

    private LocalDate date(Map<String, Object> body, String... keys) {
        Object value = value(body, keys);
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return LocalDate.parse(String.valueOf(value));
    }

    private Object value(Map<String, Object> body, String... keys) {
        if (body == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    private String requiredCsv(CSVRecord record, String name) {
        String value = csv(record, name);
        if (value == null) {
            throw new BusinessException(name + " 不能为空");
        }
        return value;
    }

    private BigDecimal requiredDecimal(CSVRecord record, String name) {
        BigDecimal value = decimal(csv(record, name));
        if (value == null) {
            throw new BusinessException(name + " 不能为空");
        }
        return value;
    }

    private LocalDate requiredDate(CSVRecord record, String name) {
        String value = requiredCsv(record, name);
        return LocalDate.parse(value);
    }

    private String csv(CSVRecord record, String name) {
        if (record.isMapped(name)) {
            String value = record.get(name);
            return value == null || value.isBlank() ? null : value.trim();
        }
        String bomName = "\uFEFF" + name;
        if (record.isMapped(bomName)) {
            String value = record.get(bomName);
            return value == null || value.isBlank() ? null : value.trim();
        }
        return null;
    }

    private BigDecimal firstDecimal(CSVRecord record, String... names) {
        for (String name : names) {
            BigDecimal value = decimal(csv(record, name));
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private BigDecimal decimal(String value) {
        return decimalObject(value);
    }

    private BigDecimal decimalObject(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue());
        }
        return new BigDecimal(String.valueOf(value).trim());
    }
}
