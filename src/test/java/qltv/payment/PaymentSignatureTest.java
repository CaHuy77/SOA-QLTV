package qltv.payment;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PaymentSignatureTest {

    private static final String SECRET = "test-secret";

    @Test
    void signAndVerify_roundTrip() {
        String signature = PaymentSignature.sign(SECRET, 12L, 200_000L, "TX-123", "SUCCESS");

        assertThat(PaymentSignature.verify(SECRET, 12L, 200_000L, "TX-123", "SUCCESS", signature))
                .isTrue();
    }

    @Test
    void verify_rejectsTamperedPayloadOrSignature() {
        String signature = PaymentSignature.sign(SECRET, 12L, 200_000L, "TX-123", "SUCCESS");

        assertThat(PaymentSignature.verify(SECRET, 12L, 100_000L, "TX-123", "SUCCESS", signature))
                .isFalse();
        assertThat(PaymentSignature.verify("wrong-secret", 12L, 200_000L, "TX-123", "SUCCESS", signature))
                .isFalse();
        assertThat(PaymentSignature.verify(SECRET, 12L, 200_000L, "TX-123", "SUCCESS", ""))
                .isFalse();
    }

    @Test
    void configurableGateway_buildsUrlFromTemplate() {
        PaymentProperties properties = new PaymentProperties();
        properties.setQrUrlTemplate("https://pay.example/qr?borrowId={borrowId}&amount={amount}&desc={description}&returnUrl={returnUrl}");
        ConfigurableQrPaymentGateway gateway = new ConfigurableQrPaymentGateway(properties);

        PaymentInitResult result = gateway.createPayment(new PaymentRequest(
                7L, 1L, "DG001", 100_000L, "Dat coc muon sach phieu #7", "http://localhost/borrows/7/pay/result"));

        assertThat(result.configured()).isTrue();
        assertThat(result.redirectUrl())
                .startsWith("https://pay.example/qr?borrowId=7&amount=100000")
                .contains("returnUrl=http%3A%2F%2Flocalhost%2Fborrows%2F7%2Fpay%2Fresult");
    }

    @Test
    void configurableGateway_reportsNotConfiguredWhenTemplateBlank() {
        ConfigurableQrPaymentGateway gateway = new ConfigurableQrPaymentGateway(new PaymentProperties());

        PaymentInitResult result = gateway.createPayment(new PaymentRequest(
                7L, 1L, "DG001", 100_000L, "desc", "return"));

        assertThat(result.configured()).isFalse();
        assertThat(result.message()).contains("chưa được cấu hình");
    }
}
