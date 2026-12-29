package qltv.borrow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import qltv.account.Account;
import qltv.account.AccountRepository;
import qltv.book.Book;
import qltv.book.BookRepository;
import qltv.borrow.config.BorrowProperties;
import qltv.borrow.entity.BookCopy;
import qltv.borrow.entity.Borrow;
import qltv.borrow.entity.BorrowItem;
import qltv.borrow.enums.BorrowItemStatus;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.CopyStatus;
import qltv.borrow.enums.DepositStatus;
import qltv.borrow.enums.ReturnCondition;
import qltv.borrow.repository.BookCopyRepository;
import qltv.borrow.repository.BorrowItemRepository;
import qltv.borrow.repository.BorrowRepository;
import qltv.reader.Reader;
import qltv.reader.ReaderRepository;

@ExtendWith(MockitoExtension.class)
class BorrowServiceTest {

    @Mock
    private BorrowRepository borrowRepository;
    @Mock
    private BorrowItemRepository borrowItemRepository;
    @Mock
    private BookCopyRepository bookCopyRepository;
    @Mock
    private ReaderRepository readerRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private AccountRepository accountRepository;

    private BorrowProperties properties;
    private BorrowService service;

    @BeforeEach
    void setUp() {
        properties = new BorrowProperties();
        service = new BorrowService(borrowRepository, borrowItemRepository, bookCopyRepository,
                readerRepository, bookRepository, accountRepository, properties);
        lenient().when(accountRepository.findById(any())).thenReturn(Optional.empty());
    }

    // ------------------------------------------------------------------
    // Lập phiếu + giữ chỗ chờ cọc
    // ------------------------------------------------------------------

    @Test
    void createBorrow_reservesCopyAndCreatesPendingDeposit() {
        Reader reader = activeReader(true, true);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRepository.existsByReaderIdAndStatusInAndDueDateBefore(eq(1L), anyList(), any()))
                .thenReturn(false);
        when(borrowItemRepository.countActiveByReader(eq(1L), anyCollection())).thenReturn(0L);

        Book book = new Book();
        book.setId(10L);
        book.setTitle("Lập trình Java");
        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));

        BookCopy copy = copy(100L, 10L, CopyStatus.AVAILABLE);
        when(bookCopyRepository.findFirstByBookIdAndStatusOrderByIdAsc(10L, CopyStatus.AVAILABLE))
                .thenReturn(Optional.of(copy));

        when(borrowRepository.save(any(Borrow.class))).thenAnswer(inv -> {
            Borrow b = inv.getArgument(0);
            b.setId(99L);
            return b;
        });

        Long id = service.createBorrow(1L, List.of(10L), 2L);

        assertThat(id).isEqualTo(99L);
        ArgumentCaptor<Borrow> captor = ArgumentCaptor.forClass(Borrow.class);
        verify(borrowRepository).save(captor.capture());
        Borrow saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BorrowStatus.PENDING_DEPOSIT);
        assertThat(saved.getDepositStatus()).isEqualTo(DepositStatus.UNPAID);
        assertThat(saved.getDepositAmount()).isEqualByComparingTo("100000");
        assertThat(saved.getBorrowDate()).isNull();
        assertThat(saved.getDueDate()).isNull();
        assertThat(saved.getItems()).hasSize(1);
        assertThat(saved.getItems().get(0).getStatus()).isEqualTo(BorrowItemStatus.PENDING);
        assertThat(saved.getItems().get(0).getCopyId()).isEqualTo(100L);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.RESERVED);
    }

    @Test
    void requestBorrow_createsSelfRequestWithoutLibrarian() {
        Reader reader = activeReader(true, true);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRepository.existsByReaderIdAndStatusInAndDueDateBefore(eq(1L), anyList(), any()))
                .thenReturn(false);
        when(borrowItemRepository.countActiveByReader(eq(1L), anyCollection())).thenReturn(0L);

        Book book = new Book();
        book.setId(10L);
        book.setTitle("Lập trình Java");
        when(bookRepository.findById(10L)).thenReturn(Optional.of(book));

        BookCopy copy = copy(100L, 10L, CopyStatus.AVAILABLE);
        when(bookCopyRepository.findFirstByBookIdAndStatusOrderByIdAsc(10L, CopyStatus.AVAILABLE))
                .thenReturn(Optional.of(copy));

        when(borrowRepository.save(any(Borrow.class))).thenAnswer(inv -> {
            Borrow b = inv.getArgument(0);
            b.setId(77L);
            return b;
        });

        Long id = service.requestBorrow(1L, 10L);

        assertThat(id).isEqualTo(77L);
        ArgumentCaptor<Borrow> captor = ArgumentCaptor.forClass(Borrow.class);
        verify(borrowRepository).save(captor.capture());
        Borrow saved = captor.getValue();
        assertThat(saved.getLibrarianId()).isNull();
        assertThat(saved.getReaderId()).isEqualTo(1L);
        assertThat(saved.getStatus()).isEqualTo(BorrowStatus.PENDING_APPROVAL);
        assertThat(saved.getDepositAmount()).isEqualByComparingTo("100000");
        assertThat(saved.getItems()).hasSize(1);
        assertThat(saved.getItems().get(0).getStatus()).isEqualTo(BorrowItemStatus.PENDING);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.RESERVED);
    }

    @Test
    void requestBorrow_rejectsMissingBook() {
        assertThatThrownBy(() -> service.requestBorrow(1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Không xác định được sách");
    }

    @Test
    void createBorrow_rejectsLockedAccount() {
        Reader reader = activeReader(true, false);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));

        assertThatThrownBy(() -> service.createBorrow(1L, List.of(10L), 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Tài khoản độc giả đã bị khóa");

        verify(borrowRepository, never()).save(any());
    }

    @Test
    void createBorrow_rejectsReaderWithOverdueBook() {
        Reader reader = activeReader(true, true);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRepository.existsByReaderIdAndStatusInAndDueDateBefore(eq(1L), anyList(), any()))
                .thenReturn(true);

        assertThatThrownBy(() -> service.createBorrow(1L, List.of(10L), 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("quá hạn");

        verify(bookCopyRepository, never()).findFirstByBookIdAndStatusOrderByIdAsc(any(), any());
    }

    @Test
    void createBorrow_rejectsWhenLimitExceeded() {
        Reader reader = activeReader(true, true);
        when(readerRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(reader));
        when(borrowRepository.existsByReaderIdAndStatusInAndDueDateBefore(eq(1L), anyList(), any()))
                .thenReturn(false);
        when(borrowItemRepository.countActiveByReader(eq(1L), anyCollection())).thenReturn(5L);

        assertThatThrownBy(() -> service.createBorrow(1L, List.of(10L), 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tối đa 5 cuốn");
    }

    // ------------------------------------------------------------------
    // Thanh toán cọc
    // ------------------------------------------------------------------

    @Test
    void confirmDepositPaid_movesBorrowToBorrowing() {
        Borrow borrow = pendingBorrow(5L, 1L, 2);
        BookCopy c1 = copy(100L, 10L, CopyStatus.RESERVED);
        BookCopy c2 = copy(101L, 11L, CopyStatus.RESERVED);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(c1));
        when(bookCopyRepository.findById(101L)).thenReturn(Optional.of(c2));

        service.confirmDepositPaid(5L, 200_000L, "TX-001");

        LocalDate today = LocalDate.now();
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.BORROWING);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.PAID);
        assertThat(borrow.getDepositAmount()).isEqualByComparingTo("200000");
        assertThat(borrow.getPaidAt()).isNotNull();
        assertThat(borrow.getPaymentRef()).isEqualTo("TX-001");
        assertThat(borrow.getBorrowDate()).isEqualTo(today);
        assertThat(borrow.getDueDate()).isEqualTo(today.plusDays(14));
        assertThat(borrow.getItems()).allMatch(i -> i.getStatus() == BorrowItemStatus.BORROWING);
        assertThat(c1.getStatus()).isEqualTo(CopyStatus.BORROWED);
        assertThat(c2.getStatus()).isEqualTo(CopyStatus.BORROWED);
    }

    @Test
    void confirmDepositPaid_isIdempotentWhenAlreadyPaid() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        borrow.setStatus(BorrowStatus.BORROWING);
        borrow.setDepositStatus(DepositStatus.PAID);
        borrow.setPaymentRef("OLD-REF");
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        service.confirmDepositPaid(5L, 100_000L, "NEW-REF");

        assertThat(borrow.getPaymentRef()).isEqualTo("OLD-REF");
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.BORROWING);
        verify(bookCopyRepository, never()).findById(any());
    }

    @Test
    void confirmDepositPaid_rejectsWrongAmount() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.confirmDepositPaid(5L, 99_000L, "TX-001"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không khớp tiền cọc");

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.PENDING_DEPOSIT);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.UNPAID);
    }

    @Test
    void confirmDepositPaid_rejectsCancelledBorrow() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        borrow.setStatus(BorrowStatus.CANCELLED);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.confirmDepositPaid(5L, 100_000L, "TX-001"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("đã bị hủy");
    }

    // ------------------------------------------------------------------
    // Duyệt / từ chối yêu cầu mượn của độc giả
    // ------------------------------------------------------------------

    @Test
    void approveBorrowRequest_movesPendingApprovalToPendingDeposit() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        borrow.setStatus(BorrowStatus.PENDING_APPROVAL);
        borrow.setLibrarianId(null);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        service.approveBorrowRequest(5L);

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.PENDING_DEPOSIT);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.UNPAID);
        assertThat(borrow.getItems().get(0).getStatus()).isEqualTo(BorrowItemStatus.PENDING);
        verify(bookCopyRepository, never()).save(any());
    }

    @Test
    void approveBorrowRequest_rejectsNonPendingApproval() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.approveBorrowRequest(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("chờ duyệt");

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.PENDING_DEPOSIT);
    }

    @Test
    void rejectBorrowRequest_releasesCopyAndMarksRejected() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        borrow.setStatus(BorrowStatus.PENDING_APPROVAL);
        borrow.setLibrarianId(null);
        BookCopy copy = copy(100L, 10L, CopyStatus.RESERVED);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.rejectBorrowRequest(5L);

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.REJECTED);
        assertThat(borrow.getItems().get(0).getStatus()).isEqualTo(BorrowItemStatus.CANCELLED);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.UNPAID);
    }

    @Test
    void rejectBorrowRequest_rejectsNonPendingApproval() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.rejectBorrowRequest(5L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("chờ duyệt");

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.PENDING_DEPOSIT);
    }

    @Test
    void confirmDepositPaid_rejectsNotYetApprovedRequest() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        borrow.setStatus(BorrowStatus.PENDING_APPROVAL);
        borrow.setLibrarianId(null);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.confirmDepositPaid(5L, 100_000L, "TX-001"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không ở trạng thái chờ thanh toán cọc");

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.PENDING_APPROVAL);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.UNPAID);
    }

    // ------------------------------------------------------------------
    // Hủy phiếu chờ cọc
    // ------------------------------------------------------------------

    @Test
    void cancelPendingBorrow_allowsOwnerToCancelPendingApproval() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        borrow.setStatus(BorrowStatus.PENDING_APPROVAL);
        BookCopy copy = copy(100L, 10L, CopyStatus.RESERVED);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.cancelPendingBorrow(5L, 1L, false);

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.CANCELLED);
        assertThat(borrow.getItems().get(0).getStatus()).isEqualTo(BorrowItemStatus.CANCELLED);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
    }

    @Test
    void cancelPendingBorrow_releasesReservedCopy() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        BookCopy copy = copy(100L, 10L, CopyStatus.RESERVED);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.cancelPendingBorrow(5L, 1L, false);

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.CANCELLED);
        assertThat(borrow.getItems().get(0).getStatus()).isEqualTo(BorrowItemStatus.CANCELLED);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.UNPAID);
    }

    @Test
    void cancelPendingBorrow_rejectsOtherReader() {
        Borrow borrow = pendingBorrow(5L, 1L, 1);
        when(borrowRepository.findByIdForUpdate(5L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.cancelPendingBorrow(5L, 2L, false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không có quyền");

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.PENDING_DEPOSIT);
    }

    // ------------------------------------------------------------------
    // Trả sách + phạt + quyết toán cọc
    // ------------------------------------------------------------------

    @Test
    void returnItem_onTimeRefundsFullDeposit() {
        Borrow borrow = borrowingBorrow(1, LocalDate.now().plusDays(5), 100_000);
        BorrowItem item = borrow.getItems().get(0);
        BookCopy copy = copy(100L, 10L, CopyStatus.BORROWED);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.returnItem(1L, item.getId(), ReturnCondition.NORMAL, BigDecimal.ZERO);

        assertThat(item.getStatus()).isEqualTo(BorrowItemStatus.RETURNED);
        assertThat(item.getReturnDate()).isEqualTo(LocalDate.now());
        assertThat(item.getFine()).isEqualByComparingTo("0");
        assertThat(item.getCompensationAmount()).isEqualByComparingTo("0");
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.RETURNED);
        assertThat(borrow.getDeductedAmount()).isEqualByComparingTo("0");
        assertThat(borrow.getRefundAmount()).isEqualByComparingTo("100000");
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.REFUNDED);
        assertThat(borrow.getRefundedAt()).isNotNull();
    }

    @Test
    void returnItem_lateDeductsFineFromDeposit() {
        Borrow borrow = borrowingBorrow(1, LocalDate.now().minusDays(2), 100_000);
        BorrowItem item = borrow.getItems().get(0);
        BookCopy copy = copy(100L, 10L, CopyStatus.BORROWED);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.returnItem(1L, item.getId(), ReturnCondition.NORMAL, BigDecimal.ZERO);

        assertThat(item.getFine()).isEqualByComparingTo("10000");
        assertThat(borrow.getDeductedAmount()).isEqualByComparingTo("10000");
        assertThat(borrow.getRefundAmount()).isEqualByComparingTo("90000");
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.PARTIALLY_REFUNDED);
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
    }

    @Test
    void returnItem_lostDeductsFullCopyDeposit() {
        Borrow borrow = borrowingBorrow(1, LocalDate.now().plusDays(5), 100_000);
        BorrowItem item = borrow.getItems().get(0);
        BookCopy copy = copy(100L, 10L, CopyStatus.BORROWED);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.returnItem(1L, item.getId(), ReturnCondition.LOST, BigDecimal.ZERO);

        assertThat(item.getStatus()).isEqualTo(BorrowItemStatus.LOST);
        assertThat(item.getCompensationAmount()).isEqualByComparingTo("100000");
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.LOST);
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.RETURNED);
        assertThat(borrow.getDeductedAmount()).isEqualByComparingTo("100000");
        assertThat(borrow.getRefundAmount()).isEqualByComparingTo("0");
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.FORFEITED);
    }

    @Test
    void returnItem_damagedDeductsEnteredCompensation() {
        Borrow borrow = borrowingBorrow(1, LocalDate.now().plusDays(5), 100_000);
        BorrowItem item = borrow.getItems().get(0);
        BookCopy copy = copy(100L, 10L, CopyStatus.BORROWED);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(copy));

        service.returnItem(1L, item.getId(), ReturnCondition.DAMAGED, new BigDecimal("30000"));

        assertThat(item.getStatus()).isEqualTo(BorrowItemStatus.RETURNED);
        assertThat(item.getCompensationAmount()).isEqualByComparingTo("30000");
        assertThat(copy.getStatus()).isEqualTo(CopyStatus.DAMAGED);
        assertThat(borrow.getDeductedAmount()).isEqualByComparingTo("30000");
        assertThat(borrow.getRefundAmount()).isEqualByComparingTo("70000");
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.PARTIALLY_REFUNDED);
    }

    @Test
    void returnItem_rejectsDamagedCompensationAboveDepositPerItem() {
        Borrow borrow = borrowingBorrow(1, LocalDate.now().plusDays(5), 100_000);
        BorrowItem item = borrow.getItems().get(0);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));

        assertThatThrownBy(() -> service.returnItem(
                1L, item.getId(), ReturnCondition.DAMAGED, new BigDecimal("150000")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không được vượt quá tiền cọc");

        assertThat(item.getStatus()).isEqualTo(BorrowItemStatus.BORROWING);
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.BORROWING);
    }

    @Test
    void returnItem_doesNotSettleUntilLastCopyReturned() {
        Borrow borrow = borrowingBorrow(2, LocalDate.now().plusDays(5), 200_000);
        BorrowItem first = borrow.getItems().get(0);
        BorrowItem second = borrow.getItems().get(1);
        BookCopy firstCopy = copy(100L, 10L, CopyStatus.BORROWED);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(firstCopy));

        service.returnItem(1L, first.getId(), ReturnCondition.NORMAL, BigDecimal.ZERO);

        assertThat(first.getStatus()).isEqualTo(BorrowItemStatus.RETURNED);
        assertThat(second.getStatus()).isEqualTo(BorrowItemStatus.BORROWING);
        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.BORROWING);
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.PAID);
        assertThat(borrow.getRefundAmount()).isEqualByComparingTo("0");
        assertThat(borrow.getRefundedAt()).isNull();
    }

    @Test
    void returnAll_returnsRemainingCopiesAndSettlesDeposit() {
        Borrow borrow = borrowingBorrow(2, LocalDate.now().plusDays(5), 200_000);
        BookCopy c1 = copy(100L, 10L, CopyStatus.BORROWED);
        BookCopy c2 = copy(101L, 11L, CopyStatus.BORROWED);
        when(borrowRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(borrow));
        when(bookCopyRepository.findById(100L)).thenReturn(Optional.of(c1));
        when(bookCopyRepository.findById(101L)).thenReturn(Optional.of(c2));

        service.returnAll(1L);

        assertThat(borrow.getStatus()).isEqualTo(BorrowStatus.RETURNED);
        assertThat(borrow.getItems()).allMatch(i -> i.getStatus() == BorrowItemStatus.RETURNED);
        assertThat(borrow.getRefundAmount()).isEqualByComparingTo("200000");
        assertThat(borrow.getDepositStatus()).isEqualTo(DepositStatus.REFUNDED);
        assertThat(c1.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
        assertThat(c2.getStatus()).isEqualTo(CopyStatus.AVAILABLE);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private Reader activeReader(boolean readerActive, boolean accountActive) {
        Account account = new Account();
        account.setId(3L);
        account.setActive(accountActive);

        Reader reader = new Reader();
        reader.setId(1L);
        reader.setReaderCode("DG001");
        reader.setFullName("Lê Hoàng Phương");
        reader.setActive(readerActive);
        reader.setAccount(account);
        return reader;
    }

    private BookCopy copy(Long id, Long bookId, CopyStatus status) {
        BookCopy copy = new BookCopy();
        copy.setId(id);
        copy.setBookId(bookId);
        copy.setBarcode("BOOK" + bookId + "-001");
        copy.setStatus(status);
        return copy;
    }

    private Borrow pendingBorrow(Long id, Long readerId, int itemCount) {
        Borrow borrow = new Borrow();
        borrow.setId(id);
        borrow.setReaderId(readerId);
        borrow.setLibrarianId(2L);
        borrow.setStatus(BorrowStatus.PENDING_DEPOSIT);
        borrow.setDepositStatus(DepositStatus.UNPAID);
        borrow.setDepositAmount(BigDecimal.valueOf(100_000L * itemCount));
        for (int i = 0; i < itemCount; i++) {
            BorrowItem item = new BorrowItem();
            item.setId((long) (100 + i));
            item.setCopyId((long) (100 + i));
            item.setStatus(BorrowItemStatus.PENDING);
            borrow.addItem(item);
        }
        return borrow;
    }

    private Borrow borrowingBorrow(int itemCount, LocalDate dueDate, long deposit) {
        Borrow borrow = new Borrow();
        borrow.setId(1L);
        borrow.setReaderId(1L);
        borrow.setLibrarianId(2L);
        borrow.setStatus(BorrowStatus.BORROWING);
        borrow.setDepositStatus(DepositStatus.PAID);
        borrow.setDepositAmount(BigDecimal.valueOf(deposit));
        borrow.setBorrowDate(LocalDate.now().minusDays(5));
        borrow.setDueDate(dueDate);
        for (int i = 0; i < itemCount; i++) {
            BorrowItem item = new BorrowItem();
            item.setId((long) (50 + i));
            item.setCopyId((long) (100 + i));
            item.setStatus(BorrowItemStatus.BORROWING);
            borrow.addItem(item);
        }
        return borrow;
    }
}
