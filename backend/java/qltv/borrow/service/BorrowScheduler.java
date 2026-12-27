package qltv.borrow.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Tác vụ định kỳ: đồng bộ quá hạn và tự hủy phiếu chờ cọc quá hạn giữ chỗ. */
@Component
public class BorrowScheduler {

    private final BorrowService borrowService;

    public BorrowScheduler(BorrowService borrowService) {
        this.borrowService = borrowService;
    }

    /** Đầu mỗi ngày chuyển các phiếu đang mượn đã quá hạn sang OVERDUE. */
    @Scheduled(cron = "0 0 0 * * *")
    public void markOverdueDaily() {
        borrowService.syncOverdue();
    }

    /** Mỗi 10 phút hủy các phiếu chờ thanh toán cọc đã quá thời gian giữ chỗ. */
    @Scheduled(fixedDelay = 600_000, initialDelay = 60_000)
    public void expirePendingBorrows() {
        borrowService.expirePendingBorrows();
    }
}
