package qltv.book;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import qltv.borrow.enums.CopyStatus;
import qltv.borrow.service.BookCopyService;

@Controller
@RequestMapping("/books")
public class BookController {

    private final BookService bookService;
    private final BookCopyService bookCopyService;

    public BookController(BookService bookService, BookCopyService bookCopyService) {
        this.bookService = bookService;
        this.bookCopyService = bookCopyService;
    }

    @PostMapping("/save")
    public String save(
            @ModelAttribute Book book,
            @RequestParam String authorName,
            @RequestParam String publisherName,
            @RequestParam(defaultValue = "1") Integer copyCount,
            RedirectAttributes redirectAttributes) {

        boolean isUpdate = book.getId() != null;

        try {
            bookService.save(book, authorName, publisherName, copyCount);

            redirectAttributes.addFlashAttribute(
                    "success",
                    isUpdate ? "Cập nhật sách thành công!"
                             : "Thêm sách thành công! Đã tạo " + copyCount + " bản sao."
            );

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    "Không thể lưu sách. Vui lòng kiểm tra dữ liệu."
            );
        }

        return "redirect:/books";
    }

    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {

        try {
            bookService.delete(id);

            redirectAttributes.addFlashAttribute(
                    "success",
                    "Xóa sách thành công!"
            );

        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute(
                    "error",
                    "Không thể xóa sách. Có thể sách đang được sử dụng."
            );
        }

        return "redirect:/books";
    }

    // ---------------------------------------------------------------------
    // QUẢN LÝ BẢN SAO SÁCH
    // ---------------------------------------------------------------------

    @PostMapping("/{id}/copies/add")
    public String addCopy(@PathVariable Long id,
                          @RequestParam(required = false) String q,
                          @RequestParam(required = false) Long categoryId,
                          @RequestParam(required = false) Integer publishYear,
                          @RequestParam(required = false) Integer page,
                          RedirectAttributes ra) {
        try {
            var copy = bookCopyService.addCopy(id);
            ra.addFlashAttribute("success", "Đã thêm bản sao " + copy.getBarcode());
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể thêm bản sao. Vui lòng thử lại.");
        }
        return redirectToBooks(id, q, categoryId, publishYear, page, ra);
    }

    @PostMapping("/{id}/copies/{copyId}/status")
    public String updateCopyStatus(@PathVariable Long id,
                                   @PathVariable Long copyId,
                                   @RequestParam String status,
                                   @RequestParam(required = false) String q,
                                   @RequestParam(required = false) Long categoryId,
                                   @RequestParam(required = false) Integer publishYear,
                                   @RequestParam(required = false) Integer page,
                                   RedirectAttributes ra) {
        try {
            CopyStatus target = CopyStatus.valueOf(status.trim().toUpperCase());
            bookCopyService.updateStatus(copyId, target);
            ra.addFlashAttribute("success", "Đã cập nhật trạng thái bản sao");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể cập nhật trạng thái bản sao");
        }
        return redirectToBooks(id, q, categoryId, publishYear, page, ra);
    }

    @PostMapping("/{id}/copies/{copyId}/delete")
    public String deleteCopy(@PathVariable Long id,
                             @PathVariable Long copyId,
                             @RequestParam(required = false) String q,
                             @RequestParam(required = false) Long categoryId,
                             @RequestParam(required = false) Integer publishYear,
                             @RequestParam(required = false) Integer page,
                             RedirectAttributes ra) {
        try {
            bookCopyService.deleteCopy(copyId);
            ra.addFlashAttribute("success", "Đã xóa bản sao");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể xóa bản sao. Vui lòng thử lại.");
        }
        return redirectToBooks(id, q, categoryId, publishYear, page, ra);
    }

    private String redirectToBooks(Long bookId, String q, Long categoryId,
                                   Integer publishYear, Integer page,
                                   RedirectAttributes ra) {
        ra.addAttribute("copiesOf", bookId);
        if (q != null && !q.isBlank()) ra.addAttribute("q", q);
        if (categoryId != null) ra.addAttribute("categoryId", categoryId);
        if (publishYear != null) ra.addAttribute("publishYear", publishYear);
        if (page != null && page > 0) ra.addAttribute("page", page);
        return "redirect:/books";
    }
}
