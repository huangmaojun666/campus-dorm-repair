package org.campusrepair.repair;

import java.util.List;
import java.util.UUID;

/**
 * T33 实现此接口并注册 Spring Bean。使用当前会话核对引用、上传人、用途和有效期，
 * 在调用方事务内绑定到本轮，失败时抛出运行时异常使完工整体回滚。
 */
public interface ResultPhotoBinder {
    void bind(String orderNo, UUID roundId, UUID actorId, List<String> refs);
}
