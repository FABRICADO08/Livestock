# Security Policy

## Supported Versions

Security fixes are applied to the latest code on the `main` branch. Production
deploys to Render are built from `main`, so keeping up with `main` keeps you
protected.

| Version / Branch | Supported          |
| ---------------- | ------------------ |
| `main` (latest)  | :white_check_mark: |
| anything older   | :x:                |

## Dependency & Vulnerability Management

- **Dependabot** (`.github/dependabot.yml`) opens weekly pull requests for
  Maven and Android Gradle dependencies, GitHub Actions, and Docker base images whenever new
  versions are published.
- **CI** (`.github/workflows/ci.yml`) builds and tests every push and pull request.
- **CodeQL** is configured through GitHub repository security settings (default setup); it performs static analysis and uploads code-scanning results. There is no custom CodeQL workflow in this repository.
- Repository maintainers should also enable **Dependency graph**,
  **Dependabot alerts**, and **Dependabot security updates** under
  *Settings → Code security* so known CVEs trigger automatic fix PRs
  immediately.

## Reporting a Vulnerability

Please report vulnerabilities privately — do not open a public issue.

Use GitHub's **private vulnerability reporting**:
[Report a vulnerability](https://github.com/FABRICADO08/Livestock/security/advisories/new)

Include a description of the issue, affected component/endpoint, steps to
reproduce, and potential impact. You can expect an acknowledgement within a
few days and a status update once the report is triaged. If the report is
accepted, a fix will be developed and released on `main`, and credit will be
given in the security advisory unless you prefer to remain anonymous.


## Secret handling and incident response

- Never commit `local.properties`, `.env`, OAuth credentials, database connection strings, signing keys or service-account files.
- Store runtime credentials in the deployment platform's secret store and CI-only values in GitHub Actions secrets.
- If a credential is committed or exposed, revoke/rotate it immediately. Removing the file from the current branch does not remove it from Git history; history cleanup must be coordinated after rotation.
- Production session cookies must remain Secure and HttpOnly. Credentialed CORS requests must use an explicit origin allowlist.
- Android builds must receive the Google web client ID through a local Gradle property or CI secret; do not hardcode private signing material in the repository.
