package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface IdentityEventMapper extends BaseMapper<IdentityEventMapper.IdentityEvent> {
    @TableName("identity_event")
    class IdentityEvent {

        @TableId(type = IdType.AUTO)
        private Long id;

        private final String username;
        private final String eventType;

        IdentityEvent(String username, String eventType) {
            this.username = username;
            this.eventType = eventType;
        }
    }

    List<IdentityAudit.Event> latest();
}
