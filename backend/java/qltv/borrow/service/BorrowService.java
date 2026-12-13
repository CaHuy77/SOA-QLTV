// backend/java/qltv/borrow/service/BorrowService.java
package qltv.borrow.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import qltv.account.Account;
import qltv.account.AccountRepository;
import qltv.book.Book;
import qltv.book.BookRepository;
import qltv.borrow.dto.BookOption;
import qltv.borrow.dto.BorrowDetail;
import qltv.borrow.dto.BorrowItemRow;
import qltv.borrow.dto.BorrowRow;
import qltv.borrow.dto.BorrowStats;
import qltv.borrow.dto.CopyStat;
import qltv.borrow.dto.ReaderOption;
import qltv.borrow.entity.BookCopy;
import qltv.borrow.entity.Borrow;
import qltv.borrow.entity.BorrowItem;
import qltv.borrow.enums.BorrowItemStatus;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.CopyStatus;
import qltv.borrow.repository.BookCopyCount;
import qltv.borrow.repository.BookCopyRepository;
import qltv.borrow.repository.BorrowItemRepository;
import qltv.borrow.repository.BorrowRepository;
import qltv.reader.Reader;
import qltv.reader.ReaderRepository;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import qltv.borrow.dto.BorrowHistoryRow;

/** Dịch vụ mượn - trả sách (FR16 - FR21). */
@Service
public class BorrowService {

    /** Thời hạn mượn mặc định, tính bằng ngày. */
    public static final int LOAN_DAYS = 14;

    /** Số cuốn tối đa một độc giả được mượn cùng lúc. */
    public static final int MAX_ACTIVE_ITEMS = 5;

    /** Các trạng thái phiếu mà độc giả vẫn chưa trả hết sách. */
    private static final List<BorrowStatus> UNRETURNED =
            List.of(BorrowStatus.BORROWING, BorrowStatus.OVERDUE);

    private final BorrowRepository borrowRepository;
    private final BorrowItemRepository borrowItemRepository;
    private final BookCopyRepository bookCopyRepository;
    private final ReaderRepository readerRepository;
    private final BookRepository bookRepository;
    private final AccountRepository accountRepository;

    public BorrowService(BorrowRepository borrowRepository,
                         BorrowItemRepository borrowItemRepository,
                         BookCopyRepository bookCopyRepository,
                         ReaderRepository readerRepository,
                         BookRepository bookRepository,
                         AccountRepository accountRepository) {
        this.borrowRepository = borrowRepository;
        this.borrowItemRepository = borrowItemRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.readerRepository = readerRepository;
        this.bookRepository = bookRepository;
        this.accountRepository = accountRepository;
    }

    // =====================================================================
    // LẬP PHIẾU MƯỢN  (FR16, FR17, FR18, FR20)
    // =====================================================================

    /**
     * Lập phiếu mượn cho độc giả.
     *
     * @param readerId    id độc giả (readers.id)
     * @param bookIds     các đầu sách muốn mượn (books.id), mỗi đầu sách một cuốn
     * @param librarianId id tài khoản thủ thư lập phiếu (accounts.id)
     * @return id phiếu mượn vừa tạo
     * @throws IllegalArgumentException khi không đủ điều kiện mượn (message tiếng Việt)
     */
    @Transactional
    public Long createBorrow(Long readerId, List<Long> bookIds, Long librarianId) {

        // ---- 1. Kiểm tra dữ liệu đầu vào ----
        if (readerId == null) {
            throw new IllegalArgumentException("Vui lòng chọn độc giả");
        }

        List<Long> chosen = bookIds == null
                ? List.of()
                : bookIds.stream().filter(Objects::nonNull).toList();

        if (chosen.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất một cuốn sách");
        }

        Set<Long> distinct = new HashSet<>(chosen);
        if (distinct.size() != chosen.size()) {
            throw new IllegalArgumentException(
                    "Không được chọn trùng một đầu sách trong cùng một phiếu");
        }

        // Khóa theo thứ tự id tăng dần để hai giao dịch không khóa chéo nhau (deadlock)
        List<Long> sortedBookIds = distinct.stream().sorted().toList();

        // ---- 2. Kiểm tra độc giả (FR17) ----
        Reader reader = readerRepository.findById(readerId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy độc giả"));

        if (!reader.isActive()) {
            throw new IllegalArgumentException("Thẻ độc giả đã bị khóa, không thể mượn sách");
        }

        LocalDate today = LocalDate.now();

        if (borrowRepository.existsByReaderIdAndStatusInAndDueDateBefore(
                readerId, UNRETURNED, today)) {
            throw new IllegalArgumentException(
                    "Độc giả đang có sách quá hạn chưa trả, không thể mượn thêm");
        }

        long borrowing = borrowItemRepository.countBorrowingByReader(readerId);
        if (borrowing + sortedBookIds.size() > MAX_ACTIVE_ITEMS) {
            throw new IllegalArgumentException(
                    "Độc giả đang mượn " + borrowing + " cuốn, chỉ được mượn tối đa "
                            + MAX_ACTIVE_ITEMS + " cuốn cùng lúc");
        }

        // ---- 3. Kiểm tra sách, giữ bản sao còn trống (FR17, FR20) ----
        Borrow borrow = new Borrow();
        borrow.setReaderId(readerId);
        borrow.setLibrarianId(librarianId);
        borrow.setBorrowDate(today);
        borrow.setDueDate(today.plusDays(LOAN_DAYS));
        borrow.setStatus(BorrowStatus.BORROWING);

        for (Long bookId : sortedBookIds) {
            Book book = bookRepository.findById(bookId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Không tìm thấy sách có mã " + bookId));

            // Có khóa dòng: hai thủ thư cùng mượn một cuốn cuối cùng thì chỉ một người được (NFR13)
            BookCopy copy = bookCopyRepository
                    .findFirstByBookIdAndStatusOrderByIdAsc(bookId, CopyStatus.AVAILABLE)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Sách \"" + book.getTitle() + "\" hiện không còn bản nào để mượn"));

            copy.setStatus(CopyStatus.BORROWED);
            bookCopyRepository.save(copy);

            BorrowItem item = new BorrowItem();
            item.setCopyId(copy.getId());
            item.setStatus(BorrowItemStatus.BORROWING);
            borrow.addItem(item);
        }

        // ---- 4. Lưu phiếu và các dòng sách (FR18) ----
        // Nếu bất kỳ bước nào ở trên lỗi, cả giao dịch bị hủy: không có bản sao nào bị đổi trạng thái (NFR20)
        return borrowRepository.save(borrow).getId();
    }

    // =====================================================================
    // GHI NHẬN TRẢ SÁCH  (FR19, FR20)
    // =====================================================================

    /** Trả một cuốn trong phiếu. Phiếu thành RETURNED khi mọi cuốn đã được trả. */
    @Transactional
    public void returnItem(Long borrowId, Long itemId) {
        Borrow borrow = lockBorrow(borrowId);

        BorrowItem item = borrow.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Không tìm thấy cuốn sách này trong phiếu mượn"));

        if (item.getStatus() != BorrowItemStatus.BORROWING) {
            throw new IllegalArgumentException("Cuốn sách này đã được trả trước đó");
        }

        giveBack(item, LocalDate.now());

        boolean allReturned = borrow.getItems().stream()
                .noneMatch(i -> i.getStatus() == BorrowItemStatus.BORROWING);
        if (allReturned) {
            borrow.setStatus(BorrowStatus.RETURNED);
        }
    }

    /** Trả tất cả các cuốn còn lại của phiếu. */
    @Transactional
    public void returnAll(Long borrowId) {
        Borrow borrow = lockBorrow(borrowId);

        List<BorrowItem> pending = borrow.getItems().stream()
                .filter(i -> i.getStatus() == BorrowItemStatus.BORROWING)
                .toList();

        if (pending.isEmpty()) {
            throw new IllegalArgumentException("Phiếu mượn này đã được trả hết");
        }

        LocalDate today = LocalDate.now();
        pending.forEach(item -> giveBack(item, today));

        borrow.setStatus(BorrowStatus.RETURNED);
    }

    private Borrow lockBorrow(Long borrowId) {
        return borrowRepository.findByIdForUpdate(borrowId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu mượn"));
    }

    /** Ghi ngày trả và trả bản sao về trạng thái còn trong kho. */
    private void giveBack(BorrowItem item, LocalDate today) {
        item.setStatus(BorrowItemStatus.RETURNED);
        item.setReturnDate(today);

        BookCopy copy = bookCopyRepository.findById(item.getCopyId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bản sao sách"));
        copy.setStatus(CopyStatus.AVAILABLE);
        bookCopyRepository.save(copy);
    }
    // =====================================================================
    // DỮ LIỆU CHO FORM LẬP PHIẾU
    // =====================================================================

    /** Độc giả còn hoạt động, sắp theo mã thẻ. */
    @Transactional(readOnly = true)
    public List<ReaderOption> findActiveReaders() {
        return readerRepository.findAll(Sort.by("readerCode")).stream()
                .filter(Reader::isActive)
                .map(r -> new ReaderOption(r.getId(), r.getReaderCode(), r.getFullName()))
                .toList();
    }

    /** Tất cả đầu sách kèm số bản sao còn trống; sách hết bản có available = 0. */
    @Transactional(readOnly = true)
    public List<BookOption> findBookOptions() {
        List<Book> books = bookRepository.findAll(Sort.by("title"));
        if (books.isEmpty()) {
            return List.of();
        }

        Map<Long, Long> available = bookCopyRepository
                .countByBookIds(books.stream().map(Book::getId).toList())
                .stream()
                .collect(Collectors.toMap(BookCopyCount::getBookId, BookCopyCount::getAvailable));

        return books.stream()
                .map(b -> new BookOption(b.getId(), b.getTitle(),
                        available.getOrDefault(b.getId(), 0L)))
                .toList();
    }
        // =====================================================================
    // DỮ LIỆU CHO CÁC CHỨC NĂNG KHÁC (SÁCH, THỐNG KÊ)
    // =====================================================================

    /** Số bản sao (tổng / còn trống) của nhiều đầu sách cùng lúc. Sách chưa có bản sao thì không có trong map. */
    @Transactional(readOnly = true)
    public Map<Long, CopyStat> copyCountsOf(Collection<Long> bookIds) {
        if (bookIds == null || bookIds.isEmpty()) {
            return Map.of();
        }

        return bookCopyRepository.countByBookIds(bookIds).stream()
                .collect(Collectors.toMap(
                        BookCopyCount::getBookId,
                        c -> new CopyStat(c.getTotal(), c.getAvailable())));
    }

    /** Thống kê mượn - trả (FR25, FR26). Cập nhật phiếu quá hạn trước khi đếm. */
    @Transactional
    public BorrowStats getStats() {
        borrowRepository.markOverdue(LocalDate.now());

        long borrowing = borrowRepository.countByStatus(BorrowStatus.BORROWING);
        long overdue = borrowRepository.countByStatus(BorrowStatus.OVERDUE);
        long returned = borrowRepository.countByStatus(BorrowStatus.RETURNED);

        return new BorrowStats(
                borrowRepository.count(),
                borrowing,
                overdue,
                returned,
                borrowing + overdue,
                borrowItemRepository.countByStatus(BorrowItemStatus.BORROWING),
                bookCopyRepository.countByStatus(CopyStatus.AVAILABLE),
                bookCopyRepository.countByStatus(CopyStatus.BORROWED));
    }
    // =====================================================================
    // TRA CỨU PHIẾU MƯỢN  (FR21, FR23, FR24)
    // =====================================================================

    /**
     * Danh sách phiếu mượn có phân trang, mới nhất trước.
     *
     * @param q        từ khóa theo mã hoặc tên độc giả (rỗng = tất cả)
     * @param status   lọc theo trạng thái phiếu (null = tất cả)
     * @param readerId chỉ lấy phiếu của độc giả này (null = tất cả); controller dùng khi vai trò là Độc giả
     * @param page     số trang, bắt đầu từ 0
     */
    @Transactional
    public Page<BorrowRow> search(String q, BorrowStatus status, Long readerId, int page) {
        // Đồng bộ trạng thái quá hạn trước khi đọc để lọc và hiển thị đúng
        borrowRepository.markOverdue(LocalDate.now());

        String keyword = q == null ? "" : q.trim();
        if (page < 0) {
            page = 0;
        }

        Page<Borrow> data = borrowRepository.search(
                keyword, readerId, status, PageRequest.of(page, 10));

        // Tra cứu hàng loạt để tránh truy vấn lặp theo từng dòng
        Map<Long, Reader> readers = readerRepository
                .findAllById(data.stream().map(Borrow::getReaderId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Reader::getId, Function.identity()));

        Map<Long, BookCopy> copies = bookCopyRepository
                .findAllById(data.stream()
                        .flatMap(b -> b.getItems().stream())
                        .map(BorrowItem::getCopyId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(BookCopy::getId, Function.identity()));

        Map<Long, String> titles = bookRepository
                .findAllById(copies.values().stream()
                        .map(BookCopy::getBookId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Book::getId, Book::getTitle));

        return data.map(b -> toRow(b, readers, copies, titles));
    }

    /** Chi tiết một phiếu mượn. */
    @Transactional
    public BorrowDetail findDetail(Long id) {
        borrowRepository.markOverdue(LocalDate.now());

        Borrow borrow = borrowRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu mượn"));

        Reader reader = readerRepository.findById(borrow.getReaderId()).orElse(null);
        String librarianName = accountRepository.findById(borrow.getLibrarianId())
                .map(Account::getFullName)
                .orElse("—");

        List<BorrowItemRow> items = borrow.getItems().stream()
                .map(item -> {
                    BookCopy copy = bookCopyRepository.findById(item.getCopyId()).orElse(null);
                    Long bookId = copy == null ? null : copy.getBookId();
                    String title = bookId == null ? "—"
                            : bookRepository.findById(bookId).map(Book::getTitle).orElse("—");

                    return new BorrowItemRow(
                            item.getId(),
                            bookId,
                            title,
                            copy == null ? "—" : copy.getBarcode(),
                            item.getReturnDate(),
                            item.getStatus());
                })
                .toList();

        return new BorrowDetail(
                borrow.getId(),
                borrow.getReaderId(),
                reader == null ? "—" : reader.getReaderCode(),
                reader == null ? "—" : reader.getFullName(),
                librarianName,
                borrow.getBorrowDate(),
                borrow.getDueDate(),
                borrow.getStatus(),
                items);
    }

    private BorrowRow toRow(Borrow b,
                            Map<Long, Reader> readers,
                            Map<Long, BookCopy> copies,
                            Map<Long, String> titles) {
        Reader reader = readers.get(b.getReaderId());

        List<String> bookTitles = b.getItems().stream()
                .map(i -> copies.get(i.getCopyId()))
                .filter(Objects::nonNull)
                .map(c -> titles.getOrDefault(c.getBookId(), "—"))
                .toList();

        int returned = (int) b.getItems().stream()
                .filter(i -> i.getStatus() == BorrowItemStatus.RETURNED)
                .count();

        return new BorrowRow(
                b.getId(),
                reader == null ? "—" : reader.getReaderCode(),
                reader == null ? "—" : reader.getFullName(),
                b.getBorrowDate(),
                b.getDueDate(),
                b.getStatus(),
                b.getItems().size(),
                returned,
                bookTitles);
    }
 // =====================================================================
    // LỊCH SỬ GIAO DỊCH & TÍNH TIỀN PHẠT QUÁ HẠN
    // =====================================================================

    /** Mức phạt quá hạn mặc định: 5.000đ / ngày / cuốn. */
    public static final long LATE_FEE_PER_DAY = 5000L;

    @Transactional
    public List<BorrowHistoryRow> getTransactionHistory(String q, BorrowStatus statusFilter, Long readerId) {
        LocalDate today = LocalDate.now();
        borrowRepository.markOverdue(today);

        String keyword = (q == null) ? "" : q.trim().toLowerCase();

        List<Borrow> borrows = borrowRepository.findAll(Sort.by(Sort.Direction.DESC, "id"));
        if (readerId != null) {
            borrows = borrows.stream()
                    .filter(b -> readerId.equals(b.getReaderId()))
                    .toList();
        }

        if (borrows.isEmpty()) {
            return List.of();
        }

        Map<Long, Reader> readers = readerRepository
                .findAllById(borrows.stream().map(Borrow::getReaderId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Reader::getId, Function.identity()));

        Map<Long, BookCopy> copies = bookCopyRepository
                .findAllById(borrows.stream()
                        .flatMap(b -> b.getItems().stream())
                        .map(BorrowItem::getCopyId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(BookCopy::getId, Function.identity()));

        Map<Long, String> titles = bookRepository
                .findAllById(copies.values().stream()
                        .map(BookCopy::getBookId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Book::getId, Book::getTitle));

        List<BorrowHistoryRow> history = new ArrayList<>();

        for (Borrow b : borrows) {
            Reader reader = readers.get(b.getReaderId());
            String rCode = reader == null ? "—" : reader.getReaderCode();
            String rName = reader == null ? "—" : reader.getFullName();

            for (BorrowItem item : b.getItems()) {
                BookCopy copy = copies.get(item.getCopyId());
                String barcode = copy == null ? "—" : copy.getBarcode();
                String bookTitle = (copy == null) ? "—" : titles.getOrDefault(copy.getBookId(), "—");

                LocalDate endDate = (item.getReturnDate() != null) ? item.getReturnDate() : today;
                long overdueDays = (b.getDueDate() != null && endDate.isAfter(b.getDueDate()))
                        ? ChronoUnit.DAYS.between(b.getDueDate(), endDate)
                        : 0L;
                long fineAmount = overdueDays * LATE_FEE_PER_DAY;

                boolean isReturned = item.getStatus() == BorrowItemStatus.RETURNED;
                boolean isOverdue = overdueDays > 0;

                if (statusFilter != null) {
                    if (statusFilter == BorrowStatus.RETURNED && !isReturned) continue;
                    if (statusFilter == BorrowStatus.BORROWING && (isReturned || isOverdue)) continue;
                    if (statusFilter == BorrowStatus.OVERDUE && !isOverdue) continue;
                }

                if (!keyword.isEmpty()) {
                    String borrowCode = "#" + b.getId();
                    boolean matched = borrowCode.toLowerCase().contains(keyword)
                            || String.valueOf(b.getId()).contains(keyword)
                            || rCode.toLowerCase().contains(keyword)
                            || rName.toLowerCase().contains(keyword)
                            || bookTitle.toLowerCase().contains(keyword)
                            || barcode.toLowerCase().contains(keyword);
                    if (!matched) continue;
                }

                String statusLabel;
                if (isReturned) {
                    statusLabel = isOverdue ? "Đã trả (trễ " + overdueDays + " ngày)" : "Đã trả";
                } else {
                    statusLabel = isOverdue ? "Quá hạn (" + overdueDays + " ngày)" : "Đang mượn";
                }

                history.add(new BorrowHistoryRow(
                        b.getId(),
                        item.getId(),
                        rCode,
                        rName,
                        bookTitle,
                        barcode,
                        b.getBorrowDate(),
                        b.getDueDate(),
                        item.getReturnDate(),
                        statusLabel,
                        isOverdue,
                        overdueDays,
                        fineAmount
                ));
            }
        }

        return history;
    }
}