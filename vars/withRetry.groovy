// Retry a flaky block (network, registry...) with a growing pause between attempts.
//   withRetry(3) { sh 'npm ci' }
def call(int attempts = 3, Closure body) {
    int attempt = 0
    retry(attempts) {
        attempt++
        if (attempt > 1) {
            int pause = 5 * (attempt - 1)
            echo "Retry ${attempt}/${attempts} after ${pause}s"
            sleep time: pause, unit: 'SECONDS'
        }
        body()
    }
}
