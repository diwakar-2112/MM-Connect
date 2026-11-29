#!/usr/bin/env bash
set -euo pipefail
umask 077
unset APP_IMAGE

# Installed by the operator as /usr/local/sbin/mm-connect-deploy-api.
# Standard input carries a metadata line followed by the compressed image.
config_dir=/etc/mm-connect
env_file="$config_dir/server.env"
compose_file=/home/ubuntu/mm-connect-testing-r1/deploy/compose.prod.yaml

fail() {
  printf '%s\n' "$*" >&2
  exit 1
}

IFS=' ' read -r commit release checksum extra || fail 'Missing release metadata.'
[[ "$commit" =~ ^[a-f0-9]{40}$ && "$release" =~ ^[0-9]{1,20}-[0-9]{1,8}$ \
   && "$checksum" =~ ^[a-f0-9]{64}$ && -z "$extra" ]] || fail 'Invalid release metadata.'
[[ -f "$env_file" && -f "$compose_file" ]] || fail 'The existing Lightsail stack is required.'

exec 9>"$config_dir/deploy.lock"
flock -n 9 || fail 'Another API deployment is running.'

image="mm-connect-api:testing-$commit-$release"
work_dir=$(mktemp -d "$config_dir/.deploy.XXXXXXXXXX")
archive="$work_dir/image.tar.gz"
original_env="$work_dir/original.env"
next_env="$work_dir/server.env"
trap 'rm -f -- "$archive" "$original_env" "$next_env"; rmdir -- "$work_dir"' EXIT

compose() {
  docker compose --project-name mm-connect-testing --file "$compose_file" --env-file "$env_file" "$@"
}

[[ -n "$(compose ps --status running --quiet db)" && -n "$(compose ps --status running --quiet proxy)" ]] \
  || fail 'Start the existing database and proxy before deploying an API image.'

cat > "$archive"
printf '%s  %s\n' "$checksum" "$archive" | sha256sum --check --status \
  || fail 'The uploaded image checksum does not match.'
docker image load --input "$archive"
rm -f -- "$archive"
metadata=$(docker image inspect --format '{{.Os}}/{{.Architecture}} {{index .Config.Labels "org.opencontainers.image.revision"}}' "$image")
[[ "$metadata" == "linux/amd64 $commit" ]] || fail 'The image does not match the requested revision or platform.'

# Preserve runtime inputs, including any edits made while the image was uploaded.
cp -- "$env_file" "$original_env"
awk -v image="$image" '
  /^[[:space:]]*(export[[:space:]]+)?APP_IMAGE[[:space:]]*=/ {
    count++; print "APP_IMAGE=" image; next
  }
  { print }
  END { if (count != 1) exit 1 }
' "$original_env" > "$next_env" || fail 'Expected exactly one APP_IMAGE in server.env.'
docker compose --project-name mm-connect-testing --file "$compose_file" --env-file "$next_env" config --quiet

previous=$(compose ps --all --quiet api)
if [[ -n "$previous" ]]; then
  printf 'Previous API image: %s\n' "$(docker inspect --format '{{.Config.Image}}' "$previous")"
fi

# Save the selected release for later Compose commands. Flyway runs at API startup.
cmp -s -- "$original_env" "$env_file" || fail 'server.env changed during deployment. Rerun after the edit is saved.'
mv -f -- "$next_env" "$env_file"
compose up -d --no-deps --pull never --wait --wait-timeout 240 api
container=$(compose ps --quiet api)
expected=$(docker image inspect --format '{{.Id}}' "$image")
actual=$(docker inspect --format '{{.Image}}' "$container")
[[ "$actual" == "$expected" ]] || fail 'Compose is running a different API image.'
printf 'Healthy API image: %s\n' "$image"
