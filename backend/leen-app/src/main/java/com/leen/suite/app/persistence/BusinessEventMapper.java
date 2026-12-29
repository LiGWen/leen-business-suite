package com.leen.suite.app.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface BusinessEventMapper extends BaseMapper<BusinessEventMapper.Event> {
    @TableName("event_log")
    class Event {

        @TableId(type = IdType.AUTO)
        private Long id;

        private final String actor;
        private final String action;
        private final long recordId;
        private final String note;

        Event(String actor, String action, long recordId, String note) {
            this.actor = actor;
            this.action = action;
            this.recordId = recordId;
            this.note = note;
        }
    }
}
