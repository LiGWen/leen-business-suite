package com.leen.suite.crm.infrastructure;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface FollowUpMapper extends BaseMapper<FollowUpMapper.FollowUp> {
    @TableName("crm_follow_up")
    record FollowUp(@TableId(type = IdType.INPUT) Long documentId, long opportunityId, String content) {}
}
