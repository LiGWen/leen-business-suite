package com.leen.suite.manufacturing.repository;

import com.leen.suite.kernel.Row;
import com.leen.suite.manufacturing.domain.MovementType;
import com.leen.suite.persistence.QueryWindow;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 实收实发只追加流水，来源单号唯一；依赖调用方锁定原料范围或成品批次。 */
@Repository
public class StockLedger {

    private final StockMapper stock;

    StockLedger(StockMapper stock) {
        this.stock = stock;
    }

    public void post(Row source, MovementType type, String actor) {
        stock.insert(
            new StockMapper.MovementEntity(
                source.id(),
                type,
                source.title(),
                type.signedUnits(source.kind(), source.qty()),
                actor
            )
        );
    }

    public record Balance(String code, long onHand, long reserved, long available) {}

    public record Movement(long sourceId, MovementType type, String item, int delta, String actor, OffsetDateTime at) {}

    public long availableRaw(String code) {
        return stock.availableRaw(code);
    }

    public List<Balance> balances() {
        return stock.balances();
    }

    public long finishedOnHand() {
        return stock.finishedOnHand();
    }

    public List<Movement> recent(String keyword, int offset, int limit) {
        return recent(com.leen.suite.kernel.ResourceAccess.Owners.all(), keyword, offset, limit);
    }

    public List<Movement> recent(
        com.leen.suite.kernel.ResourceAccess.Owners owners,
        String keyword,
        int offset,
        int limit
    ) {
        return stock.recent(owners, keyword, new QueryWindow<>(offset, limit));
    }
}
