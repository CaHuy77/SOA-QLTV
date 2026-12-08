// backend/java/qltv/borrow/dto/BookOption.java
package qltv.borrow.dto;

/** Một lựa chọn sách trong form lập phiếu, kèm số bản sao còn có thể cho mượn (FR10, FR24). */
public record BookOption(Long id, String title, long available) {
}
