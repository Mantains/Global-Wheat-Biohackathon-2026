package org.globalwheat.field;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Vault {
    private static final String ALIAS = "wheat.gateway";
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("field", Context.MODE_PRIVATE);
    }
    private static synchronized SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey)store.getKey(ALIAS, null);
        KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT |
                KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    static void save(Context c, String token) throws Exception {
        SharedPreferences.Editor edit = prefs(c).edit();
        if (token.isEmpty()) {
            edit.remove("secret").remove("iv").apply();
            return;
        }
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key());
        edit.putString("secret", Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)), 2))
            .putString("iv", Base64.encodeToString(cipher.getIV(), 2)).apply();
    }
    static String read(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        if (!p.contains("secret")) return "";
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p.getString("iv",""),2)));
        return new String(cipher.doFinal(Base64.decode(p.getString("secret",""),2)), StandardCharsets.UTF_8);
    }
}
