// backend/java/qltv/borrow/dto/BorrowDetail.java
package qltv.borrow.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.DepositStatus;

/** Chi tiết một phiếu mượn, dùng cho màn hình xem, thanh toán cọc và ghi nhận trả sách. */
public record BorrowDetail(
        Long id,
        Long readerId,
        String readerCode,
        String readerName,
        String librarianName,
        LocalDate borrowDate,
        LocalDate dueDate,
        BorrowStatus status,
        BigDecimal depositAmount,
        DepositStatus depositStatus,
        LocalDateTime paidAt,
        String paymentRef,
        BigDecimal deductedAmount,
        BigDecimal refundAmount,
        LocalDateTime refundedAt,
        LocalDateTime createdAt,
        List<BorrowItemRow> items
) {
}
