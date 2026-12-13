// backend/java/qltv/borrow/enums/BorrowStatus.java
package qltv.borrow.enums;

/** Trạng thái phiếu mượn (cột borrows.status). */
public enum BorrowStatus {
    BORROWING,   // đang mượn
    RETURNED,    // đã trả hết
    OVERDUE      // quá hạn
}
