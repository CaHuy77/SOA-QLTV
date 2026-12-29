// backend/java/qltv/borrow/repository/BorrowRepository.java
package qltv.borrow.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import qltv.borrow.entity.Borrow;
import qltv.borrow.enums.BorrowStatus;

public interface BorrowRepository extends JpaRepository<Borrow, Long> {

    /** Lấy phiếu kèm các dòng sách (open-in-view đang tắt nên phải fetch sẵn). */
    @Query("select b from Borrow b left join fetch b.items where b.id = :id")
    Optional<Borrow> findWithItemsById(@Param("id") Long id);

    /** Lấy phiếu và KHÓA dòng (SELECT ... FOR UPDATE) khi ghi nhận trả sách / thanh toán / hủy. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Borrow b where b.id = :id")
    Optional<Borrow> findByIdForUpdate(@Param("id") Long id);

    /** Chuyển các phiếu đang mượn đã quá hạn sang OVERDUE. Trả về số phiếu được cập nhật. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Borrow b
            set b.status = qltv.borrow.enums.BorrowStatus.OVERDUE
            where b.status = qltv.borrow.enums.BorrowStatus.BORROWING
              and b.dueDate < :today
            """)
    int markOverdue(@Param("today") LocalDate today);

    /**
     * Tìm phiếu theo mã phiếu / mã hoặc tên độc giả / tên sách / mã vạch, lọc theo độc giả và trạng thái.
     * Mới nhất xếp trước.
     */
    @Query(value = """
            select b from Borrow b, Reader r
            where r.id = b.readerId
              and (:readerId is null or b.readerId = :readerId)
              and (:status is null or b.status = :status)
              and (:q = ''
                   or str(b.id) like concat('%', :q, '%')
                   or lower(r.readerCode) like lower(concat('%', :q, '%'))
                   or lower(r.fullName) like lower(concat('%', :q, '%'))
                   or exists (
                       select 1 from BorrowItem i, BookCopy c, Book bk
                       where i.borrow = b
                         and c.id = i.copyId
                         and bk.id = c.bookId
                         and (lower(bk.title) like lower(concat('%', :q, '%'))
                              or lower(c.barcode) like lower(concat('%', :q, '%')))
                   ))
            order by b.id desc
            """,
            countQuery = """
            select count(b) from Borrow b, Reader r
            where r.id = b.readerId
              and (:readerId is null or b.readerId = :readerId)
              and (:status is null or b.status = :status)
              and (:q = ''
                   or str(b.id) like concat('%', :q, '%')
                   or lower(r.readerCode) like lower(concat('%', :q, '%'))
                   or lower(r.fullName) like lower(concat('%', :q, '%'))
                   or exists (
                       select 1 from BorrowItem i, BookCopy c, Book bk
                       where i.borrow = b
                         and c.id = i.copyId
                         and bk.id = c.bookId
                         and (lower(bk.title) like lower(concat('%', :q, '%'))
                              or lower(c.barcode) like lower(concat('%', :q, '%')))
                   ))
            """)
    Page<Borrow> search(@Param("q") String q,
                        @Param("readerId") Long readerId,
                        @Param("status") BorrowStatus status,
                        Pageable pageable);

    Page<Borrow> findByReaderId(Long readerId, Pageable pageable);

    Page<Borrow> findByStatus(BorrowStatus status, Pageable pageable);

    /** Số phiếu của độc giả theo các trạng thái (vd: đang mượn / quá hạn). */
    long countByReaderIdAndStatusIn(Long readerId, Collection<BorrowStatus> statuses);

    /** Độc giả có phiếu chưa trả mà đã quá hạn hay không (điều kiện chặn mượn). */
    boolean existsByReaderIdAndStatusInAndDueDateBefore(
            Long readerId, Collection<BorrowStatus> statuses, LocalDate date);

    /** Các phiếu đang mượn nhưng đã quá hạn (FR21, FR26). */
    List<Borrow> findByStatusAndDueDateBefore(BorrowStatus status, LocalDate date);

    /** Các phiếu chờ thanh toán cọc đã tạo trước thời điểm cutoff. */
    List<Borrow> findByStatusAndCreatedAtBefore(BorrowStatus status, LocalDateTime cutoff);

    long countByStatus(BorrowStatus status);

    long countByStatusNot(BorrowStatus status);

    long countByStatusNotIn(Collection<BorrowStatus> statuses);
}
