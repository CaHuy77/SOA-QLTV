
package qltv.statistics;

import org.springframework.stereotype.Service;

import qltv.borrow.dto.BorrowStats;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.CopyStatus;
import qltv.borrow.enums.BorrowItemStatus;
import qltv.borrow.repository.BorrowRepository;
import qltv.borrow.repository.BorrowItemRepository;
import qltv.borrow.repository.BookCopyRepository;

@Service
public class StatisticsService {

    private final BorrowRepository borrowRepository;
    private final BorrowItemRepository borrowItemRepository;
    private final BookCopyRepository bookCopyRepository;

    public StatisticsService(
            BorrowRepository borrowRepository,
            BorrowItemRepository borrowItemRepository,
            BookCopyRepository bookCopyRepository) {

        this.borrowRepository = borrowRepository;
        this.borrowItemRepository = borrowItemRepository;
        this.bookCopyRepository = bookCopyRepository;
    }

    public BorrowStats getBorrowStats() {

        long totalBorrows = borrowRepository.count();

        long pendingDeposit = borrowRepository.countByStatus(
                BorrowStatus.PENDING_DEPOSIT);

        long borrowing = borrowRepository.countByStatus(
                BorrowStatus.BORROWING);

        long overdue = borrowRepository.countByStatus(
                BorrowStatus.OVERDUE);

        long returned = borrowRepository.countByStatus(
                BorrowStatus.RETURNED);

        long unreturned = borrowing + overdue;

        long itemsOut = borrowItemRepository.countByStatus(
                BorrowItemStatus.BORROWING);

        long copiesAvailable = bookCopyRepository.countByStatus(
                CopyStatus.AVAILABLE);

        long copiesReserved = bookCopyRepository.countByStatus(
                CopyStatus.RESERVED);

        long copiesBorrowed = bookCopyRepository.countByStatus(
                CopyStatus.BORROWED);

        return new BorrowStats(
                totalBorrows,
                pendingDeposit,
                borrowing,
                overdue,
                returned,
                unreturned,
                itemsOut,
                copiesAvailable,
                copiesReserved,
                copiesBorrowed
        );
    }
}
