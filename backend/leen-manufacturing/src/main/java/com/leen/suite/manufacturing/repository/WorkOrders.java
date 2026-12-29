package com.leen.suite.manufacturing.repository;

import com.leen.suite.kernel.Ledger;
import com.leen.suite.kernel.Row;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Repository;

/** 手工排产、自动排程、补产和返工使用同一入口；原工单和补产工单都指向同一销售订单。 */
@Repository
public class WorkOrders {

    private final Ledger ledger;
    private final WorkOrderMapper orders;
    private final ReservationMapper reservations;

    WorkOrders(Ledger ledger, WorkOrderMapper orders, ReservationMapper reservations) {
        this.ledger = ledger;
        this.orders = orders;
        this.reservations = reservations;
    }

    public record Capacity(long id, String title, int qty, LocalDate lastDay) {}

    public record Slot(long line, String name, LocalDate start, LocalDate end) {}

    public List<Capacity> capacities() {
        return reservations.capacities();
    }

    public void reserveLine(long workId, long productId, Slot slot) {
        reservations.insert(
            new ReservationMapper.Reservation(workId, slot.line(), productId, slot.start(), slot.end())
        );
    }

    public Row create(String product, String remark, int units, long orderId, String actor) {
        long id = ledger.open(new Ledger.Header("work", "待开工", orderId, actor), remark);
        orders.insert(new WorkOrderMapper.WorkOrder(id, orderId, product, units));
        return ledger.find(id);
    }
}
