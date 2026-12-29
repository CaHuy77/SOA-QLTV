// backend/java/qltv/borrow/repository/BorrowItemRepository.java
package qltv.borrow.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    /** Bản sao đã từng nằm trong bất kỳ phiếu mượn nào hay chưa (để chặn xóa bản sao đã dùng). */
    boolean existsByCopyId(Long copyId);

    /** Tổng số cuốn độc giả đang mượn (dùng cho quy tắc giới hạn số sách). */
    @Query("""
            select count(i) from BorrowItem i
            where i.borrow.readerId = :readerId
              and i.status = qltv.borrow.enums.BorrowItemStatus.BORROWING
            """)
    long countBorrowingByReader(@Param("readerId") Long readerId);

    /** Tổng số cuốn đang chiếm chỗ của độc giả: chờ thanh toán cọc + đang mượn. */
    @Query("""
            select count(i) from BorrowItem i
            where i.borrow.readerId = :readerId
              and i.status in :statuses
            """)
    long countActiveByReader(@Param("readerId") Long readerId,
                             @Param("statuses") Collection<BorrowItemStatus> statuses);

    long countByStatus(BorrowItemStatus status);

    /**
     * Lịch sử giao dịch theo từng cuốn sách, có lọc và phân trang ở tầng DB.
     *
     * @param q        từ khóa đã trim, rỗng = tất cả
     * @param readerId null = tất cả độc giả
     * @param status   rỗng = tất cả trạng thái; ngược lại là tên BorrowStatus
     * @param today    ngày hiện tại để xác định đang quá hạn
     */
    @Query(value = """
            SELECT b.id AS borrowId,
                   i.id AS itemId,
                   r.reader_code AS readerCode,
                   r.full_name AS readerName,
                   bk.title AS bookTitle,
                   c.barcode AS barcode,
                   b.borrow_date AS borrowDate,
                   b.due_date AS dueDate,
                   i.return_date AS returnDate,
                   i.status AS itemStatus,
                   b.status AS borrowStatus,
                   i.fine AS fine,
                   i.compensation_amount AS compensationAmount,
                   b.deposit_amount AS depositAmount,
                   b.deposit_status AS depositStatus,
                   b.deducted_amount AS deductedAmount,
                   b.refund_amount AS refundAmount
            FROM borrow_items i
            JOIN borrows b ON b.id = i.borrow_id
            JOIN readers r ON r.id = b.reader_id
            JOIN book_copies c ON c.id = i.copy_id
            JOIN books bk ON bk.id = c.book_id
            WHERE (:readerId IS NULL OR b.reader_id = :readerId)
              AND (:status = ''
                   OR (:status = 'PENDING_APPROVAL' AND b.status = 'PENDING_APPROVAL')
                   OR (:status = 'PENDING_DEPOSIT' AND b.status = 'PENDING_DEPOSIT')
                   OR (:status = 'BORROWING' AND i.status = 'BORROWING'
                       AND (b.due_date IS NULL OR b.due_date >= :today))
                   OR (:status = 'OVERDUE' AND b.status = 'OVERDUE' AND i.status = 'BORROWING')
                   OR (:status = 'RETURNED' AND i.status = 'RETURNED')
                   OR (:status = 'CANCELLED' AND b.status = 'CANCELLED')
                   OR (:status = 'REJECTED' AND b.status = 'REJECTED'))
              AND (:q = ''
                   OR LOWER(CONCAT('#', b.id)) LIKE CONCAT('%', :q, '%')
                   OR LOWER(CONCAT(b.id, '')) LIKE CONCAT('%', :q, '%')
                   OR LOWER(r.reader_code) LIKE CONCAT('%', :q, '%')
                   OR LOWER(r.full_name) LIKE CONCAT('%', :q, '%')
                   OR LOWER(bk.title) LIKE CONCAT('%', :q, '%')
                   OR LOWER(c.barcode) LIKE CONCAT('%', :q, '%'))
            ORDER BY b.id DESC, i.id ASC
            """,
            countQuery = """
            SELECT COUNT(*)
            FROM borrow_items i
            JOIN borrows b ON b.id = i.borrow_id
            JOIN readers r ON r.id = b.reader_id
            JOIN book_copies c ON c.id = i.copy_id
            JOIN books bk ON bk.id = c.book_id
            WHERE (:readerId IS NULL OR b.reader_id = :readerId)
              AND (:status = ''
                   OR (:status = 'PENDING_APPROVAL' AND b.status = 'PENDING_APPROVAL')
                   OR (:status = 'PENDING_DEPOSIT' AND b.status = 'PENDING_DEPOSIT')
                   OR (:status = 'BORROWING' AND i.status = 'BORROWING'
                       AND (b.due_date IS NULL OR b.due_date >= :today))
                   OR (:status = 'OVERDUE' AND b.status = 'OVERDUE' AND i.status = 'BORROWING')
                   OR (:status = 'RETURNED' AND i.status = 'RETURNED')
                   OR (:status = 'CANCELLED' AND b.status = 'CANCELLED')
                   OR (:status = 'REJECTED' AND b.status = 'REJECTED'))
              AND (:q = ''
                   OR LOWER(CONCAT('#', b.id)) LIKE CONCAT('%', :q, '%')
                   OR LOWER(CONCAT(b.id, '')) LIKE CONCAT('%', :q, '%')
                   OR LOWER(r.reader_code) LIKE CONCAT('%', :q, '%')
                   OR LOWER(r.full_name) LIKE CONCAT('%', :q, '%')
                   OR LOWER(bk.title) LIKE CONCAT('%', :q, '%')
                   OR LOWER(c.barcode) LIKE CONCAT('%', :q, '%'))
            """,
            nativeQuery = true)
    Page<BorrowHistoryProjection> searchHistory(@Param("q") String q,
                                                @Param("readerId") Long readerId,
                                                @Param("status") String status,
                                                @Param("today") LocalDate today,
                                                Pageable pageable);
}
