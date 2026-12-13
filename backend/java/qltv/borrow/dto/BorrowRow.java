// backend/java/qltv/borrow/dto/BorrowRow.java
package qltv.borrow.dto;

import java.time.LocalDate;
import java.util.List;

import qltv.borrow.enums.BorrowStatus;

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
        List<String> bookTitles
) {
}
