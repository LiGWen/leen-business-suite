package com.ligwen.suite.manufacturing;

/** 单个物料编码的供需快照。预留尚未领用，所以在库量包含预留量。 */
public record MaterialBalance(String code, long demand, long onHand, long reserved, long available, long shortage) {}
