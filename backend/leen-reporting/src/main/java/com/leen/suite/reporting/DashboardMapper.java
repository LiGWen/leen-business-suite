package com.leen.suite.reporting;

import com.leen.suite.kernel.Row;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface DashboardMapper {
    record Visibility(
        String actor,
        String role,
        boolean supervisor,
        java.util.Map<String, com.leen.suite.kernel.ResourceAccess.Owners> scopes
    ) {}

    List<Row> documents(Visibility visibility);
    List<Event> events(Visibility visibility);
}
