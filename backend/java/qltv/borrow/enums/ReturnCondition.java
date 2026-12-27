package qltv.borrow.enums;

/** Tình trạng sách khi ghi nhận trả. */
public enum ReturnCondition {
    NORMAL("Bình thường"),
    DAMAGED("Hỏng"),
    LOST("Mất");

    private final String label;

    ReturnCondition(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
