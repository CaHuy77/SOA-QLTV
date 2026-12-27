package qltv.payment;

/** Kết quả khởi tạo thanh toán QR. */
public record PaymentInitResult(boolean configured, String redirectUrl, String message) {

    public static PaymentInitResult redirect(String url) {
        return new PaymentInitResult(true, url, null);
    }

    public static PaymentInitResult notConfigured(String message) {
        return new PaymentInitResult(false, null, message);
    }
}
