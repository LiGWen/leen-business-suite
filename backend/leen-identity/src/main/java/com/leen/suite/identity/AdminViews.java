package com.leen.suite.identity;

import java.time.OffsetDateTime;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** 管理读模型采用字段白名单，数据库实体的新增字段不会自动进入 HTTP 响应。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface AdminViews {
    record Person(String username, String displayName, String contact, String positionCode, long version) {}

    record Position(String code, String label, boolean enabled) {}

    record Role(String code, String label, String scopeKey, boolean enabled, long version) {}

    record Menu(String moduleKey, String label, String category, String routePath, int positionNo, long version) {}

    record Change(
        String actor,
        String targetKey,
        String previousValue,
        String currentValue,
        OffsetDateTime changedAt
    ) {}

    record Option(String optionKey, String groupKey, String label, boolean enabled, int positionNo, long version) {}

    @Mapping(target = "version", source = "editVersion")
    Person person(StaffEntity source);

    List<Person> people(List<StaffEntity> rows);
    List<Position> positions(List<PositionMapper.Position> rows);
    List<Menu> menus(List<MenuMapper.Menu> rows);
    List<Role> roles(List<AccessMapper.Role> rows);
    List<Change> changes(List<ChangeMapper.Change> rows);
    List<Option> options(List<OptionMapper.Option> rows);
}
