package qltv.borrow.enums;

/** Trạng thái từng cuốn trong phiếu (cột borrow_items.status). */
public enum BorrowItemStatus {
    PENDING,     // giữ chỗ, chờ thanh toán cọc
    BORROWING,   // đang mượn
    RETURNED,    // đã trả
    LOST,        // mất
    CANCELLED    // phiếu đã hủy trước khi thanh toán
}
