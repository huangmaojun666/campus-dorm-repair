package org.campusrepair.acceptance.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("acceptance_record")
public class AcceptanceRecordEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID roundId;
    private UUID studentId;
    private AcceptanceOutcome outcome;
    private String reason;
    private Instant acceptedAt;
}
