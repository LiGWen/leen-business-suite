package com.leen.suite.app.persistence;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.leen.suite.kernel.AccessPolicy;
import com.leen.suite.persistence.AuditedEntity;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.apache.ibatis.reflection.MetaObject;

/** 审计身份只能来自认证上下文；没有经办人时拒绝写入，不能默认为管理员。 */
final class AuditFillHandler implements MetaObjectHandler {

    @Override
    public void insertFill(MetaObject meta) {
        fill(meta, true);
    }

    @Override
    public void updateFill(MetaObject meta) {
        fill(meta, false);
    }

    private void fill(MetaObject meta, boolean creating) {
        if (!(meta.getOriginalObject() instanceof AuditedEntity)) return;
        String actor = AccessPolicy.currentActor();
        var now = OffsetDateTime.now(ZoneOffset.UTC);
        if (creating) {
            meta.setValue("createdBy", actor);
            meta.setValue("createdAt", now);
        }
        meta.setValue("updatedBy", actor);
        meta.setValue("updatedAt", now);
    }
}
