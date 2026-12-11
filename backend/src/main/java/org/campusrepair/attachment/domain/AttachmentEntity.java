package org.campusrepair.attachment.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("attachment")
public class AttachmentEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private String orderNo;
    private UUID roundId;
    private UUID uploadedBy;
    private AttachmentPurpose purpose;
    private String mediaType;
    private Long byteCount;
    private String storageRef;
    private AttachmentVisibility visibility;
}
