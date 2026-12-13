package com.cityclean.infra.file;

import com.cityclean.common.exception.BizException;
import com.cityclean.common.exception.ErrorCode;
import com.cityclean.security.context.SecurityContextHelper;
import com.cityclean.security.feature.TenantQuotaChecker;
import com.cityclean.tenant.context.TenantContextHolder;
import io.minio.*;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

@Slf4j
@Service
public class FileStorageService {

    private final FileRecordMapper fileRecordMapper;
    private final ObjectProvider<TenantQuotaChecker> quotaCheckerProvider;
    private final String minioEndpoint;
    private final String accessKey;
    private final String secretKey;
    private final String bucket;
    private final Path fallbackDir;
    private volatile MinioClient minioClient;

    public FileStorageService(
            FileRecordMapper fileRecordMapper,
            ObjectProvider<TenantQuotaChecker> quotaCheckerProvider,
            @Value("${cityclean.minio.endpoint:http://localhost:9000}") String minioEndpoint,
            @Value("${cityclean.minio.access-key:minioadmin}") String accessKey,
            @Value("${cityclean.minio.secret-key:minioadmin123}") String secretKey,
            @Value("${cityclean.minio.bucket:cityclean}") String bucket,
            @Value("${cityclean.storage.fallback-dir:/tmp/cityclean-storage}") String fallbackDir) {
        this.fileRecordMapper = fileRecordMapper;
        this.quotaCheckerProvider = quotaCheckerProvider;
        this.minioEndpoint = minioEndpoint;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucket = bucket;
        this.fallbackDir = Path.of(fallbackDir);
    }

    private MinioClient getClient() {
        if (minioClient == null) {
            synchronized (this) {
                if (minioClient == null) {
                    minioClient = MinioClient.builder()
                            .endpoint(minioEndpoint)
                            .credentials(accessKey, secretKey)
                            .build();
                }
            }
        }
        return minioClient;
    }

    public FileRecord upload(MultipartFile file, String bizModule) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上传文件不能为空");
        }
        Long tenantId = SecurityContextHelper.getTenantId();
        Long userId = SecurityContextHelper.getUserId();
        TenantQuotaChecker checker = quotaCheckerProvider.getIfAvailable();
        if (checker != null) {
            checker.checkStorageQuota(tenantId, file.getSize());
        }
        String safeModule = (bizModule == null || bizModule.isBlank()) ? "general" : bizModule.replaceAll("[^a-zA-Z0-9_-]", "");
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.bin";
        String ext = originalName.contains(".") ? originalName.substring(originalName.lastIndexOf('.')) : "";
        String ym = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMM"));
        String objectKey = "t-" + tenantId + "/" + safeModule + "/" + ym + "/" + UUID.randomUUID() + ext;

        try {
            byte[] bytes = file.getBytes();
            String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";
            try {
                MinioClient client = getClient();
                boolean exists = client.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    client.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                }
                client.putObject(PutObjectArgs.builder()
                        .bucket(bucket)
                        .object(objectKey)
                        .stream(new ByteArrayInputStream(bytes), bytes.length, -1)
                        .contentType(contentType)
                        .build());
            } catch (Exception minioEx) {
                log.warn("MinIO upload unavailable ({}), saving to local fallback storage", minioEx.getMessage());
                Path target = fallbackDir.resolve(objectKey);
                Files.createDirectories(target.getParent());
                Files.write(target, bytes);
            }

            FileRecord record = new FileRecord();
            record.setTenantId(tenantId);
            record.setBizModule(safeModule);
            record.setOriginalName(originalName);
            record.setObjectKey(objectKey);
            record.setContentType(contentType);
            record.setFileSize((long) bytes.length);
            record.setUploaderUserId(userId);
            fileRecordMapper.insert(record);
            return record;
        } catch (Exception e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "文件上传失败: " + e.getMessage());
        }
    }

    public FileContent download(Long fileId, Long expectedTenantId) {
        FileRecord record = TenantContextHolder.callIgnoreTenant(() -> fileRecordMapper.selectById(fileId));
        if (record == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "文件不存在");
        }
        if (expectedTenantId != null && !expectedTenantId.equals(record.getTenantId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问其他租户的文件");
        }
        try {
            byte[] data;
            try (InputStream is = getClient().getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(record.getObjectKey())
                    .build())) {
                data = is.readAllBytes();
            } catch (Exception minioEx) {
                Path local = fallbackDir.resolve(record.getObjectKey());
                if (!Files.exists(local)) {
                    throw new BizException(ErrorCode.NOT_FOUND, "存储对象不存在");
                }
                data = Files.readAllBytes(local);
            }
            return new FileContent(record, data);
        } catch (BizException be) {
            throw be;
        } catch (Exception e) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "读取文件失败: " + e.getMessage());
        }
    }

    public record FileContent(FileRecord record, byte[] bytes) {}
}
