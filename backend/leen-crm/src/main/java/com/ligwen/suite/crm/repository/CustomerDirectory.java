package com.ligwen.suite.crm.repository;

import com.ligwen.suite.crm.domain.CustomerSummary;
import java.util.List;

public interface CustomerDirectory {
    List<CustomerSummary> search(String actor, boolean supervisor, String keyword, int offset, int limit);
}
