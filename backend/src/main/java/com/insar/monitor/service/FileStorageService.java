package com.insar.monitor.service;

import com.insar.monitor.common.BusinessException;
import com.insar.monitor.config.StorageProperties;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;

@Service
public class FileStorageService {
    private final StorageProperties properties;

    public FileStorageService(StorageProperties properties) {
        this.properties = properties;
    }

    public StoredFile store(String category, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("上传文件不能为空");
        }
        try {
            String originalName = sanitize(file.getOriginalFilename());
            String suffix = suffix(originalName);
            String datePath = LocalDate.now().toString().replace("-", "");
            Path baseDir = Path.of(properties.getUploadDir()).toAbsolutePath().normalize();
            Path targetDir = baseDir.resolve(category).resolve(datePath);
            Files.createDirectories(targetDir);
            String storedName = UUID.randomUUID() + suffix;
            Path target = targetDir.resolve(storedName).normalize();
            if (!target.startsWith(baseDir)) {
                throw new BusinessException("非法文件路径");
            }
            file.transferTo(target);
            String publicPath = properties.getPublicPrefix() + "/" + category + "/" + datePath + "/" + storedName;
            return new StoredFile(originalName, publicPath, target.toString(), file.getSize());
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(500, "文件保存失败");
        }
    }

    private static String sanitize(String filename) {
        String name = filename == null || filename.isBlank() ? "upload.bin" : filename;
        return name.replace("\\", "_")
            .replace("/", "_")
            .replace("..", "_")
            .trim();
    }

    private static String suffix(String filename) {
        int index = filename.lastIndexOf('.');
        if (index < 0) {
            return "";
        }
        String suffix = filename.substring(index).toLowerCase(Locale.ROOT);
        return suffix.length() > 12 ? "" : suffix;
    }

    public record StoredFile(String originalName, String publicPath, String absolutePath, long size) {
    }
}
