package com.ligwen.suite.reporting;

import java.time.OffsetDateTime;

/** 业务审计只向工作台提供追溯必需的字段，不回传原备注。 */
public record Event(String actor, String action, long recordId, OffsetDateTime at) {}
