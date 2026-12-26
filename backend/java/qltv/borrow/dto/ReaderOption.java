// backend/java/qltv/borrow/dto/ReaderOption.java
package qltv.borrow.dto;

/** Một lựa chọn độc giả trong form lập phiếu. */
public record ReaderOption(Long id, String readerCode, String fullName) {
}
