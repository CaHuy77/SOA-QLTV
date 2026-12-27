package qltv.borrow.enums;

/** Trạng thái tiền đặt cọc của phiếu mượn. */
public enum DepositStatus {
    UNPAID("Chưa thanh toán"),
    PAID("Đã thanh toán"),
    REFUNDED("Đã hoàn cọc"),
    PARTIALLY_REFUNDED("Hoàn một phần"),
    FORFEITED("Đã khấu trừ hết");

    private final String label;

    DepositStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
