package com.leen.suite.crm.infrastructure;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("crm_customer")
class CustomerEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String accountOwner;
    private String customerName;

    private String memo;
    private Long memoVersion;

    public String getMemo() {
        return memo;
    }

    public Long getMemoVersion() {
        return memoVersion;
    }

    CustomerEntity() {}

    CustomerEntity(String actor, String name) {
        this.accountOwner = actor;
        this.customerName = name;
    }

    public Long getId() {
        return id;
    }

    public String getAccountOwner() {
        return accountOwner;
    }

    public String getCustomerName() {
        return customerName;
    }
}
