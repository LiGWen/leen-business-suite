package com.leen.suite.app.audit;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.leen.suite.persistence.QueryWindow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface OperationMapper extends BaseMapper<OperationMapper.OperationEntity> {
    @TableName("operation_log")
    class OperationEntity {

        @TableId(type = IdType.AUTO)
        private Long id;

        private final String requestId;
        private final String actor;
        private final String operationKey;
        private final int httpStatus;
        private final long durationMs;

        OperationEntity(OperationLog.Write entry) {
            requestId = entry.requestId();
            actor = entry.actor();
            operationKey = entry.operation();
            httpStatus = entry.status();
            durationMs = entry.durationMs();
        }
    }

    List<OperationLog.Entry> search(
        @Param("keyword") String keyword,
        @Param("page") QueryWindow<OperationLog.Entry> page
    );
}
