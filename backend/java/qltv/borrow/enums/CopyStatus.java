package qltv.borrow.enums;

/** Trạng thái bản sao sách (cột book_copies.status). */
public enum CopyStatus {
    AVAILABLE,   // còn trong kho, có thể cho mượn
    RESERVED,    // đang giữ chỗ cho phiếu chờ thanh toán cọc
    BORROWED,    // đang được mượn
    LOST,        // mất
    DAMAGED      // hỏng
}
