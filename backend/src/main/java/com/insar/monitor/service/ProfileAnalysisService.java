package com.insar.monitor.service;

import com.insar.monitor.common.BusinessException;
import com.insar.monitor.config.StorageProperties;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.Raster;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ProfileAnalysisService {
    private static final int DEFAULT_SAMPLE_COUNT = 300;
    private static final int DEFAULT_POINT_WINDOW_SIZE = 3;
    private static final int PRODUCT_KIND = 1;
    private static final int DEM_KIND = 2;
    private static final Pattern FULL_DATE_PATTERN = Pattern.compile("(?:^|\\D)((?:19|20)\\d{2})[-_年.]?(\\d{2})[-_月.]?(\\d{2})(?:日)?(?!\\d)");
    private static final Pattern SHORT_DATE_PATTERN = Pattern.compile("(?:^|\\D)(\\d{2})(\\d{2})(\\d{2})(?!\\d)");

    private final JdbcTemplate jdbcTemplate;
    private final StorageProperties storageProperties;
    private final Map<String, GeoTiffRaster> rasterCache = new ConcurrentHashMap<>();

    public ProfileAnalysisService(JdbcTemplate jdbcTemplate, StorageProperties storageProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.storageProperties = storageProperties;
    }

    public Map<String, Object> sampleProfile(Map<String, Object> body) {
        List<Coordinate> line = parseLine(body.get("line"));
        int sampleCount = clamp(intValue(body.get("sampleCount"), DEFAULT_SAMPLE_COUNT), 2, 1000);
        List<Long> productIds = longValues(body.get("productIds"));
        List<Long> demIds = longValues(body.get("demIds"));
        Long productId = longValue(body.get("productId"));
        Long demId = longValue(body.get("demId"));
        if (productId != null && !productIds.contains(productId)) {
            productIds.add(productId);
        }
        if (demId != null && !demIds.contains(demId)) {
            demIds.add(demId);
        }
        if (productIds.isEmpty() && demIds.isEmpty()) {
            throw new BusinessException("productIds/demIds 至少需要一个");
        }

        List<SampleRaster> productRasters = productIds.stream().map(this::loadProductRaster).toList();
        List<SampleRaster> demRasters = demIds.stream().map(this::loadDemRaster).toList();
        double totalDistance = totalDistance(line);
        if (!Double.isFinite(totalDistance) || totalDistance <= 0) {
            throw new BusinessException("剖面线长度无效");
        }

        List<Map<String, Object>> samples = new ArrayList<>();
        List<Double> deformationValues = new ArrayList<>();
        List<Double> elevationValues = new ArrayList<>();
        for (int index = 0; index < sampleCount; index++) {
            double distance = sampleCount == 1 ? 0 : totalDistance * index / (sampleCount - 1);
            Coordinate coordinate = interpolate(line, distance);
            List<Map<String, Object>> productValues = sampleRasters(productRasters, coordinate);
            List<Map<String, Object>> demValues = sampleRasters(demRasters, coordinate);
            Double deformation = averageLayerValues(productValues);
            Double elevation = averageLayerValues(demValues);
            collectFiniteValues(productValues, deformationValues);
            collectFiniteValues(demValues, elevationValues);

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("index", index);
            row.put("distance", round(distance, 3));
            row.put("lon", coordinate.lon());
            row.put("lat", coordinate.lat());
            row.put("deformation", deformation);
            row.put("elevation", elevation);
            row.put("productValues", productValues);
            row.put("demValues", demValues);
            samples.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalDistance", round(totalDistance, 3));
        result.put("sampleCount", samples.size());
        result.put("productId", productIds.isEmpty() ? null : productIds.getFirst());
        result.put("demId", demIds.isEmpty() ? null : demIds.getFirst());
        result.put("productIds", productIds);
        result.put("demIds", demIds);
        result.put("samples", samples);
        result.put("stats", stats(deformationValues, elevationValues));
        return result;
    }

    public Map<String, Object> samplePointTimeSeries(Map<String, Object> body) {
        double lon = doubleValue(firstValue(body, "lon", "lng", "x"));
        double lat = doubleValue(firstValue(body, "lat", "y"));
        if (!Double.isFinite(lon) || !Double.isFinite(lat)) {
            throw new BusinessException("点选坐标必须是有效经纬度");
        }
        int windowSize = normalizeWindowSize(intValue(body.get("windowSize"), DEFAULT_POINT_WINDOW_SIZE));
        List<Long> productIds = longValues(body.get("productIds"));
        Long productId = longValue(body.get("productId"));
        if (productId != null && !productIds.contains(productId)) {
            productIds.add(productId);
        }
        if (productIds.isEmpty()) {
            throw new BusinessException("productIds 至少需要一个");
        }

        List<Map<String, Object>> series = new ArrayList<>();
        int validCount = 0;
        for (Long id : productIds) {
            Map<String, Object> product = jdbcTemplate.queryForMap(
                "SELECT id, product_name, tif_path, unit FROM insar_product WHERE id = ?",
                id
            );
            String path = stringValue(product.get("tif_path"));
            String label = stringValue(product.get("product_name"));
            String unit = stringValue(product.get("unit"));
            GeoTiffRaster raster = loadRaster(path, label, PRODUCT_KIND);
            Double value = raster.sampleMean(lon, lat, windowSize);
            if (value != null) {
                validCount++;
            }

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("productId", id);
            row.put("product_name", label);
            row.put("productName", label);
            row.put("file_name", fileNameFromPath(path));
            row.put("tif_path", path);
            row.put("unit", unit == null || unit.isBlank() ? "mm" : unit);
            row.put("lon", lon);
            row.put("lat", lat);
            row.put("rasterValue", value);
            row.put("cumulative", value);
            row.put("sampleWindowSize", windowSize);
            row.put("sampleWindowText", windowSize + "×" + windowSize + " 像元均值");
            series.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("lon", lon);
        result.put("lat", lat);
        result.put("windowSize", windowSize);
        result.put("totalCount", series.size());
        result.put("validCount", validCount);
        result.put("productIds", productIds);
        result.put("series", series);
        return result;
    }

    public byte[] exportPointTimeSeriesCsv(MultipartFile file, String productIdsText, int requestedWindowSize) {
        int windowSize = normalizeWindowSize(requestedWindowSize);
        List<Long> productIds = longValuesFromText(productIdsText);
        if (productIds.isEmpty()) {
            throw new BusinessException("productIds 至少需要一个");
        }
        List<CsvPoint> points = parsePointCsv(file);
        if (points.isEmpty()) {
            throw new BusinessException("CSV中没有可用点位");
        }
        List<TimeSeriesRaster> rasters = loadTimeSeriesRasters(productIds);
        if (rasters.isEmpty()) {
            throw new BusinessException("没有可用形变成果TIF");
        }

        StringBuilder csv = new StringBuilder("\uFEFF");
        List<String> header = new ArrayList<>(List.of("point_code", "point_name", "lon", "lat", "valid_count", "total_count", "sample_window"));
        for (TimeSeriesRaster raster : rasters) {
            header.add(raster.timeLabel());
        }
        appendCsvRow(csv, header);

        for (CsvPoint point : points) {
            List<String> row = new ArrayList<>();
            row.add(point.code());
            row.add(point.name());
            row.add(formatCsvNumber(point.lon()));
            row.add(formatCsvNumber(point.lat()));
            List<String> values = new ArrayList<>();
            int validCount = 0;
            for (TimeSeriesRaster raster : rasters) {
                Double value = raster.raster().sampleMean(point.lon(), point.lat(), windowSize);
                if (value != null) {
                    validCount++;
                }
                values.add(formatCsvNumber(value));
            }
            row.add(String.valueOf(validCount));
            row.add(String.valueOf(rasters.size()));
            row.add(windowSize + "x" + windowSize);
            row.addAll(values);
            appendCsvRow(csv, row);
        }
        return csv.toString().getBytes(StandardCharsets.UTF_8);
    }

    private List<TimeSeriesRaster> loadTimeSeriesRasters(List<Long> productIds) {
        List<TimeSeriesRaster> rasters = new ArrayList<>();
        for (Long id : productIds) {
            Map<String, Object> product = jdbcTemplate.queryForMap(
                "SELECT id, product_name, tif_path, unit FROM insar_product WHERE id = ?",
                id
            );
            String path = stringValue(product.get("tif_path"));
            String productName = stringValue(product.get("product_name"));
            String unit = stringValue(product.get("unit"));
            String fileName = fileNameFromPath(path);
            DateInfo dateInfo = firstDateInfo(productName, fileName, path);
            String fallbackLabel = productName == null || productName.isBlank() ? fileName : productName;
            rasters.add(new TimeSeriesRaster(
                id,
                productName,
                fileName,
                unit == null || unit.isBlank() ? "mm" : unit,
                dateInfo == null ? fallbackLabel : dateInfo.shortLabel(),
                dateInfo == null ? Long.MAX_VALUE : dateInfo.sortKey(),
                loadRaster(path, productName, PRODUCT_KIND)
            ));
        }
        rasters.sort((a, b) -> {
            int sortOrder = Long.compare(a.sortKey(), b.sortKey());
            if (sortOrder != 0) {
                return sortOrder;
            }
            int labelOrder = String.valueOf(a.timeLabel()).compareTo(String.valueOf(b.timeLabel()));
            if (labelOrder != 0) {
                return labelOrder;
            }
            return Long.compare(a.id(), b.id());
        });
        return rasters;
    }

    private static List<CsvPoint> parsePointCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("CSV文件不能为空");
        }
        List<CsvPoint> points = new ArrayList<>();
        try (
            Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
            CSVParser parser = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setTrim(true)
                .build()
                .parse(reader)
        ) {
            for (CSVRecord record : parser) {
                String lonText = csvValue(record, "lon", "lng", "longitude", "x", "经度");
                String latText = csvValue(record, "lat", "latitude", "y", "纬度");
                if (isBlank(lonText) && isBlank(latText)) {
                    continue;
                }
                if (isBlank(lonText) || isBlank(latText)) {
                    throw new BusinessException("CSV第" + record.getRecordNumber() + "行缺少经纬度");
                }
                double lon = csvDouble(lonText, record.getRecordNumber(), "经度");
                double lat = csvDouble(latText, record.getRecordNumber(), "纬度");
                if (lon < -180 || lon > 180 || lat < -90 || lat > 90) {
                    throw new BusinessException("CSV第" + record.getRecordNumber() + "行经纬度超出范围");
                }

                String code = csvValue(record, "point_code", "pointCode", "code", "id", "点号");
                String name = csvValue(record, "point_name", "pointName", "name", "点名");
                int pointIndex = points.size() + 1;
                if (isBlank(code)) {
                    code = String.format(Locale.US, "P%03d", pointIndex);
                }
                points.add(new CsvPoint(cleanCsvText(code), cleanCsvText(name), lon, lat));
            }
        } catch (IOException ex) {
            throw new BusinessException(500, "CSV读取失败");
        }
        return points;
    }

    private static String csvValue(CSVRecord record, String... names) {
        Map<String, String> values = record.toMap();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            String header = normalizeCsvHeader(entry.getKey());
            for (String name : names) {
                if (header.equals(normalizeCsvHeader(name))) {
                    String value = cleanCsvText(entry.getValue());
                    if (!value.isBlank()) {
                        return value;
                    }
                }
            }
        }
        return null;
    }

    private static String normalizeCsvHeader(String value) {
        return cleanCsvText(value)
            .toLowerCase(Locale.ROOT)
            .replace("_", "")
            .replace("-", "")
            .replace(" ", "");
    }

    private static String cleanCsvText(String value) {
        return value == null ? "" : value.replace("\uFEFF", "").trim();
    }

    private static double csvDouble(String value, long recordNumber, String fieldName) {
        try {
            return Double.parseDouble(cleanCsvText(value));
        } catch (NumberFormatException ex) {
            throw new BusinessException("CSV第" + recordNumber + "行" + fieldName + "不是有效数字");
        }
    }

    private static List<Long> longValuesFromText(String text) {
        List<Long> values = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return values;
        }
        for (String token : text.split("[,;\\s，；]+")) {
            if (token.isBlank()) {
                continue;
            }
            try {
                Long value = Long.parseLong(token);
                if (!values.contains(value)) {
                    values.add(value);
                }
            } catch (NumberFormatException ex) {
                throw new BusinessException("productIds格式无效");
            }
        }
        return values;
    }

    private static int normalizeWindowSize(int requestedWindowSize) {
        int windowSize = clamp(requestedWindowSize, 1, 9);
        if (windowSize % 2 == 0) {
            windowSize -= 1;
        }
        return Math.max(1, windowSize);
    }

    private static DateInfo firstDateInfo(String... values) {
        for (String value : values) {
            DateInfo info = extractDateInfo(value);
            if (info != null) {
                return info;
            }
        }
        return null;
    }

    private static DateInfo extractDateInfo(String value) {
        String text = String.valueOf(value == null ? "" : value);
        Matcher fullDate = FULL_DATE_PATTERN.matcher(text);
        if (fullDate.find()) {
            return validDateInfo(
                Integer.parseInt(fullDate.group(1)),
                Integer.parseInt(fullDate.group(2)),
                Integer.parseInt(fullDate.group(3))
            );
        }
        Matcher shortDate = SHORT_DATE_PATTERN.matcher(text);
        if (shortDate.find()) {
            return validDateInfo(
                2000 + Integer.parseInt(shortDate.group(1)),
                Integer.parseInt(shortDate.group(2)),
                Integer.parseInt(shortDate.group(3))
            );
        }
        return null;
    }

    private static DateInfo validDateInfo(int year, int month, int day) {
        try {
            LocalDate date = LocalDate.of(year, month, day);
            long sortKey = date.getYear() * 10000L + date.getMonthValue() * 100L + date.getDayOfMonth();
            String shortLabel = String.format(Locale.US, "%02d%02d%02d", date.getYear() % 100, date.getMonthValue(), date.getDayOfMonth());
            return new DateInfo(sortKey, shortLabel);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static void appendCsvRow(StringBuilder csv, List<String> values) {
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) {
                csv.append(',');
            }
            csv.append(csvCell(values.get(index)));
        }
        csv.append('\n');
    }

    private static String csvCell(String value) {
        String text = value == null ? "" : value;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static String formatCsvNumber(Double value) {
        return value != null && Double.isFinite(value) ? String.format(Locale.US, "%.6f", value) : "";
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private SampleRaster loadProductRaster(long productId) {
        Map<String, Object> product = jdbcTemplate.queryForMap("SELECT id, product_name, tif_path, unit FROM insar_product WHERE id = ?", productId);
        String path = stringValue(product.get("tif_path"));
        String label = stringValue(product.get("product_name"));
        String unit = stringValue(product.get("unit"));
        return new SampleRaster(
            productId,
            "product-" + productId,
            label == null || label.isBlank() ? "成果" + productId : label,
            unit == null || unit.isBlank() ? "mm" : unit,
            PRODUCT_KIND,
            loadRaster(path, label, PRODUCT_KIND)
        );
    }

    private SampleRaster loadDemRaster(long demId) {
        Map<String, Object> dem = jdbcTemplate.queryForMap("SELECT id, dem_name, dem_path FROM dem_data WHERE id = ?", demId);
        String path = stringValue(dem.get("dem_path"));
        String label = stringValue(dem.get("dem_name"));
        return new SampleRaster(
            demId,
            "dem-" + demId,
            label == null || label.isBlank() ? "DEM" + demId : label,
            "m",
            DEM_KIND,
            loadRaster(path, label, DEM_KIND)
        );
    }

    private List<Map<String, Object>> sampleRasters(List<SampleRaster> rasters, Coordinate coordinate) {
        List<Map<String, Object>> values = new ArrayList<>();
        for (SampleRaster raster : rasters) {
            Double value = raster.raster().sample(coordinate.lon(), coordinate.lat());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", raster.id());
            item.put("key", raster.key());
            item.put("label", raster.label());
            item.put("unit", raster.unit());
            item.put("kind", raster.kind() == DEM_KIND ? "dem" : "product");
            item.put("value", value);
            values.add(item);
        }
        return values;
    }

    private static Double averageLayerValues(List<Map<String, Object>> values) {
        double sum = 0;
        int count = 0;
        for (Map<String, Object> item : values) {
            Object rawValue = item.get("value");
            if (rawValue instanceof Number number && Double.isFinite(number.doubleValue())) {
                sum += number.doubleValue();
                count++;
            }
        }
        return count == 0 ? null : sum / count;
    }

    private static void collectFiniteValues(List<Map<String, Object>> source, List<Double> target) {
        for (Map<String, Object> item : source) {
            Object rawValue = item.get("value");
            if (rawValue instanceof Number number && Double.isFinite(number.doubleValue())) {
                target.add(number.doubleValue());
            }
        }
    }

    private GeoTiffRaster loadRaster(String publicPath, String label, int kind) {
        Path path = resolveUploadPath(publicPath);
        String cacheKey = path + ":" + path.toFile().lastModified() + ":" + path.toFile().length();
        return rasterCache.computeIfAbsent(cacheKey, ignored -> {
            try {
                GeoTiffTags tags = GeoTiffTags.read(path);
                Raster raster = readRaster(path);
                return new GeoTiffRaster(label, kind, raster, tags);
            } catch (IOException ex) {
                throw new BusinessException(500, "读取 GeoTIFF 失败：" + label);
            }
        });
    }

    private Raster readRaster(Path path) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(path.toFile())) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new IOException("No TIFF reader found");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream);
                return reader.readRaster(0, null);
            } finally {
                reader.dispose();
            }
        }
    }

    private Path resolveUploadPath(String publicPath) {
        String prefix = storageProperties.getPublicPrefix();
        if (publicPath == null || publicPath.isBlank()) {
            throw new BusinessException("栅格文件路径为空");
        }
        String relative = publicPath;
        if (relative.startsWith(prefix)) {
            relative = relative.substring(prefix.length());
        }
        relative = relative.replace('\\', '/');
        while (relative.startsWith("/")) {
            relative = relative.substring(1);
        }
        Path baseDir = Path.of(storageProperties.getUploadDir()).toAbsolutePath().normalize();
        Path target = baseDir.resolve(relative).normalize();
        if (!target.startsWith(baseDir) || !target.toFile().isFile()) {
            throw new BusinessException("栅格文件不存在：" + publicPath);
        }
        return target;
    }

    private Map<String, Object> stats(List<Double> deformationValues, List<Double> elevationValues) {
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("deformationMin", min(deformationValues));
        stats.put("deformationMax", max(deformationValues));
        stats.put("elevationMin", min(elevationValues));
        stats.put("elevationMax", max(elevationValues));
        return stats;
    }

    private static List<Coordinate> parseLine(Object value) {
        if (!(value instanceof List<?> rawLine) || rawLine.size() < 2) {
            throw new BusinessException("line 至少需要两个坐标点");
        }
        List<Coordinate> line = new ArrayList<>();
        for (Object rawPoint : rawLine) {
            if (rawPoint instanceof List<?> values && values.size() >= 2) {
                line.add(new Coordinate(doubleValue(values.get(0)), doubleValue(values.get(1))));
            } else if (rawPoint instanceof Map<?, ?> map) {
                line.add(new Coordinate(doubleValue(firstValue(map, "lon", "lng", "x")), doubleValue(firstValue(map, "lat", "y"))));
            } else {
                throw new BusinessException("line 坐标格式无效");
            }
        }
        if (line.stream().anyMatch(item -> !Double.isFinite(item.lon()) || !Double.isFinite(item.lat()))) {
            throw new BusinessException("line 坐标必须是有效经纬度");
        }
        return line;
    }

    private static Object firstValue(Map<?, ?> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key)) {
                return map.get(key);
            }
        }
        return null;
    }

    private static double totalDistance(List<Coordinate> line) {
        double originLat = line.getFirst().lat();
        double total = 0;
        for (int index = 0; index < line.size() - 1; index++) {
            LocalMeters start = toLocalMeters(line.get(index), originLat);
            LocalMeters end = toLocalMeters(line.get(index + 1), originLat);
            total += Math.hypot(end.x() - start.x(), end.y() - start.y());
        }
        return total;
    }

    private static Coordinate interpolate(List<Coordinate> line, double distance) {
        double originLat = line.getFirst().lat();
        double accumulated = 0;
        for (int index = 0; index < line.size() - 1; index++) {
            Coordinate start = line.get(index);
            Coordinate end = line.get(index + 1);
            LocalMeters a = toLocalMeters(start, originLat);
            LocalMeters b = toLocalMeters(end, originLat);
            double segmentLength = Math.hypot(b.x() - a.x(), b.y() - a.y());
            if (segmentLength <= 0) {
                continue;
            }
            if (accumulated + segmentLength >= distance) {
                double ratio = Math.max(0, Math.min(1, (distance - accumulated) / segmentLength));
                return new Coordinate(
                    start.lon() + (end.lon() - start.lon()) * ratio,
                    start.lat() + (end.lat() - start.lat()) * ratio
                );
            }
            accumulated += segmentLength;
        }
        return line.getLast();
    }

    private static LocalMeters toLocalMeters(Coordinate coordinate, double originLat) {
        double cosLat = Math.cos(Math.toRadians(originLat));
        return new LocalMeters(coordinate.lon() * 111320 * cosLat, coordinate.lat() * 110540);
    }

    private static Double min(List<Double> values) {
        return values.stream().filter(Objects::nonNull).min(Double::compareTo).orElse(null);
    }

    private static Double max(List<Double> values) {
        return values.stream().filter(Objects::nonNull).max(Double::compareTo).orElse(null);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int intValue(Object value, int fallback) {
        if (value == null || String.valueOf(value).isBlank()) {
            return fallback;
        }
        if (value instanceof Number number) {
            return number.intValue();
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private static Long longValue(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        return Long.parseLong(String.valueOf(value));
    }

    private static List<Long> longValues(Object value) {
        List<Long> values = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                Long parsed = longValue(item);
                if (parsed != null && !values.contains(parsed)) {
                    values.add(parsed);
                }
            }
            return values;
        }
        Long parsed = longValue(value);
        if (parsed != null) {
            values.add(parsed);
        }
        return values;
    }

    private static double doubleValue(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.doubleValue();
        }
        return Double.parseDouble(String.valueOf(value));
    }

    private static String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String fileNameFromPath(String path) {
        if (path == null || path.isBlank()) {
            return "";
        }
        String normalized = path.replace('\\', '/');
        int index = normalized.lastIndexOf('/');
        return index >= 0 ? normalized.substring(index + 1) : normalized;
    }

    private static double round(double value, int precision) {
        double scale = Math.pow(10, precision);
        return Math.round(value * scale) / scale;
    }

    private record Coordinate(double lon, double lat) {
    }

    private record LocalMeters(double x, double y) {
    }

    private record SampleRaster(long id, String key, String label, String unit, int kind, GeoTiffRaster raster) {
    }

    private record CsvPoint(String code, String name, double lon, double lat) {
    }

    private record TimeSeriesRaster(long id, String productName, String fileName, String unit, String timeLabel, long sortKey, GeoTiffRaster raster) {
    }

    private record DateInfo(long sortKey, String shortLabel) {
    }

    private static final class GeoTiffRaster {
        private final String label;
        private final int kind;
        private final Raster raster;
        private final GeoTiffTags tags;

        private GeoTiffRaster(String label, int kind, Raster raster, GeoTiffTags tags) {
            this.label = label;
            this.kind = kind;
            this.raster = raster;
            this.tags = tags;
        }

        private Double sample(double lon, double lat) {
            int[] pixel = pixel(lon, lat);
            if (pixel == null) {
                return null;
            }
            return samplePixel(pixel[0], pixel[1]);
        }

        private Double sampleMean(double lon, double lat, int windowSize) {
            int[] center = pixel(lon, lat);
            if (center == null) {
                return null;
            }
            int safeWindowSize = Math.max(1, windowSize);
            if (safeWindowSize % 2 == 0) {
                safeWindowSize -= 1;
            }
            int radius = safeWindowSize / 2;
            int minCol = Math.max(0, center[0] - radius);
            int maxCol = Math.min(raster.getWidth() - 1, center[0] + radius);
            int minRow = Math.max(0, center[1] - radius);
            int maxRow = Math.min(raster.getHeight() - 1, center[1] + radius);
            double sum = 0;
            int count = 0;
            for (int row = minRow; row <= maxRow; row++) {
                for (int col = minCol; col <= maxCol; col++) {
                    Double value = samplePixel(col, row);
                    if (value != null) {
                        sum += value;
                        count++;
                    }
                }
            }
            return count == 0 ? null : sum / count;
        }

        private int[] pixel(double lon, double lat) {
            int col = (int) Math.floor((lon - tags.originX()) / tags.pixelWidth() + tags.tiePointCol());
            int row = (int) Math.floor((tags.originY() - lat) / tags.pixelHeight() + tags.tiePointRow());
            if (col < 0 || row < 0 || col >= raster.getWidth() || row >= raster.getHeight()) {
                return null;
            }
            return new int[] { col, row };
        }

        private Double samplePixel(int col, int row) {
            double value = raster.getSampleDouble(col, row, 0);
            if (!Double.isFinite(value) || Math.abs(value) > 1e30) {
                return null;
            }
            if (tags.noData() != null && Math.abs(value - tags.noData()) < 1e-9) {
                return null;
            }
            return value;
        }
    }

    private record GeoTiffTags(double pixelWidth, double pixelHeight, double tiePointCol, double tiePointRow,
                               double originX, double originY, Double noData) {
        private static final int TYPE_ASCII = 2;
        private static final int TYPE_DOUBLE = 12;
        private static final int TAG_MODEL_PIXEL_SCALE = 33550;
        private static final int TAG_MODEL_TIEPOINT = 33922;
        private static final int TAG_GDAL_NODATA = 42113;

        private static GeoTiffTags read(Path path) throws IOException {
            try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
                byte[] header = new byte[16];
                file.readFully(header);
                ByteOrder order = header[0] == 'I' && header[1] == 'I' ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
                int magic = unsignedShort(header, 2, order);
                Map<Integer, TiffEntry> entries = magic == 43 ? readBigTiff(file, header, order) : readClassicTiff(file, header, order);
                double[] scale = readDoubles(file, entries.get(TAG_MODEL_PIXEL_SCALE), order);
                double[] tiePoints = readDoubles(file, entries.get(TAG_MODEL_TIEPOINT), order);
                if (scale.length < 2 || tiePoints.length < 6) {
                    throw new IOException("GeoTIFF is missing georeference tags");
                }
                Double noData = parseNoData(readAscii(file, entries.get(TAG_GDAL_NODATA), order));
                return new GeoTiffTags(
                    Math.abs(scale[0]),
                    Math.abs(scale[1]),
                    tiePoints[0],
                    tiePoints[1],
                    tiePoints[3],
                    tiePoints[4],
                    noData
                );
            }
        }

        private static Map<Integer, TiffEntry> readClassicTiff(RandomAccessFile file, byte[] header, ByteOrder order) throws IOException {
            long offset = unsignedInt(header, 4, order);
            file.seek(offset);
            int count = readUnsignedShort(file, order);
            Map<Integer, TiffEntry> entries = new LinkedHashMap<>();
            for (int index = 0; index < count; index++) {
                byte[] data = readBytes(file, 12);
                int tag = unsignedShort(data, 0, order);
                int type = unsignedShort(data, 2, order);
                long valueCount = unsignedInt(data, 4, order);
                long valueOffset = unsignedInt(data, 8, order);
                entries.put(tag, new TiffEntry(type, valueCount, valueOffset, 4));
            }
            return entries;
        }

        private static Map<Integer, TiffEntry> readBigTiff(RandomAccessFile file, byte[] header, ByteOrder order) throws IOException {
            long offset = signedLong(header, 8, order);
            file.seek(offset);
            long count = readLong(file, order);
            Map<Integer, TiffEntry> entries = new LinkedHashMap<>();
            for (long index = 0; index < count; index++) {
                byte[] data = readBytes(file, 20);
                int tag = unsignedShort(data, 0, order);
                int type = unsignedShort(data, 2, order);
                long valueCount = signedLong(data, 4, order);
                long valueOffset = signedLong(data, 12, order);
                entries.put(tag, new TiffEntry(type, valueCount, valueOffset, 8));
            }
            return entries;
        }

        private static double[] readDoubles(RandomAccessFile file, TiffEntry entry, ByteOrder order) throws IOException {
            if (entry == null || entry.type() != TYPE_DOUBLE || entry.count() <= 0 || entry.count() > 1024) {
                return new double[0];
            }
            byte[] data = entryData(file, entry, 8, order);
            double[] values = new double[(int) entry.count()];
            ByteBuffer buffer = ByteBuffer.wrap(data).order(order);
            for (int index = 0; index < values.length; index++) {
                values[index] = buffer.getDouble();
            }
            return values;
        }

        private static String readAscii(RandomAccessFile file, TiffEntry entry, ByteOrder order) throws IOException {
            if (entry == null || entry.type() != TYPE_ASCII || entry.count() <= 0 || entry.count() > 4096) {
                return null;
            }
            byte[] data = entryData(file, entry, 1, order);
            int length = data.length;
            while (length > 0 && data[length - 1] == 0) {
                length--;
            }
            return new String(data, 0, length).trim();
        }

        private static byte[] entryData(RandomAccessFile file, TiffEntry entry, int bytesPerValue, ByteOrder order) throws IOException {
            long byteCount = entry.count() * bytesPerValue;
            if (byteCount > Integer.MAX_VALUE) {
                throw new IOException("TIFF tag too large");
            }
            if (byteCount <= entry.inlineBytes()) {
                byte[] inline = inlineValueBytes(entry, order);
                byte[] data = new byte[(int) byteCount];
                System.arraycopy(inline, 0, data, 0, data.length);
                return data;
            }
            file.seek(entry.valueOffset());
            return readBytes(file, (int) byteCount);
        }

        private static byte[] inlineValueBytes(TiffEntry entry, ByteOrder order) {
            ByteBuffer buffer = ByteBuffer.allocate(entry.inlineBytes()).order(order);
            if (entry.inlineBytes() == 4) {
                buffer.putInt((int) entry.valueOffset());
            } else {
                buffer.putLong(entry.valueOffset());
            }
            return buffer.array();
        }

        private static Double parseNoData(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            try {
                return Double.parseDouble(value);
            } catch (NumberFormatException ex) {
                return null;
            }
        }

        private static int readUnsignedShort(RandomAccessFile file, ByteOrder order) throws IOException {
            return unsignedShort(readBytes(file, 2), 0, order);
        }

        private static long readLong(RandomAccessFile file, ByteOrder order) throws IOException {
            return signedLong(readBytes(file, 8), 0, order);
        }

        private static byte[] readBytes(RandomAccessFile file, int count) throws IOException {
            byte[] data = new byte[count];
            file.readFully(data);
            return data;
        }

        private static int unsignedShort(byte[] data, int offset, ByteOrder order) {
            return Short.toUnsignedInt(ByteBuffer.wrap(data, offset, 2).order(order).getShort());
        }

        private static long unsignedInt(byte[] data, int offset, ByteOrder order) {
            return Integer.toUnsignedLong(ByteBuffer.wrap(data, offset, 4).order(order).getInt());
        }

        private static long signedLong(byte[] data, int offset, ByteOrder order) {
            return ByteBuffer.wrap(data, offset, 8).order(order).getLong();
        }

        private record TiffEntry(int type, long count, long valueOffset, int inlineBytes) {
        }
    }
}
