package com.leen.suite.crm.application;

import com.leen.suite.crm.domain.CustomerSummary;
import com.leen.suite.crm.repository.CustomerDirectory;
import com.leen.suite.kernel.*;
import com.leen.suite.kernel.ResourceAccess.Owners;
import java.util.*;
import org.springframework.stereotype.Service;

/** 台账和各个按钮分别授权。导出只取当前查询页中另有导出权限的行。 */
@Service
public record CustomerQuery(CustomerDirectory customers) {
    public enum Edit {
        memoAdd,
        memoEdit,
        memoDelete,
    }

    private Owners scope(String actor, String key) {
        String role = AccessPolicy.requireLedger(actor, "customers");
        var access = AccessPolicy.custom(actor);
        if (access != null) return access.owners(key);
        if (role.equals("admin")) return Owners.all();
        if (!key.equals("ledger:customers")) return new Owners(false, Set.of());
        return AccessPolicy.isSupervisor(role) ? Owners.all() : Owners.only(actor);
    }

    public PageResult<CustomerSummary> search(String actor, PageQuery query) {
        var owners = scope(actor, "ledger:customers");
        return PageResult.search(query, (term, offset, limit) -> customers.search(owners, term, offset, limit));
    }

    public Set<String> buttons(String actor, String owner) {
        var result = new TreeSet<String>();
        for (String name : List.of("memoAdd", "memoEdit", "memoDelete", "exportCustomers")) {
            if (scope(actor, "button:" + name).permits(owner)) result.add(name);
        }
        return result;
    }

    private Owners requireButton(String actor, String name) {
        var owners = scope(actor, "button:" + name);
        if (!owners.unrestricted() && owners.names().isEmpty()) throw CommonError.FORBIDDEN.reject(
            "未授予该客户档案操作"
        );
        return owners;
    }

    public List<CustomerSummary> export(String actor, PageQuery query) {
        var owners = requireButton(actor, "exportCustomers");
        return search(actor, query)
            .records()
            .stream()
            .filter(row -> owners.permits(row.owner()))
            .toList();
    }

    public void change(String actor, long id, long version, Edit operation, String text) {
        var owners = requireButton(actor, operation.name());
        String value = text.strip();
        if (value.isEmpty() != (operation == Edit.memoDelete)) throw Command.invalid(
            "新增、编辑须填写备注，删除请留空"
        );
        if (!customers.changeMemo(id, version, value, operation == Edit.memoAdd, owners)) {
            throw CommonError.DOCUMENT_CONFLICT.reject("客户不在授权范围内或备注已变更，请刷新");
        }
    }
}
