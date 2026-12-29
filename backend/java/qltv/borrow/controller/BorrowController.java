
// backend/java/qltv/borrow/controller/BorrowController.java
package qltv.borrow.controller;

import java.math.BigDecimal;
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
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import qltv.account.Account;
import qltv.account.AccountService;
import qltv.account.Role;
import qltv.borrow.dto.BorrowDetail;
import qltv.borrow.dto.BorrowHistoryRow;
import qltv.borrow.dto.BorrowRow;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.DepositStatus;
import qltv.borrow.enums.ReturnCondition;
import qltv.borrow.service.BorrowService;
import qltv.payment.PaymentGateway;
import qltv.payment.PaymentInitResult;
import qltv.payment.PaymentProperties;
import qltv.payment.PaymentRequest;
import qltv.reader.Reader;

/**
 * Quản lý mượn - trả sách.
 * Xem: mọi người dùng đã đăng nhập (Độc giả chỉ thấy phiếu của chính mình).
 * Lập phiếu, duyệt/từ chối yêu cầu mượn, trả sách: ADMIN và LIBRARIAN (chặn ở SecurityConfig).
 * Gửi yêu cầu mượn / thanh toán cọc / hủy phiếu chờ: Độc giả sở hữu phiếu
 * (staff được hủy phiếu chờ duyệt hoặc chờ cọc).
 */
@Controller
@RequestMapping("/borrows")
public class BorrowController {

    private final BorrowService borrowService;
    private final AccountService accountService;
    private final PaymentGateway paymentGateway;
    private final PaymentProperties paymentProperties;

    public BorrowController(BorrowService borrowService,
                            AccountService accountService,
                            PaymentGateway paymentGateway,
                            PaymentProperties paymentProperties) {
        this.borrowService = borrowService;
        this.accountService = accountService;
        this.paymentGateway = paymentGateway;
        this.paymentProperties = paymentProperties;
    }

    // ---------------------------------------------------------------------
    // DANH SÁCH + TRA CỨU + CHI TIẾT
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

        // Đồng bộ trạng thái quá hạn đúng 1 lần cho cả request
        borrowService.syncOverdue();

        BorrowStatus statusFilter = parseStatus(status);
        String activeTab = "history".equals(tab) ? "history" : "borrows";
        int safePage = Math.max(page, 0);

        // Danh sách: nhân viên thấy tất cả, Độc giả chỉ thấy phiếu của mình
        Page<BorrowRow> data;
        Long filterReaderId;
        if (staff) {
            data = borrowService.search(q, statusFilter, null, safePage);
            filterReaderId = null;
        } else if (ownReader == null) {
            data = Page.empty();
            filterReaderId = -1L;
        } else {
            data = borrowService.search(q, statusFilter, ownReader.getId(), safePage);
            filterReaderId = ownReader.getId();
        }

        model.addAttribute("view", "borrows");
        model.addAttribute("title", staff ? "Quản lý phiếu mượn" : "Phiếu mượn của tôi");
        model.addAttribute("activeTab", activeTab);
        model.addAttribute("data", data);
        model.addAttribute("q", q);
        model.addAttribute("status", statusFilter == null ? "" : statusFilter.name());
        model.addAttribute("statuses", BorrowStatus.values());
        model.addAttribute("canManage", staff);
        model.addAttribute("noReaderProfile", !staff && ownReader == null);
        model.addAttribute("page", safePage);
        model.addAttribute("loanDays", borrowService.getLoanDays());
        model.addAttribute("maxItems", borrowService.getMaxActiveItems());
        model.addAttribute("depositPerItem", borrowService.getDepositPerItem());
        model.addAttribute("lateFeePerDay", borrowService.getLateFeePerDay());
        model.addAttribute("mockPaymentEnabled", paymentProperties.isMockEnabled());

        // Chỉ truy vấn lịch sử khi thực sự đang ở tab Lịch sử giao dịch
        if ("history".equals(activeTab)) {
            Page<BorrowHistoryRow> historyPage = borrowService.getTransactionHistory(
                    q, statusFilter, filterReaderId, safePage);
            model.addAttribute("historyPage", historyPage);
            model.addAttribute("historyItems", historyPage.getContent());
        }

        // Chi tiết một phiếu (mở modal xem / thanh toán / trả sách)
        if (viewId != null) {
            try {
                BorrowDetail detail = borrowService.findDetail(viewId);
                boolean allowed = staff
                        || (ownReader != null && ownReader.getId().equals(detail.readerId()));

                if (allowed) {
                    model.addAttribute("detail", detail);
                } else if (!model.containsAttribute("error")) {
                    // Giữ thông báo lỗi cụ thể của thao tác vừa thực hiện (nếu có)
                    model.addAttribute("error", "Bạn không có quyền xem phiếu mượn này");
                }
            } catch (IllegalArgumentException e) {
                if (!model.containsAttribute("error")) {
                    model.addAttribute("error", e.getMessage());
                }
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
    // ĐỘC GIẢ TỰ GỬI YÊU CẦU MƯỢN SÁCH
    // ---------------------------------------------------------------------

    @PostMapping("/request")
    public String requestBorrow(@RequestParam("bookId") Long bookId,
                                Principal principal,
                                RedirectAttributes ra) {
        try {
            Account account = accountService.findByUsername(principal.getName());

            if (account.getRole() != Role.READER) {
                throw new IllegalArgumentException(
                        "Chỉ độc giả mới được tự gửi yêu cầu mượn sách");
            }

            Reader reader = accountService.findReaderOf(account);

            if (reader == null) {
                throw new IllegalArgumentException(
                        "Tài khoản chưa được liên kết với hồ sơ độc giả");
            }

            Long id = borrowService.requestBorrow(reader.getId(), bookId);

            ra.addFlashAttribute("success",
                    "Đã gửi yêu cầu mượn sách! Mã phiếu #" + id
                            + " đang ở trạng thái Chờ duyệt. Vui lòng chờ thủ thư duyệt yêu cầu.");

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());

        } catch (Exception e) {
            ra.addFlashAttribute("error",
                    "Không thể gửi yêu cầu mượn sách. Vui lòng thử lại.");
        }

        return "redirect:/borrows";
    }

    // ---------------------------------------------------------------------
    // LẬP PHIẾU MƯỢN
    // ---------------------------------------------------------------------

    @PostMapping("/save")
    public String save(@RequestParam(required = false) Long readerId,
                       @RequestParam(required = false) List<Long> bookIds,
                       Principal principal,
                       RedirectAttributes ra) {
        try {
            Account librarian = accountService.findByUsername(principal.getName());
            Long id = borrowService.createBorrow(readerId, bookIds, librarian.getId());

            ra.addFlashAttribute("success",
                    "Lập phiếu mượn thành công! Mã phiếu #" + id
                            + ". Độc giả cần thanh toán tiền cọc để phiếu chuyển sang Đang mượn.");

        } catch (IllegalArgumentException e) {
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
    // DUYỆT / TỪ CHỐI YÊU CẦU MƯỢN (THỦ THƯ / ADMIN)
    // ---------------------------------------------------------------------

    @PostMapping("/{id}/approve")
    public String approve(@PathVariable Long id,
                          @RequestParam(required = false) String tab,
                          @RequestParam(required = false) String q,
                          @RequestParam(required = false) String status,
                          @RequestParam(required = false) Integer page,
                          RedirectAttributes ra) {
        try {
            borrowService.approveBorrowRequest(id);
            ra.addFlashAttribute("success",
                    "Đã duyệt yêu cầu mượn phiếu #" + id
                            + ". Phiếu chuyển sang Chờ thanh toán cọc.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể duyệt yêu cầu mượn. Vui lòng thử lại.");
        }
        return redirectToBorrows(id, tab, q, status, page, ra);
    }

    @PostMapping("/{id}/reject")
    public String reject(@PathVariable Long id,
                         @RequestParam(required = false) String tab,
                         @RequestParam(required = false) String q,
                         @RequestParam(required = false) String status,
                         @RequestParam(required = false) Integer page,
                         RedirectAttributes ra) {
        try {
            borrowService.rejectBorrowRequest(id);
            ra.addFlashAttribute("success",
                    "Đã từ chối yêu cầu mượn phiếu #" + id
                            + " và giải phóng bản sao đang giữ chỗ.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể từ chối yêu cầu mượn. Vui lòng thử lại.");
        }
        return redirectToBorrows(id, tab, q, status, page, ra);
    }

    // ---------------------------------------------------------------------
    // THANH TOÁN CỌC (ĐỘC GIẢ) + HỦY PHIẾU CHỜ DUYỆT / CHỜ CỌC
    // ---------------------------------------------------------------------

    @PostMapping("/{id}/pay")
    public String pay(@PathVariable Long id,
                      @RequestParam(required = false) String tab,
                      @RequestParam(required = false) String q,
                      @RequestParam(required = false) String status,
                      @RequestParam(required = false) Integer page,
                      Principal principal,
                      RedirectAttributes ra) {
        try {
            Account account = accountService.findByUsername(principal.getName());
            if (account.getRole() != Role.READER) {
                throw new IllegalArgumentException("Chỉ độc giả mới được thanh toán tiền cọc");
            }
            Reader own = accountService.findReaderOf(account);
            if (own == null) {
                throw new IllegalArgumentException("Tài khoản chưa có hồ sơ độc giả");
            }

            BorrowDetail detail = borrowService.findDetail(id);
            if (!own.getId().equals(detail.readerId())) {
                throw new IllegalArgumentException("Bạn không có quyền thanh toán phiếu mượn này");
            }
            if (detail.status() != BorrowStatus.PENDING_DEPOSIT
                    || detail.depositStatus() != DepositStatus.UNPAID) {
                throw new IllegalArgumentException("Phiếu mượn không còn ở trạng thái chờ thanh toán cọc");
            }

            String returnUrl = ServletUriComponentsBuilder.fromCurrentContextPath()
                    .path("/borrows/{id}/pay/result")
                    .buildAndExpand(id)
                    .toUriString();

            PaymentRequest request = new PaymentRequest(
                    id,
                    own.getId(),
                    own.getReaderCode(),
                    detail.depositAmount().longValue(),
                    "Dat coc muon sach phieu #" + id,
                    returnUrl);

            PaymentInitResult result = paymentGateway.createPayment(request);
            if (!result.configured() || result.redirectUrl() == null || result.redirectUrl().isBlank()) {
                ra.addFlashAttribute("warning", result.message() != null
                        ? result.message()
                        : "Cổng thanh toán QR chưa được cấu hình.");
                return redirectToBorrows(id, tab, q, status, page, ra);
            }
            return "redirect:" + result.redirectUrl();

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
            return redirectToBorrows(id, tab, q, status, page, ra);
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể khởi tạo thanh toán. Vui lòng thử lại.");
            return redirectToBorrows(id, tab, q, status, page, ra);
        }
    }

    /** Trang quay lại sau khi độc giả hoàn tất quét QR (kết quả thật do callback xác nhận). */
    @GetMapping("/{id}/pay/result")
    public String payResult(@PathVariable Long id,
                            Principal principal,
                            RedirectAttributes ra) {
        try {
            Account account = accountService.findByUsername(principal.getName());
            if (account.getRole() != Role.READER) {
                throw new IllegalArgumentException("Chỉ độc giả mới được xem kết quả thanh toán cọc");
            }
            Reader own = accountService.findReaderOf(account);
            if (own == null) {
                throw new IllegalArgumentException("Tài khoản chưa có hồ sơ độc giả");
            }
            BorrowDetail detail = borrowService.findDetail(id);
            if (!own.getId().equals(detail.readerId())) {
                throw new IllegalArgumentException("Bạn không có quyền xem phiếu mượn này");
            }
            if (detail.depositStatus() == DepositStatus.PAID) {
                ra.addFlashAttribute("success", "Thanh toán cọc thành công! Phiếu đã chuyển sang Đang mượn.");
            } else if (detail.status() == BorrowStatus.PENDING_DEPOSIT) {
                ra.addFlashAttribute("warning",
                        "Hệ thống đang chờ xác nhận thanh toán từ cổng QR. Vui lòng tải lại trang sau ít phút.");
            } else {
                ra.addFlashAttribute("error", "Phiếu mượn không còn chờ thanh toán cọc.");
            }
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        }
        ra.addAttribute("viewId", id);
        return "redirect:/borrows";
    }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id,
                         @RequestParam(required = false) String tab,
                         @RequestParam(required = false) String q,
                         @RequestParam(required = false) String status,
                         @RequestParam(required = false) Integer page,
                         Principal principal,
                         RedirectAttributes ra) {
        try {
            Account account = accountService.findByUsername(principal.getName());
            boolean staff = account.getRole() != Role.READER;
            Long ownReaderId = staff ? null : accountService.findReaderOf(account) == null
                    ? null : accountService.findReaderOf(account).getId();
            if (!staff && ownReaderId == null) {
                throw new IllegalArgumentException("Tài khoản chưa có hồ sơ độc giả");
            }
            borrowService.cancelPendingBorrow(id, ownReaderId, staff);
            ra.addFlashAttribute("success", "Đã hủy phiếu mượn và giải phóng bản sao đang giữ chỗ.");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể hủy phiếu mượn. Vui lòng thử lại.");
        }
        return redirectToBorrows(id, tab, q, status, page, ra);
    }

    // ---------------------------------------------------------------------
    // GHI NHẬN TRẢ SÁCH
    // ---------------------------------------------------------------------

    /** Trả tất cả các cuốn còn lại của phiếu ở tình trạng bình thường. */
    @PostMapping("/{id}/return")
    public String returnAll(@PathVariable Long id,
                            @RequestParam(required = false) String tab,
                            @RequestParam(required = false) String q,
                            @RequestParam(required = false) String status,
                            @RequestParam(required = false) Integer page,
                            RedirectAttributes ra) {
        try {
            borrowService.returnAll(id);
            ra.addFlashAttribute("success", "Ghi nhận trả sách và quyết toán cọc thành công!");
        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể ghi nhận trả sách. Vui lòng thử lại.");
        }
        return redirectToBorrows(id, tab, q, status, page, ra);
    }

    /** Trả một cuốn trong phiếu, kèm tình trạng Bình thường / Hỏng / Mất. */
    @PostMapping("/{id}/items/{itemId}/return")
    public String returnItem(@PathVariable Long id,
                             @PathVariable Long itemId,
                             @RequestParam(defaultValue = "NORMAL") String condition,
                             @RequestParam(required = false) String compensation,
                             @RequestParam(required = false) String tab,
                             @RequestParam(required = false) String q,
                             @RequestParam(required = false) String status,
                             @RequestParam(required = false) Integer page,
                             RedirectAttributes ra) {
        try {
            ReturnCondition parsedCondition;
            try {
                parsedCondition = ReturnCondition.valueOf(condition.trim().toUpperCase());
            } catch (Exception e) {
                throw new IllegalArgumentException("Tình trạng sách không hợp lệ");
            }

            BigDecimal comp = BigDecimal.ZERO;
            if (compensation != null && !compensation.isBlank()) {
                try {
                    comp = new BigDecimal(compensation.trim());
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("Mức bồi thường không hợp lệ");
                }
            }

            borrowService.returnItem(id, itemId, parsedCondition, comp);
            ra.addFlashAttribute("success", "Đã ghi nhận trả sách!");

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());

        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể ghi nhận trả sách. Vui lòng thử lại.");
        }

        return redirectToBorrows(id, tab, q, status, page, ra);
    }

    // ---------------------------------------------------------------------

    private String redirectToBorrows(Long viewId, String tab, String q, String status,
                                     Integer page, RedirectAttributes ra) {
        ra.addAttribute("viewId", viewId);
        if (tab != null && !tab.isBlank()) ra.addAttribute("tab", tab);
        if (q != null && !q.isBlank()) ra.addAttribute("q", q);
        if (status != null && !status.isBlank()) ra.addAttribute("status", status);
        if (page != null && page > 0) ra.addAttribute("page", page);
        return "redirect:/borrows";
    }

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
