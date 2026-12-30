package com.leen.suite.identity;

import com.baomidou.mybatisplus.annotation.*;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.time.OffsetDateTime;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface ChangeMapper extends BaseMapper<ChangeMapper.Change> {
    @TableName("access_change")
    class Change {

        @TableId(type = IdType.AUTO)
        private Long id;

        private String actor;
        private String targetKey;
        private String previousValue;
        private String currentValue;
        private OffsetDateTime changedAt;

        Change() {}

        Change(String actor, String target, String before, String after) {
            this.actor = actor;
            this.targetKey = target;
            this.previousValue = before;
            this.currentValue = after;
        }

        public String getActor() {
            return actor;
        }

        public String getTargetKey() {
            return targetKey;
        }

        public String getPreviousValue() {
            return previousValue;
        }

        public String getCurrentValue() {
            return currentValue;
        }

        public OffsetDateTime getChangedAt() {
            return changedAt;
        }
    }
}
