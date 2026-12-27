// backend/java/qltv/borrow/repository/BookCopyRepository.java
package qltv.borrow.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import qltv.borrow.entity.BookCopy;
import qltv.borrow.enums.CopyStatus;

public interface BookCopyRepository extends JpaRepository<BookCopy, Long> {

    Optional<BookCopy> findByBarcode(String barcode);

    boolean existsByBarcode(String barcode);

    List<BookCopy> findByBookId(Long bookId);

    List<BookCopy> findByBookIdOrderByIdAsc(Long bookId);

    long countByBookId(Long bookId);

    /** Số bản sao của một đầu sách theo trạng thái (vd: AVAILABLE = còn cho mượn). */
    long countByBookIdAndStatus(Long bookId, CopyStatus status);

    long countByStatus(CopyStatus status);

    /**
     * Lấy một bản sao còn trống và KHÓA dòng đó (SELECT ... FOR UPDATE)
     * để hai thủ thư không mượn trùng một bản sao (NFR13).
     * Chỉ gọi bên trong một giao dịch (@Transactional).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BookCopy> findFirstByBookIdAndStatusOrderByIdAsc(Long bookId, CopyStatus status);

    /** Thống kê tổng số bản sao và số bản sao còn trống cho nhiều đầu sách cùng lúc. */
    @Query("""
            select c.bookId as bookId,
                   count(c) as total,
                   count(case when c.status = qltv.borrow.enums.CopyStatus.AVAILABLE then 1 end) as available
            from BookCopy c
            where c.bookId in :bookIds
            group by c.bookId
            """)
    List<BookCopyCount> countByBookIds(@Param("bookIds") Collection<Long> bookIds);
}
