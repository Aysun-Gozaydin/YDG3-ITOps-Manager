package com.itops.manager.e2e;

import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.LifecycleMethodExecutionExceptionHandler;
import org.openqa.selenium.OutputType;
import org.openqa.selenium.TakesScreenshot;
import org.openqa.selenium.WebDriver;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

/**
 * Test kalırsa tarayıcının o anki ekran görüntüsünü target/e2e-screenshots/<test adı>.png olarak kaydeder.
 * İki yerde devreye girer:
 *   - test metodu kalınca (AfterTestExecutionCallback, @AfterEach'ten önce çalışır; tarayıcı henüz açıktır)
 *   - hazırlık (@BeforeEach) kalınca, ör. giriş sayfası hiç açılmazsa
 */
class ScreenshotOnFailure implements AfterTestExecutionCallback, LifecycleMethodExecutionExceptionHandler {

    private final Supplier<WebDriver> driver;

    ScreenshotOnFailure(Supplier<WebDriver> driver) {
        this.driver = driver;
    }

    @Override
    public void afterTestExecution(ExtensionContext context) throws Exception {
        if (context.getExecutionException().isPresent()) {
            save(context);
        }
    }

    @Override
    public void handleBeforeEachMethodExecutionException(ExtensionContext context, Throwable error) throws Throwable {
        save(context);
        throw error;   // test yine kalsın
    }

    private void save(ExtensionContext context) throws Exception {
        if (driver.get() == null) {
            return;   // tarayıcı hiç açılamadı
        }
        Path dir = Path.of("target", "e2e-screenshots");
        Files.createDirectories(dir);
        Path file = dir.resolve(context.getRequiredTestMethod().getName() + ".png");
        byte[] png = ((TakesScreenshot) driver.get()).getScreenshotAs(OutputType.BYTES);
        Files.write(file, png);
        System.out.println("Ekran görüntüsü kaydedildi: " + file.toAbsolutePath());
    }
}
