// Build the image of one service, tag it ci-<short_sha> and push it to the dev registry.
// Registry login uses Jenkins credentials, so nothing secret is in the repo.
def call(String svc, Map cfg = ciConfig()) {
    String tag = "ci-${env.GIT_COMMIT.take(7)}"
    withCredentials([usernamePassword(credentialsId: cfg.registryCredsId,
                                      usernameVariable: 'REG_USER',
                                      passwordVariable: 'REG_PASS')]) {
        withRetry(cfg.retries) {
            // Single quotes: the shell, not Groovy, expands the secrets (no leaks in logs).
            sh 'echo "$REG_PASS" | docker login "${DOCKER_REGISTRY%%/*}" -u "$REG_USER" --password-stdin'
        }
        sh "shared/ci/docker-build.sh ${svc} ${tag}"
        withRetry(cfg.retries) {
            sh "docker push \"\${DOCKER_REGISTRY}/${svc}:${tag}\""
        }
    }
    return "${env.DOCKER_REGISTRY}/${svc}:${tag}"
}
