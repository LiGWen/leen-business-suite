package com.leen.suite.app.persistence;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.leen.suite.kernel.Ledger;
import java.math.BigDecimal;

/** 只映射可写单据头。主键和创建时间由数据库生成，领域明细从 document_read 读取。 */
@TableName("document")
class DocumentEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String kind;
    private String title;
    private String detail;
    private Integer qty;
    private BigDecimal amount;
    private String status;
    private Long parentId;
    private String owner;

    static DocumentEntity create(Ledger.Header header, Ledger.Content content) {
        var entity = new DocumentEntity();
        entity.kind = header.kind();
        entity.title = content.title();
        entity.detail = content.detail();
        entity.qty = content.qty();
        entity.amount = content.amount();
        entity.status = header.status();
        entity.parentId = header.parentId();
        entity.owner = header.actor();
        return entity;
    }

    public Long getId() {
        return id;
    }

    public String getStatus() {
        return status;
    }

    public String getDetail() {
        return detail;
    }
}
