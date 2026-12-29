package com.ligwen.suite;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** 工作台读模型，所有统计基于当前账号有权查看的数据。 */
record Dashboard(
    List<Row> records,
    Map<String, Long> metrics,
    List<Event> audit,
    List<MaterialBalance> materials,
    Finance finance
) {}

/** 业务审计只向工作台提供追溯必需的字段，不回传原备注。 */
record Event(String actor, String action, long recordId, OffsetDateTime at) {}
