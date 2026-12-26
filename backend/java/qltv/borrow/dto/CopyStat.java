// backend/java/qltv/borrow/dto/CopyStat.java
package qltv.borrow.dto;

/** Số bản sao của một đầu sách: tổng và còn có thể cho mượn (FR10). */
public record CopyStat(long total, long available) {
}
