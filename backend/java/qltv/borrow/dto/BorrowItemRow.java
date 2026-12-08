// backend/java/qltv/borrow/dto/BorrowItemRow.java
package qltv.borrow.dto;

import java.time.LocalDate;

import qltv.borrow.enums.BorrowItemStatus;

/** Một cuốn sách trong chi tiết phiếu mượn. */
public record BorrowItemRow(
        Long itemId,
        Long bookId,
        String bookTitle,
        String barcode,
        LocalDate returnDate,
        BorrowItemStatus status
) {
}