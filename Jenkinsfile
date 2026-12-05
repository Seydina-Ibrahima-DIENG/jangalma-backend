// Pipeline Jenkins du backend (équivalent de .github/workflows/backend.yml et images.yml).
// Chaque étape tourne dans sa propre image Docker : rien à installer dans Jenkins.
pipeline {
    agent none

    options {
        timeout(time: 30, unit: 'MINUTES')
        timestamps()
        disableConcurrentBuilds()
    }

    stages {
        stage('Compiler et tester (mvn verify)') {
            agent {
                docker {
                    image 'maven:3.9-eclipse-temurin-21'
                    // Cache Maven partagé entre les builds : évite de retélécharger les dépendances
                    // DNS explicites : le DNS par défaut de Docker Desktop échoue par moments
                    args '-v jenkins-m2:/root/.m2 --dns 8.8.8.8 --dns 1.1.1.1'
                    reuseNode true
                }
            }
            steps {
                // Délais de connexion et de lecture : évite qu'un téléchargement bloqué fige le build
                // retry(3) : relance le build si un téléchargement échoue (le cache Maven garde ce qui est déjà téléchargé)
                retry(3) {
                    sh 'mvn -B -ntp -Daether.connector.connectTimeout=60000 -Daether.connector.requestTimeout=180000 verify'
                }
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: '**/target/surefire-reports/*.xml'
                }
            }
        }

        stage('Images Docker des 7 services') {
            agent {
                docker {
                    image 'docker:cli'
                    args '-v /var/run/docker.sock:/var/run/docker.sock'
                    reuseNode true
                }
            }
            steps {
                sh '''
                    for service in eureka-server api-gateway identity-service academic-service \
                                   matching-service resource-service notification-service; do
                        echo "=== Image $service ==="
                        docker build --build-arg SERVICE=$service -t jangalma-$service:${BUILD_NUMBER} .
                    done
                '''
            }
        }
    }
}
