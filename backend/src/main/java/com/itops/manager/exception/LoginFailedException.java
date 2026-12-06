package com.itops.manager.exception;

/**
 * Başarısız giriş. Istemciye HER ZAMAN aynı genel mesaj döner (kullanıcı var mi, kilitli mi,
 * onay mi bekliyor belli olmaz). Gerçek neden (reason) yalnızca testlerde ve sunucu tarafında kullanılır.
 */
public class LoginFailedException extends RuntimeException {

    public enum Reason {
        UNKNOWN_EMAIL,
        BAD_PASSWORD,
        LOCKED,
        ACCOUNT_PENDING,
        ACCOUNT_DISABLED,
        EMPLOYEE_INACTIVE
    }

    public static final String PUBLIC_MESSAGE = "E-posta veya parola hatalı ya da hesap kullanıma açık değil";

    private final Reason reason;

    public LoginFailedException(Reason reason) {
        super(PUBLIC_MESSAGE);
        this.reason = reason;
    }

    public Reason getReason() { return reason; }
}
