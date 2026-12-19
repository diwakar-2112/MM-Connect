# Backend deployment files

These files describe the Ubuntu Lightsail testing stack. The admin UI deploys
separately and shares the backend with the member app.

For branch-triggered API updates, see [GitHub Actions setup](github-actions.md).

## What each file does

| File | Purpose |
| --- | --- |
| [Dockerfile](../Dockerfile) | Builds Java 17 API in a fresh build stage; runs it as UID 10001 |
| [.dockerignore](../.dockerignore) | Keeps local settings, credentials, test pages and workspace files out of the image build |
| [Production settings](../src/main/resources/application-prod.yml) | External credentials, strict CORS, five database connections, no dev helpers or Swagger |
| [compose.prod.yaml](compose.prod.yaml) | Private PostgreSQL, API and public Caddy proxy; persistent volumes, limits and bounded logs |
| [Caddyfile](Caddyfile) | HTTPS for the configured API domain; forwards /v1/* and /actuator/health only |
| [Database initialization](postgres/01-create-app-user.sh) | Creates a non-superuser app database owner on a fresh volume |
| [.env.example](.env.example) | Empty runtime-input template; not usable credentials |

The local `compose.yaml` and `application.yml` are unchanged. The container image
excludes the local base configuration and explicitly activates `prod`; therefore
the production YAML contains all required base settings. No migration was edited.

## Before first startup

Do not start the stack yet. Remaining guided steps are S3/IAM setup, private
credentials, allowed browser origins, building/transferring the API image, and
reviewing the rendered configuration. `up` starts PostgreSQL, initializes its
empty volume and causes Flyway migrations to run when the API starts.

1. Build the API image on a developer/CI machine, not the 1 GB server. From the
   backend root, the eventual command is `docker build --pull -t mm-connect-api:testing-r1 .`.
   This downloads images/dependencies; it has not been run during preparation.
   Use a new release tag each time. Transfer the image or publish it to a registry;
   the production Compose deliberately has no build section.
2. Transfer the `deploy/` files with their directory structure. Shell files must
   use LF line endings. The repository attributes enforce that for checkout.
3. Copy `.env.example` outside Git to `/etc/mm-connect/server.env` and fill it
   privately. Restrict the file to its operator (`chmod 600`). Use separate random
   database admin/app passwords, and at least 32 random characters for JWT_SECRET.
   Single-quote values in the env file if they contain `$` or `#`; generated hex
   values avoid interpolation issues. Do not send this populated file to chat.
4. Put the Firebase Admin JSON at `/etc/mm-connect/firebase-admin.json`. The API
   runs as UID:GID 10001:10001: set that file's owner to `10001:10001` and mode
   `0400` so the read-only bind mount is readable by the API. Keep its host parent
   directory private. Docker Compose bind mounts preserve host file permissions.
   Never COPY this key into the image or paste its contents into logs/chat.
5. Provide private S3 bucket/region and least-privilege storage access credentials.
   This setup has no configured EC2-style workload role, so the
   Compose template explicitly requires environment access keys. Java's default
   AWS credentials chain is used; no MinIO endpoint or public bucket is required.
   Later deployments on role-capable hosts can use role credentials after adapting
   Compose inputs. S3 CORS must separately permit actual frontend origins for
   direct browser PUT/GET; bucket provisioning/policy is not part of these files.
6. Set exact comma-separated CORS_ALLOWED_ORIGINS for actual web clients, with
   scheme and optional port but no trailing slash/path/wildcard. A blank value
   intentionally blocks cross-origin browser access, not native Flutter. Add the
   admin UI's origin later, without deploying another backend.
7. Keep API_DOMAIN set to `mmconnect-api.qa-console.in` and supply ACME_EMAIL.
   DNS must resolve to the static server IPv4, with TCP80/443 reachable. Caddy
   obtains/renews certificates after startup; its data/config volumes preserve
   that state. No AAAA record until IPv6 works end to end.
8. Optional first staff setup: enable STAFF_BOOTSTRAP_ENABLED with private username
   and password only for the first fresh staff database. After first successful
   setup disable it and remove the bootstrap password. Existing accounts are not
   reset by changing these settings. Member Firebase authentication stays unchanged.

## Configuration review and eventual startup

From the backend checkout root, configuration-only validation is:

```bash
sudo docker compose --env-file /etc/mm-connect/server.env -f deploy/compose.prod.yaml config --quiet
```

This parses the configuration without starting containers. It does not establish
that credentials, the image, mounted-file permissions, or network services work.
Do not share plain `config` output: it expands private values. After the guided
review explicitly reaches startup, the command is:

```bash
sudo docker compose --env-file /etc/mm-connect/server.env -f deploy/compose.prod.yaml up -d --wait
```

Then inspect `ps`, private logs with secrets redacted, and
`https://mmconnect-api.qa-console.in/actuator/health`. Startup ordering waits for
the database and API health checks. An unhealthy running container is not an
automatic rollback or a full end-to-end test.

Only Caddy publishes TCP80/443. API8080 and DB5432 have no host mapping; the DB
network is internal. Retain cloud firewall rules and review Docker/host rules too.
Do not add a public database port just to connect DBeaver; use an authorized SSH
tunnel or `docker compose exec` for a later administrative task.

## Android push on Lightsail

Push defaults to off. The existing mounted Firebase service-account JSON must
belong to the configured push project. In the Google project, verify that the
FCM HTTP v1 API is enabled and the service account has
`cloudmessaging.messages.create`.

Keep `PUSH_NOTIFICATIONS_ENABLED=false` during deployment preparation. With an
FCM-enabled Android test build ready, set `PUSH_FIREBASE_PROJECT_ID=mm-connect-255c4`,
`PUSH_ANDROID_PACKAGE_NAME=com.milan.matrimony`, and
`PUSH_NOTIFICATIONS_ENABLED=true` in the private runtime environment. The app
uses the existing Firebase credential mount and Flyway applies V21. Check the
packaged deployment and a real registered Android device before promoting it.

## Data, memory and rollback

- PostgreSQL volume is persistent. **Never use `down -v`** on data you want to
  keep. Keep the Compose project name/volume mapping stable across releases.
- App DB role owns the application database/schema for Flyway but is not a
  PostgreSQL superuser. DB initialization runs once on an empty volume. Changing
  env passwords later does not rotate database roles; rotation is a separate task.
- The 1 GB host has a 2 GB swap buffer. Limits are a testing starting point:
  API512 MiB, DB192 MiB, proxy96 MiB, with bounded JVM heap/native allocations.
  OS overhead can still cause swapping or OOM. Measure real startup/load, check
  restart counts and resize if needed. This is not a 500-concurrent-user guarantee.
- Tagged API images allow an application rollback by selecting the previous
  APP_IMAGE. Flyway schema changes are not undone by image rollback. Back up and
  verify schema compatibility before applying releases. Backup/restore scripts,
  scheduling and off-account recovery copies are still required before real data.
- Recreating a server requires the DB backup, actual S3 objects, private settings,
  Firebase project, and DNS switch. A short maintenance window is expected for
  dump/restore migration. Preserve new writes when planning rollback.
- Automatic OS patch policy, SSH source restrictions, edge login rate limiting
  and backup alerts remain separate work. The deployment workflow uses the
  existing server and configured external services.
