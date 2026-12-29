package com.leen.suite.manufacturing;

import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Row;

/** 物料采购只提交申请，审批规则由运营域提供；启动模块负责连接两端。 */
@FunctionalInterface
public interface PurchaseRequest {
    Row submit(Command purchase, String actor);
}
