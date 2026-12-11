package org.campusrepair.notification.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("notification_task")
public class NotificationTaskEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID roundId;
    private UUID recipientId;
    private String eventKey;
    private NotificationEventType eventType;
    private NotificationStatus sendStatus;
    private Instant createdAt;
    private Instant acknowledgedAt;
    private String failureReason;
}
