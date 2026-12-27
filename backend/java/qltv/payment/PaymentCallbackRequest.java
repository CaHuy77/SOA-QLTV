package qltv.payment;

/** Body callback thanh toán cọc do cổng thanh toán gửi về. */
public record PaymentCallbackRequest(
        Long borrowId,
        Long amount,
        String transactionRef,
        String status,
        String signature
) {
}
