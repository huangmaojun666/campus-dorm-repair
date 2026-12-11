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
@TableName("rating")
public class RatingEntity {

    @TableId(type = IdType.INPUT)
    private String orderNo;
    private UUID studentId;
    private Integer score;
    private String comment;
    private Instant submittedAt;
}
