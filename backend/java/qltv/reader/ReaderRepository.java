package qltv.reader;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import qltv.account.Account;

import java.util.Optional;

public interface ReaderRepository extends JpaRepository<Reader, Long> {

    Optional<Reader> findByReaderCode(String readerCode);

    Optional<Reader> findByAccount(Account account);

    /**
     * Khóa dòng độc giả khi lập phiếu mượn để các request đồng thời của cùng một
     * độc giả không cùng vượt quá giới hạn số cuốn được mượn.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reader r where r.id = :id")
    Optional<Reader> findByIdForUpdate(@Param("id") Long id);

    @Query("""
           select r from Reader r
           where lower(r.readerCode) like lower(concat('%', :q, '%'))
              or lower(r.fullName) like lower(concat('%', :q, '%'))
              or lower(coalesce(r.email, '')) like lower(concat('%', :q, '%'))
           """)
    Page<Reader> search(@Param("q") String q, Pageable pageable);
}
