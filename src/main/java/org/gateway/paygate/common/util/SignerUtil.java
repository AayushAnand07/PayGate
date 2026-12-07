package org.gateway.paygate.common.util;

import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

@Component
public class SignerUtil {

    private static final String HMAC_SHA256_ALGORITHM = "HmacSHA256";

        public String sign(String payload, String secret) {
            try{
                Mac mac = Mac.getInstance(HMAC_SHA256_ALGORITHM);
                mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA256_ALGORITHM));
                byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
                return HexFormat.of().formatHex(digest);
            }
           catch (Exception e){
                throw new RuntimeException("Failed to sign payload", e);
            }
        }
}
