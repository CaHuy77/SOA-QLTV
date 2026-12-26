// backend/java/qltv/borrow/controller/BorrowController.java
package qltv.borrow.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import qltv.account.Account;
import qltv.account.AccountService;
import qltv.account.Role;
import qltv.borrow.dto.BorrowDetail;
import qltv.borrow.dto.BorrowRow;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.service.BorrowService;
import qltv.reader.Reader;

/**
 * Quản lý mượn - trả sách.
 * Xem: mọi người dùng đã đăng nhập (Độc giả chỉ thấy phiếu của chính mình).
 * Ghi (lập phiếu, trả sách): chỉ ADMIN và LIBRARIAN, được chặn ở SecurityConfig.
 */
@Controller
@RequestMapping("/borrows")
public class BorrowController {

    private final BorrowService borrowService;
    private final AccountService accountService;

    public BorrowController(BorrowService borrowService, AccountService accountService) {
        this.borrowService = borrowService;
        this.accountService = accountService;
    }

    // ---------------------------------------------------------------------
    // DANH SÁCH + TRA CỨU + CHI TIẾT  (FR21, FR23, FR24)
    // ---------------------------------------------------------------------

    @GetMapping
    public String index(@RequestParam(defaultValue = "") String q,
                        @RequestParam(required = false) String status,
                        @RequestParam(defaultValue = "0") int page,
                        @RequestParam(required = false) Long viewId,
                        @RequestParam(defaultValue = "borrows") String tab,
                        Principal principal,
                        Model model) {

        Account account = accountService.findByUsername(principal.getName());
        boolean staff = account.getRole() != Role.READER;
        Reader ownReader = staff ? null : accountService.findReaderOf(account);

        BorrowStatus statusFilter = parseStatus(status);

        // Danh sách: nhân viên thấy tất cả, Độc giả chỉ thấy phiếu của mình
        Page<BorrowRow> data;
        Long filterReaderId;
        if (staff) {
            data = borrowService.search(q, statusFilter, null, page);
            filterReaderId = null;
        } else if (ownReader == null) {
            data = Page.empty();
            filterReaderId = -1L;
        } else {
            data = borrowService.search(q, statusFilter, ownReader.getId(), page);
            filterReaderId = ownReader.getId();
        }

        model.addAttribute("view", "borrows");
        model.addAttribute("title", "Quản lý phiếu mượn");
        model.addAttribute("activeTab", tab);
        model.addAttribute("data", data);
        model.addAttribute("historyItems", borrowService.getTransactionHistory(q, statusFilter, filterReaderId));
        model.addAttribute("q", q);
        model.addAttribute("status", statusFilter == null ? "" : statusFilter.name());
        model.addAttribute("statuses", BorrowStatus.values());
        model.addAttribute("canManage", staff);
        model.addAttribute("loanDays", BorrowService.LOAN_DAYS);
        model.addAttribute("maxItems", BorrowService.MAX_ACTIVE_ITEMS);
        
        // Chi tiết một phiếu (mở modal xem / trả sách)
        if (viewId != null) {
            try {
                BorrowDetail detail = borrowService.findDetail(viewId);
                boolean allowed = staff
                        || (ownReader != null && ownReader.getId().equals(detail.readerId()));

                if (allowed) {
                    model.addAttribute("detail", detail);
                } else {
                    model.addAttribute("error", "Bạn không có quyền xem phiếu mượn này");
                }
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
            }
        }

        // Dữ liệu cho form lập phiếu: chỉ nhân viên cần
        if (staff) {
            model.addAttribute("readerOptions", borrowService.findActiveReaders());
            model.addAttribute("bookOptions", borrowService.findBookOptions());
        }

        return "index";
    }

    // ---------------------------------------------------------------------
    // LẬP PHIẾU MƯỢN  (FR16, FR17, FR18)
    // ---------------------------------------------------------------------

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long readerId,
                       @RequestParam(required = false) List<Long> bookIds,
                       Principal principal,
                       RedirectAttributes ra) {
        try {
            Account librarian = accountService.findByUsername(principal.getName());
            Long id = borrowService.createBorrow(readerId, bookIds, librarian.getId());

            ra.addFlashAttribute("success", "Lập phiếu mượn thành công! Mã phiếu: #" + id);

        } catch (IllegalArgumentException e) {
            // Không đủ điều kiện mượn: báo lỗi và giữ lại dữ liệu đã nhập để nhập lại
            ra.addFlashAttribute("error", e.getMessage());
            ra.addFlashAttribute("reopenCreate", true);
            ra.addFlashAttribute("formReaderId", readerId);
            ra.addFlashAttribute("formBookIds", bookIds);

        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể lập phiếu mượn. Vui lòng thử lại.");
        }

        return "redirect:/borrows";
    }

    // ---------------------------------------------------------------------
    // GHI NHẬN TRẢ SÁCH  (FR19, FR20)
    // ---------------------------------------------------------------------

    /** Trả tất cả các cuốn còn lại của phiếu. */
    @PostMapping("/{id}/return")
    public String returnAll(@PathVariable Long id, RedirectAttributes ra) {
        try {
            borrowService.returnAll(id);
            ra.addFlashAttribute("success", "Ghi nhận trả sách thành công!");

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());

        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể ghi nhận trả sách. Vui lòng thử lại.");
        }

        ra.addAttribute("viewId", id);   // quay lại chi tiết phiếu vừa thao tác
        return "redirect:/borrows";
    }

    /** Trả một cuốn trong phiếu. */
    @PostMapping("/{id}/items/{itemId}/return")
    public String returnItem(@PathVariable Long id,
                             @PathVariable Long itemId,
                             RedirectAttributes ra) {
        try {
            borrowService.returnItem(id, itemId);
            ra.addFlashAttribute("success", "Đã ghi nhận trả sách!");

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());

        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể ghi nhận trả sách. Vui lòng thử lại.");
        }

        ra.addAttribute("viewId", id);
        return "redirect:/borrows";
    }

    // ---------------------------------------------------------------------

    /** Chuyển chuỗi trên URL thành trạng thái; giá trị lạ hoặc rỗng = không lọc. */
    private BorrowStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return BorrowStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}