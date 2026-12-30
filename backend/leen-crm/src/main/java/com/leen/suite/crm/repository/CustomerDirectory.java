package com.leen.suite.crm.repository;

import com.leen.suite.crm.domain.CustomerSummary;
import java.util.List;

public interface CustomerDirectory {
    /** 备注的新增、修改、清除各自授权；原值状态与版本在同一条更新中判断。 */
    boolean changeMemo(
        long id,
        long version,
        String text,
        boolean adding,
        com.leen.suite.kernel.ResourceAccess.Owners owners
    );

    List<CustomerSummary> search(
        com.leen.suite.kernel.ResourceAccess.Owners owners,
        String keyword,
        int offset,
        int limit
    );
}
