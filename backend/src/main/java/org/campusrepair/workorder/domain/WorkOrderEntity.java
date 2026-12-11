package org.campusrepair.workorder.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import org.campusrepair.location.domain.LocationType;

@Getter
@Setter
@TableName("work_order")
public class WorkOrderEntity {

    @TableId(type = IdType.INPUT)
    private String orderNo;
    private UUID reporterId;
    private UUID recordedBy;
    private UUID locationId;
    private String buildingNameAtReport;
    private String locationNumberAtReport;
    private LocationType locationTypeAtReport;
    private String category;
    private String description;
    private WorkOrderStatus status;
    private WorkOrderSource source;
    private Instant createdAt;
    private Instant updatedAt;
    private Integer version;
    private String submissionKey;
    private String mainOrderNo;
    private String originalOrderNo;
}
