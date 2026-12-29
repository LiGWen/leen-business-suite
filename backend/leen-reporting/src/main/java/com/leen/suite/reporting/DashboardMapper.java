package com.leen.suite.reporting;

import com.leen.suite.kernel.Row;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;

@Mapper
interface DashboardMapper {
    record Visibility(String actor, String role, boolean supervisor) {}

    List<Row> documents(Visibility visibility);
    List<Event> events(Visibility visibility);
}
