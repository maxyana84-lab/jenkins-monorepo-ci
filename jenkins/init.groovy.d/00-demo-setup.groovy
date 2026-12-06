// Local demo setup for Jenkins (runs once at start-up from $JENKINS_HOME/init.groovy.d).
// Every secret comes from an environment variable of the Jenkins process: nothing is hardcoded.
//   JENKINS_ADMIN_PASSWORD, REGISTRY_USER, REGISTRY_PASSWORD, CHAT_WEBHOOK_URL, MONOREPO_GIT_URL
import com.cloudbees.plugins.credentials.CredentialsScope
import com.cloudbees.plugins.credentials.SystemCredentialsProvider
import com.cloudbees.plugins.credentials.domains.Domain
import com.cloudbees.plugins.credentials.impl.UsernamePasswordCredentialsImpl
import hudson.security.FullControlOnceLoggedInAuthorizationStrategy
import hudson.security.HudsonPrivateSecurityRealm
import hudson.slaves.EnvironmentVariablesNodeProperty
import hudson.util.Secret
import jenkins.branch.BranchSource
import jenkins.model.Jenkins
import jenkins.plugins.git.GitSCMSource
import jenkins.plugins.git.traits.BranchDiscoveryTrait
import jenkins.scm.impl.trait.RegexSCMHeadFilterTrait
import org.jenkinsci.plugins.plaincredentials.impl.StringCredentialsImpl
import org.jenkinsci.plugins.workflow.libs.GlobalLibraries
import org.jenkinsci.plugins.workflow.libs.LibraryConfiguration
import org.jenkinsci.plugins.workflow.libs.SCMSourceRetriever
import org.jenkinsci.plugins.workflow.multibranch.WorkflowMultiBranchProject

def env = System.getenv()
def j = Jenkins.get()
String gitUrl = env.MONOREPO_GIT_URL

// 1. Security: local admin user, logged-in users can do everything.
if (!(j.securityRealm instanceof HudsonPrivateSecurityRealm)) {
    def realm = new HudsonPrivateSecurityRealm(false)
    realm.createAccount('admin', env.JENKINS_ADMIN_PASSWORD)
    j.securityRealm = realm
    def auth = new FullControlOnceLoggedInAuthorizationStrategy()
    auth.allowAnonymousRead = false
    j.authorizationStrategy = auth
}

// Public URL of Jenkins (used for links in chat notifications).
jenkins.model.JenkinsLocationConfiguration.get().url = env.JENKINS_URL ?: 'http://localhost:8080/'

// 2. The built-in node acts as the "linux-docker" agent (has node, python, go, docker...).
j.numExecutors = 6
j.labelString = 'linux-docker'

// 3. Global environment variables (not secrets).
def props = j.globalNodeProperties
props.removeAll(EnvironmentVariablesNodeProperty)
props.add(new EnvironmentVariablesNodeProperty([
    new EnvironmentVariablesNodeProperty.Entry('DEV_DOCKER_REGISTRY', env.DEV_DOCKER_REGISTRY ?: 'localhost:5000'),
    new EnvironmentVariablesNodeProperty.Entry('EXTRA_CA_FILE', env.EXTRA_CA_FILE ?: ''),
]))

// 4. Credentials: stored encrypted by Jenkins, referenced by ID in the pipeline.
def store = SystemCredentialsProvider.instance.store
def existing = store.getCredentials(Domain.global())*.id
if (!existing.contains('dev-registry-creds')) {
    store.addCredentials(Domain.global(), new UsernamePasswordCredentialsImpl(
        CredentialsScope.GLOBAL, 'dev-registry-creds', 'Dev Docker registry',
        env.REGISTRY_USER, env.REGISTRY_PASSWORD))
}
if (!existing.contains('chat-webhook-url')) {
    store.addCredentials(Domain.global(), new StringCredentialsImpl(
        CredentialsScope.GLOBAL, 'chat-webhook-url', 'Slack/Teams incoming webhook',
        Secret.fromString(env.CHAT_WEBHOOK_URL)))
}

// 5. Global shared library "monorepo-ci" = vars/ folder of the monorepo itself.
def libSource = new GitSCMSource(gitUrl)
libSource.traits = [new BranchDiscoveryTrait()]
def lib = new LibraryConfiguration('monorepo-ci', new SCMSourceRetriever(libSource))
lib.defaultVersion = 'main'
lib.allowVersionOverride = true
GlobalLibraries.get().libraries = [lib]

// 6. Multibranch job: one pipeline per branch, only main and develop are built.
if (j.getItem('monorepo-ci') == null) {
    def job = j.createProject(WorkflowMultiBranchProject, 'monorepo-ci')
    def src = new GitSCMSource(gitUrl)
    src.id = 'monorepo'
    src.traits = [new BranchDiscoveryTrait(), new RegexSCMHeadFilterTrait('main|develop')]
    job.sourcesList.add(new BranchSource(src))
    job.save()
}
j.save()
println '[demo-setup] Jenkins configured'
