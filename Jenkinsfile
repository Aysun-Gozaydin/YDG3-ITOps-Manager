// YDG CI hattı, Adım 4b: Checkout → Build → Unit Test.
// Bir aşama başarısız olursa sonraki aşamalar çalışmaz.
pipeline {
    agent any

    // Her dakika GitHub'a bakar; yeni commit varsa hattı başlatır.
    triggers { pollSCM('* * * * *') }

    // Jenkins'in otomatik checkout'u kapalı; checkout'u aşağıda kendimiz yapıyoruz ki ekranda ayrı aşama görünsün.
    options { skipDefaultCheckout() }

    // Jenkins Java 21 ile çalışır; aşamalar proje için Java 25 kullansın.
    environment {
        JAVA_HOME = '/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home'
        PATH = "${JAVA_HOME}/bin:/opt/homebrew/bin:${env.PATH}"
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build') {
            steps {
                dir('backend') {
                    sh 'java -version'
                    sh 'mvn -version'
                    sh 'mvn -B clean compile'
                }
            }
        }

        stage('Unit Test') {
            steps {
                dir('backend') {
                    // Yalnızca birim testleri: *ApiTest dosyaları pom.xml'de hariç, veritabanı gerekmez.
                    sh 'mvn -B test'
                }
            }
            post {
                // Testler kalsa bile rapor yayımlansın.
                always {
                    junit 'backend/target/surefire-reports/*.xml'
                }
            }
        }
    }
}
