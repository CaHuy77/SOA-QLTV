
package qltv.statistics;

import org.springframework.stereotype.Service;

import qltv.borrow.dto.BorrowStats;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.CopyStatus;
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

        long borrowing = borrowRepository.countByStatus(BorrowStatus.BORROWING);

        long overdue = borrowRepository.countByStatus(BorrowStatus.OVERDUE);

        long returned = borrowRepository.countByStatus(BorrowStatus.RETURNED);

        long unreturned = borrowing + overdue;

        long itemsOut = borrowItemRepository.countByStatus(
                qltv.borrow.enums.BorrowItemStatus.BORROWING);

        long copiesAvailable = bookCopyRepository.countByStatus(
                CopyStatus.AVAILABLE);

        long copiesBorrowed = bookCopyRepository.countByStatus(
                CopyStatus.BORROWED);

        return new BorrowStats(
                totalBorrows,
                borrowing,
                overdue,
                returned,
                unreturned,
                itemsOut,
                copiesAvailable,
                copiesBorrowed
        );
    }
}
