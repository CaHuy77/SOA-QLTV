// backend/java/qltv/borrow/enums/CopyStatus.java
package qltv.borrow.enums;

/** Trạng thái bản sao sách (cột book_copies.status). */
public enum CopyStatus {
    AVAILABLE,   // còn trong kho, có thể cho mượn
    BORROWED,    // đang được mượn
    LOST,        // mất
    DAMAGED      // hỏng
}
