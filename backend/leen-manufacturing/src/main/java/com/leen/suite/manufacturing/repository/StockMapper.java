package com.leen.suite.manufacturing.repository;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.leen.suite.manufacturing.domain.MovementType;
import com.leen.suite.persistence.QueryWindow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
interface StockMapper extends BaseMapper<StockMapper.MovementEntity> {
    @TableName("inventory_movement")
    record MovementEntity(
        @TableId(type = IdType.INPUT) Long sourceId,
        MovementType movementType,
        String itemName,
        int unitsDelta,
        String operatorName
    ) {}

    long availableRaw(@Param("code") String code);
    long finishedOnHand();
    List<StockLedger.Balance> balances();
    List<StockLedger.Movement> recent(
        @Param("owners") com.leen.suite.kernel.ResourceAccess.Owners owners,
        @Param("keyword") String keyword,
        @Param("page") QueryWindow<StockLedger.Movement> page
    );
}
