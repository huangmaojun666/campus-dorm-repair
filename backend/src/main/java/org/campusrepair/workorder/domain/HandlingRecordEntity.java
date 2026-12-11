package org.campusrepair.workorder.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("handling_record")
public class HandlingRecordEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID roundId;
    private UUID actorId;
    private String operationType;
    private Instant recordedAt;
    private WorkOrderStatus previousStatus;
    private WorkOrderStatus nextStatus;
    private String previousContent;
    private String nextContent;
    private String publicProgress;
    private String obstructionReason;
    private String nextStep;
    private String internalNotes;
}
