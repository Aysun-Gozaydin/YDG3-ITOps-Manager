package com.itops.manager.tools;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.Console;
import java.util.Arrays;

/**
 * Komut satırı aracı: bir parolanın bcrypt hash'ini üretir (ilk ADMIN parolasını ayarlamak için).
 * Hiçbir API endpoint'ine bağlı değildir, Spring uygulamasını başlatmaz ve veritabanına BAGLANMAZ.
 *
 * Parola gizli girdi olarak terminalden okunur (ekranda görünmez), iki kez sorulur ve
 * hiçbir yere yazılmaz/loglanmaz. Cikti YALNIZCA hash'tir.
 *
 * Calistirma (backend klasöründe, etkileşimli bir terminalde):
 *   mvn -q compile dependency:build-classpath -Dmdep.outputFile=target/cp.txt
 *   java -cp "target/classes:$(cat target/cp.txt)" com.itops.manager.tools.PasswordHashTool
 */
public final class PasswordHashTool {

    private PasswordHashTool() {
    }

    public static void main(String[] args) {
        Console console = System.console();
        if (console == null) {
            System.err.println("Etkilesimli terminal gerekli (parola gizli okunur). Komutu dogrudan terminalde calistirin.");
            System.exit(1);
        }
        char[] first = console.readPassword("Yeni parola: ");
        char[] second = console.readPassword("Yeni parola (tekrar): ");
        try {
            if (first == null || second == null || !Arrays.equals(first, second)) {
                System.err.println("Parolalar eslesmiyor.");
                System.exit(1);
            }
            String password = new String(first);
            if (password.length() < 8 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                System.err.println("Parola en az 8 karakter, en fazla 72 bayt olmali.");
                System.exit(1);
            }
            System.out.println(new BCryptPasswordEncoder().encode(password));
        } finally {
            if (first != null) Arrays.fill(first, '\0');
            if (second != null) Arrays.fill(second, '\0');
        }
    }
}
