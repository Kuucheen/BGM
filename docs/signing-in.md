# Signing in

You can sign in directly with GitHub, which is the fastest option, or use a personal access token to choose exactly which permissions the
app receives.

## With GitHub

1. Tap **Sign in with GitHub** to get a one-time device code.
2. Open github.com from the app, enter the code, and authorize access.

> **Note:** Organizations can restrict third-party OAuth apps. If yours does, an organization owner needs to approve this app before it
> can access private organization data.

## With a personal access token

Use a **classic** token. Fine-grained tokens also work, but GitHub does not support them for notifications, packages, your personal
projects, or repositories owned by other people that you contribute to.

1. In the app, tap **Use a personal access token**, then **Create token on github.com** (or open
   [this pre-filled link](https://github.com/settings/tokens/new?scopes=repo,workflow,notifications,user,admin:org,gist,project,write:packages,delete:packages,delete_repo,admin:org_hook,admin:public_key,admin:ssh_signing_key,admin:gpg_key,admin:repo_hook,codespace,read:audit_log,copilot&description=Better%20GitHub%20Mobile)
   on a computer). Both pre-select all scopes the app uses.
2. Under **Expiration**, choose how long the token should stay valid. When it expires, generate a new one and update it in the app under
   **Settings → Accounts**.
3. Scroll to the bottom, click **Generate token**, and copy it (it starts with `ghp_`). GitHub only shows the token once.
4. Paste the token into the app and tap **Sign in**.
5. **SAML SSO organizations:** If an organization requires SAML single sign-on, open
   [github.com/settings/tokens](https://github.com/settings/tokens), click **Configure SSO** next to your token, and authorize it for
   that organization.

If you prefer to navigate there manually instead of using the pre-filled link, go to **Settings → Developer settings → Personal access
tokens → Tokens (classic) → Generate new token → Generate new token (classic)** and select these scopes:

| Scope | Used for |
|---|---|
| `repo` | Repositories: code, issues, pull requests, and settings |
| `workflow` | Editing GitHub Actions workflow files |
| `notifications` | Your inbox and watched repositories |
| `user` | Your profile, emails, follows, blocked users, and billing |
| `admin:org` | Organizations: members, teams, invitations, and settings |
| `gist` | Creating and editing gists |
| `project` | Project boards |
| `write:packages` | Packages and restoring package versions |
| `delete:packages` | Deleting packages |
| `delete_repo` | Deleting repositories |
| `admin:org_hook` | Organization webhooks |
| `admin:public_key` | SSH keys for Git access |
| `admin:ssh_signing_key` | SSH keys for signing commits |
| `admin:gpg_key` | GPG keys for signing commits |
| `admin:repo_hook` | Repository webhooks |
| `codespace` | Codespaces |
| `read:audit_log` | Organization audit logs |
| `copilot` | Copilot settings |

You can uncheck any scopes you'd rather not grant (such as `delete_repo`), and the app will let you know which features are unavailable
without them. Treat your token like a password: anyone who has it can perform every action its scopes allow on your behalf.

## How tokens are stored

Tokens are stored encrypted using the Android Keystore on Android and the Keychain on iOS, excluded from backups, and sent only to the
GitHub host associated with each account.
