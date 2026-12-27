package qltv.payment;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Ký và xác thực callback thanh toán bằng HMAC-SHA256. */
public final class PaymentSignature {

    private PaymentSignature() {
    }

    public static String sign(String secret, Long borrowId, long amount,
                              String transactionRef, String status) {
        try {
            String payload = payload(borrowId, amount, transactionRef, status);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (Exception e) {
            throw new IllegalStateException("Không thể tạo chữ ký thanh toán", e);
        }
    }

    public static boolean verify(String secret, Long borrowId, long amount,
                                 String transactionRef, String status, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        String expected = sign(secret, borrowId, amount, transactionRef, status);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                signature.trim().toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    public static String payload(Long borrowId, long amount, String transactionRef, String status) {
        return (borrowId == null ? "" : borrowId) + "|" + amount + "|"
                + (transactionRef == null ? "" : transactionRef) + "|"
                + (status == null ? "" : status);
    }
}
