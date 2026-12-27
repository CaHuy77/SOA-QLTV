package qltv.payment;

import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import qltv.account.Account;
import qltv.account.AccountService;
import qltv.account.Role;
import qltv.borrow.dto.BorrowDetail;
import qltv.borrow.enums.BorrowStatus;
import qltv.borrow.enums.DepositStatus;
import qltv.borrow.service.BorrowService;
import qltv.reader.Reader;

/**
 * Giả lập xác nhận thanh toán cọc khi chưa có cổng QR thật.
 * Chỉ hoạt động khi app.payment.mock-enabled=true; dùng cho môi trường dev/test.
 */
@Controller
public class PaymentMockController {

    private final BorrowService borrowService;
    private final AccountService accountService;
    private final PaymentProperties properties;

    public PaymentMockController(BorrowService borrowService,
                                 AccountService accountService,
                                 PaymentProperties properties) {
        this.borrowService = borrowService;
        this.accountService = accountService;
        this.properties = properties;
    }

    @PostMapping("/api/payments/mock-confirm/{id}")
    public String mockConfirm(@PathVariable Long id,
                              Principal principal,
                              RedirectAttributes ra) {
        if (!properties.isMockEnabled()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        if (principal == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }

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

            String ref = "MOCK-" + id + "-" + System.currentTimeMillis();
            borrowService.confirmDepositPaid(id, detail.depositAmount().longValue(), ref);
            ra.addFlashAttribute("success",
                    "Đã giả lập thanh toán cọc thành công! Phiếu chuyển sang Đang mượn.");

        } catch (IllegalArgumentException e) {
            ra.addFlashAttribute("error", e.getMessage());
        } catch (Exception e) {
            ra.addFlashAttribute("error", "Không thể giả lập thanh toán cọc. Vui lòng thử lại.");
        }

        ra.addAttribute("viewId", id);
        return "redirect:/borrows";
    }
}
