package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.leen.suite.kernel.*;
import java.util.List;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 组织岗位只描述人员职责，不将任职自动转换成业务权限。密码摘要只写入，不出现在管理视图。 */
@Service
class ProfileService {

    private final StaffMapper staff;
    private final PositionMapper positions;
    private final Ledger ledger;
    private final PasswordEncoder encoder;
    private final IdentityAudit audit;

    private final AdminViews views;

    ProfileService(
        AdminViews views,
        StaffMapper staff,
        PositionMapper positions,
        Ledger ledger,
        PasswordEncoder encoder,
        IdentityAudit audit
    ) {
        this.views = views;
        this.staff = staff;
        this.positions = positions;
        this.ledger = ledger;
        this.encoder = encoder;
        this.audit = audit;
    }

    record State(List<AdminViews.Person> users, List<AdminViews.Position> positions) {}

    public State read() {
        var people = staff.selectList(Wrappers.lambdaQuery(StaffEntity.class).orderByAsc(StaffEntity::getUsername));
        return new State(views.people(people), views.positions(positions.selectList(null)));
    }

    @Transactional
    public void position(ProfileController.Post input) {
        ledger.serialize("directory_tree");
        if (
            !input.enabled() &&
            staff.exists(Wrappers.lambdaQuery(StaffEntity.class).eq(StaffEntity::getPositionCode, input.code()))
        ) throw Command.invalid("请先解除岗位下的人员关联");
        var position = new PositionMapper.Position(input.code(), input.label().strip(), input.enabled());
        try {
            if (positions.selectById(input.code()) == null) positions.insert(position);
            else positions.updateById(position);
        } catch (DuplicateKeyException duplicate) {
            throw Command.invalid("岗位名称重复");
        }
        audit.management("保存岗位 " + input.code() + (input.enabled() ? " 启用" : " 停用"));
    }

    @Transactional
    public void profile(String username, ProfileController.Profile input) {
        ledger.serialize("directory_tree");
        if (input.positionCode() != null) {
            var position = positions.selectById(input.positionCode());
            if (position == null || !position.enabled()) throw Command.invalid("请选择已启用的岗位");
        }
        var change = Wrappers.lambdaUpdate(StaffEntity.class)
            .eq(StaffEntity::getUsername, username)
            .eq(StaffEntity::getEditVersion, input.version())
            .setIncrBy(StaffEntity::getEditVersion, 1)
            .set(StaffEntity::getDisplayName, input.displayName().strip())
            .set(StaffEntity::getContact, input.contact().strip())
            .set(StaffEntity::getPositionCode, input.positionCode())
            .setIncrBy(StaffEntity::getRevision, 1);
        if (staff.update(null, change) != 1) throw stale();
        audit.management(
            "更新资料 " + username + " 岗位 " + (input.positionCode() == null ? "未分配" : input.positionCode())
        );
    }

    @Transactional
    public void reset(String username, ProfileController.Reset input) {
        if (!AccountLookup.validPassword(input.password())) throw Command.invalid(
            "密码至少 12 字符且不超过 72 个 UTF-8 字节"
        );
        var change = Wrappers.lambdaUpdate(StaffEntity.class)
            .eq(StaffEntity::getUsername, username)
            .eq(StaffEntity::getEditVersion, input.version())
            .setIncrBy(StaffEntity::getEditVersion, 1)
            .set(StaffEntity::getPasswordHash, encoder.encode(input.password()))
            .setIncrBy(StaffEntity::getRevision, 1);
        if (staff.update(null, change) != 1) throw stale();
        audit.management("重置个人账号密码 " + username);
    }

    private BusinessException stale() {
        return CommonError.DOCUMENT_CONFLICT.reject("账号不存在或已变更，请刷新");
    }
}
