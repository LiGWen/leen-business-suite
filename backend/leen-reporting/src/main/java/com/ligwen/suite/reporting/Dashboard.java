package com.ligwen.suite.reporting;

import com.ligwen.suite.finance.Finance;
import com.ligwen.suite.kernel.Row;
import com.ligwen.suite.manufacturing.MaterialBalance;
import java.util.List;
import java.util.Map;

/** 工作台读模型，所有统计基于当前账号有权查看的数据。 */
public record Dashboard(
    List<Row> records,
    Map<String, Long> metrics,
    List<Event> audit,
    List<MaterialBalance> materials,
    Finance finance
) {}
