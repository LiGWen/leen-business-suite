package com.leen.suite.identity;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.leen.suite.kernel.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 只允许工作台公开参数，不提供任意 Spring 属性读写。字典项保存业务编码，不改写历史单据。 */
@Service
class SettingsService implements CommandGuard {

    record Preferences(
        String title,
        String notice,
        BigDecimal expenseLimit,
        Map<String, Map<String, String>> dictionaries
    ) {}

    private record Cache(long stamp, Preferences value) {}

    private volatile Cache cache;
    private final OptionMapper options;
    private final IdentityAudit audit;
    private final Ledger ledger;

    SettingsService(OptionMapper options, IdentityAudit audit, Ledger ledger) {
        this.options = options;
        this.audit = audit;
        this.ledger = ledger;
    }

    public List<OptionMapper.Option> read() {
        return options.selectList(Wrappers.<OptionMapper.Option>query().orderByAsc("position_no", "option_key"));
    }

    public Preferences preferences() {
        long stamp = options.stamp();
        var snapshot = cache;
        if (snapshot != null && snapshot.stamp() == stamp) return snapshot.value();
        var rows = read();
        Map<String, Map<String, String>> dictionaries = new LinkedHashMap<>();
        var params = new HashMap<String, String>();
        for (var row : rows) {
            if (row.groupKey().equals("param")) params.put(row.optionKey(), row.label());
            if (row.enabled() && row.groupKey().equals("type")) dictionaries.put(
                row.optionKey().substring(5),
                new LinkedHashMap<>()
            );
        }
        for (var row : rows) {
            var dictionary = dictionaries.get(row.groupKey());
            if (dictionary != null && row.enabled()) dictionary.put(
                row.optionKey().substring(row.groupKey().length() + 1),
                row.label()
            );
        }
        var result = new Preferences(
            params.get("param:title"),
            params.get("param:notice"),
            new BigDecimal(params.get("param:expenseLimit")),
            dictionaries
        );
        cache = new Cache(stamp, result);
        return result;
    }

    @Transactional
    public Preferences refresh() {
        cache = null;
        audit.management("刷新系统参数和字典缓存");
        return preferences();
    }

    @Transactional
    public void save(SettingsController.Update input) {
        ledger.serialize("system_option");
        String group = input.groupKey();
        String key = group + ":" + input.code();
        var old = options.selectById(key);
        if ((old == null ? 0 : old.version()) != input.version()) throw CommonError.DOCUMENT_CONFLICT.reject(
            "配置已变更，请重新加载"
        );
        String label = input.label().strip();
        if (!key.equals("param:notice") && label.isEmpty()) throw Command.invalid("请填写配置值");
        if (group.equals("param")) {
            if (old == null || !input.enabled()) throw Command.invalid("仅可编辑现有公开参数，不能停用");
            if (input.code().equals("title") && label.length() > 16) throw Command.invalid("工作台标题最多 16 字");
            if (
                input.code().equals("expenseLimit") && !label.matches("[0-9]{1,9}(\\.[0-9]{1,2})?")
            ) throw Command.invalid("费用上限应为非负金额，最多两位小数");
        } else if (group.equals("type")) {
            if (
                !input.code().matches("[a-z][a-z0-9_]{1,31}") || Set.of("param", "type").contains(input.code())
            ) throw Command.invalid("类型编码须以小写字母开头，不能使用保留名称");
        } else if (options.selectById("type:" + group) == null) throw Command.invalid("请先建立字典类型");
        var row = new OptionMapper.Option(key, group, label, input.enabled(), input.positionNo(), input.version() + 1);
        if (old == null) options.insert(row);
        else options.updateById(row);
        audit.management("修改配置 " + key + " 版本 " + row.version() + (row.enabled() ? " 启用" : " 停用"));
    }

    @Override
    public void check(Command command) {
        if (!"apply".equals(command.action())) return;
        var limit = preferences().expenseLimit();
        if (limit.signum() > 0 && command.money().compareTo(limit) > 0) throw Command.invalid(
            "申请金额超过单笔费用上限 " + limit + " 元"
        );
    }
}
