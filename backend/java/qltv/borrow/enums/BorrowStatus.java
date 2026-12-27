package qltv.borrow.enums;

/** Trạng thái phiếu mượn (cột borrows.status). */
public enum BorrowStatus {
    PENDING_DEPOSIT("Chờ thanh toán cọc"),
    BORROWING("Đang mượn"),
    RETURNED("Đã trả"),
    OVERDUE("Quá hạn"),
    CANCELLED("Đã hủy");

    private final String label;

    BorrowStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
