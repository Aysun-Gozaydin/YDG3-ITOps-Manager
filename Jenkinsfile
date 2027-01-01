// YDG CI hattı: Checkout → Build → Unit Test → Run → Integration Test → E2E Test → AI Agent Test → Deploy.
// Bir aşama başarısız olursa sonraki aşamalar çalışmaz.
pipeline {
    agent any

    triggers {
        // Asıl yol: GitHub, push'u webhook ile haber verir (ngrok tüneli açıkken). Konsol: "Started by GitHub push by ...".
        githubPush()
        // Yedek: tünel kapalıyken 5 dakikada bir GitHub'a bakar. Konsol: "Started by an SCM change".
        pollSCM('H/5 * * * *')
    }

    options {
        // Jenkins'in otomatik checkout'u kapalı; checkout'u aşağıda kendimiz yapıyoruz ki ekranda ayrı aşama görünsün.
        skipDefaultCheckout()
        // Aynı anda tek build: iki build aynı portları ve aynı veritabanını kullanırdı.
        disableConcurrentBuilds()
    }

    // Jenkins Java 21 ile çalışır; aşamalar proje için Java 25 kullansın.
    environment {
        JAVA_HOME = '/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home'
        // docker ve docker-credential-desktop, Docker Desktop'ın bin klasöründe.
        PATH = "${JAVA_HOME}/bin:/opt/homebrew/bin:/Applications/Docker.app/Contents/Resources/bin:${env.PATH}"
    }

    stages {
        stage('Checkout') {
            // Süre sınırı: aşama takılırsa (ör. ağ kesilirse) Jenkins onu durdurur, sonrakiler çalışmaz.
            options { timeout(time: 5, unit: 'MINUTES') }
            steps {
                script {
                    // skipDefaultCheckout açıkken GIT_* değişkenleri kendiliğinden dolmaz; checkout'un döndürdüğü
                    // haritadan alınır. AI ajanı bu commit'ten bu yana olan değişiklikleri denetler.
                    def scmVars = checkout scm
                    env.AI_BASE = scmVars.GIT_PREVIOUS_SUCCESSFUL_COMMIT ?: ''
                }
            }
        }

        stage('Build') {
            options { timeout(time: 10, unit: 'MINUTES') }
            steps {
                dir('backend') {
                    sh 'java -version'
                    sh 'mvn -version'
                    sh 'mvn -B clean compile'
                }
            }
        }

        stage('Unit Test') {
            options { timeout(time: 10, unit: 'MINUTES') }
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

        stage('Run') {
            // Olağan süre yarım dakikadan az; imaj önbelleği boşsa derleme dakikalar sürebilir.
            options { timeout(time: 20, unit: 'MINUTES') }
            // Parolalar Jenkins Credentials'tan gelir; Jenkins günlükte bunları **** olarak gizler.
            environment {
                POSTGRES_PASSWORD = credentials('ydg-postgres-password')
                JWT_SECRET        = credentials('ydg-jwt-secret')
                E2E_PASSWORD      = credentials('ydg-e2e-password')
            }
            steps {
                sh 'docker --version'
                sh 'docker compose version'
                // Temiz başlangıç: eski konteynerler ve veritabanı volume'u silinir, şema yeniden kurulur.
                sh 'docker compose down -v'
                // --wait: db ve api "healthy" olana kadar bekler; olmazsa aşama başarısız olur.
                sh 'docker compose up --build -d --wait --wait-timeout 300'
                sh 'docker compose ps'
            }
            post {
                // unsuccessful: süre sınırı dolup aşama durdurulunca da günlük yazılsın.
                unsuccessful {
                    sh 'docker compose logs --tail=80'
                }
            }
        }

        stage('Integration Test') {
            options { timeout(time: 10, unit: 'MINUTES') }
            // Testler Docker'daki test veritabanına bağlanır (Mac'teki 5432'ye değil).
            // Kanıt: konsoldaki Hibernate "Database version" satırı 16 yazar (Mac'teki PostgreSQL 14).
            environment {
                DB_PASSWORD = credentials('ydg-postgres-password')
                TEST_DB_URL = 'jdbc:postgresql://localhost:15432/iots_manager_test'
            }
            steps {
                dir('backend') {
                    // Yalnızca entegrasyon testleri (failsafe); birim testleri önceki aşamada koştu.
                    sh 'mvn -B failsafe:integration-test failsafe:verify'
                }
            }
            post {
                // Testler kalsa bile rapor yayımlansın.
                always {
                    junit 'backend/target/failsafe-reports/*.xml'
                }
            }
        }

        stage('E2E Test') {
            options { timeout(time: 10, unit: 'MINUTES') }
            // Selenium testleri Run aşamasında açılan uygulamada (web) ve tarayıcıda (browser) koşar.
            // Parola Jenkins Credentials'tan gelir. Yavaş izleme modu (E2E_SLOW_MS) burada tanımlanmaz.
            environment {
                E2E_PASSWORD = credentials('ydg-e2e-password')
            }
            steps {
                dir('backend') {
                    // Yalnızca *E2ETest dosyaları (pom.xml'deki e2e profili).
                    sh 'mvn -B -Pe2e test-compile failsafe:integration-test failsafe:verify'
                }
            }
            post {
                // Testler kalsa bile rapor yayımlansın.
                always {
                    junit 'backend/target/e2e-reports/*.xml'
                }
                // Test kalırsa ekran görüntüleri build'e eklensin; görüntü yoksa hata vermesin.
                unsuccessful {
                    archiveArtifacts artifacts: 'backend/target/e2e-screenshots/*.png', allowEmptyArchive: true
                }
            }
        }

        stage('AI Agent Test') {
            // 6a (ai-agent/agent.py): testsiz kodu bulur. Kararı kurallar verir; model yalnızca rapora öneri yazar.
            // 6b (ai-agent/scenarios.py): model gereksinimden senaryo üretir, Run aşamasında açılan API'de denenir.
            //     Hattı yalnızca API'nin 5xx vermesi veya ajanın çalışamaması durdurur; beklenti uyuşmazlığı
            //     raporda "insan kontrol etmeli" olarak kalır.
            // Ollama kapalıysa 6a'nın kuralları yine karar verir, 6b senaryo çalıştırmadığını raporun başına yazar.
            // Olağan süre birkaç dakika (6a en fazla 3, 6b 6 model çağrısı; her çağrı en çok 180 sn).
            options { timeout(time: 25, unit: 'MINUTES') }
            steps {
                dir('backend') {
                    // Birleşik rapor birim ve entegrasyon kapsamının ikisini de içermeli; biri eksikse aşama kalır.
                    sh 'test -s target/jacoco-unit.exec && test -s target/jacoco-it.exec'
                    sh 'mvn -B jacoco:merge@merge-results jacoco:report@merged-report'
                }
                // 8 GB bellek: model yüklenmeden önce Selenium tarayıcısı durur (E2E bitti).
                // Konteyner etiketle bulunur: yalnızca ydg-itops projesinin browser servisi; compose parola istemez.
                sh '''
                    id=$(docker ps -q --filter label=com.docker.compose.project=ydg-itops --filter label=com.docker.compose.service=browser)
                    if [ -n "$id" ]; then docker stop "$id" || echo "browser durdurulamadı; aşama devam ediyor"; else echo "browser çalışmıyor; durdurulacak konteyner yok"; fi
                '''
                sh '''
                    if [ -n "$AI_BASE" ]; then
                        BASE="$AI_BASE"
                        echo "AI ajanı base: $BASE (son başarılı build)"
                    else
                        BASE=HEAD
                        echo "Önceki başarılı build yok; base=HEAD, git farkı boş: Kural 1 ve 2 bu build'de denetlenmez, Kural 3 ve 4 denetlenir."
                    fi
                    python3 ai-agent/agent.py --base "$BASE"
                '''
                // 6b: yukarıdaki 6a adımı kalırsa bu adım çalışmaz, hat hemen durur.
                // Parola yalnızca bu adımda tanımlıdır; Jenkins günlükte **** olarak gizler.
                withCredentials([string(credentialsId: 'ydg-e2e-password', variable: 'E2E_PASSWORD')]) {
                    sh 'python3 ai-agent/scenarios.py'
                }
            }
            post {
                // Aşama kalsa da raporlar build'e eklensin; tarayıcı yeniden başlasın.
                // 6a kaldıysa 6b raporu oluşmaz; allowEmptyArchive bu yüzden açık.
                always {
                    archiveArtifacts artifacts: 'backend/target/ai-agent-rapor.md, backend/target/ai-agent-senaryolar.md', allowEmptyArchive: true
                    sh '''
                        id=$(docker ps -aq --filter label=com.docker.compose.project=ydg-itops --filter label=com.docker.compose.service=browser)
                        if [ -n "$id" ]; then docker start "$id" || echo "browser başlatılamadı"; else echo "browser konteyneri yok; başlatılmadı"; fi
                    '''
                }
            }
        }

        stage('Deploy') {
            // Önceki aşamalardan biri kalırsa Jenkins bu aşamayı atlar: testten geçmeyen sürüm canlıya çıkmaz.
            // docker/canli/deploy.sh: testlerden geçen imajı yeniden derlemeden canlı ortama (http://localhost:25173)
            // kurar ve doğrular. Doğrulama kalırsa önceki sürüme döner, aşama yine kırmızı olur.
            options { timeout(time: 15, unit: 'MINUTES') }
            // Test ortamınınkilerden farklı değerler. Yönetici parolası yalnızca ilk kurulumda kullanılır.
            environment {
                CANLI_POSTGRES_PASSWORD = credentials('ydg-canli-postgres-password')
                CANLI_JWT_SECRET        = credentials('ydg-canli-jwt-secret')
                CANLI_ADMIN_PASSWORD    = credentials('ydg-canli-admin-password')
            }
            steps {
                sh 'docker/canli/deploy.sh'
            }
        }
    }

    // 6c (ai-agent/build_report.py): build bitince, yeşil de olsa kırmızı da olsa, ne olduğunu tek raporda özetler.
    // Kesin bilgiyi Python çıkarır; model yalnızca kırmızı build'de olası nedeni yazar.
    post {
        always {
            // Build sonucunu değiştirmez: hata veya süre aşımı catchError'da kalır, yalnızca rapor eksik olur.
            // 5 dakikalık sınır betiğin içindedir (TIME_LIMIT). Jenkins'in timeout adımı bilerek kullanılmaz:
            // catchError içinde bile build'i ABORTED yapıyor (denendi).
            catchError(buildResult: 'SUCCESS', stageResult: 'SUCCESS', message: '6c raporu oluşmadı; build sonucu değişmedi') {
                // Parolalar betiğe yalnızca raporda gizlenebilsinler diye verilir.
                withCredentials([
                    string(credentialsId: 'ydg-postgres-password', variable: 'POSTGRES_PASSWORD'),
                    string(credentialsId: 'ydg-jwt-secret', variable: 'JWT_SECRET'),
                    string(credentialsId: 'ydg-e2e-password', variable: 'E2E_PASSWORD'),
                    string(credentialsId: 'ydg-canli-postgres-password', variable: 'CANLI_POSTGRES_PASSWORD'),
                    string(credentialsId: 'ydg-canli-jwt-secret', variable: 'CANLI_JWT_SECRET'),
                    string(credentialsId: 'ydg-canli-admin-password', variable: 'CANLI_ADMIN_PASSWORD')
                ]) {
                    withEnv(["BUILD_SONUCU=${currentBuild.currentResult}"]) {
                        // Önceki build'in raporu bu build'e eklenmesin diye önce silinir.
                        sh '''
                            rm -f backend/target/ai-agent-ozet.md
                            python3 ai-agent/build_report.py --docker
                        '''
                    }
                }
                archiveArtifacts artifacts: 'backend/target/ai-agent-ozet.md'
            }
        }
    }
}
