package com.leen.suite.app;

import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Row;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

/** 写入 DTO 不接受经办人或状态。输出 VO 只映射 Workflow 已按角色脱敏的业务快照。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface ActionConverter {
    record ActionRequest(
        @NotBlank(message = "请选择业务动作") String action,
        Long id,
        @Size(max = 120, message = "名称不能超过 120 字") String title,
        @Size(max = 290, message = "说明请控制在 290 字以内") String detail,
        Integer qty,
        BigDecimal amount
    ) {}

    record ActionView(
        long id,
        String kind,
        String title,
        String detail,
        int qty,
        BigDecimal amount,
        String status,
        Long parentId,
        String owner,
        OffsetDateTime createdAt
    ) {}

    Command command(ActionRequest request);
    ActionView view(Row snapshot);
}
