// backend/java/qltv/borrow/dto/BorrowRow.java
package qltv.borrow.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.DepositStatus;

/** Một dòng trong danh sách phiếu mượn (FR21, FR23, FR24). */
public record BorrowRow(
        Long id,
        String readerCode,
        String readerName,
        LocalDate borrowDate,
        LocalDate dueDate,
        BorrowStatus status,
        int totalItems,
        int returnedItems,
        List<String> bookTitles,
        BigDecimal depositAmount,
        DepositStatus depositStatus
) {
}
