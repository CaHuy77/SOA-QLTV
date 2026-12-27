package qltv.payment;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import qltv.borrow.service.BorrowService;

/**
 * Nhận callback xác nhận thanh toán cọc từ cổng thanh toán.
 * Hợp đồng đề xuất: POST JSON {borrowId, amount, transactionRef, status, signature}
 * với signature = HMAC_SHA256(secret, "borrowId|amount|transactionRef|status").
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentCallbackController {

    private final BorrowService borrowService;
    private final PaymentProperties properties;

    public PaymentCallbackController(BorrowService borrowService, PaymentProperties properties) {
        this.borrowService = borrowService;
        this.properties = properties;
    }

    @PostMapping("/deposit/callback")
    public ResponseEntity<Map<String, Object>> depositCallback(@RequestBody PaymentCallbackRequest request) {
        if (request == null || request.borrowId() == null || request.amount() == null
                || request.transactionRef() == null || request.transactionRef().isBlank()
                || request.status() == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Dữ liệu callback không hợp lệ"));
        }

        boolean validSignature = PaymentSignature.verify(
                properties.getCallbackSecret(),
                request.borrowId(),
                request.amount(),
                request.transactionRef(),
                request.status(),
                request.signature());
        if (!validSignature) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("success", false, "message", "Chữ ký callback không hợp lệ"));
        }

        String status = request.status().trim().toUpperCase();
        if (!status.equals("SUCCESS") && !status.equals("PAID")) {
            return ResponseEntity.ok(Map.of("success", false, "message", "Giao dịch không thành công, bỏ qua"));
        }

        try {
            borrowService.confirmDepositPaid(request.borrowId(), request.amount(), request.transactionRef().trim());
            return ResponseEntity.ok(Map.of("success", true, "message", "Đã xác nhận thanh toán cọc"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("success", false, "message", "Không thể xác nhận thanh toán"));
        }
    }
}
