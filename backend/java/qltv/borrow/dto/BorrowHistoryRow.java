package qltv.borrow.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import qltv.borrow.enums.BorrowItemStatus;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.DepositStatus;

/** Một dòng trong bảng Lịch sử giao dịch mượn - trả và tính tiền phạt. */
public record BorrowHistoryRow(
        Long borrowId,
        Long itemId,
        String readerCode,
        String readerName,
        String bookTitle,
        String barcode,
        LocalDate borrowDate,
        LocalDate dueDate,
        LocalDate returnDate,
        String statusLabel,
        BorrowItemStatus itemStatus,
        BorrowStatus borrowStatus,
        boolean overdue,
        long overdueDays,
        long fineAmount,
        long compensationAmount,
        long depositAmount,
        DepositStatus depositStatus,
        long deductedAmount,
        long refundAmount
) {
    /** Tổng tiền phạt quá hạn + bồi thường mất/hỏng của cuốn này. */
    public long totalCharge() {
        return fineAmount + compensationAmount;
    }
}
