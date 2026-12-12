// backend/java/qltv/borrow/repository/BookCopyCount.java
package qltv.borrow.repository;

/** Kết quả thống kê số bản sao của một đầu sách (phục vụ FR10). */
public interface BookCopyCount {
    Long getBookId();
    Long getTotal();       // tổng số bản sao
    Long getAvailable();   // số bản sao còn có thể cho mượn
}