// Central settings for the monorepo CI. Change values here, not in the Jenkinsfile.
def call() {
    return [
        // Branches that run the full CI on push, and that PRs must target.
        mainBranches     : ['main', 'develop'],
        // Agent label with node, python3, go, golangci-lint, gitleaks and docker installed.
        agentLabel       : 'linux-docker',
        // Jenkins credential IDs. Only IDs live in code, the secrets live in Jenkins.
        registryCredsId  : 'dev-registry-creds',     // Username/password (or ECR token)
        chatWebhookCredId: 'chat-webhook-url',       // Secret text: Slack or Teams webhook
        chatType         : 'slack',                  // 'slack' or 'teams'
        retries          : 3,
    ]
}
