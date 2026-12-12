package qltv.borrow.dto;

import java.time.LocalDate;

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
        boolean overdue,
        long overdueDays,
        long fineAmount
) {
}