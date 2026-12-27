package qltv.dashboard;

import org.springframework.stereotype.Service;

import qltv.book.BookRepository;
import qltv.reader.ReaderRepository;
import qltv.borrow.repository.BorrowRepository;
import qltv.borrow.repository.BookCopyRepository;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.CopyStatus;

@Service
public class DashboardService {

    private final BookRepository bookRepository;
    private final ReaderRepository readerRepository;
    private final BorrowRepository borrowRepository;
    private final BookCopyRepository bookCopyRepository;

    public DashboardService(
            BookRepository bookRepository,
            ReaderRepository readerRepository,
            BorrowRepository borrowRepository,
            BookCopyRepository bookCopyRepository) {

        this.bookRepository = bookRepository;
        this.readerRepository = readerRepository;
        this.borrowRepository = borrowRepository;
        this.bookCopyRepository = bookCopyRepository;
    }

    public long getTotalBooks() {
        return bookRepository.count();
    }

    public long getTotalReaders() {
        return readerRepository.count();
    }

    public long getTotalBorrows() {
        return borrowRepository.count();
    }

    public long getBorrowing() {
        return borrowRepository.countByStatus(BorrowStatus.BORROWING);
    }

    public long getOverdue() {
        return borrowRepository.countByStatus(BorrowStatus.OVERDUE);
    }

    public long getReturned() {
        return borrowRepository.countByStatus(BorrowStatus.RETURNED);
    }

    public long getCopiesAvailable() {
        return bookCopyRepository.countByStatus(CopyStatus.AVAILABLE);
    }

    public long getCopiesBorrowed() {
        return bookCopyRepository.countByStatus(CopyStatus.BORROWED);
    }
}