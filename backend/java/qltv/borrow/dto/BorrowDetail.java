// backend/java/qltv/borrow/dto/BorrowDetail.java
package qltv.borrow.dto;

import java.time.LocalDate;
import java.util.List;

import qltv.borrow.enums.BorrowStatus;

/** Chi tiết một phiếu mượn, dùng cho màn hình xem và ghi nhận trả sách. */
public record BorrowDetail(
        Long id,
        Long readerId,
        String readerCode,
        String readerName,
        String librarianName,
        LocalDate borrowDate,
        LocalDate dueDate,
        BorrowStatus status,
        List<BorrowItemRow> items
) {
}
