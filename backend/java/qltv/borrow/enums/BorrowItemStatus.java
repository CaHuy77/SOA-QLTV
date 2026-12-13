// backend/java/qltv/borrow/enums/BorrowItemStatus.java
package qltv.borrow.enums;

/** Trạng thái từng cuốn trong phiếu (cột borrow_items.status). */
public enum BorrowItemStatus {
    BORROWING,   // đang mượn
    RETURNED,    // đã trả
    LOST         // mất (chưa dùng trong phạm vi SRS)
}