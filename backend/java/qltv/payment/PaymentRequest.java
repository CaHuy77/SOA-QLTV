package qltv.payment;

/** Dữ liệu đầu vào để tạo giao dịch thanh toán cọc. */
public record PaymentRequest(
        Long borrowId,
        Long readerId,
        String readerCode,
        long amount,
        String description,
        String returnUrl
) {
}
