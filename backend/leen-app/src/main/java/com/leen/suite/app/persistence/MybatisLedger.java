package com.leen.suite.app.persistence;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.leen.suite.kernel.Command;
import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

/** 共享单据仓储。锁、领域明细、状态变更和事件账使用 Workflow 的同一事务。 */
@Repository
public class MybatisLedger implements Ledger {

    private static final Set<String> TYPED = Set.of("lead", "contact", "order", "work");
    private final DocumentMapper documents;
    private final BusinessEventMapper events;

    MybatisLedger(DocumentMapper documents, BusinessEventMapper events) {
        this.documents = documents;
        this.events = events;
    }

    @Override
    public Row lock(Long id, String kind, String status) {
        if (id == null) throw Command.invalid("请选择单据");
        if (documents.lockDocument(id) == null) throw Command.invalid("找不到单据");
        Row r = find(id);
        if (
            (!kind.equals(r.kind()) && !kind.equals("approval")) || !status.equals(r.status())
        ) throw new ResponseStatusException(HttpStatus.CONFLICT, "单据类型或状态不符，请刷新后重试");
        return r;
    }

    @Override
    public Row insert(Header header, Content content) {
        if (TYPED.contains(header.kind())) throw new IllegalArgumentException(
            "请通过领域仓储创建单据：" + header.kind()
        );
        return find(insertHeader(header, content));
    }

    @Override
    public long open(Header header, String remark) {
        if (!TYPED.contains(header.kind())) throw new IllegalArgumentException("未注册的领域单据：" + header.kind());
        return insertHeader(header, Content.units("", remark, 0));
    }

    private long insertHeader(Header header, Content content) {
        var entity = DocumentEntity.create(header, content);
        documents.insert(entity);
        return entity.getId();
    }

    @Override
    public Row child(Row parent, String kind, int qty, String status, String actor) {
        return insert(
            new Header(kind, status, parent.id(), actor),
            Content.units(parent.title(), parent.detail(), qty)
        );
    }

    @Override
    public List<Row> children(long id, String kind) {
        return documents.children(id, kind);
    }

    @Override
    public List<Row> lookup(String kind, String title, String status) {
        return documents.lookup(kind, title, status);
    }

    @Override
    public void serialize(String scope) {
        if (documents.lockDefinition(scope) == null) throw new IllegalStateException("缺少定义锁：" + scope);
    }

    @Override
    public Row find(long id) {
        Row row = documents.snapshot(id);
        if (row == null) throw Command.invalid("找不到单据");
        return row;
    }

    @Override
    public Row move(Row r, String state) {
        return change(r.id(), state, null);
    }

    @Override
    public Row resolve(Row r, String state, String note) {
        String text = r.detail() + " · " + note;
        if (text.length() > 600) throw Command.invalid("原说明和处理意见合计过长");
        return change(r.id(), state, text);
    }

    private Row change(long id, String state, String detail) {
        var update = Wrappers.lambdaUpdate(DocumentEntity.class)
            .eq(DocumentEntity::getId, id)
            .set(DocumentEntity::getStatus, state)
            .set(detail != null, DocumentEntity::getDetail, detail);
        if (documents.update(null, update) != 1) throw Command.invalid("找不到单据");
        return find(id);
    }

    @Override
    public int remaining(Row parent, String kind) {
        return parent.qty() - documents.childUnits(parent.id(), kind);
    }

    @Override
    public void audit(String actor, Command cmd, Row result) {
        events.insert(new BusinessEventMapper.Event(actor, cmd.action(), result.id(), cmd.detail()));
    }
}
