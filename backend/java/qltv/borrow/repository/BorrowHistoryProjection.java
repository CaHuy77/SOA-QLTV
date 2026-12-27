// backend/java/qltv/borrow/repository/BorrowHistoryProjection.java
package qltv.borrow.repository;

import java.time.LocalDate;

/** Kết quả native query cho một dòng lịch sử giao dịch mượn - trả. */
public interface BorrowHistoryProjection {

    Long getBorrowId();

    Long getItemId();

    String getReaderCode();

    String getReaderName();

    String getBookTitle();

    String getBarcode();

    LocalDate getBorrowDate();

    LocalDate getDueDate();

    LocalDate getReturnDate();

    String getItemStatus();

    String getBorrowStatus();

    java.math.BigDecimal getFine();

    java.math.BigDecimal getCompensationAmount();

    java.math.BigDecimal getDepositAmount();

    String getDepositStatus();

    java.math.BigDecimal getDeductedAmount();

    java.math.BigDecimal getRefundAmount();
}
