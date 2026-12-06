// Monorepo CI: detect changed services, lint, test, scan, build images, notify.
// CD (deploy) is out of scope: the pipeline stops at a manual "ready to deploy" gate.
//
// The shared library (vars/ in this repo) is registered in Jenkins as "monorepo-ci".
@Library('monorepo-ci') _

def cfg = ciConfig()
List services = []

pipeline {
    agent none

    parameters {
        booleanParam(name: 'FORCE_ALL_SERVICES', defaultValue: false,
                     description: 'Ignore git diff and check every service')
    }

    options {
        buildDiscarder(logRotator(numToKeepStr: '30'))
        disableConcurrentBuilds(abortPrevious: true)   // a new push cancels the old build
        parallelsAlwaysFailFast()                       // fail-fast in every parallel block
        timeout(time: 60, unit: 'MINUTES')
    }

    environment {
        // Registry URL comes from a Jenkins global variable; not a secret, but not hardcoded either.
        DOCKER_REGISTRY = "${env.DEV_DOCKER_REGISTRY ?: 'localhost:5000'}"
    }

    stages {
        stage('CI') {
            agent { label cfg.agentLabel }
            stages {
                stage('Detect Changes') {
                    steps {
                        script {
                            env.SHORT_SHA = env.GIT_COMMIT.take(7)   // kept for later stages and notifications
                            if (!detectChangedServices.isEligible(cfg)) {
                                echo "Branch '${env.BRANCH_NAME}' is not main/develop or a PR to them: skipping CI"
                            } else {
                                services = detectChangedServices(cfg)
                            }
                            env.SERVICES = services.join(',')
                            currentBuild.description = services ? "services: ${env.SERVICES}" : 'no service changes'
                            echo "Services to check: ${services ?: 'none'}"
                        }
                    }
                }

                stage('Lint & Code Quality') {
                    when { expression { services } }
                    steps {
                        script {
                            forEachService(services) { svc ->
                                withRetry(cfg.retries) { sh "shared/ci/deps.sh ${svc}" }   // network: retry
                                sh "shared/ci/lint.sh ${svc}"                                // code: no retry
                            }
                        }
                    }
                }

                stage('Unit Tests') {
                    when { expression { services } }
                    steps {
                        script {
                            forEachService(services) { svc ->
                                try {
                                    sh "shared/ci/test.sh ${svc}"
                                } finally {
                                    publishServiceReports(svc)
                                }
                            }
                        }
                    }
                }

                stage('Security Scans') {
                    when { expression { services } }
                    steps {
                        script {
                            Map scans = [failFast: true]
                            scans['secrets (gitleaks)'] = { sh 'shared/ci/scan.sh --secrets' }
                            services.each { svc ->
                                String s = svc
                                scans["sast ${s}"] = { sh "shared/ci/scan.sh ${s}" }
                            }
                            parallel scans
                        }
                    }
                    post {
                        always { archiveArtifacts artifacts: 'reports/**/*.json', allowEmptyArchive: true }
                    }
                }

                stage('Docker Build & Push') {
                    when { expression { services } }
                    steps {
                        script {
                            forEachService(services) { svc -> dockerBuildPush(svc, cfg) }
                        }
                    }
                    post {
                        success { archiveArtifacts artifacts: 'reports/images.txt', allowEmptyArchive: true }
                    }
                }
            }
        }

        stage('Ready to Deploy?') {
            // Manual gate only for main. No agent is held while a person decides.
            when {
                beforeAgent true
                allOf { branch 'main'; expression { services } }
            }
            steps {
                timeout(time: 1, unit: 'HOURS') {
                    input message: "Images ci-${env.SHORT_SHA} are in the dev registry. Mark as ready to deploy?",
                          ok: 'Ready to deploy'
                }
                echo 'Approved. Deployment (CD) is out of scope for this pipeline.'
            }
        }
    }

    post {
        always {
            node(cfg.agentLabel) {
                notifyChat(currentBuild.currentResult, cfg)
            }
        }
    }
}
