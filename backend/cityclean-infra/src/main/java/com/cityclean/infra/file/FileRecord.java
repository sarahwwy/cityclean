package com.cityclean.infra.file;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("file_record")
public class FileRecord extends BaseTenantEntity {
    private String bizModule;
    private String originalName;
    private String objectKey;
    private String contentType;
    private Long fileSize;
    private Long uploaderUserId;
}
