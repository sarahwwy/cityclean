package com.cityclean.infra.file;

import com.cityclean.common.api.Result;
import com.cityclean.security.context.SecurityContextHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequiredArgsConstructor
public class FileController {

    private final FileStorageService fileStorageService;

    @PostMapping({"/api/v1/tenant/files/upload", "/api/v1/mp/files/upload"})
    public Result<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "module", defaultValue = "task") String module) {
        FileRecord record = fileStorageService.upload(file, module);
        return Result.ok(Map.of(
                "id", record.getId(),
                "originalName", record.getOriginalName(),
                "objectKey", record.getObjectKey(),
                "url", "/api/v1/files/content/" + record.getId() + "?tid=" + record.getTenantId(),
                "size", record.getFileSize()
        ));
    }

    @GetMapping("/api/v1/files/content/{id}")
    public ResponseEntity<byte[]> content(@PathVariable Long id,
                                          @RequestParam(value = "tid", required = false) Long tid) {
        Long tenantId = SecurityContextHelper.getCurrentUserOrNull() != null
                ? SecurityContextHelper.getCurrentUser().getTenantId()
                : tid;
        FileStorageService.FileContent fc = fileStorageService.download(id, tenantId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "private, max-age=3600")
                .contentType(MediaType.parseMediaType(
                        fc.record().getContentType() != null ? fc.record().getContentType() : "application/octet-stream"))
                .body(fc.bytes());
    }
}
