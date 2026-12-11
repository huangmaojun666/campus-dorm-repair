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
@TableName("repair_round")
public class RepairRoundEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private String orderNo;
    private Integer roundNo;
    private DispatchPath dispatchPath;
    private UUID startedBy;
    private Instant startedAt;
    private String repairResult;
    private Instant completedAt;
    private Instant pendingAcceptanceSince;
}
