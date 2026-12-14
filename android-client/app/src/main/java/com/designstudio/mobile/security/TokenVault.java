package com.designstudio.mobile.security;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

public class TokenVault {
  private final SharedPreferences prefs;
  private static final String ALIAS = "designstudio.refresh";

  public TokenVault(Context context) {
    prefs = context.getSharedPreferences("session", 0);
  }

  private SecretKey key() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
    KeyGenerator generator = KeyGenerator.getInstance("AES", "AndroidKeyStore");
    generator.init(
        new KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes("GCM")
            .setEncryptionPaddings("NoPadding")
            .build());
    return generator.generateKey();
  }

  public synchronized void save(String value) throws Exception {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key());
    byte[] ciphertext = cipher.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    if (!prefs
        .edit()
        .putString("iv", Base64.encodeToString(cipher.getIV(), 2))
        .putString("data", Base64.encodeToString(ciphertext, 2))
        .commit()) throw new java.io.IOException("Ошибка записи сессии");
  }

  public synchronized String read() throws Exception {
    String data = prefs.getString("data", null);
    if (data == null) return null;
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(
        Cipher.DECRYPT_MODE,
        key(),
        new GCMParameterSpec(128, Base64.decode(prefs.getString("iv", ""), 2)));
    return new String(
        cipher.doFinal(Base64.decode(data, 2)), java.nio.charset.StandardCharsets.UTF_8);
  }

  public synchronized void clear() {
    prefs.edit().clear().commit();
  }
}
