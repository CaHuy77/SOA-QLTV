package qltv.payment;

/** Cổng tích hợp thanh toán QR. Có thể thay implementation khi bên thanh toán bàn giao API. */
public interface PaymentGateway {

    PaymentInitResult createPayment(PaymentRequest request);
}
