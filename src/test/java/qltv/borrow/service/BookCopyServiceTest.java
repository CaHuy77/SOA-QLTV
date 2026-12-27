package qltv.borrow.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import qltv.book.BookRepository;
import qltv.borrow.entity.BookCopy;
import qltv.borrow.enums.CopyStatus;
import qltv.borrow.repository.BookCopyRepository;
import qltv.borrow.repository.BorrowItemRepository;

@ExtendWith(MockitoExtension.class)
class BookCopyServiceTest {

    @Mock
    private BookCopyRepository bookCopyRepository;
    @Mock
    private BorrowItemRepository borrowItemRepository;
    @Mock
    private BookRepository bookRepository;

    private BookCopyService service;

    @BeforeEach
    void setUp() {
        service = new BookCopyService(bookCopyRepository, borrowItemRepository, bookRepository);
    }

    @Test
    void createCopies_generatesSequentialUniqueBarcodes() {
        when(bookRepository.existsById(10L)).thenReturn(true);
        when(bookCopyRepository.countByBookId(10L)).thenReturn(2L);
        when(bookCopyRepository.existsByBarcode(any())).thenReturn(false);
        when(bookCopyRepository.save(any(BookCopy.class))).thenAnswer(inv -> inv.getArgument(0));

        List<BookCopy> copies = service.createCopies(10L, 2);

        assertThat(copies).hasSize(2);
        assertThat(copies.get(0).getBarcode()).isEqualTo("BOOK10-003");
        assertThat(copies.get(1).getBarcode()).isEqualTo("BOOK10-004");
        assertThat(copies).allMatch(c -> c.getStatus() == CopyStatus.AVAILABLE);
        assertThat(copies).allMatch(c -> c.getBookId().equals(10L));
    }

    @Test
    void createCopies_rejectsInvalidQuantity() {
        when(bookRepository.existsById(10L)).thenReturn(true);

        assertThatThrownBy(() -> service.createCopies(10L, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Số lượng bản sao");
    }

    @Test
    void updateStatus_rejectsManualChangeForBorrowedCopy() {
        BookCopy copy = new BookCopy();
        copy.setId(1L);
        copy.setStatus(CopyStatus.BORROWED);
        when(bookCopyRepository.findById(1L)).thenReturn(java.util.Optional.of(copy));

        assertThatThrownBy(() -> service.updateStatus(1L, CopyStatus.AVAILABLE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("không thể đổi trạng thái");
    }

    @Test
    void deleteCopy_rejectsCopyUsedInBorrowHistory() {
        BookCopy copy = new BookCopy();
        copy.setId(1L);
        copy.setStatus(CopyStatus.AVAILABLE);
        when(bookCopyRepository.findById(1L)).thenReturn(java.util.Optional.of(copy));
        when(borrowItemRepository.existsByCopyId(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteCopy(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("đã từng nằm trong phiếu mượn");
        verify(bookCopyRepository, never()).delete(any());
    }
}
