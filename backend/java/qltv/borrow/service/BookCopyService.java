package qltv.borrow.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import qltv.book.BookRepository;
import qltv.borrow.entity.BookCopy;
import qltv.borrow.enums.CopyStatus;
import qltv.borrow.repository.BookCopyRepository;
import qltv.borrow.repository.BorrowItemRepository;

/** Quản lý các bản sao vật lý (book_copies) của đầu sách. */
@Service
public class BookCopyService {

    private static final int MAX_COPIES_PER_REQUEST = 100;

    private final BookCopyRepository bookCopyRepository;
    private final BorrowItemRepository borrowItemRepository;
    private final BookRepository bookRepository;

    public BookCopyService(BookCopyRepository bookCopyRepository,
                           BorrowItemRepository borrowItemRepository,
                           BookRepository bookRepository) {
        this.bookCopyRepository = bookCopyRepository;
        this.borrowItemRepository = borrowItemRepository;
        this.bookRepository = bookRepository;
    }

    /** Sinh một hoặc nhiều bản sao AVAILABLE với mã vạch riêng cho đầu sách. */
    @Transactional
    public List<BookCopy> createCopies(Long bookId, int quantity) {
        if (bookId == null || !bookRepository.existsById(bookId)) {
            throw new IllegalArgumentException("Không tìm thấy sách");
        }
        if (quantity < 1) {
            throw new IllegalArgumentException("Số lượng bản sao phải từ 1 trở lên");
        }
        if (quantity > MAX_COPIES_PER_REQUEST) {
            throw new IllegalArgumentException(
                    "Mỗi lần chỉ nên tạo tối đa " + MAX_COPIES_PER_REQUEST + " bản sao");
        }

        int sequence = (int) bookCopyRepository.countByBookId(bookId) + 1;
        java.util.ArrayList<BookCopy> created = new java.util.ArrayList<>();
        for (int i = 0; i < quantity; i++) {
            String barcode;
            do {
                barcode = String.format("BOOK%d-%03d", bookId, sequence++);
            } while (bookCopyRepository.existsByBarcode(barcode));

            BookCopy copy = new BookCopy();
            copy.setBookId(bookId);
            copy.setBarcode(barcode);
            copy.setStatus(CopyStatus.AVAILABLE);
            created.add(bookCopyRepository.save(copy));
        }
        return created;
    }

    /** Thêm một bản sao mới cho đầu sách. */
    @Transactional
    public BookCopy addCopy(Long bookId) {
        return createCopies(bookId, 1).get(0);
    }

    @Transactional(readOnly = true)
    public List<BookCopy> listCopies(Long bookId) {
        return bookCopyRepository.findByBookIdOrderByIdAsc(bookId);
    }

    /**
     * Cập nhật trạng thái thủ công cho bản sao chưa nằm trong phiếu mượn.
     * Không cho đổi trạng thái BORROWED/RESERVED bằng tay.
     */
    @Transactional
    public void updateStatus(Long copyId, CopyStatus newStatus) {
        BookCopy copy = findCopy(copyId);
        if (newStatus == null) {
            throw new IllegalArgumentException("Vui lòng chọn trạng thái bản sao");
        }
        if (newStatus != CopyStatus.AVAILABLE
                && newStatus != CopyStatus.DAMAGED
                && newStatus != CopyStatus.LOST) {
            throw new IllegalArgumentException(
                    "Chỉ có thể chuyển bản sao sang Còn trong kho / Hỏng / Mất");
        }
        if (copy.getStatus() == CopyStatus.BORROWED || copy.getStatus() == CopyStatus.RESERVED) {
            throw new IllegalArgumentException(
                    "Bản sao đang được mượn hoặc giữ chỗ, không thể đổi trạng thái thủ công");
        }
        copy.setStatus(newStatus);
        bookCopyRepository.save(copy);
    }

    /** Xóa bản sao nếu chưa từng được dùng trong bất kỳ phiếu mượn nào. */
    @Transactional
    public void deleteCopy(Long copyId) {
        BookCopy copy = findCopy(copyId);
        if (copy.getStatus() == CopyStatus.BORROWED || copy.getStatus() == CopyStatus.RESERVED) {
            throw new IllegalArgumentException(
                    "Bản sao đang được mượn hoặc giữ chỗ, không thể xóa");
        }
        if (borrowItemRepository.existsByCopyId(copyId)) {
            throw new IllegalArgumentException(
                    "Bản sao đã từng nằm trong phiếu mượn, không thể xóa");
        }
        bookCopyRepository.delete(copy);
    }

    private BookCopy findCopy(Long copyId) {
        return bookCopyRepository.findById(copyId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bản sao sách"));
    }
}
