# Deploy the testing API from GitHub Actions

Push a reviewed backend release to `deploy/testing`. The
[workflow](../.github/workflows/deploy-testing.yml) runs backend tests, builds an
AMD64 Docker image on GitHub, sends it to the existing Lightsail instance over
SSH, and checks the public HTTPS health endpoint. The image tag includes the
commit and GitHub run attempt. A queued run must still point at the current
branch head before it can deploy. [GitHub push filters](https://docs.github.com/en/actions/reference/workflows-and-actions/workflow-syntax#onpushbranchestagsbranches-ignoretags-ignore).

The [server helper](deploy-testing-api.sh) uses the existing `mm-connect-testing`
Compose project and `/etc/mm-connect/server.env`. It saves the new `APP_IMAGE`
and recreates the `api` service. PostgreSQL, Caddy, their volumes, and the other
runtime settings stay in place. Flyway applies pending migrations when the API
starts. Expect a short API interruption on this single-server stack.

## 1. Install the server helper once

Transfer `deploy/deploy-testing-api.sh` to the Lightsail user's home directory
as `mm-connect-deploy-api.sh` using the existing operator SSH connection. Then
run this in the Lightsail terminal.

```bash
sudo install -o root -g root -m 0755 ~/mm-connect-deploy-api.sh /usr/local/sbin/mm-connect-deploy-api
sudo bash -n /usr/local/sbin/mm-connect-deploy-api
```

The helper expects the current release layout at
`/home/ubuntu/mm-connect-testing-r1/deploy/compose.prod.yaml` and a running `db`
and `proxy`. Keep `/etc/mm-connect` writable by root only and `server.env` private.
If the operator moves the Compose bundle, update the installed helper's path.

## 2. Give Actions a dedicated SSH key

Generate a new key locally. In PowerShell, use a new filename and leave the
passphrase empty for the unattended runner.

```powershell
$key = Join-Path $env:USERPROFILE '.ssh\mm-connect-lightsail-actions'
ssh-keygen -t ed25519 -C 'mm-connect-lightsail-actions' -f $key
Get-Content -LiteralPath "$key.pub"
```

Append the public key to `~ubuntu/.ssh/authorized_keys` as one line with the
following prefix. Preserve the operator's existing lines. The Ubuntu account's
existing noninteractive `sudo` access is required for this forced command.

```text
restrict,command="/usr/bin/sudo -n /usr/local/sbin/mm-connect-deploy-api" ssh-ed25519 <public-key-body> mm-connect-lightsail-actions
```

This key authenticates only the deploy command. Treat its private part as access
to publish backend code. Keep it in an Actions secret in a repository whose
workflow editors you trust. [SSH key options](https://man.openbsd.org/sshd#AUTHORIZED_KEYS_FILE_FORMAT).

## 3. Set the GitHub inputs

Open repository **Settings → Secrets and variables → Actions**. Create two
repository variables and one repository secret. [GitHub Actions secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets).

| Name | Type | Value |
| --- | --- | --- |
| `LIGHTSAIL_HOST` | Variable | Lightsail's attached public IPv4 address or its DNS-only host name |
| `LIGHTSAIL_KNOWN_HOSTS` | Variable | One `known_hosts` entry for that exact hostname or IP and the instance's SSH host public key |
| `LIGHTSAIL_DEPLOY_KEY` | Secret | Contents of the new private deployment key, with the header and footer |

Get the host public key over your existing trusted Lightsail browser SSH
terminal with `sudo cat /etc/ssh/ssh_host_ed25519_key.pub`. For the
`known_hosts` entry, prefix the first two fields of that output with the exact
value of `LIGHTSAIL_HOST`, separated by spaces. The runner verifies this host key
on every deploy. SSH TCP 22 must already be reachable from the Actions runner.

Application secrets stay in `/etc/mm-connect/server.env` and the existing
Firebase file on the server.

## 4. Deploy and verify

Commit the workflow with the backend tree, including `Dockerfile`, `.dockerignore`,
the production profile, and the migrations. Push the reviewed commit to
`deploy/testing` and open the GitHub Actions run. A passing run means the new
container reached its health check and the API answered `UP` over HTTPS.
Verify the intended feature from the portal after the first deployment.

The job records the previous image tag. If an update fails after the new image
is selected, inspect the server before choosing a rollback. An image rollback
requires a schema-compatible old release because applied migrations persist.
Compose configuration and proxy changes still use the operator's server
deployment steps. Keep track of retained images as releases accumulate.
