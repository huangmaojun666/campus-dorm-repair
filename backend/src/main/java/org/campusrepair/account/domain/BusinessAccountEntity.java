package org.campusrepair.account.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@TableName("business_account")
public class BusinessAccountEntity {

    @TableId(type = IdType.INPUT)
    private UUID id;
    private String loginId;
    private String passwordHash;
    private AccountRole role;
    private Boolean enabled;
    private String email;
}
