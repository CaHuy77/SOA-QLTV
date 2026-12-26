// backend/java/qltv/borrow/repository/BorrowItemRepository.java
package qltv.borrow.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import qltv.borrow.entity.BorrowItem;
import qltv.borrow.enums.BorrowItemStatus;

public interface BorrowItemRepository extends JpaRepository<BorrowItem, Long> {

    List<BorrowItem> findByBorrowId(Long borrowId);

    /** Số cuốn trong phiếu chưa trả (khi bằng 0 thì phiếu chuyển sang RETURNED). */
    long countByBorrowIdAndStatus(Long borrowId, BorrowItemStatus status);

    /** Bản sao này đang nằm trong một phiếu chưa trả hay không. */
    boolean existsByCopyIdAndStatus(Long copyId, BorrowItemStatus status);

    /** Tổng số cuốn độc giả đang mượn (dùng cho quy tắc giới hạn số sách). */
    @Query("""
            select count(i) from BorrowItem i
            where i.borrow.readerId = :readerId
              and i.status = qltv.borrow.enums.BorrowItemStatus.BORROWING
            """)
    long countBorrowingByReader(@Param("readerId") Long readerId);
    long countByStatus(BorrowItemStatus status);
}