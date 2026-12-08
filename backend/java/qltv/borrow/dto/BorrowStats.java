// backend/java/qltv/borrow/dto/BorrowStats.java
package qltv.borrow.dto;

/** Số liệu mượn - trả và bản sao cho Dịch vụ thống kê (FR25, FR26). */
public record BorrowStats(
        long totalBorrows,      // tổng số phiếu (lượt mượn)
        long borrowing,         // phiếu đang mượn, chưa quá hạn
        long overdue,           // phiếu quá hạn
        long returned,          // phiếu đã trả hết
        long unreturned,        // phiếu chưa trả = đang mượn + quá hạn
        long itemsOut,          // số cuốn sách đang được mượn
        long copiesAvailable,   // số bản sao còn trong kho
        long copiesBorrowed     // số bản sao đang được mượn
) {
}
