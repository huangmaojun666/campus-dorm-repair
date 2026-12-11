package org.campusrepair.repair.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("dispatch_record")
public class DispatchRecordEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID roundId;
    private DispatchPath dispatchPath;
    private UUID handledBy;
    private UUID workerId;
    private Instant recordedAt;
    private Boolean isCurrent;
    private String externalRecipient;
    private Instant transferredAt;
    private String externalArrangement;
    private Instant visitStart;
    private Instant visitEnd;
    private String attendanceRequirement;
    private String changeReason;
}
