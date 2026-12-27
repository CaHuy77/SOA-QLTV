// backend/java/qltv/borrow/dto/BorrowStats.java
package qltv.borrow.dto;

/** Số liệu mượn - trả và bản sao cho Dịch vụ thống kê (FR25, FR26). */
public record BorrowStats(
        long totalBorrows,      // tổng số phiếu không bị hủy
        long pendingDeposit,    // phiếu chờ thanh toán cọc
        long borrowing,         // phiếu đang mượn, chưa quá hạn
        long overdue,           // phiếu quá hạn
        long returned,          // phiếu đã trả hết / quyết toán xong
        long unreturned,        // phiếu chưa trả = đang mượn + quá hạn
        long itemsOut,          // số cuốn sách đang được mượn
        long copiesAvailable,   // số bản sao còn trong kho
        long copiesReserved,    // số bản sao đang giữ chỗ chờ thanh toán cọc
        long copiesBorrowed     // số bản sao đang được mượn
) {
}
