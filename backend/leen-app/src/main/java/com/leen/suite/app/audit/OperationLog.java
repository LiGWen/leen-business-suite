package com.leen.suite.app.audit;

import com.leen.suite.kernel.PageQuery;
import com.leen.suite.kernel.PageResult;
import com.leen.suite.persistence.QueryWindow;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Repository;

/** 请求结束后才调用；与业务服务内的强一致事件账分开。 */
@Repository
class OperationLog {

    private final OperationMapper operations;

    OperationLog(OperationMapper operations) {
        this.operations = operations;
    }

    record Entry(String requestId, String actor, String operation, int status, long durationMs, OffsetDateTime at) {}

    record Write(String requestId, String actor, String operation, int status, long durationMs) {}

    void append(Write entry) {
        operations.insert(new OperationMapper.OperationEntity(entry));
    }

    PageResult<Entry> search(PageQuery query) {
        return PageResult.search(query, (term, offset, limit) ->
            operations.search(term, new QueryWindow<>(offset, limit))
        );
    }
}
