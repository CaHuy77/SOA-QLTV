// backend/java/qltv/borrow/service/BorrowService.java
package qltv.borrow.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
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
import qltv.borrow.config.BorrowProperties;
import qltv.borrow.dto.BookOption;
import qltv.borrow.dto.BorrowDetail;
import qltv.borrow.dto.BorrowHistoryRow;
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
import qltv.borrow.enums.DepositStatus;
import qltv.borrow.enums.ReturnCondition;
import qltv.borrow.repository.BookCopyCount;
import qltv.borrow.repository.BookCopyRepository;
import qltv.borrow.repository.BorrowHistoryProjection;
import qltv.borrow.repository.BorrowItemRepository;
import qltv.borrow.repository.BorrowRepository;
import qltv.reader.Reader;
import qltv.reader.ReaderRepository;

/** Dịch vụ mượn - trả sách, đặt cọc và quyết toán cọc (FR16 - FR21). */
@Service
public class BorrowService {

    /** Giá trị mặc định (có thể đổi trong application.properties qua app.borrow.*). */
    public static final int LOAN_DAYS = 14;
    public static final int MAX_ACTIVE_ITEMS = 5;
    public static final long DEPOSIT_PER_ITEM = 100_000L;
    public static final long LATE_FEE_PER_DAY = 5_000L;

    /** Các trạng thái phiếu mà độc giả vẫn chưa trả hết sách. */
    private static final List<BorrowStatus> UNRETURNED =
            List.of(BorrowStatus.BORROWING, BorrowStatus.OVERDUE);

    /** Các trạng thái cuốn sách đang chiếm suất mượn của độc giả. */
    private static final List<BorrowItemStatus> ACTIVE_ITEM_STATUSES =
            List.of(BorrowItemStatus.PENDING, BorrowItemStatus.BORROWING);

    private static final int HISTORY_PAGE_SIZE = 20;

    private final BorrowRepository borrowRepository;
    private final BorrowItemRepository borrowItemRepository;
    private final BookCopyRepository bookCopyRepository;
    private final ReaderRepository readerRepository;
    private final BookRepository bookRepository;
    private final AccountRepository accountRepository;
    private final BorrowProperties properties;

    public BorrowService(BorrowRepository borrowRepository,
                         BorrowItemRepository borrowItemRepository,
                         BookCopyRepository bookCopyRepository,
                         ReaderRepository readerRepository,
                         BookRepository bookRepository,
                         AccountRepository accountRepository,
                         BorrowProperties properties) {
        this.borrowRepository = borrowRepository;
        this.borrowItemRepository = borrowItemRepository;
        this.bookCopyRepository = bookCopyRepository;
        this.readerRepository = readerRepository;
        this.bookRepository = bookRepository;
        this.accountRepository = accountRepository;
        this.properties = properties;
    }

    public int getLoanDays() {
        return properties.getLoanDays();
    }

    public int getMaxActiveItems() {
        return properties.getMaxActiveItems();
    }

    public long getDepositPerItem() {
        return properties.getDepositPerItem();
    }

    public long getLateFeePerDay() {
        return properties.getLateFeePerDay();
    }

    // =====================================================================
    // LẬP PHIẾU MƯỢN + GIỮ CHỖ + CHỜ THANH TOÁN CỌC
    // =====================================================================

    /**
     * Độc giả tự gửi yêu cầu mượn sách: phiếu ở trạng thái PENDING_APPROVAL (Chờ duyệt)
     * và giữ chỗ bản sao (RESERVED). Thủ thư/Admin duyệt xong phiếu mới chuyển sang
     * PENDING_DEPOSIT để độc giả thanh toán cọc.
     */
    @Transactional
    public Long requestBorrow(Long readerId, Long bookId) {
        if (bookId == null) {
            throw new IllegalArgumentException("Không xác định được sách cần mượn");
        }

        return createBorrowInternal(readerId, List.of(bookId), null,
                BorrowStatus.PENDING_APPROVAL);
    }

    /**
     * Thủ thư/Admin lập phiếu mượn ở trạng thái PENDING_DEPOSIT và giữ chỗ bản sao (RESERVED).
     * Phiếu chỉ chuyển sang BORROWING sau khi cổng thanh toán xác nhận đã cọc.
     */
    @Transactional
    public Long createBorrow(Long readerId, List<Long> bookIds, Long librarianId) {
        return createBorrowInternal(readerId, bookIds, librarianId,
                BorrowStatus.PENDING_DEPOSIT);
    }

    private Long createBorrowInternal(Long readerId, List<Long> bookIds, Long librarianId,
                                      BorrowStatus initialStatus) {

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

        // Khóa dòng độc giả để kiểm tra giới hạn mượn và tạo phiếu là nguyên tử
        Reader reader = readerRepository.findByIdForUpdate(readerId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy độc giả"));

        if (!reader.isActive()) {
            throw new IllegalArgumentException("Thẻ độc giả đã bị khóa, không thể mượn sách");
        }
        if (reader.getAccount() == null || !reader.getAccount().isActive()) {
            throw new IllegalArgumentException("Tài khoản độc giả đã bị khóa, không thể mượn sách");
        }

        LocalDate today = LocalDate.now();

        if (borrowRepository.existsByReaderIdAndStatusInAndDueDateBefore(
                readerId, UNRETURNED, today)) {
            throw new IllegalArgumentException(
                    "Độc giả đang có sách quá hạn chưa trả, không thể mượn thêm");
        }

        long activeItems = borrowItemRepository.countActiveByReader(readerId, ACTIVE_ITEM_STATUSES);
        int maxItems = properties.getMaxActiveItems();
        if (activeItems + sortedBookIds.size() > maxItems) {
            throw new IllegalArgumentException(
                    "Độc giả đang mượn/giữ chỗ " + activeItems + " cuốn, chỉ được mượn tối đa "
                            + maxItems + " cuốn cùng lúc");
        }

        Borrow borrow = new Borrow();
        borrow.setReaderId(readerId);
        borrow.setLibrarianId(librarianId);
        borrow.setStatus(initialStatus);
        borrow.setDepositStatus(DepositStatus.UNPAID);
        borrow.setDepositAmount(BigDecimal.valueOf(properties.getDepositPerItem())
                .multiply(BigDecimal.valueOf(sortedBookIds.size())));
        // borrowDate/dueDate để null, gán khi thanh toán cọc thành công

        for (Long bookId : sortedBookIds) {
            Book book = bookRepository.findById(bookId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Không tìm thấy sách có mã " + bookId));

            // Khóa dòng bản sao: hai thủ thư cùng lấy cuốn cuối cùng thì chỉ một người được
            BookCopy copy = bookCopyRepository
                    .findFirstByBookIdAndStatusOrderByIdAsc(bookId, CopyStatus.AVAILABLE)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Sách \"" + book.getTitle() + "\" hiện không còn bản nào để mượn"));

            copy.setStatus(CopyStatus.RESERVED);
            bookCopyRepository.save(copy);

            BorrowItem item = new BorrowItem();
            item.setCopyId(copy.getId());
            item.setStatus(BorrowItemStatus.PENDING);
            borrow.addItem(item);
        }

        return borrowRepository.save(borrow).getId();
    }

    /**
     * Xác nhận đã thanh toán cọc (gọi từ callback cổng thanh toán hoặc mock khi test).
     * Idempotent: gọi lặp lại cho phiếu đã thanh toán không gây lỗi, không đổi dữ liệu.
     */
    @Transactional
    public void confirmDepositPaid(Long borrowId, long amount, String transactionRef) {
        Borrow borrow = lockBorrow(borrowId);

        if (borrow.getStatus() == BorrowStatus.CANCELLED) {
            throw new IllegalArgumentException("Phiếu mượn đã bị hủy, không thể thanh toán cọc");
        }

        // Callback gọi lặp: phiếu đã qua bước thanh toán thì bỏ qua
        if (borrow.getDepositStatus() != DepositStatus.UNPAID) {
            return;
        }

        if (borrow.getStatus() != BorrowStatus.PENDING_DEPOSIT) {
            throw new IllegalArgumentException("Phiếu mượn không ở trạng thái chờ thanh toán cọc");
        }

        if (amount <= 0
                || BigDecimal.valueOf(amount).compareTo(borrow.getDepositAmount()) != 0) {
            throw new IllegalArgumentException("Số tiền thanh toán không khớp tiền cọc của phiếu");
        }

        if (transactionRef == null || transactionRef.isBlank()) {
            throw new IllegalArgumentException("Thiếu mã giao dịch thanh toán");
        }

        LocalDate today = LocalDate.now();
        borrow.setDepositStatus(DepositStatus.PAID);
        borrow.setPaidAt(LocalDateTime.now());
        borrow.setPaymentRef(transactionRef.trim());
        borrow.setStatus(BorrowStatus.BORROWING);
        borrow.setBorrowDate(today);
        borrow.setDueDate(today.plusDays(properties.getLoanDays()));

        for (BorrowItem item : borrow.getItems()) {
            if (item.getStatus() != BorrowItemStatus.PENDING) {
                throw new IllegalArgumentException("Phiếu mượn có cuốn sách không còn ở trạng thái chờ cọc");
            }
            item.setStatus(BorrowItemStatus.BORROWING);

            BookCopy copy = bookCopyRepository.findById(item.getCopyId())
                    .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bản sao sách"));
            if (copy.getStatus() != CopyStatus.RESERVED) {
                throw new IllegalArgumentException(
                        "Bản sao \"" + copy.getBarcode() + "\" không còn được giữ chỗ cho phiếu này");
            }
            copy.setStatus(CopyStatus.BORROWED);
            bookCopyRepository.save(copy);
        }
    }

    /**
     * Thủ thư/Admin duyệt yêu cầu mượn sách: PENDING_APPROVAL -> PENDING_DEPOSIT.
     * Bản sao vẫn được giữ chỗ (RESERVED) để độc giả thanh toán cọc.
     */
    @Transactional
    public void approveBorrowRequest(Long borrowId) {
        Borrow borrow = lockBorrow(borrowId);
        if (borrow.getStatus() != BorrowStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Chỉ có thể duyệt yêu cầu mượn đang chờ duyệt");
        }
        borrow.setStatus(BorrowStatus.PENDING_DEPOSIT);
    }

    /**
     * Thủ thư/Admin từ chối yêu cầu mượn sách: phiếu chuyển sang REJECTED, giải phóng
     * bản sao đang giữ chỗ và hủy các cuốn trong phiếu.
     */
    @Transactional
    public void rejectBorrowRequest(Long borrowId) {
        Borrow borrow = lockBorrow(borrowId);
        if (borrow.getStatus() != BorrowStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException("Chỉ có thể từ chối yêu cầu mượn đang chờ duyệt");
        }
        releaseAndFinish(borrow, BorrowStatus.REJECTED);
    }

    /**
     * Hủy phiếu đang chờ duyệt / chờ thanh toán cọc và giải phóng bản sao đang giữ chỗ.
     * Độc giả chỉ được hủy phiếu của chính mình; nhân viên được hủy bất kỳ phiếu nào
     * đang chờ duyệt hoặc chờ thanh toán cọc.
     */
    @Transactional
    public void cancelPendingBorrow(Long borrowId, Long readerId, boolean staff) {
        Borrow borrow = lockBorrow(borrowId);

        if (!staff && (readerId == null || !readerId.equals(borrow.getReaderId()))) {
            throw new IllegalArgumentException("Bạn không có quyền hủy phiếu mượn này");
        }
        if (borrow.getStatus() != BorrowStatus.PENDING_DEPOSIT
                && borrow.getStatus() != BorrowStatus.PENDING_APPROVAL) {
            throw new IllegalArgumentException(
                    "Chỉ có thể hủy phiếu đang chờ duyệt hoặc chờ thanh toán cọc");
        }
        releaseAndFinish(borrow, BorrowStatus.CANCELLED);
    }

    /** Tự động hủy các phiếu chờ cọc quá thời gian giữ chỗ (mặc định 24 giờ). */
    @Transactional
    public int expirePendingBorrows() {
        int hours = properties.getPendingExpireHours();
        if (hours <= 0) {
            return 0;
        }
        LocalDateTime cutoff = LocalDateTime.now().minusHours(hours);
        List<Borrow> expired = borrowRepository.findByStatusAndCreatedAtBefore(
                BorrowStatus.PENDING_DEPOSIT, cutoff);
        int count = 0;
        for (Borrow candidate : expired) {
            Borrow locked = borrowRepository.findByIdForUpdate(candidate.getId()).orElse(null);
            if (locked != null && locked.getStatus() == BorrowStatus.PENDING_DEPOSIT) {
                releaseAndFinish(locked, BorrowStatus.CANCELLED);
                count++;
            }
        }
        return count;
    }

    /** Giải phóng bản sao đang giữ chỗ, hủy các cuốn PENDING và đặt trạng thái cuối cho phiếu. */
    private void releaseAndFinish(Borrow borrow, BorrowStatus finalStatus) {
        for (BorrowItem item : borrow.getItems()) {
            if (item.getStatus() == BorrowItemStatus.PENDING) {
                item.setStatus(BorrowItemStatus.CANCELLED);
                BookCopy copy = bookCopyRepository.findById(item.getCopyId()).orElse(null);
                if (copy != null && copy.getStatus() == CopyStatus.RESERVED) {
                    copy.setStatus(CopyStatus.AVAILABLE);
                    bookCopyRepository.save(copy);
                }
            }
        }
        borrow.setStatus(finalStatus);
    }

    // =====================================================================
    // GHI NHẬN TRẢ SÁCH + QUYẾT TOÁN CỌC
    // =====================================================================

    /**
     * Trả một cuốn trong phiếu.
     *
     * @param condition    NORMAL / DAMAGED / LOST
     * @param compensation tiền bồi thường khi hỏng (0..tiền cọc 1 cuốn); khi LOST tự tính bằng tiền cọc 1 cuốn
     */
    @Transactional
    public void returnItem(Long borrowId, Long itemId, ReturnCondition condition, BigDecimal compensation) {
        Borrow borrow = lockBorrow(borrowId);
        requireReturnableBorrow(borrow);

        BorrowItem item = borrow.getItems().stream()
                .filter(i -> i.getId().equals(itemId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Không tìm thấy cuốn sách này trong phiếu mượn"));

        if (item.getStatus() != BorrowItemStatus.BORROWING) {
            throw new IllegalArgumentException("Cuốn sách này đã được xử lý trước đó");
        }

        LocalDate today = LocalDate.now();
        processReturn(borrow, item, condition == null ? ReturnCondition.NORMAL : condition,
                compensation, today);
        finishIfAllProcessed(borrow);
    }

    /** Trả tất cả các cuốn còn lại của phiếu ở tình trạng bình thường. */
    @Transactional
    public void returnAll(Long borrowId) {
        Borrow borrow = lockBorrow(borrowId);
        requireReturnableBorrow(borrow);

        List<BorrowItem> pending = borrow.getItems().stream()
                .filter(i -> i.getStatus() == BorrowItemStatus.BORROWING)
                .toList();

        if (pending.isEmpty()) {
            throw new IllegalArgumentException("Phiếu mượn này đã được trả hết");
        }

        LocalDate today = LocalDate.now();
        for (BorrowItem item : pending) {
            processReturn(borrow, item, ReturnCondition.NORMAL, BigDecimal.ZERO, today);
        }
        finishIfAllProcessed(borrow);
    }

    private void requireReturnableBorrow(Borrow borrow) {
        if (borrow.getStatus() != BorrowStatus.BORROWING
                && borrow.getStatus() != BorrowStatus.OVERDUE) {
            throw new IllegalArgumentException(
                    "Chỉ có thể trả sách cho phiếu đang mượn hoặc quá hạn");
        }
    }

    private void processReturn(Borrow borrow, BorrowItem item, ReturnCondition condition,
                               BigDecimal compensation, LocalDate today) {
        BigDecimal fine = overdueFine(borrow.getDueDate(), today);
        BigDecimal comp = normalizeCompensation(condition, compensation);

        item.setFine(fine);
        item.setCompensationAmount(comp);
        item.setReturnDate(today);
        item.setStatus(condition == ReturnCondition.LOST
                ? BorrowItemStatus.LOST : BorrowItemStatus.RETURNED);

        BookCopy copy = bookCopyRepository.findById(item.getCopyId())
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bản sao sách"));
        switch (condition) {
            case NORMAL -> copy.setStatus(CopyStatus.AVAILABLE);
            case DAMAGED -> copy.setStatus(CopyStatus.DAMAGED);
            case LOST -> copy.setStatus(CopyStatus.LOST);
        }
        bookCopyRepository.save(copy);
    }

    private BigDecimal normalizeCompensation(ReturnCondition condition, BigDecimal compensation) {
        return switch (condition) {
            case NORMAL -> BigDecimal.ZERO;
            case LOST -> BigDecimal.valueOf(properties.getDepositPerItem());
            case DAMAGED -> {
                BigDecimal value = compensation == null ? BigDecimal.ZERO : compensation;
                if (value.signum() < 0) {
                    throw new IllegalArgumentException("Mức bồi thường không được âm");
                }
                if (value.compareTo(BigDecimal.valueOf(properties.getDepositPerItem())) > 0) {
                    throw new IllegalArgumentException(
                            "Mức bồi thường hỏng không được vượt quá tiền cọc một cuốn ("
                                    + properties.getDepositPerItem() + "đ)");
                }
                yield value;
            }
        };
    }

    private BigDecimal overdueFine(LocalDate dueDate, LocalDate endDate) {
        if (dueDate == null || endDate == null || !endDate.isAfter(dueDate)) {
            return BigDecimal.ZERO;
        }
        long days = ChronoUnit.DAYS.between(dueDate, endDate);
        return BigDecimal.valueOf(days * properties.getLateFeePerDay());
    }

    /**
     * Nếu mọi cuốn đã được xử lý (RETURNED/LOST) thì chốt tiền phạt + bồi thường vào cọc,
     * hoàn phần còn lại và đánh dấu phiếu RETURNED.
     */
    private void finishIfAllProcessed(Borrow borrow) {
        boolean stillBorrowing = borrow.getItems().stream()
                .anyMatch(i -> i.getStatus() == BorrowItemStatus.BORROWING);
        if (stillBorrowing) {
            return;
        }

        BigDecimal totalCharge = borrow.getItems().stream()
                .map(i -> safe(i.getFine()).add(safe(i.getCompensationAmount())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal deposit = safe(borrow.getDepositAmount());
        BigDecimal deducted = totalCharge.min(deposit);
        BigDecimal refund = deposit.subtract(deducted);

        borrow.setDeductedAmount(deducted);
        borrow.setRefundAmount(refund);
        borrow.setRefundedAt(LocalDateTime.now());
        borrow.setStatus(BorrowStatus.RETURNED);

        if (deducted.signum() == 0) {
            borrow.setDepositStatus(DepositStatus.REFUNDED);
        } else if (refund.signum() > 0) {
            borrow.setDepositStatus(DepositStatus.PARTIALLY_REFUNDED);
        } else {
            borrow.setDepositStatus(DepositStatus.FORFEITED);
        }
    }

    private BigDecimal safe(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    // =====================================================================
    // ĐỒNG BỘ QUÁ HẠN
    // =====================================================================

    /** Chuyển các phiếu đang mượn đã quá hạn sang OVERDUE (gọi 1 lần đầu request / scheduler). */
    @Transactional
    public int syncOverdue() {
        return borrowRepository.markOverdue(LocalDate.now());
    }

    // =====================================================================
    // DỮ LIỆU CHO FORM LẬP PHIẾU
    // =====================================================================

    /** Độc giả còn hoạt động (cả thẻ và tài khoản), sắp theo mã thẻ. */
    @Transactional(readOnly = true)
    public List<ReaderOption> findActiveReaders() {
        return readerRepository.findAll(Sort.by("readerCode")).stream()
                .filter(Reader::isActive)
                .filter(r -> r.getAccount() != null && r.getAccount().isActive())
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

    /** Số bản sao (tổng / còn trống) của nhiều đầu sách cùng lúc. */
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

        long pendingDeposit = borrowRepository.countByStatus(BorrowStatus.PENDING_DEPOSIT);
        long borrowing = borrowRepository.countByStatus(BorrowStatus.BORROWING);
        long overdue = borrowRepository.countByStatus(BorrowStatus.OVERDUE);
        long returned = borrowRepository.countByStatus(BorrowStatus.RETURNED);

        return new BorrowStats(
                borrowRepository.countByStatusNotIn(
                        List.of(BorrowStatus.CANCELLED, BorrowStatus.REJECTED)),
                pendingDeposit,
                borrowing,
                overdue,
                returned,
                borrowing + overdue,
                borrowItemRepository.countByStatus(BorrowItemStatus.BORROWING),
                bookCopyRepository.countByStatus(CopyStatus.AVAILABLE),
                bookCopyRepository.countByStatus(CopyStatus.RESERVED),
                bookCopyRepository.countByStatus(CopyStatus.BORROWED));
    }

    // =====================================================================
    // TRA CỨU PHIẾU MƯỢN
    // =====================================================================

    /**
     * Danh sách phiếu mượn có phân trang, mới nhất trước.
     * Controller gọi syncOverdue() một lần trước khi tra cứu.
     */
    @Transactional(readOnly = true)
    public Page<BorrowRow> search(String q, BorrowStatus status, Long readerId, int page) {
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
    @Transactional(readOnly = true)
    public BorrowDetail findDetail(Long id) {
        Borrow borrow = borrowRepository.findWithItemsById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu mượn"));

        Reader reader = readerRepository.findById(borrow.getReaderId()).orElse(null);
        String librarianName = borrow.getLibrarianId() == null
                ? "Độc giả tự tạo phiếu"
                : accountRepository.findById(borrow.getLibrarianId())
                        .map(Account::getFullName)
                        .orElse("—");

        Set<Long> copyIds = borrow.getItems().stream()
                .map(BorrowItem::getCopyId)
                .collect(Collectors.toSet());
        Map<Long, BookCopy> copies = bookCopyRepository.findAllById(copyIds).stream()
                .collect(Collectors.toMap(BookCopy::getId, Function.identity()));
        Map<Long, String> titles = bookRepository.findAllById(
                        copies.values().stream().map(BookCopy::getBookId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Book::getId, Book::getTitle));

        List<BorrowItemRow> items = borrow.getItems().stream()
                .map(item -> {
                    BookCopy copy = copies.get(item.getCopyId());
                    String title = copy == null ? "—"
                            : titles.getOrDefault(copy.getBookId(), "—");
                    return new BorrowItemRow(
                            item.getId(),
                            copy == null ? null : copy.getBookId(),
                            title,
                            copy == null ? "—" : copy.getBarcode(),
                            item.getReturnDate(),
                            item.getStatus(),
                            item.getFine() == null ? BigDecimal.ZERO : item.getFine(),
                            item.getCompensationAmount() == null
                                    ? BigDecimal.ZERO : item.getCompensationAmount());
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
                safe(borrow.getDepositAmount()),
                borrow.getDepositStatus(),
                borrow.getPaidAt(),
                borrow.getPaymentRef(),
                safe(borrow.getDeductedAmount()),
                safe(borrow.getRefundAmount()),
                borrow.getRefundedAt(),
                borrow.getCreatedAt(),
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
                bookTitles,
                safe(b.getDepositAmount()),
                b.getDepositStatus());
    }

    // =====================================================================
    // LỊCH SỬ GIAO DỊCH (LỌC + PHÂN TRANG Ở DB)
    // =====================================================================

    /**
     * Lịch sử giao dịch theo từng cuốn sách, lọc theo từ khóa / trạng thái / độc giả
     * và phân trang trực tiếp trong database.
     */
    @Transactional(readOnly = true)
    public Page<BorrowHistoryRow> getTransactionHistory(String q, BorrowStatus statusFilter,
                                                        Long readerId, int page) {
        LocalDate today = LocalDate.now();
        String keyword = q == null ? "" : q.trim().toLowerCase();
        String status = statusFilter == null ? "" : statusFilter.name();
        int safePage = Math.max(page, 0);

        Page<BorrowHistoryProjection> rows = borrowItemRepository.searchHistory(
                keyword, readerId, status, today,
                PageRequest.of(safePage, HISTORY_PAGE_SIZE));

        return rows.map(p -> toHistoryRow(p, today));
    }

    private BorrowHistoryRow toHistoryRow(BorrowHistoryProjection p, LocalDate today) {
        BorrowItemStatus itemStatus = BorrowItemStatus.valueOf(p.getItemStatus());
        BorrowStatus borrowStatus = BorrowStatus.valueOf(p.getBorrowStatus());

        long overdueDays = 0;
        if (itemStatus != BorrowItemStatus.PENDING && itemStatus != BorrowItemStatus.CANCELLED) {
            LocalDate endDate = p.getReturnDate() != null ? p.getReturnDate() : today;
            if (p.getDueDate() != null && endDate.isAfter(p.getDueDate())) {
                overdueDays = ChronoUnit.DAYS.between(p.getDueDate(), endDate);
            }
        }
        boolean overdue = overdueDays > 0;

        String statusLabel = switch (itemStatus) {
            case PENDING -> borrowStatus == BorrowStatus.PENDING_APPROVAL
                    ? "Chờ duyệt" : "Chờ thanh toán cọc";
            case BORROWING -> overdue
                    ? "Quá hạn (" + overdueDays + " ngày)" : "Đang mượn";
            case RETURNED -> overdue
                    ? "Đã trả (trễ " + overdueDays + " ngày)" : "Đã trả";
            case LOST -> overdue
                    ? "Mất (quá hạn " + overdueDays + " ngày)" : "Mất";
            case CANCELLED -> borrowStatus == BorrowStatus.REJECTED
                    ? "Đã từ chối" : "Đã hủy";
        };

        long fineAmount;
        if (itemStatus == BorrowItemStatus.RETURNED || itemStatus == BorrowItemStatus.LOST) {
            fineAmount = p.getFine() == null ? 0L : p.getFine().longValue();
        } else if (itemStatus == BorrowItemStatus.BORROWING) {
            fineAmount = overdueDays * properties.getLateFeePerDay();
        } else {
            fineAmount = 0L;
        }

        return new BorrowHistoryRow(
                p.getBorrowId(),
                p.getItemId(),
                p.getReaderCode(),
                p.getReaderName(),
                p.getBookTitle(),
                p.getBarcode(),
                p.getBorrowDate(),
                p.getDueDate(),
                p.getReturnDate(),
                statusLabel,
                itemStatus,
                borrowStatus,
                overdue,
                overdueDays,
                fineAmount,
                p.getCompensationAmount() == null ? 0L : p.getCompensationAmount().longValue(),
                p.getDepositAmount() == null ? 0L : p.getDepositAmount().longValue(),
                p.getDepositStatus() == null ? DepositStatus.UNPAID
                        : DepositStatus.valueOf(p.getDepositStatus()),
                p.getDeductedAmount() == null ? 0L : p.getDeductedAmount().longValue(),
                p.getRefundAmount() == null ? 0L : p.getRefundAmount().longValue());
    }

    // =====================================================================
    // TIỆN ÍCH NỘI BỘ
    // =====================================================================

    private Borrow lockBorrow(Long borrowId) {
        return borrowRepository.findByIdForUpdate(borrowId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy phiếu mượn"));
    }
}
