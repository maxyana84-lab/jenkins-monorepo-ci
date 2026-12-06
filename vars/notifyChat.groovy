// Send the build result to Slack or MS Teams through an incoming webhook.
// The webhook URL is a Jenkins "Secret text" credential.
def call(String status, Map cfg = ciConfig()) {
    String icon = [SUCCESS: ':white_check_mark:', FAILURE: ':x:', UNSTABLE: ':warning:',
                   ABORTED: ':no_entry_sign:'].get(status, ':information_source:')
    String services = env.SERVICES ?: 'none'
    String text = "${icon} *${env.JOB_NAME}* #${env.BUILD_NUMBER}: *${status}*\n" +
                  "Branch: ${env.BRANCH_NAME}  Commit: ${(env.GIT_COMMIT ?: '').take(7)}\n" +
                  "Services: ${services}\n${env.BUILD_URL}"
    Map payload = cfg.chatType == 'teams' ? [text: text.replace('*', '**')] : [text: text]
    writeFile file: 'chat-payload.json', text: groovy.json.JsonOutput.toJson(payload)
    try {
        withCredentials([string(credentialsId: cfg.chatWebhookCredId, variable: 'WEBHOOK_URL')]) {
            withRetry(cfg.retries) {
                sh 'curl -fsS -X POST -H "Content-Type: application/json" --data @chat-payload.json "$WEBHOOK_URL"'
            }
        }
    } catch (err) {
        // A broken chat must never change the result of the build itself.
        echo "Chat notification failed: ${err}"
    }
}
