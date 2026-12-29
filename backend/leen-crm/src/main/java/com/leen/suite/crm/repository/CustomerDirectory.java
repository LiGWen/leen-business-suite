package com.leen.suite.crm.repository;

import com.leen.suite.crm.domain.CustomerSummary;
import java.util.List;

public interface CustomerDirectory {
    List<CustomerSummary> search(String actor, boolean supervisor, String keyword, int offset, int limit);
}
