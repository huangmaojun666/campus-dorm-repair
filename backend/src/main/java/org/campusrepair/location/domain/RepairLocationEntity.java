package org.campusrepair.location.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("repair_location")
public class RepairLocationEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private UUID buildingId;
    private String locationNumber;
    private LocationType locationType;
    private Boolean enabled;
}
