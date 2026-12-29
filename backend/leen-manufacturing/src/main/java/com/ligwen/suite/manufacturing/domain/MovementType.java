package com.ligwen.suite.manufacturing.domain;

/** 一笔实物流动对应一个来源。排产预留、待收料、待入库不产生流水。 */
public enum MovementType {
    RAW_IN("raw", 1),
    RAW_OUT("allocation", -1),
    FINISHED_IN("lot", 1),
    FINISHED_OUT("shipment", -1);

    private final String sourceKind;
    private final int direction;

    MovementType(String sourceKind, int direction) {
        this.sourceKind = sourceKind;
        this.direction = direction;
    }

    public int signedUnits(String kind, int units) {
        if (!sourceKind.equals(kind) || units <= 0) throw new IllegalArgumentException("库存流水的来源或数量不正确");
        return units * direction;
    }
}
