package com.leen.suite.identity;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.ReportingPolicy;

/** 普通账号查询不读取密码摘要。视图只声明前端需要的字段，不输出内部会话版本。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
interface DirectoryConverter {
    DirectoryView.Department department(DepartmentEntity source);
    List<DirectoryView.Department> departments(List<DepartmentEntity> source);

    @Mapping(target = "role", source = "roleKey")
    DirectoryView.Member member(StaffEntity source);

    List<DirectoryView.Member> members(List<StaffEntity> source);

    DirectoryCommands.Rename rename(long id, DirectoryRequests.RenameDepartment input);
    DirectoryCommands.Registration registration(DirectoryRequests.NewUser input);
    AssignmentChange assignment(String username, DirectoryRequests.Assignment input);
}
