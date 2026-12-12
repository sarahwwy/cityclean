package com.cityclean.task.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.cityclean.common.model.BaseTenantEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName("attendance_record")
public class AttendanceRecord extends BaseTenantEntity {
    private Long employeeId;
    private Long taskId;
    private Long projectId;
    private Long homeOrderId;
    private Long scheduleId;
    private LocalDate attendanceDate;
    private LocalDateTime checkInTime;
    private BigDecimal checkInLat;
    private BigDecimal checkInLng;
    private BigDecimal checkInDistanceM;
    private LocalDateTime checkOutTime;
    private BigDecimal checkOutLat;
    private BigDecimal checkOutLng;
    private Integer workMinutes;
    private String status; // NORMAL, ABNORMAL_PENDING, APPROVED, REJECTED
    private String exceptionReason;
    private String exceptionPhotoUrl;
    private Long approverUserId;
    private String approvalComment;
}
