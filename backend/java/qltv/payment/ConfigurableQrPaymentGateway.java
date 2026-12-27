package qltv.payment;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import org.springframework.stereotype.Component;

/** Tạo URL trang QR từ cấu hình; phần QR thực tế do thành viên khác phụ trách. */
@Component
public class ConfigurableQrPaymentGateway implements PaymentGateway {

    private final PaymentProperties properties;

    public ConfigurableQrPaymentGateway(PaymentProperties properties) {
        this.properties = properties;
    }

    @Override
    public PaymentInitResult createPayment(PaymentRequest request) {
        String template = properties.getQrUrlTemplate();
        if (template == null || template.isBlank()) {
            return PaymentInitResult.notConfigured(
                    "Cổng thanh toán QR chưa được cấu hình. Vui lòng liên hệ thư viện để thanh toán cọc.");
        }

        String amount = String.valueOf(request.amount());
        String description = enc(request.description());
        String returnUrl = enc(request.returnUrl() == null ? "" : request.returnUrl());
        String url = template;

        if (containsPlaceholder(url)) {
            url = url.replace("{borrowId}", String.valueOf(request.borrowId()))
                     .replace("{amount}", amount)
                     .replace("{readerId}", String.valueOf(request.readerId()))
                     .replace("{readerCode}", enc(request.readerCode() == null ? "" : request.readerCode()))
                     .replace("{description}", description)
                     .replace("{returnUrl}", returnUrl);
        } else {
            String sep = url.contains("?") ? "&" : "?";
            url = url + sep
                    + "borrowId=" + request.borrowId()
                    + "&amount=" + amount
                    + "&description=" + description
                    + "&returnUrl=" + returnUrl;
        }

        return PaymentInitResult.redirect(url);
    }

    private boolean containsPlaceholder(String url) {
        return url.contains("{borrowId}") || url.contains("{amount}")
                || url.contains("{readerId}") || url.contains("{readerCode}")
                || url.contains("{description}") || url.contains("{returnUrl}");
    }

    private String enc(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
