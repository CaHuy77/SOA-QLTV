package qltv.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Cấu hình tích hợp cổng thanh toán QR (do thành viên khác cung cấp URL/API). */
@Component
@ConfigurationProperties(prefix = "app.payment")
public class PaymentProperties {

    /**
     * URL mẫu trang QR. Hỗ trợ placeholder:
     * {borrowId}, {amount}, {description}, {returnUrl}.
     * Để trống nếu chưa kết nối cổng thanh toán.
     */
    private String qrUrlTemplate = "";

    /** Secret dùng để ký/xác thực callback thanh toán (HMAC-SHA256). */
    private String callbackSecret = "change-me-in-production";

    /** Bật endpoint giả lập thanh toán để test khi chưa có cổng QR thật. */
    private boolean mockEnabled = false;

    public String getQrUrlTemplate() {
        return qrUrlTemplate;
    }

    public void setQrUrlTemplate(String qrUrlTemplate) {
        this.qrUrlTemplate = qrUrlTemplate;
    }

    public String getCallbackSecret() {
        return callbackSecret;
    }

    public void setCallbackSecret(String callbackSecret) {
        this.callbackSecret = callbackSecret;
    }

    public boolean isMockEnabled() {
        return mockEnabled;
    }

    public void setMockEnabled(boolean mockEnabled) {
        this.mockEnabled = mockEnabled;
    }
}
